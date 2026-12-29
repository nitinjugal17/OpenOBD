package com.example.openobd.ui

import android.app.Application
import com.example.openobd.domain.obd.probeBatteryBmsReadOnly
import com.example.openobd.domain.obd.probeTpmsDidReadOnly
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
import kotlinx.coroutines.flow.update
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
    val errorMessage: String? = null,
    val simulatorScenario: SimulatorScenario = SimulatorScenario.LEAN_VACUUM_LEAK,
    val consecutiveEmptyPolls: Int = 0,
    val lastLiveDataAtMs: Long? = null,
    val discoveryFailed: Boolean = false,
    val discoveryFailureDetail: String? = null,
    val linkWasLost: Boolean = false,
    val linkHealth: com.example.openobd.domain.transport.VehicleLinkHealth =
        com.example.openobd.domain.transport.VehicleLinkHealth.disconnected(),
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
    val obdSessionLogger = com.example.openobd.data.logging.ObdSessionLogger(application)
    val scanner = AndroidDeviceScanner(application)
    private val protocolEngine = Elm327ProtocolEngine()
    val lastRawFrame: StateFlow<String> = protocolEngine.lastRawFrame
    private var lastConnectTapDeviceId: String? = null
    private var lastConnectTapMs: Long = 0L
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
    private val batteryClient = com.example.openobd.data.transport.AndroidBatteryHardwareClient(application)
    private var batteryFeedJob: Job? = null
    private var batteryTestJob: Job? = null
    private var batteryStartMs: Long = System.currentTimeMillis()
    private val tpmsClient = com.example.openobd.data.transport.AndroidTpmsClient(application)
    private val usbBtClient = com.example.openobd.data.transport.UsbBluetoothHciClient(application)
    private var tpmsSimJob: Job? = null
    private var tpmsLiveTestJob: Job? = null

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

    private val _integrityReport = MutableStateFlow(
        com.example.openobd.data.security.AppIntegrityGuard.inspect(application)
    )
    val integrityReport: StateFlow<com.example.openobd.domain.security.IntegrityReport> =
        _integrityReport.asStateFlow()

    fun refreshIntegrityReport(): com.example.openobd.domain.security.IntegrityReport {
        val updated = com.example.openobd.data.security.AppIntegrityGuard.inspect(getApplication())
        _integrityReport.value = updated
        return updated
    }

    init {
        localEngine.refreshFileMetadata()
    }

    @Volatile private var activeTransport: ObdTransport? = null
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val lifecycleDispatcher = Dispatchers.IO.limitedParallelism(1)
    private var connectJob: Job? = null
    private var autoDetectJob: Job? = null
    private val autoDetectGen = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var connectAttemptId: Long = 0L
    private var pollingJob: Job? = null
    private var transportStateJob: Job? = null
    private var reconnectJob: Job? = null
    private var lastConnectedDevice: ObdDevice? = null
    @Volatile private var userRequestedDisconnect: Boolean = false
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

    private val _partScanState = MutableStateFlow<com.example.openobd.domain.ai.PartScanUiState>(
        com.example.openobd.domain.ai.PartScanUiState.Idle
    )
    val partScanState: StateFlow<com.example.openobd.domain.ai.PartScanUiState> = _partScanState.asStateFlow()

    private val _isDragSuiteOpen = MutableStateFlow(false)
    val isDragSuiteOpen: StateFlow<Boolean> = _isDragSuiteOpen.asStateFlow()

    private val _isDynoOpen = MutableStateFlow(false)
    val isDynoOpen: StateFlow<Boolean> = _isDynoOpen.asStateFlow()

    private val gForceTracker = com.example.openobd.data.sensor.AndroidGForceSensorTracker(application)
    private val gForceProcessor = com.example.openobd.domain.gforce.GForceProcessor()
    private val gForceLogBuffer = com.example.openobd.domain.export.GForceLogBuffer()
    private var gForceSimJob: Job? = null

    private val _gForceLogCount = MutableStateFlow(0)
    val gForceLogCount: StateFlow<Int> = _gForceLogCount.asStateFlow()

    private val _isGForceOpen = MutableStateFlow(false)
    val isGForceOpen: StateFlow<Boolean> = _isGForceOpen.asStateFlow()

    private val _gForceUiState = MutableStateFlow(
        com.example.openobd.domain.gforce.GForceUiState(
            hasSensor = gForceTracker.status.value.hasSensor,
            sensorName = gForceTracker.status.value.sensorName,
            usesLinearAccel = gForceTracker.status.value.usesLinearAccel,
            statusMessage = gForceTracker.status.value.message,
        )
    )
    val gForceUiState: StateFlow<com.example.openobd.domain.gforce.GForceUiState> = _gForceUiState.asStateFlow()

    private val egtCalculator = com.example.openobd.domain.egt.EgtAndTurbineCalculator()
    private var egtSimJob: Job? = null
    private var egtLastBundlePollMs: Long = 0L

    private val _isEgtScreenOpen = MutableStateFlow(false)
    val isEgtScreenOpen: StateFlow<Boolean> = _isEgtScreenOpen.asStateFlow()

    private val _egtUiState = MutableStateFlow(com.example.openobd.domain.egt.EgtMonitorUiState())
    val egtUiState: StateFlow<com.example.openobd.domain.egt.EgtMonitorUiState> = _egtUiState.asStateFlow()

    private val acousticManager = com.example.openobd.data.audio.AndroidAcousticCaptureManager(application)
    private val acousticEngine = com.example.openobd.domain.acoustics.AcousticAnalyzerEngine()
    private var acousticSimJob: Job? = null

    private val _isAcousticOpen = MutableStateFlow(false)
    val isAcousticOpen: StateFlow<Boolean> = _isAcousticOpen.asStateFlow()
    private val _isCarXRayOpen = MutableStateFlow(false)
    val isCarXRayOpen: StateFlow<Boolean> = _isCarXRayOpen.asStateFlow()
    private val _isFogVisionOpen = MutableStateFlow(false)
    val isFogVisionOpen: StateFlow<Boolean> = _isFogVisionOpen.asStateFlow()
    private val _isAndroidAutoOpen = MutableStateFlow(false)
    val isAndroidAutoOpen: StateFlow<Boolean> = _isAndroidAutoOpen.asStateFlow()
    val androidAutoController = com.example.openobd.data.androidauto.AndroidAutoController(application) {
        settingsRepository.settings.value.androidAutoConfig
    }
    val androidAutoState: StateFlow<com.example.openobd.domain.androidauto.AaHeadUnitState> = androidAutoController.state
    val mechObdiumRepository = com.example.openobd.data.mechobdium.OpenMechanicObdiumRepository(application)
    private val _isMechObdiumOpen = MutableStateFlow(false)
    val isMechObdiumOpen: StateFlow<Boolean> = _isMechObdiumOpen.asStateFlow()
    private val _mechObdiumInitialQuery = MutableStateFlow("")
    val mechObdiumInitialQuery: StateFlow<String> = _mechObdiumInitialQuery.asStateFlow()
    private val _mechObdiumStats = MutableStateFlow(
        com.example.openobd.domain.mechobdium.MechObdiumCoverageStats(0, 0, 0, 0, 0, 0),
    )
    val mechObdiumStats: StateFlow<com.example.openobd.domain.mechobdium.MechObdiumCoverageStats> = _mechObdiumStats.asStateFlow()
    val nhtsaVpicRepository = com.example.openobd.data.vpic.NhtsaVpicRepository(application)
    val repairGuideRepository = com.example.openobd.data.vpic.RepairGuideRepository(
        context = application,
        apiKeyProvider = { settingsRepository.settings.value.repairGuideApiKey },
        baseUrlProvider = { settingsRepository.settings.value.repairGuideBaseUrl },
    )
    private val _isVpicGuidesOpen = MutableStateFlow(false)
    val isVpicGuidesOpen: StateFlow<Boolean> = _isVpicGuidesOpen.asStateFlow()
    private val _vpicGuidesUiState = MutableStateFlow(com.example.openobd.ui.vpic.VpicAndGuidesUiState())
    val vpicGuidesUiState: StateFlow<com.example.openobd.ui.vpic.VpicAndGuidesUiState> = _vpicGuidesUiState.asStateFlow()
    val connectorLibsRepository = com.example.openobd.data.connectors.ConnectorLibsRepository(application)
    private var collatedReportJob: Job? = null
    private val _isConnectorHubOpen = MutableStateFlow(false)
    val isConnectorHubOpen: StateFlow<Boolean> = _isConnectorHubOpen.asStateFlow()
    private val _collatedReportUiState = MutableStateFlow(com.example.openobd.ui.connectors.CollatedReportUiState())
    val collatedReportUiState: StateFlow<com.example.openobd.ui.connectors.CollatedReportUiState> = _collatedReportUiState.asStateFlow()
    val obdexRepository = com.example.openobd.data.obdex.ObdexRepository(application)
    private val repairManualStore = com.example.openobd.data.masterreport.RepairManualStore(application)
    private var masterReportJob: Job? = null
    private val _isMasterReportOpen = MutableStateFlow(false)
    val isMasterReportOpen: StateFlow<Boolean> = _isMasterReportOpen.asStateFlow()
    private val _masterReportUiState = MutableStateFlow(com.example.openobd.ui.masterreport.MasterReportUiState())
    val masterReportUiState: StateFlow<com.example.openobd.ui.masterreport.MasterReportUiState> = _masterReportUiState.asStateFlow()
    private var allLibsHubJob: Job? = null
    private var allLibsCleanupJob: Job? = null
    private val _isAllLibsHubOpen = MutableStateFlow(false)
    val isAllLibsHubOpen: StateFlow<Boolean> = _isAllLibsHubOpen.asStateFlow()
    private val _allLibsHubUiState = MutableStateFlow(com.example.openobd.ui.unified.AllLibsHubUiState())
    val allLibsHubUiState: StateFlow<com.example.openobd.ui.unified.AllLibsHubUiState> = _allLibsHubUiState.asStateFlow()
    val operationCharmRepository = com.example.openobd.data.charm.OperationCharmRepository(application)
    private var charmJob: Job? = null
    private val _isCharmOpen = MutableStateFlow(false)
    val isCharmOpen: StateFlow<Boolean> = _isCharmOpen.asStateFlow()
    private val _charmUiState = MutableStateFlow(com.example.openobd.domain.charm.CharmUiState())
    val charmUiState: StateFlow<com.example.openobd.domain.charm.CharmUiState> = _charmUiState.asStateFlow()
    val federatedStackRepository = com.example.openobd.data.stack.FederatedStackRepository(application)
    private var stackTraceJob: Job? = null
    private var stackApiJob: Job? = null
    private val _isStackHubOpen = MutableStateFlow(false)
    val isStackHubOpen: StateFlow<Boolean> = _isStackHubOpen.asStateFlow()
    private val _stackUiState = MutableStateFlow(com.example.openobd.domain.stack.StackUiState())
    val stackUiState: StateFlow<com.example.openobd.domain.stack.StackUiState> = _stackUiState.asStateFlow()
    val assetVaultRepository = com.example.openobd.data.vault.OfflineAssetVaultRepository(application)
    val federatedDb = com.example.openobd.data.stack.FederatedSqliteDatabase(application)
    private var vaultJob: Job? = null
    private val _isVaultOpen = MutableStateFlow(false)
    val isVaultOpen: StateFlow<Boolean> = _isVaultOpen.asStateFlow()
    private val _vaultUiState = MutableStateFlow(com.example.openobd.domain.vault.VaultUiState())
    val vaultUiState: StateFlow<com.example.openobd.domain.vault.VaultUiState> = _vaultUiState.asStateFlow()
    private val vitalSnapshotController = com.example.openobd.data.vitals.VitalSnapshotController(application, repository)
    val vitalRecorderState: StateFlow<com.example.openobd.data.vitals.VitalRecorderLiveState> = vitalSnapshotController.liveState
    val vitalTrips: StateFlow<List<com.example.openobd.domain.vitals.VitalTripRecord>> =
        repository.vitalTrips.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _isVitalSnapshotsOpen = MutableStateFlow(false)
    val isVitalSnapshotsOpen: StateFlow<Boolean> = _isVitalSnapshotsOpen.asStateFlow()
    private val electricalMonitorController = com.example.openobd.data.electrical.ElectricalMonitorController(
        context = application,
        repository = repository,
        sessionLogger = obdSessionLogger,
    )
    val liveElectricalSnapshot: StateFlow<com.example.openobd.domain.electrical.LiveElectricalSnapshot> =
        electricalMonitorController.liveSnapshot
    val electricalCrankEvents: StateFlow<List<com.example.openobd.domain.electrical.CrankBreakoutEventRecord>> =
        repository.electricalCrankEvents.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val electricalTripSummaries: StateFlow<List<com.example.openobd.domain.electrical.ElectricalTripSummaryRecord>> =
        repository.electricalTripSummaries.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _isCrankAmpsOpen = MutableStateFlow(false)
    val isCrankAmpsOpen: StateFlow<Boolean> = _isCrankAmpsOpen.asStateFlow()
    private val _vitalComparisonReport = MutableStateFlow<com.example.openobd.domain.vitals.TripComparisonReport?>(null)
    val vitalComparisonReport: StateFlow<com.example.openobd.domain.vitals.TripComparisonReport?> = _vitalComparisonReport.asStateFlow()
    private val _vitalSelectedTripSamples = MutableStateFlow<List<com.example.openobd.domain.vitals.VehicleVitalSnapshot>>(emptyList())
    val vitalSelectedTripSamples: StateFlow<List<com.example.openobd.domain.vitals.VehicleVitalSnapshot>> = _vitalSelectedTripSamples.asStateFlow()
    private val _selectedCar3dPartId = MutableStateFlow<com.example.openobd.domain.car3d.Car3dPartId?>(
        com.example.openobd.domain.car3d.Car3dPartId.ENGINE_BLOCK
    )
    val selectedCar3dPartId: StateFlow<com.example.openobd.domain.car3d.Car3dPartId?> = _selectedCar3dPartId.asStateFlow()
    private val _accessoryLoadState = MutableStateFlow(com.example.openobd.domain.car3d.AccessoryLoadState())
    val accessoryLoadState: StateFlow<com.example.openobd.domain.car3d.AccessoryLoadState> = _accessoryLoadState.asStateFlow()
    private val _car3dCaruspexEngineText = MutableStateFlow("")
    val car3dCaruspexEngineText: StateFlow<String> = _car3dCaruspexEngineText.asStateFlow()
    private val _userDisplacementOverride = MutableStateFlow(false)
    val userDisplacementOverride: StateFlow<Boolean> = _userDisplacementOverride.asStateFlow()
    private val _alwaysOnNoiseMapping = MutableStateFlow(false)
    val alwaysOnNoiseMapping: StateFlow<Boolean> = _alwaysOnNoiseMapping.asStateFlow()
    private val noiseEventIdSeq = AtomicLong(1L)
    private val lastNoiseEventLogByZoneMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val _noiseEventLog = MutableStateFlow<List<com.example.openobd.domain.car3d.AcousticNoiseLogEntry>>(emptyList())
    val noiseEventLog: StateFlow<List<com.example.openobd.domain.car3d.AcousticNoiseLogEntry>> = _noiseEventLog.asStateFlow()

    private val _acousticUiState = MutableStateFlow(
        com.example.openobd.domain.acoustics.AcousticAnalyzerUiState(
            hasMicPermission = acousticManager.hasRecordPermission(),
            availableMics = acousticManager.devices.value,
            statusMessage = acousticManager.statusMessage.value,
        )
    )
    val acousticUiState: StateFlow<com.example.openobd.domain.acoustics.AcousticAnalyzerUiState> = _acousticUiState.asStateFlow()

    private val _isCockpitOpen = MutableStateFlow(false)
    val isCockpitOpen: StateFlow<Boolean> = _isCockpitOpen.asStateFlow()

    private val wiringRepository = com.example.openobd.data.wiring.WiringDiagramRepository(application)
    private var wiringBoardLoaded = false

    private val _isWiringScreenOpen = MutableStateFlow(false)
    val isWiringScreenOpen: StateFlow<Boolean> = _isWiringScreenOpen.asStateFlow()

    private val _wiringUiState = MutableStateFlow(com.example.openobd.domain.wiring.WiringUiState())
    val wiringUiState: StateFlow<com.example.openobd.domain.wiring.WiringUiState> = _wiringUiState.asStateFlow()

    private val _isFullScanOpen = MutableStateFlow(false)
    val isFullScanOpen: StateFlow<Boolean> = _isFullScanOpen.asStateFlow()

    private val _fullScanReport = MutableStateFlow<com.example.openobd.domain.obd.FullVehicleScanReport?>(null)
    val fullScanReport: StateFlow<com.example.openobd.domain.obd.FullVehicleScanReport?> = _fullScanReport.asStateFlow()

    private val _isAllSensorsOpen = MutableStateFlow(false)
    val isAllSensorsOpen: StateFlow<Boolean> = _isAllSensorsOpen.asStateFlow()

    private val _allSensorsReport = MutableStateFlow<com.example.openobd.domain.obd.AllUnitsSensorReport?>(null)
    val allSensorsReport: StateFlow<com.example.openobd.domain.obd.AllUnitsSensorReport?> = _allSensorsReport.asStateFlow()

    private val dtcBookmarkPrefs = application.getSharedPreferences("openobd_dtc_bookmarks", android.content.Context.MODE_PRIVATE)
    private val _isDtcDatabaseOpen = MutableStateFlow(false)
    val isDtcDatabaseOpen: StateFlow<Boolean> = _isDtcDatabaseOpen.asStateFlow()

    private val _dtcDatabaseInitialQuery = MutableStateFlow("")
    val dtcDatabaseInitialQuery: StateFlow<String> = _dtcDatabaseInitialQuery.asStateFlow()

    private val _bookmarkedDtcCodes = MutableStateFlow(
        dtcBookmarkPrefs.getStringSet("codes", emptySet())?.toSet().orEmpty()
    )
    val bookmarkedDtcCodes: StateFlow<Set<String>> = _bookmarkedDtcCodes.asStateFlow()

    private val _dtcAiAdviceMap = MutableStateFlow<Map<String, com.example.openobd.domain.ai.DtcAiAdvisorState>>(emptyMap())
    val dtcAiAdviceMap: StateFlow<Map<String, com.example.openobd.domain.ai.DtcAiAdvisorState>> = _dtcAiAdviceMap.asStateFlow()

    private val _dtcVerificationMap = MutableStateFlow<Map<String, com.example.openobd.domain.ai.OfficialVerificationState>>(emptyMap())
    val dtcVerificationMap: StateFlow<Map<String, com.example.openobd.domain.ai.OfficialVerificationState>> = _dtcVerificationMap.asStateFlow()

    private val _specVerificationState = MutableStateFlow<com.example.openobd.domain.ai.OfficialVerificationState>(
        com.example.openobd.domain.ai.OfficialVerificationState.Idle
    )
    val specVerificationState: StateFlow<com.example.openobd.domain.ai.OfficialVerificationState> = _specVerificationState.asStateFlow()

    private val _isBatteryTesterOpen = MutableStateFlow(false)
    val isBatteryTesterOpen: StateFlow<Boolean> = _isBatteryTesterOpen.asStateFlow()

    private val _batteryUiState = MutableStateFlow(com.example.openobd.domain.battery.BatteryTesterUiState())
    val batteryUiState: StateFlow<com.example.openobd.domain.battery.BatteryTesterUiState> = _batteryUiState.asStateFlow()

    val savedBatteryTests: StateFlow<List<com.example.openobd.domain.battery.SavedBatteryTest>> = repository.batteryTests
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isTpmsOpen = MutableStateFlow(false)
    val isTpmsOpen: StateFlow<Boolean> = _isTpmsOpen.asStateFlow()

    private val _tpmsUiState = MutableStateFlow(
        com.example.openobd.domain.tpms.TpmsUiState(
            savedSensors = settingsRepository.settings.value.savedTpmsSensors,
            monitoringConfig = settingsRepository.settings.value.tpmsMonitoringConfig,
            showAllNearbyBle = settingsRepository.settings.value.tpmsMonitoringConfig.autoIncludeAllBleSensors,
            isStorageEncrypted = settingsRepository.settings.value.isKeyStorageEncrypted,
            loadConfig = settingsRepository.settings.value.tpmsLoadConfig
                ?: com.example.openobd.domain.tpms.TireLoadConfig(
                    curbWeightKg = settingsRepository.settings.value.dynoConfig.curbWeightKg,
                    ambientTempC = settingsRepository.settings.value.dynoConfig.ambientTempC,
                ),
        )
    )
    val tpmsUiState: StateFlow<com.example.openobd.domain.tpms.TpmsUiState> = _tpmsUiState.asStateFlow()
    private var lastTpmsPersistAtMs: Long = 0L
    private var tpmsMonitorTickerJob: Job? = null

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

    // --- Offline Honda / Acura Diagnostic Suite (HondaDiagnosticSuite, GPL-3.0-or-later) ---
    val hondaDatabaseStore = com.example.openobd.data.honda.HondaDatabaseStore(application)
    private val _isHondaSuiteOpen = MutableStateFlow(false)
    val isHondaSuiteOpen: StateFlow<Boolean> = _isHondaSuiteOpen.asStateFlow()
    private val _hondaSuiteInitialQuery = MutableStateFlow("")
    val hondaSuiteInitialQuery: StateFlow<String> = _hondaSuiteInitialQuery.asStateFlow()
    private val _isProbingHonda = MutableStateFlow(false)
    val isProbingHonda: StateFlow<Boolean> = _isProbingHonda.asStateFlow()
    private val _hondaLiveProbeReport = MutableStateFlow<com.example.openobd.domain.honda.HondaLiveProbeReport?>(null)
    val hondaLiveProbeReport: StateFlow<com.example.openobd.domain.honda.HondaLiveProbeReport?> = _hondaLiveProbeReport.asStateFlow()

    // --- Offline-First OBDb Catalog & Dynamic GitHub Sync (https://github.com/OBDb, CC BY-SA 4.0) ---
    val obdbRepository = com.example.openobd.data.obdb.ObdbRepository(application)
    private val _isObdbOpen = MutableStateFlow(false)
    val isObdbOpen: StateFlow<Boolean> = _isObdbOpen.asStateFlow()
    private val _isReadingObdbLive = MutableStateFlow(false)
    val isReadingObdbLive: StateFlow<Boolean> = _isReadingObdbLive.asStateFlow()
    private val _obdbLiveReadResult = MutableStateFlow<com.example.openobd.domain.obdb.ObdbLiveReadResult?>(null)
    val obdbLiveReadResult: StateFlow<com.example.openobd.domain.obdb.ObdbLiveReadResult?> = _obdbLiveReadResult.asStateFlow()

    // --- Offline commaai/opendbc CAN DBC Library & Live Sniffer Decoder (MIT License) ---
    val opendbcRepository = com.example.openobd.data.opendbc.OpendbcRepository(application)
    private val _isOpendbcOpen = MutableStateFlow(false)
    val isOpendbcOpen: StateFlow<Boolean> = _isOpendbcOpen.asStateFlow()
    private val _opendbcInitialName = MutableStateFlow("")
    val opendbcInitialName: StateFlow<String> = _opendbcInitialName.asStateFlow()
    private val _opendbcInitialMake = MutableStateFlow("")
    val opendbcInitialMake: StateFlow<String> = _opendbcInitialMake.asStateFlow()
    private val _opendbcEntries = MutableStateFlow<List<com.example.openobd.domain.opendbc.DbcIndexEntry>>(emptyList())
    val opendbcEntries: StateFlow<List<com.example.openobd.domain.opendbc.DbcIndexEntry>> = _opendbcEntries.asStateFlow()
    private val _activeSnifferDbc = MutableStateFlow<com.example.openobd.domain.opendbc.DbcFile?>(null)
    val activeSnifferDbc: StateFlow<com.example.openobd.domain.opendbc.DbcFile?> = _activeSnifferDbc.asStateFlow()

    // --- Offline SenseiIssei/Caruspex Intelligence Hub (MIT + CC BY-SA/CC BY/Apache-2.0/CC0 data) ---
    val caruspexRepository = com.example.openobd.data.caruspex.CaruspexRepository.create(application)
    private val _isCaruspexOpen = MutableStateFlow(false)
    val isCaruspexOpen: StateFlow<Boolean> = _isCaruspexOpen.asStateFlow()
    private val _caruspexInitialTab = MutableStateFlow(com.example.openobd.ui.caruspex.CaruspexTab.VEHICLES)
    val caruspexInitialTab: StateFlow<com.example.openobd.ui.caruspex.CaruspexTab> = _caruspexInitialTab.asStateFlow()
    private val _caruspexInitialQuery = MutableStateFlow("")
    val caruspexInitialQuery: StateFlow<String> = _caruspexInitialQuery.asStateFlow()
    private val _caruspexInitialBrand = MutableStateFlow("")
    val caruspexInitialBrand: StateFlow<String> = _caruspexInitialBrand.asStateFlow()

    // --- AI + All-Local-Libs Motorsport Race Engineer DTC Analyzer ---
    private val _isMotorsportDtcOpen = MutableStateFlow(false)
    val isMotorsportDtcOpen: StateFlow<Boolean> = _isMotorsportDtcOpen.asStateFlow()
    private val _motorsportDtcInitialCode = MutableStateFlow("")
    val motorsportDtcInitialCode: StateFlow<String> = _motorsportDtcInitialCode.asStateFlow()
    private val _motorsportDtcReport = MutableStateFlow<com.example.openobd.domain.dtc.MotorsportDtcReport?>(null)
    val motorsportDtcReport: StateFlow<com.example.openobd.domain.dtc.MotorsportDtcReport?> = _motorsportDtcReport.asStateFlow()
    private val _isAnalyzingMotorsportDtc = MutableStateFlow(false)
    val isAnalyzingMotorsportDtc: StateFlow<Boolean> = _isAnalyzingMotorsportDtc.asStateFlow()
    private val _motorsportAiState = MutableStateFlow<com.example.openobd.domain.dtc.MotorsportAiState>(
        com.example.openobd.domain.dtc.MotorsportAiState.Idle
    )
    val motorsportAiState: StateFlow<com.example.openobd.domain.dtc.MotorsportAiState> = _motorsportAiState.asStateFlow()

    // --- Unified One-Screen Performance Hub & Global Touch-Lock State ---
    private val _isPerfHubOpen = MutableStateFlow(false)
    val isPerfHubOpen: StateFlow<Boolean> = _isPerfHubOpen.asStateFlow()
    private val _isScreenLocked = MutableStateFlow(false)
    val isScreenLocked: StateFlow<Boolean> = _isScreenLocked.asStateFlow()

    // --- Vehicle 360° Tandem Intelligence Hub & External AI Handoff/Import ---
    val savedExternalAiResults: StateFlow<List<com.example.openobd.domain.ai.ExternalAiSavedResult>> =
        repository.externalAiResults.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _isVehicle360Open = MutableStateFlow(false)
    val isVehicle360Open: StateFlow<Boolean> = _isVehicle360Open.asStateFlow()
    private val _vehicle360InitialTab = MutableStateFlow(com.example.openobd.ui.intelligence.Vehicle360Tab.OVERVIEW)
    val vehicle360InitialTab: StateFlow<com.example.openobd.ui.intelligence.Vehicle360Tab> = _vehicle360InitialTab.asStateFlow()
    private val _vehicle360FocusDtc = MutableStateFlow("")
    val vehicle360FocusDtc: StateFlow<String> = _vehicle360FocusDtc.asStateFlow()
    private val _vehicle360Dossier = MutableStateFlow<com.example.openobd.domain.intelligence.Vehicle360Dossier?>(null)
    val vehicle360Dossier: StateFlow<com.example.openobd.domain.intelligence.Vehicle360Dossier?> = _vehicle360Dossier.asStateFlow()
    private val _isBuildingVehicle360 = MutableStateFlow(false)
    val isBuildingVehicle360: StateFlow<Boolean> = _isBuildingVehicle360.asStateFlow()
    private val _externalAiDraftText = MutableStateFlow("")
    val externalAiDraftText: StateFlow<String> = _externalAiDraftText.asStateFlow()
    private val _externalAiDraftSourceApp = MutableStateFlow("ChatGPT")
    val externalAiDraftSourceApp: StateFlow<String> = _externalAiDraftSourceApp.asStateFlow()
    private val _externalAiDraftParsed = MutableStateFlow<com.example.openobd.domain.ai.ExternalAiParsedResult?>(null)
    val externalAiDraftParsed: StateFlow<com.example.openobd.domain.ai.ExternalAiParsedResult?> = _externalAiDraftParsed.asStateFlow()
    private val _externalAiDraftError = MutableStateFlow<String?>(null)
    val externalAiDraftError: StateFlow<String?> = _externalAiDraftError.asStateFlow()

    // --- One-Click 14-Stage All-Libs Master Diagnosis State ---
    private val _isOneClickDiagOpen = MutableStateFlow(false)
    val isOneClickDiagOpen: StateFlow<Boolean> = _isOneClickDiagOpen.asStateFlow()
    private val _isToolHubOpen = MutableStateFlow(false)
    val isToolHubOpen: StateFlow<Boolean> = _isToolHubOpen.asStateFlow()
    private val _isLiveCaptureOpen = MutableStateFlow(false)
    val isLiveCaptureOpen: StateFlow<Boolean> = _isLiveCaptureOpen.asStateFlow()
    private val _liveCaptureTargetDevice = MutableStateFlow<ObdDevice?>(null)
    val liveCaptureTargetDevice: StateFlow<ObdDevice?> = _liveCaptureTargetDevice.asStateFlow()
    private val _liveCaptureReport = MutableStateFlow<com.example.openobd.domain.obd.LiveCaptureReport?>(null)
    val liveCaptureReport: StateFlow<com.example.openobd.domain.obd.LiveCaptureReport?> = _liveCaptureReport.asStateFlow()
    private val _bleDiagnostics = MutableStateFlow<com.example.openobd.domain.transport.BleLinkDiagnostics?>(null)
    val bleDiagnostics: StateFlow<com.example.openobd.domain.transport.BleLinkDiagnostics?> = _bleDiagnostics.asStateFlow()
    private var liveCaptureJob: Job? = null
    private var bleDiagJob: Job? = null
    private val _dashboardCustomizerRequest = MutableStateFlow(0)
    val dashboardCustomizerRequest: StateFlow<Int> = _dashboardCustomizerRequest.asStateFlow()
    private val _oneClickReport = MutableStateFlow<com.example.openobd.domain.intelligence.OneClickDiagnosisReport?>(null)
    val oneClickReport: StateFlow<com.example.openobd.domain.intelligence.OneClickDiagnosisReport?> = _oneClickReport.asStateFlow()
    private val _oneClickExtAiContext = MutableStateFlow("")
    val oneClickExtAiContext: StateFlow<String> = _oneClickExtAiContext.asStateFlow()
    private var oneClickDiagJob: Job? = null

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

    private val _manualFuelOverride = MutableStateFlow<com.example.openobd.domain.obd.DetectedFuelType?>(null)
    val manualFuelOverride: StateFlow<com.example.openobd.domain.obd.DetectedFuelType?> = _manualFuelOverride.asStateFlow()

    private val _detectedVehicle = MutableStateFlow(com.example.openobd.domain.obd.VehicleDetectionResult())
    val detectedVehicle: StateFlow<com.example.openobd.domain.obd.VehicleDetectionResult> = _detectedVehicle.asStateFlow()

    private val _lastDbcFingerprintMatch = MutableStateFlow<com.example.openobd.domain.opendbc.OpendbcFingerprintMatch?>(null)
    val lastDbcFingerprintMatch: StateFlow<com.example.openobd.domain.opendbc.OpendbcFingerprintMatch?> = _lastDbcFingerprintMatch.asStateFlow()

    private val _isReadingEcu = MutableStateFlow(false)
    val isReadingEcu: StateFlow<Boolean> = _isReadingEcu.asStateFlow()

    private val _cleanupReport = MutableStateFlow<DtcCleanupReport?>(null)
    val cleanupReport: StateFlow<DtcCleanupReport?> = _cleanupReport.asStateFlow()

    private val _cleanupProgress = MutableStateFlow<List<DtcCleanupStep>>(emptyList())
    val cleanupProgress: StateFlow<List<DtcCleanupStep>> = _cleanupProgress.asStateFlow()

    private val _lockState = MutableStateFlow(
        VehicleLockState(dtcClearLocked = settingsRepository.settings.value.dtcClearLocked)
    )
    val lockState: StateFlow<VehicleLockState> = _lockState.asStateFlow()
    val obdLogSizeBytes: StateFlow<Long> = obdSessionLogger.logSizeBytes

    private val _isTerminalOpen = MutableStateFlow(false)
    val isTerminalOpen: StateFlow<Boolean> = _isTerminalOpen.asStateFlow()

    private val _terminalInitialFlashTab = MutableStateFlow(false)
    val terminalInitialFlashTab: StateFlow<Boolean> = _terminalInitialFlashTab.asStateFlow()

    private val terminalIdSeq = AtomicLong(1L)
    private val _terminalEntries = MutableStateFlow<List<TerminalLogEntry>>(emptyList())
    val terminalEntries: StateFlow<List<TerminalLogEntry>> = _terminalEntries.asStateFlow()

    private val _terminalHistory = MutableStateFlow<List<String>>(emptyList())
    val terminalHistory: StateFlow<List<String>> = _terminalHistory.asStateFlow()

    private val exclusivePollPauseCount = java.util.concurrent.atomic.AtomicInteger(0)
    private val customPidHoldsBus = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile
    private var manualTerminalPause: Boolean = false

    private val _isPollingPausedForTerminal = MutableStateFlow(false)
    val isPollingPausedForTerminal: StateFlow<Boolean> = _isPollingPausedForTerminal.asStateFlow()

    private fun syncPollingPausedFlag() {
        _isPollingPausedForTerminal.value = manualTerminalPause || exclusivePollPauseCount.get() > 0
    }

    private fun acquireExclusiveObdBus() {
        exclusivePollPauseCount.incrementAndGet()
        syncPollingPausedFlag()
    }

    private fun releaseExclusiveObdBus() {
        exclusivePollPauseCount.updateAndGet { cur -> (cur - 1).coerceAtLeast(0) }
        syncPollingPausedFlag()
    }

    private suspend fun <T> withExclusiveObdBus(block: suspend () -> T): T {
        acquireExclusiveObdBus()
        return try {
            protocolEngine.runExclusiveTransaction {
                block()
            }
        } finally {
            releaseExclusiveObdBus()
        }
    }

    private val _isRunningTerminalCommand = MutableStateFlow(false)
    val isRunningTerminalCommand: StateFlow<Boolean> = _isRunningTerminalCommand.asStateFlow()

    private val _flashState = MutableStateFlow(FlashWorkbenchState())
    val flashState: StateFlow<FlashWorkbenchState> = _flashState.asStateFlow()

    // --- Custom OBD-II Manufacturer PID Command Editor ---
    private val _isCustomPidEditorOpen = MutableStateFlow(false)
    val isCustomPidEditorOpen: StateFlow<Boolean> = _isCustomPidEditorOpen.asStateFlow()

    val customPids: StateFlow<List<com.example.openobd.domain.obd.CustomPidDefinition>> = repository.customPids
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _customPidReadings = MutableStateFlow<Map<Long, com.example.openobd.domain.obd.CustomPidReading>>(emptyMap())
    val customPidReadings: StateFlow<Map<Long, com.example.openobd.domain.obd.CustomPidReading>> = _customPidReadings.asStateFlow()

    private val _isCustomPidPolling = MutableStateFlow(false)
    val isCustomPidPolling: StateFlow<Boolean> = _isCustomPidPolling.asStateFlow()

    private val _customPidPollIntervalMs = MutableStateFlow(1_000L)
    val customPidPollIntervalMs: StateFlow<Long> = _customPidPollIntervalMs.asStateFlow()

    private val _customPidBusyId = MutableStateFlow<Long?>(null)
    val customPidBusyId: StateFlow<Long?> = _customPidBusyId.asStateFlow()

    private var customPidPollingJob: Job? = null

    // --- Engine Oil ("Mobil") Change Check & Car Capacity Database ---
    private val _isOilCheckOpen = MutableStateFlow(false)
    val isOilCheckOpen: StateFlow<Boolean> = _isOilCheckOpen.asStateFlow()

    private val _isProbingOilSensors = MutableStateFlow(false)
    val isProbingOilSensors: StateFlow<Boolean> = _isProbingOilSensors.asStateFlow()

    private val _oilProbeResult = MutableStateFlow(com.example.openobd.domain.oil.OilSensorProbeResult())
    val oilProbeResult: StateFlow<com.example.openobd.domain.oil.OilSensorProbeResult> = _oilProbeResult.asStateFlow()

    private val _oilAssessment = MutableStateFlow<com.example.openobd.domain.oil.OilHealthAssessment?>(null)
    val oilAssessment: StateFlow<com.example.openobd.domain.oil.OilHealthAssessment?> = _oilAssessment.asStateFlow()

    // --- Safe Pace Guard (Average-Speed Toll Corridor Monitor) ---
    private val _isTollMonitorOpen = MutableStateFlow(false)
    val isTollMonitorOpen: StateFlow<Boolean> = _isTollMonitorOpen.asStateFlow()

    private val _tollMetrics = MutableStateFlow<com.example.openobd.domain.toll.TollTimeCheckMetrics?>(null)
    val tollMetrics: StateFlow<com.example.openobd.domain.toll.TollTimeCheckMetrics?> = _tollMetrics.asStateFlow()

    private val _tollNotice = MutableStateFlow<String?>(null)
    val tollNotice: StateFlow<String?> = _tollNotice.asStateFlow()

    private val _paceAdvisorState = MutableStateFlow(com.example.openobd.domain.toll.PaceRouteAdvisorState())
    val paceAdvisorState: StateFlow<com.example.openobd.domain.toll.PaceRouteAdvisorState> = _paceAdvisorState.asStateFlow()

    private var tollTickerJob: Job? = null
    private var recorderCollectJob: Job? = null
    private var paceSearchJob: Job? = null
    private var paceAnalyzeJob: Job? = null
    private var paceOriginJob: Job? = null
    private var paceLiveRoadJob: Job? = null
    private var lastOriginGeocodeLat: Double? = null
    private var lastOriginGeocodeLon: Double? = null
    private var lastOriginGeocodeMs: Long = 0L
    private var lastLiveAheadLat: Double? = null
    private var lastLiveAheadLon: Double? = null
    private var lastLiveAheadMs: Long = 0L
    private var tollLastPersistMs: Long = 0L
    private var tollLastStopAtMs: Long = 0L
    private var tollEarlyWarnedForRun = false
    private var tollWrongDirWarnedForRun = false
    private var tollClearedNotifiedForRun = false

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
    private var manualImportJob: Job? = null
    private var manualSearchJob: Job? = null
    private var lastManualSearchQuery: String = ""

    private val _modelImportStatus = MutableStateFlow<String?>(null)
    val modelImportStatus: StateFlow<String?> = _modelImportStatus.asStateFlow()

    private val _cloudTestStatus = MutableStateFlow<String?>(null)
    val cloudTestStatus: StateFlow<String?> = _cloudTestStatus.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uiMessages = _uiMessages.asSharedFlow()

    init {
        protocolEngine.onBusTrace = { tag, msg ->
            obdSessionLogger.log(tag, msg)
        }
        obdSessionLogger.log("APP", "OpenOBD ViewModel initialized (dtcClearLocked=${settingsRepository.settings.value.dtcClearLocked})")
        scanner.setOnUsbDeviceDetachedListener { detachedPath ->
            handleUsbDeviceDetached(detachedPath)
        }
        viewModelScope.launch {
            scanner.discoveryFailed.collect { failed ->
                val msg = scanner.statusMessage.value
                updateConnectionState(
                    _connectionState.value.copy(
                        discoveryFailed = failed,
                        discoveryFailureDetail = if (failed) msg else null,
                    )
                )
            }
        }
        viewModelScope.launch {
            scanner.statusMessage.collect { msg ->
                if (scanner.discoveryFailed.value) {
                    updateConnectionState(
                        _connectionState.value.copy(
                            discoveryFailed = true,
                            discoveryFailureDetail = msg,
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            protocolEngine.initStepLog.collect { log ->
                // Preserve diagnostic init log on error/detach until a fresh connection or explicit Drop resets it
                if (log.isNotEmpty()) {
                    mutateConnectionState { it.copy(initLog = log) }
                }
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
        // Start battery hardware collectors only after all StateFlows (including _batteryUiState) are initialized.
        batteryClient.setConfigProvider { _batteryUiState.value.config }
        viewModelScope.launch {
            batteryClient.connectionStatus.collect { status ->
                _batteryUiState.update { cur ->
                    if (cur.connectionStatus != com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING &&
                        cur.connectionStatus != com.example.openobd.domain.battery.BatteryConnectionStatus.OBD_FEED
                    ) {
                        cur.copy(connectionStatus = status)
                    } else {
                        cur
                    }
                }
            }
        }
        viewModelScope.launch {
            batteryClient.isScanning.collect { scanning ->
                _batteryUiState.update { it.copy(isScanning = scanning) }
            }
        }
        viewModelScope.launch {
            batteryClient.statusMessage.collect { msg ->
                if (msg != null) _batteryUiState.update { it.copy(statusMessage = msg) }
            }
        }
        viewModelScope.launch {
            batteryClient.discoveredDevices.collect { list ->
                _batteryUiState.update { it.copy(discoveredDevices = list) }
            }
        }
        viewModelScope.launch {
            batteryClient.rawLogs.collect { line ->
                _batteryUiState.update { cur ->
                    cur.copy(rawLogLines = (cur.rawLogLines + line).takeLast(60))
                }
            }
        }
        viewModelScope.launch {
            batteryClient.readings.collect { reading ->
                appendBatteryReading(reading)
            }
        }
        tpmsClient.updateSavedSensors(settingsRepository.settings.value.savedTpmsSensors)
        tpmsClient.setShowAllNearbyBle(settingsRepository.settings.value.tpmsMonitoringConfig.autoIncludeAllBleSensors)
        tpmsClient.setContinuousMonitorEnabled(settingsRepository.settings.value.tpmsMonitoringConfig.continuousMonitorEnabled)
        _tpmsUiState.value = recomputeTpmsState(
            _tpmsUiState.value.copy(obdVehicleContext = buildTpmsObdVehicleContext())
        )
        ensureTpmsMonitorTickerRunning()
        viewModelScope.launch {
            settingsRepository.settings.collect { st ->
                val cur = _tpmsUiState.value
                val configChanged = st.tpmsMonitoringConfig != cur.monitoringConfig
                tpmsClient.updateSavedSensors(st.savedTpmsSensors)
                if (configChanged) {
                    tpmsClient.setContinuousMonitorEnabled(st.tpmsMonitoringConfig.continuousMonitorEnabled)
                    tpmsClient.setShowAllNearbyBle(st.tpmsMonitoringConfig.autoIncludeAllBleSensors)
                }
                val next = cur.copy(
                    savedSensors = st.savedTpmsSensors,
                    monitoringConfig = st.tpmsMonitoringConfig,
                    showAllNearbyBle = if (configChanged) st.tpmsMonitoringConfig.autoIncludeAllBleSensors else cur.showAllNearbyBle,
                    isStorageEncrypted = st.isKeyStorageEncrypted,
                )
                _tpmsUiState.value = recomputeTpmsState(next)
            }
        }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                _connectionState,
                vehicleProfile,
                _ecuInfo,
                _snapshot,
            ) { _, _, _, _ -> Unit }.collect {
                refreshTpmsObdVehicleContext()
            }
        }
        viewModelScope.launch {
            tpmsClient.linkedReceiverAddress.collect { addr ->
                _tpmsUiState.update { it.copy(linkedReceiverAddress = addr) }
            }
        }
        viewModelScope.launch {
            tpmsClient.connectionStatus.collect { status ->
                _tpmsUiState.update { cur ->
                    if (cur.connectionStatus != com.example.openobd.domain.tpms.TpmsConnectionStatus.SIMULATING &&
                        cur.connectionStatus != com.example.openobd.domain.tpms.TpmsConnectionStatus.CONNECTED_OBD
                    ) {
                        cur.copy(connectionStatus = status)
                    } else {
                        cur
                    }
                }
            }
        }
        viewModelScope.launch {
            tpmsClient.statusMessage.collect { msg ->
                if (msg != null) _tpmsUiState.update { it.copy(statusMessage = msg) }
            }
        }
        viewModelScope.launch {
            tpmsClient.isScanning.collect { scanning ->
                _tpmsUiState.update { it.copy(isScanning = scanning) }
            }
        }
        viewModelScope.launch {
            tpmsClient.discoveredDevices.collect { devices ->
                _tpmsUiState.update { it.copy(discoveredDevices = devices) }
            }
        }
        viewModelScope.launch {
            tpmsClient.readings.collect { reading ->
                val cur = _tpmsUiState.value
                val savedList = cur.savedSensors
                val lookupAddress = reading.deviceAddress.ifBlank { reading.sensorId }
                val matched = com.example.openobd.domain.tpms.TpmsProtocolParser.resolveSavedSensor(
                    savedSensors = savedList,
                    deviceAddress = lookupAddress,
                    sensorId = reading.sensorId,
                )
                // Only accept BLE-ADV readings that match an explicitly mapped, enabled sensor.
                if (reading.sourceLabel == "BLE-ADV" && matched == null) return@collect
                if (matched != null && !matched.enabled) return@collect
                // Note: AndroidTpmsClient already applies pressure/temp calibration offsets once.
                val resolvedReading = if (matched != null) {
                    reading.copy(position = matched.position, deviceAddress = matched.address)
                } else {
                    reading.copy(deviceAddress = lookupAddress)
                }
                val now = System.currentTimeMillis()
                val discMatch = if (matched != null) {
                    cur.discoveredDevices.firstOrNull { d ->
                        com.example.openobd.domain.tpms.TpmsProtocolParser.resolveSavedSensor(
                            listOf(matched),
                            d.address,
                            d.previewSensorId,
                        ) != null
                    }
                } else {
                    null
                }
                val updatedSaved = if (matched != null) {
                    savedList.map { s ->
                        if (com.example.openobd.domain.tpms.TpmsProtocolParser.resolveSavedSensor(
                                listOf(s),
                                matched.address,
                                matched.sensorId,
                            ) != null && s.position == matched.position
                        ) {
                            s.copy(
                                lastSeenMs = now,
                                lastPressurePsi = resolvedReading.pressurePsi,
                                lastTempC = resolvedReading.temperatureC,
                                lastBatteryPct = resolvedReading.batteryPct ?: s.lastBatteryPct,
                                lastRssi = resolvedReading.rssi ?: s.lastRssi,
                                lastRawHex = resolvedReading.rawFrame.ifBlank { s.lastRawHex },
                                lastDecoderUsed = resolvedReading.decoderUsed.ifBlank { s.lastDecoderUsed },
                                lastMfgCompanyId = s.lastMfgCompanyId
                                    ?: discMatch?.previewCompanyId
                                    ?: discMatch?.mfgCompanyIds?.firstOrNull(),
                                lastServiceUuids = s.lastServiceUuids.ifEmpty { discMatch?.serviceUuids.orEmpty() },
                            )
                        } else {
                            s
                        }
                    }
                } else {
                    savedList
                }
                val baseReadings = if (resolvedReading.sourceLabel != "SIM" && cur.readings.values.any { it.sourceLabel == "SIM" }) {
                    cur.readings.filterValues { it.sourceLabel != "SIM" }
                } else {
                    cur.readings
                }
                val next = cur.copy(
                    readings = baseReadings + (resolvedReading.position to resolvedReading),
                    savedSensors = updatedSaved,
                )
                _tpmsUiState.value = recomputeTpmsState(next, nowMs = now)
                if (matched != null && (now - lastTpmsPersistAtMs >= 15_000L || matched.lastSeenMs == null)) {
                    lastTpmsPersistAtMs = now
                    settingsRepository.updateSavedTpmsSensors(updatedSaved)
                }
            }
        }
        viewModelScope.launch {
            tpmsClient.rawLogs.collect { line ->
                _tpmsUiState.update { cur ->
                    cur.copy(rawLogLines = (cur.rawLogLines + line).takeLast(200))
                }
            }
        }
        viewModelScope.launch {
            tpmsClient.debugPackets.collect { pkt ->
                _tpmsUiState.update { cur ->
                    cur.copy(debugPackets = retainTpmsDebugPackets(cur.debugPackets, pkt))
                }
            }
        }
        viewModelScope.launch {
            tpmsClient.gattServices.collect { svcs ->
                _tpmsUiState.update { it.copy(gattServices = svcs) }
            }
        }
        viewModelScope.launch {
            tpmsClient.gattProbeStatus.collect { msg ->
                if (msg != null) {
                    _tpmsUiState.update { cur ->
                        cur.copy(liveTestState = cur.liveTestState.copy(gattProbeMessage = msg))
                    }
                }
            }
        }
        viewModelScope.launch {
            usbBtClient.state.collect { st ->
                _tpmsUiState.update { it.copy(usbBtState = st) }
            }
        }
        viewModelScope.launch {
            usbBtClient.advReports.collect { report ->
                handleUsbBtAdvReport(report)
            }
        }
        viewModelScope.launch {
            gForceTracker.status.collect { st ->
                _gForceUiState.value = _gForceUiState.value.copy(
                    hasSensor = st.hasSensor,
                    sensorName = st.sensorName,
                    usesLinearAccel = st.usesLinearAccel,
                    isLive = st.isListening && !_gForceUiState.value.isSimulating,
                    sampleRateHz = if (_gForceUiState.value.isSimulating) 25f else st.sampleRateHz,
                    statusMessage = st.message,
                )
            }
        }
        viewModelScope.launch {
            gForceTracker.readings.collect { reading ->
                if (reading == null || (!_isGForceOpen.value && !_isPerfHubOpen.value) || _gForceUiState.value.isSimulating) return@collect
                val sample = gForceProcessor.processHardwareReading(reading)
                publishGForceSample(sample, reading.sampleRateHz)
            }
        }
        viewModelScope.launch {
            _connectionState.collect { conn ->
                val connected = conn.state == ConnectionState.CONNECTED
                if (_egtUiState.value.isObdConnected != connected) {
                    _egtUiState.value = _egtUiState.value.copy(
                        isObdConnected = connected,
                        statusHint = when {
                            _egtUiState.value.isSimulating -> "Safety Simulation Mode active."
                            connected -> "Connected — streaming OBD-II airflow, AFR & thermal estimates."
                            else -> "Connect OBD-II adapter or start Safety Sim to monitor EGT & turbine efficiency."
                        },
                    )
                }
            }
        }
        viewModelScope.launch {
            acousticManager.devices.collect { list ->
                _acousticUiState.value = _acousticUiState.value.copy(
                    hasMicPermission = acousticManager.hasRecordPermission(),
                    availableMics = list,
                )
            }
        }
        viewModelScope.launch {
            acousticManager.activeCount.collect { count ->
                _acousticUiState.value = _acousticUiState.value.copy(
                    parallelActiveCount = count,
                    isCapturing = count > 0,
                )
            }
        }
        viewModelScope.launch {
            acousticManager.statusMessage.collect { msg ->
                if (!_acousticUiState.value.isSimulating) {
                    _acousticUiState.value = _acousticUiState.value.copy(statusMessage = msg)
                }
            }
        }
        viewModelScope.launch {
            acousticManager.frames.collect { frame ->
                if (!_acousticUiState.value.isSimulating) {
                    ingestAcousticFrame(frame)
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

    val isUsbHostSupported: Boolean get() = scanner.isUsbHostSupported

    fun refreshUsbDevices(announce: Boolean = true) {
        val found = scanner.refreshUsbDevices()
        if (announce) {
            _uiMessages.tryEmit(
                if (found.isEmpty()) "No compatible USB ELM327/serial adapter detected. Check OTG cable & adapter power."
                else "Found ${found.size} USB serial adapter(s) — tap to connect."
            )
        }
    }

    fun setUsbBaudRate(baudRate: Int) {
        settingsRepository.setUsbBaudRate(baudRate)
        val label = com.example.openobd.domain.transport.UsbElmCatalog.formatBaudOption(baudRate)
        _uiMessages.tryEmit("USB baud rate set to $label${if (baudRate > 0) " bps" else " (38400→500000 probe)"}")
    }

    fun handleUsbDeviceAttached(deviceName: String?) {
        val found = scanner.refreshUsbDevices()
        val match = if (deviceName != null) found.firstOrNull { it.id == "usb:$deviceName" } else found.firstOrNull()
        val btMatch = usbBtClient.detectAttachedAdapter()
        val usbMgr = getApplication<Application>().getSystemService(android.hardware.usb.UsbManager::class.java)
        val attachedDev = if (deviceName != null) usbMgr?.deviceList?.get(deviceName) else null
        val isUvcCam = attachedDev != null && com.example.openobd.domain.fogvision.UsbCameraCatalog.isUvcDevice(
            deviceClass = attachedDev.deviceClass,
            interfaceClasses = (0 until attachedDev.interfaceCount).map { attachedDev.getInterface(it).interfaceClass },
        )
        if (isUvcCam) {
            val camName = com.example.openobd.domain.fogvision.UsbCameraCatalog.formatDisplayName(
                productName = runCatching { attachedDev.productName }.getOrNull(),
                manufacturerName = runCatching { attachedDev.manufacturerName }.getOrNull(),
                vendorId = attachedDev.vendorId,
                productId = attachedDev.productId,
            )
            _isFogVisionOpen.value = true
            _uiMessages.tryEmit("USB camera detected: $camName — tap USB Cam in Fog Vision to stream.")
            return
        }
        val liveReal = _connectionState.value.linkHealth.isRealVehicleConnected &&
            _connectionState.value.state == ConnectionState.CONNECTED
        if (btMatch != null) {
            _uiMessages.tryEmit("USB BT adapter detected: ${btMatch.second.displayName} — open TPMS → Debug HUD → Guide & USB BT.")
            return
        }
        val isAoapOrPhone = attachedDev != null && com.example.openobd.domain.androidauto.AoapProtocol.isAoapDevice(
            attachedDev.vendorId,
            attachedDev.productId,
        )
        if (isAoapOrPhone && settingsRepository.settings.value.androidAutoConfig.autoLaunchOnUsb) {
            _isAndroidAutoOpen.value = true
            androidAutoController.onUsbDeviceAttached(deviceName)
            _uiMessages.tryEmit("Android Auto AOAP phone detected — launching Head Unit.")
            return
        }
        if (!liveReal) {
            _currentTab.value = AppTab.SCANNER
        }
        _uiMessages.tryEmit(
            if (match != null) "USB adapter plugged in: ${match.name} — tap to connect."
            else "USB device attached — check Scanner → USB Cable (OTG), TPMS → USB BT, or Fog Vision → USB Cam."
        )
    }

    fun handleUsbBtAction(action: String) {
        when {
            action == "detect" -> {
                val res = usbBtClient.detectAttachedAdapter()
                _uiMessages.tryEmit(
                    if (res != null) "Detected ${res.second.displayName} (${res.second.vidPidHex})"
                    else "No USB OTG Bluetooth adapter detected."
                )
            }
            action == "probe" -> usbBtClient.probeAndStartLeScan(enableLeScan = true)
            action == "stop" -> usbBtClient.stopLeScan()
            action == "radio:builtin" -> {
                usbBtClient.stopLeScan()
                _tpmsUiState.value = _tpmsUiState.value.copy(
                    liveTestState = _tpmsUiState.value.liveTestState.copy(
                        radioMode = com.example.openobd.domain.tpms.TpmsRadioMode.BUILTIN_BLE,
                    ),
                )
                tpmsClient.startScan(clearPrevious = false)
                _uiMessages.tryEmit("Using Built-in Android BLE (zero extra driver).")
            }
            action == "radio:usb" -> {
                val curUsb = _tpmsUiState.value.usbBtState
                if (curUsb.detected && curUsb.driverMode == com.example.openobd.domain.transport.UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED) {
                    _uiMessages.tryEmit("${curUsb.deviceName} needs ${curUsb.requiredFirmwareFile ?: "firmware"} — stay on Built-in BLE.")
                } else {
                    _tpmsUiState.value = _tpmsUiState.value.copy(
                        liveTestState = _tpmsUiState.value.liveTestState.copy(
                            radioMode = com.example.openobd.domain.tpms.TpmsRadioMode.USB_BT_OTG,
                        ),
                    )
                    usbBtClient.probeAndStartLeScan(enableLeScan = true)
                }
            }
            action.startsWith("gatt_probe:") -> {
                val mac = action.removePrefix("gatt_probe:").trim()
                val label = _tpmsUiState.value.discoveredDevices
                    .firstOrNull { it.address.equals(mac, ignoreCase = true) }?.name ?: "BLE Sensor"
                _tpmsUiState.value = _tpmsUiState.value.copy(
                    liveTestState = _tpmsUiState.value.liveTestState.copy(
                        gattProbeTargetMac = mac,
                        gattProbeMessage = "Probing GATT on $mac via built-in BLE…",
                    ),
                )
                tpmsClient.probeGattReadOnly(mac, label)
            }
            action.startsWith("live_test_start:") -> {
                val parts = action.removePrefix("live_test_start:").split(":")
                val durationSec = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 600) ?: 60
                val refreshSec = parts.getOrNull(1)?.toIntOrNull()?.let { if (it in 15..120) it else 0 } ?: 0
                startBuiltinBleLiveTest(durationSec, refreshSec)
            }
            action == "live_test_stop" -> {
                tpmsLiveTestJob?.cancel()
                tpmsLiveTestJob = null
                _tpmsUiState.value = _tpmsUiState.value.copy(
                    liveTestState = _tpmsUiState.value.liveTestState.copy(running = false),
                )
            }
        }
    }

    private fun startBuiltinBleLiveTest(durationSec: Int, refreshIntervalSec: Int) {
        tpmsLiveTestJob?.cancel()
        usbBtClient.stopLeScan()
        val startMs = System.currentTimeMillis()
        _tpmsUiState.value = _tpmsUiState.value.copy(
            liveTestState = com.example.openobd.domain.tpms.TpmsLiveTestState(
                running = true,
                completed = false,
                durationSec = durationSec,
                refreshIntervalSec = refreshIntervalSec,
                startedAtMs = startMs,
                elapsedSec = 0,
                radioMode = com.example.openobd.domain.tpms.TpmsRadioMode.BUILTIN_BLE,
                gattProbeTargetMac = _tpmsUiState.value.liveTestState.gattProbeTargetMac,
                gattProbeMessage = _tpmsUiState.value.liveTestState.gattProbeMessage,
            ),
        )
        tpmsClient.startScan(clearPrevious = false)
        tpmsLiveTestJob = viewModelScope.launch {
            var elapsed = 0
            while (true) {
                delay(1_000L)
                elapsed += 1
                if (refreshIntervalSec >= 15 && elapsed % refreshIntervalSec == 0) {
                    tpmsClient.refreshPassiveScanOnce()
                }
                val done = durationSec > 0 && elapsed >= durationSec
                _tpmsUiState.value = _tpmsUiState.value.copy(
                    liveTestState = _tpmsUiState.value.liveTestState.copy(
                        running = !done,
                        completed = done,
                        elapsedSec = elapsed,
                    ),
                )
                if (done) {
                    _uiMessages.tryEmit("Built-in BLE live test complete (${durationSec}s).")
                    break
                }
            }
        }
    }

    private fun handleUsbBtAdvReport(report: com.example.openobd.domain.transport.HciLeAdvReport) {
        val hexStr = report.rawAdBytes.take(31).joinToString(" ") { "%02X".format(java.util.Locale.US, it) }
        val savedMatch = com.example.openobd.domain.tpms.TpmsProtocolParser.resolveSavedSensor(
            _tpmsUiState.value.savedSensors,
            report.address,
        )
        var decoded: com.example.openobd.domain.tpms.TpmsSensorReading? = null
        var encNote: String? = null
        val userKey = savedMatch?.aesKeyHex.orEmpty()
        for ((cid, payload) in report.manufacturerData) {
            decoded = com.example.openobd.domain.tpms.TpmsProtocolParser.parseManufacturerAdvertisement(
                bytes = payload,
                deviceAddress = report.address,
                forcedProfile = savedMatch?.decoderProfile ?: com.example.openobd.domain.tpms.TpmsDecoderProfile.AUTO,
                companyId = cid,
                deviceName = report.localName.orEmpty(),
                serviceUuids = report.serviceUuids16,
                aesKeyHex = userKey,
                rawAdHex = hexStr,
            )
            if (decoded != null) break
            val enc = com.example.openobd.domain.tpms.TpmsProtocolParser.detectEncryptedFfe0MacFrame(
                bytes = payload,
                companyId = cid,
                deviceAddress = report.address,
                serviceUuids = report.serviceUuids16,
                rawAdHex = hexStr,
            )
            if (enc != null) {
                encNote = if (com.example.openobd.domain.tpms.TpmsProtocolParser.normalizeAes128KeyHex(userKey).length == 32) {
                    val plain = com.example.openobd.domain.tpms.TpmsProtocolParser.tryDecryptFfe0Aes128Block(enc.cipherBlockBytes, userKey, report.address)?.second
                    if (plain != null) "AES plaintext: $plain" else "Encrypted 0xFFE0 · invalid key"
                } else {
                    "Encrypted JK/0xFFE0 MAC+16B AES block · ${enc.cipherBlockHex}"
                }
            }
        }
        if (decoded == null) {
            for ((svcUuid, payload) in report.serviceData16) {
                decoded = com.example.openobd.domain.tpms.TpmsProtocolParser.parseServiceDataAdvertisement(
                    bytes = payload,
                    deviceAddress = report.address,
                    forcedProfile = savedMatch?.decoderProfile ?: com.example.openobd.domain.tpms.TpmsDecoderProfile.AUTO,
                    deviceName = report.localName.orEmpty(),
                    serviceUuid = svcUuid,
                )
                if (decoded != null) break
            }
        }
        val pkt = com.example.openobd.domain.tpms.TpmsDebugPacket(
            id = System.nanoTime(),
            timestampMs = System.currentTimeMillis(),
            sourceType = "USB-BT",
            deviceName = report.localName ?: savedMatch?.name ?: "USB-BT LE",
            deviceAddress = report.address,
            rssi = report.rssi,
            companyId = report.manufacturerData.keys.firstOrNull(),
            serviceUuids = report.serviceUuids16,
            payloadHex = hexStr,
            rawAdHex = hexStr,
            byteCount = report.rawAdBytes.size,
            mappedPosition = savedMatch?.position,
            mappedName = savedMatch?.name,
            profileUsed = savedMatch?.decoderProfile ?: com.example.openobd.domain.tpms.TpmsDecoderProfile.AUTO,
            decodedOk = decoded != null,
            decoderUsed = decoded?.decoderUsed.orEmpty(),
            rawPsi = decoded?.pressurePsi,
            rawTempC = decoded?.temperatureC,
            calibratedPsi = decoded?.pressurePsi,
            calibratedTempC = decoded?.temperatureC,
            batteryPct = decoded?.batteryPct,
            sensorId = decoded?.sensorId.orEmpty(),
            isLeaking = decoded?.isLeaking == true,
            note = when {
                decoded != null -> "USB-BT HCI OK"
                encNote != null -> encNote
                else -> "USB-BT raw ADV"
            },
        )
        _tpmsUiState.value = _tpmsUiState.value.copy(
            debugPackets = retainTpmsDebugPackets(_tpmsUiState.value.debugPackets, pkt),
        )
        if (decoded != null && savedMatch != null && savedMatch.enabled) {
            val mapped = decoded.copy(
                position = savedMatch.position,
                pressurePsi = (decoded.pressurePsi + savedMatch.pressureOffsetPsi).coerceAtLeast(0.0),
                temperatureC = decoded.temperatureC + savedMatch.tempOffsetC,
                sourceLabel = "USB-BT",
                rssi = report.rssi,
            )
            _tpmsUiState.value = _tpmsUiState.value.copy(
                readings = _tpmsUiState.value.readings + (savedMatch.position to mapped),
            )
        }
    }

    fun handleUsbDeviceDetached(deviceName: String) {
        val active = _connectionState.value.activeDevice
        if (active?.id == "usb:$deviceName" && _connectionState.value.state != ConnectionState.DISCONNECTED) {
            val droppedName = active.name
            obdSessionLogger.log("USB_DETACH", "USB adapter detached: $droppedName ($deviceName)")
            updateConnectionState(
                _connectionState.value.copy(
                    state = ConnectionState.DISCONNECTED,
                    linkWasLost = true,
                    errorMessage = "USB adapter '$droppedName' was unplugged. Reconnect the OTG cable to resume live data.",
                    consecutiveEmptyPolls = 0,
                    lastLiveDataAtMs = null,
                )
            )
            disconnectInternal()
            clearVehicleSessionTelemetry()
            _uiMessages.tryEmit("USB adapter unplugged ($droppedName)")
        }
    }

    fun addAndConnectWifi(host: String, portText: String) {
        val port = portText.toIntOrNull() ?: WifiObdTransport.DEFAULT_PORT
        settingsRepository.setWifiEndpoint(host, port)
        val device = scanner.addWifiEndpoint(host, port)
        connectToDevice(device)
    }

    fun startSimulator(scenario: SimulatorScenario = _connectionState.value.simulatorScenario) {
        if (isRealVehicleActive()) {
            _uiMessages.tryEmit("Disconnect the real vehicle adapter before starting Simulator demo mode.")
            return
        }
        mutateConnectionState { it.copy(simulatorScenario = scenario) }
        connectToDevice(scanner.getSimulatorDevice())
    }

    fun setSimulatorScenario(scenario: SimulatorScenario) {
        mutateConnectionState { it.copy(simulatorScenario = scenario) }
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

    private fun updateConnectionState(next: ConnectionUiState) {
        mutateConnectionState { next }
    }

    private inline fun mutateConnectionState(crossinline transform: (ConnectionUiState) -> ConnectionUiState) {
        _connectionState.update { prev ->
            val next = transform(prev)
            val health = com.example.openobd.domain.transport.VehicleLinkStatusResolver.resolve(
                state = next.state,
                transportType = next.activeDevice?.transportType,
                activeDeviceName = next.activeDevice?.name,
                errorMessage = next.errorMessage,
                scanStatusMessage = next.discoveryFailureDetail ?: scanner.statusMessage.value,
                discoveryFailed = next.discoveryFailed,
                linkWasLost = next.linkWasLost,
                consecutiveEmptyPolls = next.consecutiveEmptyPolls,
                hasLiveData = next.lastLiveDataAtMs != null,
            )
            next.copy(linkHealth = health)
        }
    }

    private fun isRealVehicleActive(): Boolean =
        com.example.openobd.domain.transport.VehicleLinkStatusResolver.isRealVehicleActive(
            state = _connectionState.value.state,
            transportType = _connectionState.value.activeDevice?.transportType,
        )

    private fun rejectSimIfRealVehicleConnected(featureLabel: String): Boolean {
        if (isRealVehicleActive()) {
            _uiMessages.tryEmit("Real vehicle connected — $featureLabel simulation is turned off. Disconnect first to run simulation.")
            return true
        }
        return false
    }

    /**
     * Stops every subsystem simulation and clears leftover synthetic/demo readings so
     * connecting a real vehicle always presents 100% actual connected vehicle data.
     */
    private fun stopAllSubsystemSimulations() {
        tpmsSimJob?.cancel()
        tpmsSimJob = null
        if (_tpmsUiState.value.connectionStatus == com.example.openobd.domain.tpms.TpmsConnectionStatus.SIMULATING) {
            _tpmsUiState.value = _tpmsUiState.value.copy(
                connectionStatus = com.example.openobd.domain.tpms.TpmsConnectionStatus.DISCONNECTED,
                readings = emptyMap(),
                statusMessage = "Real vehicle connected — TPMS simulation turned off.",
            )
        }

        dragSimJob?.cancel()
        dragSimJob = null

        if (gForceSimJob?.isActive == true || _gForceUiState.value.isSimulating) {
            gForceSimJob?.cancel()
            gForceSimJob = null
            _gForceUiState.value = _gForceUiState.value.copy(isSimulating = false)
            if (_isGForceOpen.value || _isPerfHubOpen.value) gForceTracker.start()
        }

        if (egtSimJob?.isActive == true || _egtUiState.value.isSimulating) {
            egtSimJob?.cancel()
            egtSimJob = null
            egtCalculator.reset()
            _egtUiState.value = _egtUiState.value.copy(
                isSimulating = false,
                latest = null,
                history = emptyList(),
                peaks = com.example.openobd.domain.egt.EgtPeakSummary(),
                statusHint = "Real vehicle connected — EGT simulation turned off, awaiting live vehicle PIDs.",
            )
        }

        if (acousticSimJob?.isActive == true || _acousticUiState.value.isSimulating) {
            acousticSimJob?.cancel()
            acousticSimJob = null
            _acousticUiState.value = _acousticUiState.value.copy(
                isSimulating = false,
                report = if (_acousticUiState.value.report?.isSimulated == true) null else _acousticUiState.value.report,
                zoneSummaries = if (_acousticUiState.value.report?.isSimulated == true) emptyList() else _acousticUiState.value.zoneSummaries,
                findings = if (_acousticUiState.value.report?.isSimulated == true) emptyList() else _acousticUiState.value.findings,
                latestFrame = if (_acousticUiState.value.latestFrame?.isSimulated == true) null else _acousticUiState.value.latestFrame,
                statusMessage = "Real vehicle connected — acoustic simulation turned off.",
            )
        }

        if (_batteryUiState.value.connectionStatus == com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING) {
            stopBatterySyntheticFeed()
            _batteryUiState.value = _batteryUiState.value.copy(
                connectionStatus = com.example.openobd.domain.battery.BatteryConnectionStatus.DISCONNECTED,
                connectedDeviceName = "",
                connectedDeviceAddress = "",
                liveReading = null,
                liveWaveform = emptyList(),
                healthResult = null,
                crankingResult = null,
                chargingResult = null,
                statusMessage = "Real vehicle connected — battery simulation turned off. Use OBD Feed or real BLE clamp.",
            )
        }
    }

    private fun clearVehicleSessionTelemetry() {
        val closingSnap = _snapshot.value
        val closingSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
        val closingInput = closingSnap?.let { buildLiveVitalSample(it, _anomalies.value, closingSim) }
        val vitalCfg = settingsRepository.settings.value.vitalSnapshotConfig
        val elecBattCfg = _batteryUiState.value.config
        val elecMeasR = _batteryUiState.value.healthResult?.internalResistanceMohm
        val elecFuel = _detectedVehicle.value.fuelType
        viewModelScope.launch(lifecycleDispatcher) {
            vitalSnapshotController.endSession(closingInput, vitalCfg)
            electricalMonitorController.onSessionEnded(
                batteryConfig = elecBattCfg,
                measuredResistanceMohm = elecMeasR,
                fuelType = elecFuel,
            )
        }
        autoDetectGen.incrementAndGet()
        autoDetectJob?.cancel()
        autoDetectJob = null
        _snapshot.value = null
        _dtcs.value = emptyList()
        _anomalies.value = emptyList()
        _ecuInfo.value = null
        _fullScanReport.value = null
        _oneClickReport.value = null
        _oneClickExtAiContext.value = ""
        _vehicle360Dossier.value = null
        _canFrames.value = emptyList()
        _transientOilCarId.value = null
        _transientOilEstimatedSpec.value = null
        _oilMatchSource.value = com.example.openobd.domain.oil.OilSpecMatchSource.CATALOG_DEFAULT
        _oilMatchDetail.value = ""
        _oilCarResetGuide.value = null
        oilManualCarLockedForSession = false
        lastOilProbeMs = 0L
        lastOilProbeTransport = null
        _car3dCaruspexEngineText.value = ""
        lastCar3dHydrateKey = ""
        _manualFuelOverride.value = null
        _lastDbcFingerprintMatch.value = null
        _detectedVehicle.value = com.example.openobd.domain.obd.VehicleDetectionResult()
        anomalyDetector.reset()
        anomalyDetector.setFuelType(com.example.openobd.domain.obd.DetectedFuelType.UNKNOWN)
        rollingTrendBuffer.reset()
        _rollingTrends.value = emptyList()
        livePowerBuffer.reset()
        _livePowerSamples.value = emptyList()
        _livePowerPeak.value = com.example.openobd.domain.dyno.LivePowerPeakSummary()
        _livePowerFuelProfile.value = com.example.openobd.domain.dyno.PowerFuelProfile.GASOLINE
        sessionLogBuffer.reset()
        _sessionSampleCount.value = 0
        fuelEconomyEngine.reset()
        fuelEconomyEngine.configureForFuel(stoichAfr = 14.7, fuelDensityGramsPerLiter = 745.0)
        _fuelEconomy.value = FuelEconomySnapshot()
        _sessionPeaks.value = emptyMap()
        _dpfSnapshot.value = null
        _dpfCleanupReport.value = null
        _dpfCleanupSteps.value = emptyList()
        _allSensorsReport.value = null
        _customPidReadings.value = emptyMap()
        _hondaLiveProbeReport.value = null
        _obdbLiveReadResult.value = null
        _motorsportDtcReport.value = null
        _motorsportAiState.value = com.example.openobd.domain.dtc.MotorsportAiState.Idle
        _oilProbeResult.value = com.example.openobd.domain.oil.OilSensorProbeResult()
        _oilAssessment.value = null
        _cleanupReport.value = null
        _cleanupProgress.value = emptyList()
        _dtcAiAdviceMap.value = emptyMap()
        _dtcVerificationMap.value = emptyMap()
        _activeSnifferDbc.value = null
        _selectedScanProfile.value = com.example.openobd.domain.obd.EcuScanProfile.STANDARD_ISO
        _egtUiState.value = _egtUiState.value.copy(
            fuelType = com.example.openobd.domain.egt.EgtFuelType.GASOLINE,
            latest = null,
            history = emptyList(),
            peaks = com.example.openobd.domain.egt.EgtPeakSummary(),
            sensorBundle = com.example.openobd.domain.egt.EgtObdSensorBundle(),
        )
        _batteryUiState.value = _batteryUiState.value.copy(
            obdBatterySnapshot = null,
            connectionStatus = if (_batteryUiState.value.connectionStatus == com.example.openobd.domain.battery.BatteryConnectionStatus.OBD_FEED) {
                com.example.openobd.domain.battery.BatteryConnectionStatus.DISCONNECTED
            } else _batteryUiState.value.connectionStatus,
        )
        _tpmsUiState.value = _tpmsUiState.value.copy(obdProbeResult = null)
        collatedReportJob?.cancel()
        collatedReportJob = null
        masterReportJob?.cancel()
        masterReportJob = null
        _collatedReportUiState.value = _collatedReportUiState.value.copy(isLoading = false, report = null, error = null)
        _masterReportUiState.value = _masterReportUiState.value.copy(isLoading = false, report = null, error = null)
        allLibsHubJob?.cancel()
        allLibsHubJob = null
        allLibsCleanupJob?.cancel()
        allLibsCleanupJob = null
        _allLibsHubUiState.value = _allLibsHubUiState.value.copy(isRunning = false, isRunningCleanup = false, report = null, cleanupReport = null, cleanupSteps = emptyList(), error = null)
        charmJob?.cancel()
        charmJob = null
        _charmUiState.value = _charmUiState.value.copy(isLoading = false, isLoadingDoc = false, statusText = "", match = null, selectedDoc = null, error = null, lastHttpBlocked = false)
        stackTraceJob?.cancel()
        stackTraceJob = null
        stackApiJob?.cancel()
        stackApiJob = null
        _stackUiState.value = _stackUiState.value.copy(isLoadingTrace = false, isLoadingMaterial = false, isLoadingPartApi = false, trace = null, partQuotes = emptyList(), partApiStatus = "", error = null)
    }

    fun connectToDevice(device: ObdDevice) {
        connectToDeviceInternal(device, isAutoReconnect = false, attemptedAltTransport = false)
    }

    fun retryActiveOrLastDevice() {
        val target = _connectionState.value.activeDevice ?: lastConnectedDevice ?: return
        connectToDeviceInternal(target, isAutoReconnect = false, attemptedAltTransport = false)
    }

    fun switchBtTransportAndConnect(device: ObdDevice) {
        val isDualModeMac = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(device.address)
        if (!isDualModeMac || (device.transportType != TransportType.BLE && device.transportType != TransportType.SPP)) {
            connectToDevice(device)
            return
        }
        val altType = if (device.transportType == TransportType.BLE) TransportType.SPP else TransportType.BLE
        val altPrefix = if (altType == TransportType.BLE) "ble" else "spp"
        val altDevice = device.copy(id = "$altPrefix:${device.address}", transportType = altType)
        connectToDeviceInternal(altDevice, isAutoReconnect = false, attemptedAltTransport = true)
    }

    private fun checkBluetoothPreflight(device: ObdDevice): String? {
        if (device.transportType != TransportType.BLE && device.transportType != TransportType.SPP) return null
        val app = getApplication<android.app.Application>()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                app,
                android.Manifest.permission.BLUETOOTH_CONNECT,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return "Bluetooth Connect permission required. Tap Allow or Scan to grant access."
            }
        }
        val adapter = scanner.bluetoothAdapter
            ?: return "Bluetooth hardware is unavailable on this device."
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) {
            return "Bluetooth is turned off. Turn on Bluetooth and try connecting again."
        }
        return null
    }

    private fun connectToDeviceInternal(
        device: ObdDevice,
        isAutoReconnect: Boolean,
        attemptedAltTransport: Boolean = false,
    ) {
        if (!isAutoReconnect) {
            val nowMs = System.currentTimeMillis()
            val st = _connectionState.value.state
            if ((st == ConnectionState.CONNECTING || st == ConnectionState.INITIALIZING) &&
                lastConnectTapDeviceId == device.id &&
                (nowMs - lastConnectTapMs) < 2_500L
            ) {
                obdSessionLogger.log("CONNECT", "Ignored duplicate connect tap for ${device.name} (${device.id})")
                return
            }
            lastConnectTapDeviceId = device.id
            lastConnectTapMs = nowMs
        }
        obdSessionLogger.log("CONNECT", "Starting ${device.transportType.name} connect to ${device.name} (${device.address}) auto=$isAutoReconnect alt=$attemptedAltTransport")
        scanner.stopScan()
        val switchingDevice = lastConnectedDevice?.id != null && lastConnectedDevice?.id != device.id
        if (!isAutoReconnect) {
            reconnectJob?.cancel()
            reconnectJob = null
            userRequestedDisconnect = false
            lastConnectedDevice = device
        }

        // Preflight check before tearing down or starting a new transport
        checkBluetoothPreflight(device)?.let { msg ->
            obdSessionLogger.log("CONNECT_ERR", "Preflight blocked ${device.name}: $msg")
            disconnectInternal(preserveReconnectIntent = false)
            updateConnectionState(
                _connectionState.value.copy(
                    activeDevice = device,
                    state = ConnectionState.ERROR,
                    errorMessage = msg,
                    initLog = listOf("Preflight → $msg"),
                    linkWasLost = false,
                )
            )
            _uiMessages.tryEmit(msg)
            return
        }

        // Detach previous transport synchronously and capture it so the new connectJob awaits
        // full GATT/RFCOMM close() before reopening the same MAC address (prevents status=133).
        val attemptId = ++connectAttemptId
        val previousTransport = detachPreviousTransportForReconnect(preserveReconnectIntent = isAutoReconnect)

        val isRealVehicle = device.transportType != TransportType.SIMULATOR
        if (isRealVehicle) {
            stopAllSubsystemSimulations()
        }

        val transport: ObdTransport = when (device.transportType) {
            TransportType.BLE -> BleObdTransport(
                bluetoothAdapter = scanner.bluetoothAdapter,
                device = device,
                context = getApplication(),
                onLinkEvent = { tag, msg -> obdSessionLogger.log(tag, msg) },
            )
            TransportType.SPP -> SppObdTransport(
                bluetoothAdapter = scanner.bluetoothAdapter,
                device = device,
                onLinkEvent = { tag, msg -> obdSessionLogger.log(tag, msg) },
            )
            TransportType.WIFI -> {
                val parts = device.address.split(":")
                val host = parts.getOrNull(0) ?: settings.value.wifiHost
                val port = parts.getOrNull(1)?.toIntOrNull() ?: settings.value.wifiPort
                WifiObdTransport(
                    device = device,
                    host = host,
                    port = port,
                    context = getApplication(),
                    onLinkEvent = { tag, msg -> obdSessionLogger.log(tag, msg) },
                )
            }
            TransportType.USB -> {
                val usbDev = scanner.findUsbDevice(device)
                if (usbDev == null) {
                    if (previousTransport != null) {
                        viewModelScope.launch(Dispatchers.IO) { runCatching { previousTransport.disconnect() } }
                    }
                    val msg = "USB adapter disconnected or not found. Replug the OTG cable and refresh."
                    updateConnectionState(
                        _connectionState.value.copy(
                            activeDevice = device,
                            state = ConnectionState.ERROR,
                            errorMessage = msg,
                            linkWasLost = false,
                        )
                    )
                    _uiMessages.tryEmit(msg)
                    return
                }
                val ifClasses = (0 until usbDev.interfaceCount).map { usbDev.getInterface(it).interfaceClass }
                val profile = com.example.openobd.domain.transport.UsbElmCatalog.identify(
                    vendorId = usbDev.vendorId,
                    productId = usbDev.productId,
                    deviceClass = usbDev.deviceClass,
                    interfaceClasses = ifClasses,
                    productName = runCatching { usbDev.productName }.getOrNull(),
                    manufacturerName = runCatching { usbDev.manufacturerName }.getOrNull(),
                )
                if (profile == null) {
                    if (previousTransport != null) {
                        viewModelScope.launch(Dispatchers.IO) { runCatching { previousTransport.disconnect() } }
                    }
                    val msg = "Unsupported USB serial chipset for ${device.name}."
                    updateConnectionState(
                        _connectionState.value.copy(
                            activeDevice = device,
                            state = ConnectionState.ERROR,
                            errorMessage = msg,
                            linkWasLost = false,
                        )
                    )
                    _uiMessages.tryEmit(msg)
                    return
                }
                com.example.openobd.data.transport.UsbObdTransport(
                    context = getApplication(),
                    usbManager = scanner.usbManager,
                    usbDevice = usbDev,
                    profile = profile,
                    device = device,
                    preferredBaudRate = settings.value.usbBaudRate,
                    onLinkEvent = { tag, msg -> obdSessionLogger.log(tag, msg) },
                )
            }
            TransportType.SIMULATOR -> SimulatedElm327Transport(
                device = device,
                scenarioProvider = { _connectionState.value.simulatorScenario },
            )
        }

        activeTransport = transport
        bleDiagJob?.cancel()
        bleDiagJob = if (transport is BleObdTransport) {
            viewModelScope.launch {
                transport.diagnostics.collect { diag ->
                    if (activeTransport === transport) {
                        _bleDiagnostics.value = diag
                    }
                }
            }
        } else {
            _bleDiagnostics.value = null
            null
        }
        if (!isAutoReconnect || switchingDevice) {
            clearVehicleSessionTelemetry()
        }
        if (device.transportType == TransportType.SIMULATOR &&
            _connectionState.value.simulatorScenario == SimulatorScenario.THERMOSTAT_STUCK
        ) {
            anomalyDetector.setSimulatedRuntimeOverride(9L * 60L * 1000L)
        }

        val initialDiagLog = listOf("Link → ${device.transportType.name} ${device.address}")
        updateConnectionState(
            _connectionState.value.copy(
                activeDevice = device,
                state = ConnectionState.CONNECTING,
                errorMessage = null,
                initReport = null,
                initLog = initialDiagLog,
                consecutiveEmptyPolls = 0,
                lastLiveDataAtMs = if (isAutoReconnect) _connectionState.value.lastLiveDataAtMs else null,
                discoveryFailed = false,
                discoveryFailureDetail = null,
                linkWasLost = false,
            )
        )

        transportStateJob = viewModelScope.launch {
            transport.connectionState.collect { st ->
                if (attemptId == connectAttemptId &&
                    activeTransport === transport &&
                    st == ConnectionState.DISCONNECTED &&
                    _connectionState.value.state == ConnectionState.CONNECTED
                ) {
                    val droppedName = device.name
                    val rawReason = (transport as? BleObdTransport)?.lastDisconnectReason
                        ?: "Link dropped unexpectedly from $droppedName. Verify adapter power, range & ignition ON, then reconnect."
                    val emptyPollsSnap = _connectionState.value.consecutiveEmptyPolls
                    val resetBannerSnap = protocolEngine.lastPollResetBannerSeen
                    obdSessionLogger.log("LINK_DROP", "Transport dropped ($droppedName): $rawReason (emptyPolls=$emptyPollsSnap reset=$resetBannerSnap)")
                    if (!userRequestedDisconnect && isRealVehicle) {
                        val elecBattCfg = _batteryUiState.value.config
                        val elecFuel = _detectedVehicle.value.fuelType
                        viewModelScope.launch(lifecycleDispatcher) {
                            electricalMonitorController.onLinkBreakout(
                                emptyPolls = emptyPollsSnap,
                                resetBannerSeen = resetBannerSnap,
                                isHardDrop = true,
                                batteryConfig = elecBattCfg,
                                fuelType = elecFuel,
                            )
                        }
                    }
                    updateConnectionState(
                        _connectionState.value.copy(
                            state = ConnectionState.DISCONNECTED,
                            linkWasLost = true,
                            errorMessage = rawReason,
                            consecutiveEmptyPolls = 0,
                        )
                    )
                    disconnectInternal(
                        cancelTransportStateJob = false,
                        cancelConnectJob = false,
                        preserveReconnectIntent = !userRequestedDisconnect && isRealVehicle,
                    )
                    if (!userRequestedDisconnect && isRealVehicle) {
                        scheduleAutoReconnect(device, rawReason)
                    } else {
                        clearVehicleSessionTelemetry()
                        _uiMessages.tryEmit("Vehicle link lost ($droppedName)")
                    }
                }
            }
        }

        connectJob = viewModelScope.launch {
            try {
                if (previousTransport != null) {
                    withContext(Dispatchers.IO) {
                        runCatching { previousTransport.disconnect() }
                    }
                    if (attemptId != connectAttemptId || activeTransport !== transport) return@launch
                    if (isRealVehicle) delay(150L)
                } else if (isRealVehicle && (device.transportType == TransportType.BLE || device.transportType == TransportType.SPP)) {
                    // Let BT controller settle after scanner.stopScan() before opening GATT/RFCOMM
                    delay(220L)
                }
                kotlinx.coroutines.withTimeout(30_000L) {
                    transport.connect()
                }
                if (attemptId != connectAttemptId || activeTransport !== transport) {
                    withContext(Dispatchers.IO) { runCatching { transport.disconnect() } }
                    return@launch
                }
                updateConnectionState(_connectionState.value.copy(state = ConnectionState.INITIALIZING))
                protocolEngine.attachTransport(transport)
                val report = kotlinx.coroutines.withTimeout(35_000L) {
                    protocolEngine.initialize()
                }
                if (attemptId != connectAttemptId || activeTransport !== transport) return@launch
                if (isRealVehicle && !report.adapterResponded) {
                    val bleHint = (transport as? BleObdTransport)?.lastDisconnectReason?.let { " ($it)" }.orEmpty()
                    throw java.io.IOException(
                        "Adapter ${device.name} connected over ${device.transportType.name} but did not reply to ELM327 commands$bleHint"
                    )
                }
                updateConnectionState(
                    _connectionState.value.copy(
                        state = ConnectionState.CONNECTED,
                        initReport = report,
                        errorMessage = null,
                        linkWasLost = false,
                        consecutiveEmptyPolls = 0,
                    )
                )
                if (!isAutoReconnect) {
                    _currentTab.value = AppTab.DASHBOARD
                }
                _lockState.value = _lockState.value.copy(
                    bodyCapability = if (device.transportType == TransportType.SIMULATOR) EcuLockCapability.SIMULATED else EcuLockCapability.NOT_PROBED,
                    doorsLocked = null,
                    lastActionMessage = null,
                )
                if (isAutoReconnect) {
                    val vLabel = currentVehicleDisplayLabel(isSim = !isRealVehicle)
                    val vVin = _ecuInfo.value?.vinInfo?.vin?.takeIf { it.isNotBlank() } ?: vehicleProfile.value.vin
                    val vFuel = _detectedVehicle.value.fuelType.name
                    val vitalCfg = settingsRepository.settings.value.vitalSnapshotConfig
                    obdSessionLogger.log("CONNECT", "Auto-reconnected to ${device.name}; protocol=${report.protocolDescription}")
                    viewModelScope.launch(lifecycleDispatcher) {
                        vitalSnapshotController.startOrResetSession(
                            com.example.openobd.data.vitals.LiveVitalSampleInput(
                                vehicleLabel = vLabel,
                                vin = vVin,
                                fuelType = vFuel,
                                adapterName = device.name,
                                protocolName = report.protocolDescription,
                                isSimulated = !isRealVehicle,
                            ),
                            vitalCfg,
                        )
                        electricalMonitorController.onVehicleConnected(
                            vehicleLabel = vLabel,
                            vin = vVin,
                            adapterName = device.name,
                            protocolName = report.protocolDescription,
                            isSimulated = !isRealVehicle,
                            isAutoReconnect = true,
                        )
                    }
                    startPolling(report.supportedPids)
                    _uiMessages.tryEmit("Reconnected to ${device.name} — live capture resumed")
                } else {
                    val vLabel = currentVehicleDisplayLabel(isSim = !isRealVehicle)
                    val vVin = _ecuInfo.value?.vinInfo?.vin?.takeIf { it.isNotBlank() } ?: vehicleProfile.value.vin
                    val vFuel = _detectedVehicle.value.fuelType.name
                    val vitalCfg = settingsRepository.settings.value.vitalSnapshotConfig
                    viewModelScope.launch(lifecycleDispatcher) {
                        vitalSnapshotController.startOrResetSession(
                            com.example.openobd.data.vitals.LiveVitalSampleInput(
                                vehicleLabel = vLabel,
                                vin = vVin,
                                fuelType = vFuel,
                                adapterName = device.name,
                                protocolName = report.protocolDescription,
                                isSimulated = !isRealVehicle,
                            ),
                            vitalCfg,
                        )
                        electricalMonitorController.onVehicleConnected(
                            vehicleLabel = vLabel,
                            vin = vVin,
                            adapterName = device.name,
                            protocolName = report.protocolDescription,
                            isSimulated = !isRealVehicle,
                            isAutoReconnect = false,
                        )
                    }
                    if (!isRealVehicle) {
                        obdSessionLogger.log("CONNECT", "Simulator started (${_connectionState.value.simulatorScenario.name}); pids=${report.supportedPids.size}")
                    }
                    if (isRealVehicle) {
                        // Start live telemetry polling immediately so gauges light up right away
                        // without a 30-60s post-connect freeze from deep scans / duplicate Mode 03 calls.
                        obdSessionLogger.log("CONNECT", "Connected to ${device.name}; protocol=${report.protocolDescription} pids=${report.supportedPids.size}")
                        startPolling(report.supportedPids)
                        viewModelScope.launch {
                            delay(3_500L)
                            if (attemptId != connectAttemptId || activeTransport !== transport) return@launch
                            val lightInfo = runCatching {
                                withContext(Dispatchers.IO) {
                                    withExclusiveObdBus {
                                        protocolEngine.readLightEcuIdentity(
                                            adapterVersion = report.adapterVersion,
                                            protocolDescription = report.protocolDescription,
                                            supportedMode01Pids = report.supportedPids,
                                        )
                                    }
                                }
                            }.getOrNull()
                            if (attemptId != connectAttemptId || activeTransport !== transport) return@launch
                            if (lightInfo != null) {
                                // Never clobber a deep scan (calibrationId/modules) with a slower delayed light identity scan.
                                val currentEcu = _ecuInfo.value
                                val hasDeepData = currentEcu != null &&
                                    (!currentEcu.calibrationId.isNullOrBlank() || currentEcu.detectedModules.isNotEmpty())
                                if (!hasDeepData) {
                                    _ecuInfo.value = lightInfo
                                    refreshVehicleAutoDetection(silent = true)
                                }
                                if (attemptId == connectAttemptId && activeTransport === transport &&
                                    lightInfo.vinInfo != null &&
                                    (vehicleProfile.value.vin.isBlank() || vehicleProfile.value.vin != lightInfo.vinInfo.vin)
                                ) {
                                    syncVinToVehicleProfile(silent = true)
                                }
                                if (attemptId == connectAttemptId && activeTransport === transport &&
                                    (lightInfo.milReadiness?.compressionIgnition == true ||
                                        lightInfo.fuelTypeLabel.orEmpty().contains("diesel", ignoreCase = true))
                                ) {
                                    refreshDpfStatus(silent = true)
                                }
                                val mil = lightInfo.milReadiness
                                if (mil != null && (mil.milOn || mil.storedDtcCount > 0)) {
                                    runCatching {
                                        val list = withContext(Dispatchers.IO) {
                                            withExclusiveObdBus { protocolEngine.readAllDtcs() }
                                        }
                                        if (attemptId == connectAttemptId &&
                                            activeTransport === transport &&
                                            !protocolEngine.lastDtcReadLinkLost
                                        ) {
                                            _dtcs.value = list
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        refreshDtcs(saveToHistory = false)
                        scanDeepEcuInfo(autoSyncProfile = true)
                        startPolling(report.supportedPids)
                    }
                    _uiMessages.tryEmit(
                        when {
                            transport is com.example.openobd.data.transport.UsbObdTransport ->
                                "Connected via USB ${device.usbChipset ?: "Serial"} @ ${transport.negotiatedBaudRate ?: "auto"} baud — simulations turned off."
                            isRealVehicle -> "Connected to real vehicle via ${device.name} (${device.transportType.name}) — simulations turned off."
                            else -> "Connected to ${device.name}"
                        }
                    )
                }
            } catch (t: Throwable) {
                // MUST treat TimeoutCancellationException as a real connection error (NOT caller
                // cancellation) so BLE->SPP fallback runs and UI never freezes on CONNECTING!
                val isCallerCancel = t is kotlinx.coroutines.CancellationException &&
                    t !is kotlinx.coroutines.TimeoutCancellationException
                if (isCallerCancel) {
                    if (activeTransport === transport) {
                        withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                            runCatching { transport.disconnect() }
                        }
                    }
                    throw t
                }
                // Stale attempt aborted by a newer connect() or disconnect() — never clobber the active session!
                if (attemptId != connectAttemptId || activeTransport !== transport) {
                    withContext(Dispatchers.IO) { runCatching { transport.disconnect() } }
                    return@launch
                }
                val rawMsg = if (t is kotlinx.coroutines.TimeoutCancellationException) {
                    "Connection timed out waiting for ${device.name} (${device.transportType.name}). Check ignition ON, adapter power, and range."
                } else {
                    t.localizedMessage ?: "Connection failed"
                }
                obdSessionLogger.log("CONNECT_ERR", "${device.name} (${device.transportType.name}): $rawMsg")
                val prevLog = _connectionState.value.initLog
                disconnectInternal(
                    cancelConnectJob = false,
                    preserveReconnectIntent = isAutoReconnect,
                )
                val lowMsg = rawMsg.lowercase(java.util.Locale.US)
                val isDualModeMac = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(device.address)
                val isBtRadioError = "permission" in lowMsg || "unavailable" in lowMsg || "turned off" in lowMsg || "disabled" in lowMsg
                if (!isAutoReconnect &&
                    !attemptedAltTransport &&
                    !userRequestedDisconnect &&
                    isDualModeMac &&
                    !isBtRadioError &&
                    (device.transportType == TransportType.BLE || device.transportType == TransportType.SPP)
                ) {
                    val altType = if (device.transportType == TransportType.BLE) TransportType.SPP else TransportType.BLE
                    val altPrefix = if (altType == TransportType.BLE) "ble" else "spp"
                    val altDevice = device.copy(
                        id = "$altPrefix:${device.address}",
                        transportType = altType,
                    )
                    lastConnectedDevice = altDevice
                    obdSessionLogger.log("CONNECT_FALLBACK", "${device.transportType.name} -> ${altType.name} for ${device.name}: $rawMsg")
                    withContext(Dispatchers.IO) {
                        runCatching { transport.disconnect() }
                    }
                    _uiMessages.tryEmit("${device.transportType.name} failed on ${device.name} — trying ${altType.name} fallback…")
                    connectToDeviceInternal(altDevice, isAutoReconnect = false, attemptedAltTransport = true)
                    return@launch
                }
                val friendly = com.example.openobd.domain.transport.VehicleLinkStatusResolver.describeConnectionError(rawMsg, device.name)
                updateConnectionState(
                    _connectionState.value.copy(
                        state = ConnectionState.ERROR,
                        errorMessage = friendly,
                        initLog = (prevLog + "Error → $rawMsg").takeLast(8),
                        linkWasLost = isAutoReconnect,
                        consecutiveEmptyPolls = 0,
                        lastLiveDataAtMs = if (isAutoReconnect) _connectionState.value.lastLiveDataAtMs else null,
                    )
                )
                if (!isAutoReconnect) {
                    _uiMessages.tryEmit("Connection failed: $friendly")
                }
            }
        }
    }

    private fun scheduleAutoReconnect(device: ObdDevice, reason: String) {
        if (reconnectJob?.isActive == true) return
        reconnectJob = viewModelScope.launch {
            val backoffsMs = listOf(1_500L, 3_000L, 5_000L)
            for ((idx, waitMs) in backoffsMs.withIndex()) {
                if (userRequestedDisconnect) return@launch
                _uiMessages.tryEmit("$reason — reconnecting (${idx + 1}/${backoffsMs.size})…")
                delay(waitMs)
                if (userRequestedDisconnect) return@launch
                if (_connectionState.value.state == ConnectionState.CONNECTED) return@launch
                obdSessionLogger.log("RECONNECT", "Attempt ${idx + 1}/${backoffsMs.size} for ${device.name}: $reason")
                connectToDeviceInternal(device, isAutoReconnect = true)
                val jobSnapshot = connectJob
                val waited = kotlinx.coroutines.withTimeoutOrNull(45_000L) {
                    jobSnapshot?.join()
                }
                if (waited == null) {
                    obdSessionLogger.log("RECONNECT_ERR", "Attempt ${idx + 1} timed out waiting for connectJob (${device.name})")
                }
                if (_connectionState.value.state == ConnectionState.CONNECTED) return@launch
            }
            if (!userRequestedDisconnect && _connectionState.value.state != ConnectionState.CONNECTED) {
                obdSessionLogger.log("RECONNECT_ERR", "Exhausted auto-reconnect attempts for ${device.name}: $reason")
                clearVehicleSessionTelemetry()
                _uiMessages.tryEmit("Could not keep connection to ${device.name}: $reason")
            }
        }
    }

    fun disconnect() {
        userRequestedDisconnect = true
        lastConnectedDevice = null
        connectAttemptId++
        obdSessionLogger.log("DISCONNECT", "User disconnected from ${_connectionState.value.activeDevice?.name ?: "none"}")
        reconnectJob?.cancel()
        reconnectJob = null
        disconnectInternal()
        clearVehicleSessionTelemetry()
        _cleanupReport.value = null
        _cleanupProgress.value = emptyList()
        _lockState.value = VehicleLockState(dtcClearLocked = settingsRepository.settings.value.dtcClearLocked)
        updateConnectionState(
            _connectionState.value.copy(
                activeDevice = null,
                state = ConnectionState.DISCONNECTED,
                initReport = null,
                initLog = emptyList(),
                errorMessage = null,
                linkWasLost = false,
                consecutiveEmptyPolls = 0,
                lastLiveDataAtMs = null,
            )
        )
        _uiMessages.tryEmit("Disconnected from adapter")
    }

    private fun detachPreviousTransportForReconnect(preserveReconnectIntent: Boolean): ObdTransport? {
        if (!preserveReconnectIntent) {
            reconnectJob?.cancel()
            reconnectJob = null
        }
        connectJob?.cancel()
        connectJob = null
        canSnifferJob?.cancel()
        canSnifferJob = null
        _isSniffingCan.value = false
        liveCaptureJob?.cancel()
        liveCaptureJob = null
        bleDiagJob?.cancel()
        bleDiagJob = null
        _bleDiagnostics.value = null
        telemetryAlertEvaluator.reset()
        _activeCustomAlerts.value = emptyList()
        pollingJob?.cancel()
        pollingJob = null
        stopCustomPidPolling()
        transportStateJob?.cancel()
        transportStateJob = null
        snapshotContinuityMerger.reset()
        val prev = activeTransport
        activeTransport = null
        protocolEngine.detachTransport()
        return prev
    }

    private fun disconnectInternal(
        cancelPollingJob: Boolean = true,
        cancelTransportStateJob: Boolean = true,
        cancelConnectJob: Boolean = true,
        preserveReconnectIntent: Boolean = false,
    ) {
        if (!preserveReconnectIntent) {
            reconnectJob?.cancel()
            reconnectJob = null
        }
        if (cancelConnectJob) {
            connectJob?.cancel()
            connectJob = null
        }
        canSnifferJob?.cancel()
        canSnifferJob = null
        _isSniffingCan.value = false
        liveCaptureJob?.cancel()
        liveCaptureJob = null
        bleDiagJob?.cancel()
        bleDiagJob = null
        _bleDiagnostics.value = null
        telemetryAlertEvaluator.reset()
        _activeCustomAlerts.value = emptyList()
        if (cancelPollingJob) pollingJob?.cancel()
        pollingJob = null
        stopCustomPidPolling()
        manualTerminalPause = false
        syncPollingPausedFlag()
        if (cancelTransportStateJob) transportStateJob?.cancel()
        transportStateJob = null
        snapshotContinuityMerger.reset()
        val t = activeTransport
        activeTransport = null
        protocolEngine.detachTransport()
        if (t != null) {
            viewModelScope.launch(Dispatchers.IO) { runCatching { t.disconnect() } }
        }
    }

    private val snapshotContinuityMerger = com.example.openobd.domain.obd.SnapshotContinuityMerger()

    private fun startPolling(supportedPids: Set<Int>) {
        pollingJob?.cancel()
        snapshotContinuityMerger.reset()
        val myAttemptId = connectAttemptId
        val myTransport = activeTransport ?: return
        pollingJob = viewModelScope.launch(Dispatchers.IO) {
            val isSim = myTransport.device.transportType == TransportType.SIMULATOR
            var consecutiveErrors = 0
            var consecutiveNoEcuCycles = 0
            var cycleIndex = 0
            while (isActive && myAttemptId == connectAttemptId && activeTransport === myTransport &&
                _connectionState.value.state == ConnectionState.CONNECTED
            ) {
                if (_isPollingPausedForTerminal.value) {
                    delay(300L)
                    continue
                }
                val includeSlowPids = isSim || (cycleIndex % 2 == 0)
                val rawSnap = try {
                    protocolEngine.runExclusiveTransaction {
                        protocolEngine.pollSnapshot(
                            supportedPids = supportedPids,
                            includeSlowPids = includeSlowPids,
                        )
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    if (!isActive) throw e
                    consecutiveErrors++
                    delay(if (isSim) 750L else 600L)
                    continue
                } catch (e: Exception) {
                    if (myAttemptId != connectAttemptId || activeTransport !== myTransport) break
                    if (_connectionState.value.state != ConnectionState.CONNECTED) break
                    consecutiveErrors++
                    obdSessionLogger.log("POLL_ERR", "Poll error #$consecutiveErrors on ${myTransport.device.name}: ${e.localizedMessage ?: e.javaClass.simpleName}")
                    if (!isSim && consecutiveErrors < 4) {
                        delay(600L)
                        continue
                    }
                    val dev = myTransport.device
                    val droppedName = dev.name
                    val reason = com.example.openobd.domain.transport.VehicleLinkStatusResolver.describeConnectionError(
                        e.localizedMessage ?: "Live telemetry stalled",
                        droppedName,
                    )
                    updateConnectionState(
                        _connectionState.value.copy(
                            state = ConnectionState.DISCONNECTED,
                            linkWasLost = true,
                            errorMessage = reason,
                            consecutiveEmptyPolls = 0,
                        )
                    )
                    // Do not cancel the currently executing pollingJob before cleanup finishes.
                    disconnectInternal(
                        cancelPollingJob = false,
                        preserveReconnectIntent = !userRequestedDisconnect && !isSim,
                    )
                    if (!userRequestedDisconnect && !isSim) {
                        scheduleAutoReconnect(dev, reason)
                    } else {
                        clearVehicleSessionTelemetry()
                        _uiMessages.tryEmit("Vehicle disconnected: $reason")
                    }
                    break
                }
                if (myAttemptId != connectAttemptId || activeTransport !== myTransport) break
                cycleIndex++
                consecutiveErrors = 0
                val nowPollMs = System.currentTimeMillis()
                val snap: com.example.openobd.domain.anomaly.VehicleHealthSnapshot
                if (!isSim) {
                    // Fail fast when transport threw IOException ("DISCONNECTED") instead of stalling 8 cycles
                    if (protocolEngine.lastPollLinkLost) {
                        val dev = myTransport.device
                        val reason = "Lost link with ${dev.name}"
                        obdSessionLogger.log("LINK_LOST", "$reason during Mode 01 poll")
                        updateConnectionState(
                            _connectionState.value.copy(
                                state = ConnectionState.DISCONNECTED,
                                linkWasLost = true,
                                errorMessage = reason,
                                consecutiveEmptyPolls = 0,
                            )
                        )
                        disconnectInternal(
                            cancelPollingJob = false,
                            preserveReconnectIntent = !userRequestedDisconnect,
                        )
                        if (!userRequestedDisconnect) {
                            scheduleAutoReconnect(dev, reason)
                        } else {
                            clearVehicleSessionTelemetry()
                        }
                        break
                    }

                    val hadEcuData = protocolEngine.lastPollHadEcuData
                    if (!hadEcuData) {
                        consecutiveNoEcuCycles++
                        val nextEmpty = _connectionState.value.consecutiveEmptyPolls + 1
                        val resetBannerSnap = protocolEngine.lastPollResetBannerSeen
                        val prevHealth = _connectionState.value.linkHealth.status
                        mutateConnectionState { it.copy(consecutiveEmptyPolls = nextEmpty) }
                        if (resetBannerSnap || nextEmpty >= 2) {
                            val elecBattCfg = _batteryUiState.value.config
                            val elecFuel = _detectedVehicle.value.fuelType
                            viewModelScope.launch(lifecycleDispatcher) {
                                electricalMonitorController.onLinkBreakout(
                                    emptyPolls = nextEmpty,
                                    resetBannerSeen = resetBannerSnap,
                                    isHardDrop = false,
                                    batteryConfig = elecBattCfg,
                                    fuelType = elecFuel,
                                )
                            }
                        }

                        // Try in-place soft recovery (flush + ATE0 + ATH0 + ATCAF1 + ATSH7DF + 0100)
                        // at cycles 3 and 7 so stalled ELM clones resume without dropping Bluetooth.
                        val shouldTrySoftRecovery = (consecutiveNoEcuCycles == 3 || consecutiveNoEcuCycles == 7) &&
                            !_isPollingPausedForTerminal.value
                        if (shouldTrySoftRecovery) {
                            val recovered = runCatching { protocolEngine.recoverBusSync() }.getOrDefault(false)
                            if (myAttemptId != connectAttemptId || activeTransport !== myTransport) break
                            if (recovered) {
                                obdSessionLogger.log("RESYNC", "Soft bus resync succeeded at cycle $consecutiveNoEcuCycles")
                                consecutiveNoEcuCycles = 0
                                _uiMessages.tryEmit("OBD-II bus resynced — live capture resumed")
                                delay(300L)
                                continue
                            } else {
                                obdSessionLogger.log("RESYNC_FAIL", "Soft bus resync failed at cycle $consecutiveNoEcuCycles (linkLost=${protocolEngine.lastPollLinkLost})")
                                if (protocolEngine.lastPollLinkLost) {
                                    val dev = myTransport.device
                                    if (!userRequestedDisconnect) {
                                        val reason = "Adapter stopped responding during resync"
                                        updateConnectionState(
                                            _connectionState.value.copy(
                                                state = ConnectionState.DISCONNECTED,
                                                linkWasLost = true,
                                                errorMessage = reason,
                                                consecutiveEmptyPolls = 0,
                                            )
                                        )
                                        disconnectInternal(cancelPollingJob = false, preserveReconnectIntent = true)
                                        scheduleAutoReconnect(dev, reason)
                                        break
                                    }
                                }
                            }
                        }

                        if (prevHealth != com.example.openobd.domain.transport.VehicleLinkStatus.VEHICLE_UNAVAILABLE &&
                            nextEmpty >= com.example.openobd.domain.transport.VehicleLinkStatusResolver.DEFAULT_UNRESPONSIVE_POLL_THRESHOLD
                        ) {
                            obdSessionLogger.log("ECU_UNAVAIL", "ECU stopped responding ($nextEmpty empty polls)")
                            _uiMessages.tryEmit("Vehicle unavailable — ECU stopped responding. Check ignition ON.")
                        }
                        val adapterAliveForBattery = rawSnap.voltageV != null && _isBatteryTesterOpen.value
                        if (consecutiveNoEcuCycles >= 10 && !userRequestedDisconnect && !adapterAliveForBattery) {
                            val dev = myTransport.device
                            val reason = "Adapter stopped replying"
                            obdSessionLogger.log("LINK_DROP", "10 empty poll cycles on ${dev.name} — forcing reconnect")
                            updateConnectionState(
                                _connectionState.value.copy(
                                    state = ConnectionState.DISCONNECTED,
                                    linkWasLost = true,
                                    errorMessage = reason,
                                    consecutiveEmptyPolls = 0,
                                )
                            )
                            disconnectInternal(cancelPollingJob = false, preserveReconnectIntent = true)
                            scheduleAutoReconnect(dev, reason)
                            break
                        }
                        delay(700L)
                        continue
                    } else {
                        consecutiveNoEcuCycles = 0
                        snap = snapshotContinuityMerger.merge(rawSnap, nowPollMs)
                        val prevConn = _connectionState.value
                        val lastMs = prevConn.lastLiveDataAtMs ?: 0L
                        if (prevConn.consecutiveEmptyPolls > 0 || prevConn.lastLiveDataAtMs == null || (nowPollMs - lastMs) >= 1_000L) {
                            updateConnectionState(
                                prevConn.copy(
                                    consecutiveEmptyPolls = 0,
                                    lastLiveDataAtMs = nowPollMs,
                                )
                            )
                        }
                    }
                } else {
                    snap = rawSnap
                    val prevConn = _connectionState.value
                    val lastMs = prevConn.lastLiveDataAtMs ?: 0L
                    if (prevConn.lastLiveDataAtMs == null || (nowPollMs - lastMs) >= 1_000L) {
                        updateConnectionState(prevConn.copy(lastLiveDataAtMs = nowPollMs))
                    }
                }
                val alerts = anomalyDetector.ingest(snap)
                _snapshot.value = snap
                _anomalies.value = alerts
                _trendSummary.value = anomalyDetector.buildTrendSummary()
                _rollingTrends.value = rollingTrendBuffer.ingest(snap)
                val vitalCfg = settingsRepository.settings.value.vitalSnapshotConfig
                val vitalInput = buildLiveVitalSample(snap, alerts, isSim)
                viewModelScope.launch(lifecycleDispatcher) {
                    vitalSnapshotController.onTelemetrySample(vitalInput, vitalCfg)
                }
                val elecBatteryState = _batteryUiState.value
                val elecDetected = _detectedVehicle.value
                val elecPower = com.example.openobd.domain.car3d.Car3dTelemetryAssembler.estimateModulePower(
                    snapshot = snap,
                    batteryUiState = elecBatteryState,
                    detectedVehicle = elecDetected,
                    fullScanReport = _fullScanReport.value,
                    gForceUiState = _gForceUiState.value,
                    isConnected = true,
                    isSimulated = isSim,
                    accessoryLoads = _accessoryLoadState.value,
                )
                val elecResetSeen = protocolEngine.lastPollResetBannerSeen
                val elecVin = _ecuInfo.value?.vinInfo?.vin?.takeIf { it.isNotBlank() } ?: vehicleProfile.value.vin
                val elecProto = _ecuInfo.value?.protocolName ?: _connectionState.value.initReport?.protocolDescription.orEmpty()
                val elecClampA = elecBatteryState.liveReading?.currentA?.takeIf {
                    !isSim && !elecBatteryState.isRunningTest &&
                        elecBatteryState.connectionStatus == com.example.openobd.domain.battery.BatteryConnectionStatus.CONNECTED
                }
                val elecMeasR = elecBatteryState.healthResult?.internalResistanceMohm ?: elecBatteryState.liveReading?.resistanceMohm
                val elecSoc = elecBatteryState.healthResult?.socPct ?: elecBatteryState.obdBatterySnapshot?.bmsSocPct
                val elecLabel = vitalInput.vehicleLabel
                viewModelScope.launch(lifecycleDispatcher) {
                    electricalMonitorController.onTelemetrySample(
                        power = elecPower,
                        rpm = snap.rpm,
                        vehicleLabel = elecLabel,
                        vin = elecVin,
                        protocolName = elecProto,
                        fuelType = elecDetected.fuelType,
                        batteryConfig = elecBatteryState.config,
                        measuredClampBatteryA = elecClampA,
                        measuredResistanceMohm = elecMeasR,
                        socHintPct = elecSoc,
                        resetBannerSeen = elecResetSeen,
                        isSimulated = isSim,
                        nowMs = snap.timestampMs,
                    )
                }
                val nextPower = livePowerBuffer.ingest(
                    snapshot = snap,
                    config = settings.value.dynoConfig,
                    fuelProfile = _livePowerFuelProfile.value,
                    mode = _livePowerMode.value,
                )
                _livePowerSamples.value = nextPower
                _livePowerPeak.value = com.example.openobd.domain.dyno.LivePowerEstimator.computePeaks(nextPower)
                if ((_isEgtScreenOpen.value || _isPerfHubOpen.value) && !_egtUiState.value.isSimulating) {
                    val nowMs = System.currentTimeMillis()
                    val bundle = if (nowMs - egtLastBundlePollMs >= 3_000L) {
                        egtLastBundlePollMs = nowMs
                        runCatching {
                            protocolEngine.runExclusiveTransaction {
                                protocolEngine.readEgtSensorBundle(supportedPids)
                            }
                        }.getOrDefault(_egtUiState.value.sensorBundle)
                    } else {
                        _egtUiState.value.sensorBundle
                    }
                    val curEgt = _egtUiState.value
                    val egtSample = egtCalculator.calculate(
                        snapshot = snap,
                        bundle = bundle,
                        fuelType = curEgt.fuelType,
                        config = curEgt.turbineConfig,
                        isSimulation = false,
                    )
                    _egtUiState.value = curEgt.copy(
                        sensorBundle = bundle,
                        latest = egtSample,
                        history = egtCalculator.historySnapshot(),
                        peaks = egtCalculator.peakSummary(),
                        isObdConnected = true,
                        statusHint = when (egtSample.source) {
                            com.example.openobd.domain.egt.EgtDataSource.OBD_DIRECT_0178 ->
                                "Reading direct Mode 0178 exhaust gas temperature sensor."
                            com.example.openobd.domain.egt.EgtDataSource.CATALYST_013C ->
                                "Using Catalyst B1S1 (013C) + load-compensated manifold offset."
                            else ->
                                "Estimating EGT from live ${if (egtSample.isAirflowEstimated) "Speed-Density" else "MAF"} airflow & ${if (egtSample.isLambdaEstimated) "trim-adjusted" else "Mode 0144"} AFR."
                        },
                    )
                }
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
                delay(if (isSim) 750L else if (protocolEngine.lastPollTimedOutCount > 0) 650L else 480L)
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
                val list = withContext(Dispatchers.IO) {
                    withExclusiveObdBus { protocolEngine.readAllDtcs() }
                }
                if (protocolEngine.lastDtcReadLinkLost) {
                    obdSessionLogger.log("DTC_SCAN", "Link lost during Mode 03/07/0A DTC scan")
                    _uiMessages.tryEmit("OBD link lost while scanning fault codes — reconnect adapter.")
                    return@launch
                }
                obdSessionLogger.log("DTC_SCAN", "Read ${list.size} DTC(s): ${list.take(8).joinToString { it.code }}")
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
        _isToolHubOpen.value = false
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

    // --- Offline Honda / Acura HDS Suite Controls ---
    fun openHondaSuite(initialQuery: String = "") {
        _hondaSuiteInitialQuery.value = initialQuery.trim().uppercase(java.util.Locale.US)
        _isToolHubOpen.value = false
        _isDtcDatabaseOpen.value = false
        _isObdbOpen.value = false
        _isOpendbcOpen.value = false
        _isCaruspexOpen.value = false
        _isMotorsportDtcOpen.value = false
        _isVehicle360Open.value = false
        _isOneClickDiagOpen.value = false
        _isHondaSuiteOpen.value = true
    }

    fun closeHondaSuite() {
        _isHondaSuiteOpen.value = false
    }

    // --- Offline OBDb Signal Catalog Controls ---
    fun openObdbBrowser() {
        _isToolHubOpen.value = false
        _isDtcDatabaseOpen.value = false
        _isFullScanOpen.value = false
        _isHondaSuiteOpen.value = false
        _isOpendbcOpen.value = false
        _isCaruspexOpen.value = false
        _isMotorsportDtcOpen.value = false
        _isVehicle360Open.value = false
        _isOneClickDiagOpen.value = false
        _isObdbOpen.value = true
        viewModelScope.launch {
            if (_opendbcEntries.value.isEmpty()) {
                _opendbcEntries.value = opendbcRepository.loadIndex().entries
            }
        }
    }

    fun closeObdbBrowser() {
        _isObdbOpen.value = false
    }

    // --- Offline commaai/opendbc Library & Cross-Lib Bridge Controls ---
    fun openOpendbc(dbcName: String = "", makeFilter: String = "") {
        _opendbcInitialName.value = dbcName.trim()
        _opendbcInitialMake.value = makeFilter.trim()
        _isToolHubOpen.value = false
        _isDtcDatabaseOpen.value = false
        _isFullScanOpen.value = false
        _isHondaSuiteOpen.value = false
        _isObdbOpen.value = false
        _isCaruspexOpen.value = false
        _isMotorsportDtcOpen.value = false
        _isVehicle360Open.value = false
        _isOneClickDiagOpen.value = false
        _isOpendbcOpen.value = true
        viewModelScope.launch {
            if (_opendbcEntries.value.isEmpty()) {
                _opendbcEntries.value = opendbcRepository.loadIndex().entries
            }
            if (_activeSnifferDbc.value == null) {
                val persisted = opendbcRepository.loadMetadata().activeSnifferDbc
                if (!persisted.isNullOrBlank()) {
                    _activeSnifferDbc.value = opendbcRepository.loadDbc(persisted)
                }
            }
        }
    }

    fun closeOpendbc() {
        _isOpendbcOpen.value = false
    }

    // --- Offline SenseiIssei/Caruspex Hub Controls ---
    fun openCaruspex(
        tab: com.example.openobd.ui.caruspex.CaruspexTab = com.example.openobd.ui.caruspex.CaruspexTab.VEHICLES,
        query: String = "",
        brand: String = "",
    ) {
        _caruspexInitialTab.value = tab
        _caruspexInitialQuery.value = query.trim()
        _caruspexInitialBrand.value = brand.trim()
        _isToolHubOpen.value = false
        _isDtcDatabaseOpen.value = false
        _isFullScanOpen.value = false
        _isHondaSuiteOpen.value = false
        _isObdbOpen.value = false
        _isOpendbcOpen.value = false
        _isMotorsportDtcOpen.value = false
        _isVehicle360Open.value = false
        _isOneClickDiagOpen.value = false
        _isCaruspexOpen.value = true
    }

    fun closeCaruspex() {
        _isCaruspexOpen.value = false
    }

    // --- Motorsport Race Engineer DTC Analyzer Controls ---
    fun openMotorsportDtcAnalyzer(initialCode: String = "") {
        _motorsportDtcInitialCode.value = initialCode.trim().uppercase(java.util.Locale.US)
        _isToolHubOpen.value = false
        _isDtcDatabaseOpen.value = false
        _isHondaSuiteOpen.value = false
        _isObdbOpen.value = false
        _isOpendbcOpen.value = false
        _isCaruspexOpen.value = false
        _isVehicle360Open.value = false
        _isOneClickDiagOpen.value = false
        _motorsportAiState.value = com.example.openobd.domain.dtc.MotorsportAiState.Idle
        _motorsportDtcReport.value = null
        _isMotorsportDtcOpen.value = true
    }

    fun closeMotorsportDtcAnalyzer() {
        _isMotorsportDtcOpen.value = false
    }

    // --- One-Screen Performance Hub, Full-Screen & Touch-Lock Controls ---
    fun openPerfHub() {
        _isToolHubOpen.value = false
        _isPerfHubOpen.value = true
        // Activate live hardware sensors feeding the One-Page Wall (never leave dead panels!)
        if (!_gForceUiState.value.isSimulating) {
            gForceTracker.start()
        }
        if (gpsTracker.hasLocationPermission()) {
            gpsTracker.startTracking()
        }
        acousticManager.refreshDevices()
        _acousticUiState.value = _acousticUiState.value.copy(
            hasMicPermission = acousticManager.hasRecordPermission(),
            availableMics = acousticManager.devices.value,
        )
        val connected = _connectionState.value.state == ConnectionState.CONNECTED
        val snap = _snapshot.value
        _egtUiState.value = _egtUiState.value.copy(isObdConnected = connected)
        if (connected && snap != null && !_egtUiState.value.isSimulating) {
            val cur = _egtUiState.value
            val sample = egtCalculator.calculate(
                snapshot = snap,
                bundle = cur.sensorBundle,
                fuelType = cur.fuelType,
                config = cur.turbineConfig,
                isSimulation = false,
            )
            _egtUiState.value = cur.copy(
                isObdConnected = true,
                latest = sample,
                history = egtCalculator.historySnapshot(),
                peaks = egtCalculator.peakSummary(),
            )
        }
    }

    fun closePerfHub() {
        _isPerfHubOpen.value = false
        if (!_isGForceOpen.value && !_gForceUiState.value.isSimulating) {
            gForceTracker.stop()
        }
        if (!_isAcousticOpen.value && _acousticUiState.value.isCapturing) {
            acousticManager.stopCapture()
            _acousticUiState.value = _acousticUiState.value.copy(
                isCapturing = false,
                parallelActiveCount = 0,
            )
        }
        stopGpsIfUnused()
    }

    fun resetPerfHubPeaks() {
        _livePowerPeak.value = com.example.openobd.domain.dyno.LivePowerPeakSummary()
        _sessionPeaks.value = emptyMap()
        resetGForcePeaks()
        resetEgtPeaks()
        showUiMessage("All One-Page Wall peaks reset.")
    }

    fun togglePerfHubMic() {
        acousticManager.refreshDevices()
        val hasPerm = acousticManager.hasRecordPermission()
        _acousticUiState.value = _acousticUiState.value.copy(
            hasMicPermission = hasPerm,
            availableMics = acousticManager.devices.value,
        )
        if (!hasPerm) {
            closePerfHub()
            openAcousticScreen()
            showUiMessage("Grant microphone permission to stream live Noise & Acoustics.")
            return
        }
        if (_acousticUiState.value.isCapturing) {
            stopAcousticCapture()
        } else {
            startAcousticCapture()
        }
    }

    // --- Vehicle 360° Hub & External AI Handoff/Import Controls ---
    fun openVehicle360(
        tab: com.example.openobd.ui.intelligence.Vehicle360Tab = com.example.openobd.ui.intelligence.Vehicle360Tab.OVERVIEW,
        focusDtc: String = "",
        preserveOneClickContext: Boolean = false,
    ) {
        _isToolHubOpen.value = false
        _isDtcDatabaseOpen.value = false
        _isHondaSuiteOpen.value = false
        _isObdbOpen.value = false
        _isOpendbcOpen.value = false
        _isCaruspexOpen.value = false
        _isMotorsportDtcOpen.value = false
        _isPerfHubOpen.value = false
        _isOneClickDiagOpen.value = false
        if (!preserveOneClickContext) {
            _oneClickExtAiContext.value = ""
        }
        _vehicle360InitialTab.value = tab
        if (focusDtc.isNotBlank()) _vehicle360FocusDtc.value = focusDtc.trim().uppercase(java.util.Locale.US)
        _isVehicle360Open.value = true
        refreshVehicle360Dossier()
    }

    // --- One-Click 14-Stage All-Libs Master Diagnosis Controls ---
    fun openOneClickDiagnosis(autoStart: Boolean = false) {
        _isToolHubOpen.value = false
        _isDtcDatabaseOpen.value = false
        _isHondaSuiteOpen.value = false
        _isObdbOpen.value = false
        _isOpendbcOpen.value = false
        _isCaruspexOpen.value = false
        _isMotorsportDtcOpen.value = false
        _isVehicle360Open.value = false
        _isPerfHubOpen.value = false
        _isOneClickDiagOpen.value = true
        if (autoStart || _oneClickReport.value == null) {
            if (_oneClickReport.value?.isRunning != true) {
                startOneClickDiagnosis()
            }
        }
    }

    fun closeOneClickDiagnosis() {
        _isOneClickDiagOpen.value = false
    }

    fun cancelOneClickDiagnosis() {
        oneClickDiagJob?.cancel()
        oneClickDiagJob = null
        _oneClickReport.value = _oneClickReport.value?.copy(isRunning = false, currentStageTitle = "Stopped by user")
        _uiMessages.tryEmit("One-Click Diagnosis stopped.")
    }

    fun sendOneClickReportToExternalAi(report: com.example.openobd.domain.intelligence.OneClickDiagnosisReport) {
        _oneClickExtAiContext.value = report.buildExternalAiContextBlock()
        openVehicle360(
            tab = com.example.openobd.ui.intelligence.Vehicle360Tab.EXTERNAL_AI,
            focusDtc = report.matchedDtcCodes.firstOrNull().orEmpty(),
            preserveOneClickContext = true,
        )
        _uiMessages.tryEmit("Loaded full 14-stage report into External AI prompt (no API key needed).")
    }

    fun startOneClickDiagnosis() {
        if (oneClickDiagJob?.isActive == true) return
        oneClickDiagJob = viewModelScope.launch {
            val isConnected = _connectionState.value.state == ConnectionState.CONNECTED
            val isSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
            obdSessionLogger.log("ONE_CLICK", "Starting 14-stage Master Diagnosis (connected=$isConnected sim=$isSim)")
            val runBody: suspend () -> Unit = {
                if (isConnected) delay(160L)
                val manualChunks = runCatching { repository.getAllManualChunks() }.getOrDefault(emptyList())
                val protocolStr = _ecuInfo.value?.protocolName
                    ?: _connectionState.value.initReport?.protocolDescription
                    ?: "AUTO"
                val supported = _connectionState.value.initReport?.supportedPids ?: emptySet()
                val prof = vehicleProfile.value
                val det = _detectedVehicle.value
                val effProfile = prof.copy(
                    make = prof.make.ifBlank { det.make },
                    model = prof.model.ifBlank { det.model },
                    year = prof.year.ifBlank { det.year },
                    vin = prof.vin.ifBlank { _ecuInfo.value?.vinInfo?.vin.orEmpty() },
                    engine = prof.engine.ifBlank { det.engineHint },
                )
                val effTitle = effProfile.displayTitle()
                val matchingBatteryTest = savedBatteryTests.value.firstOrNull { t ->
                    t.vehicleLabel.isNotBlank() && effTitle.isNotBlank() && (
                        t.vehicleLabel.equals(effTitle, ignoreCase = true) ||
                            (effProfile.model.isNotBlank() && t.vehicleLabel.contains(effProfile.model, ignoreCase = true))
                        )
                }
                val input = com.example.openobd.domain.intelligence.OneClickDiagnosisInput(
                    vehicleProfile = effProfile,
                    isObdConnected = isConnected,
                    isSimulator = isSim,
                    protocolName = protocolStr,
                    supportedPids = supported,
                    currentSnapshot = _snapshot.value,
                    currentDtcs = _dtcs.value,
                    currentEcuInfo = _ecuInfo.value,
                    currentFullScanReport = _fullScanReport.value,
                    selectedScanProfile = _selectedScanProfile.value,
                    currentDpfSnapshot = _dpfSnapshot.value,
                    latestBatteryTest = matchingBatteryTest,
                    obdBatterySnapshot = _batteryUiState.value.obdBatterySnapshot,
                    tpmsUiState = _tpmsUiState.value,
                    egtUiState = _egtUiState.value,
                    egtFuelType = _egtUiState.value.fuelType,
                    dynoPeakWhp = _livePowerPeak.value.peakWheelHp.takeIf { it > 0.0 },
                    dynoPeakTqNm = _livePowerPeak.value.peakWheelTorqueNm.takeIf { it > 0.0 },
                    dragBestZeroTo100Sec = _dragState.value.splits.zeroTo100KmhSec,
                    dragBestQuarterSec = _dragState.value.splits.quarterMileSec,
                    gForcePeakG = _gForceUiState.value.peaks.maxCombinedG.takeIf { it > 0f }?.toDouble(),
                    acousticSplDb = _acousticUiState.value.latestFrame?.estimatedSplDb,
                    acousticDomFreqHz = _acousticUiState.value.latestFrame?.dominantFreqHz,
                    acousticZoneCount = _acousticUiState.value.zoneSummaries.size,
                    acousticFindings = _acousticUiState.value.findings,
                    savedDmmValues = _wiringUiState.value.dmmValues,
                    continuityStepReadings = _wiringUiState.value.continuity.stepReadings,
                    continuityBranchReadings = _wiringUiState.value.continuity.branchReadings,
                    capturedCanFrames = _canFrames.value,
                    manualChunks = manualChunks,
                    savedExternalAiResults = savedExternalAiResults.value,
                    anomalyTitles = _anomalies.value.map { it.title },
                    isMilFlashing = _ecuInfo.value?.milReadiness?.milOn == true && _dtcs.value.any { it.code.startsWith("P030") },
                    hasRedWarningLight = _dtcs.value.any { it.code in setOf("P0217", "P0524", "P1326") || it.code.startsWith("B00") },
                )
                val finalReport = withContext(Dispatchers.IO) {
                    com.example.openobd.domain.intelligence.OneClickDiagnosisEngine.runFullDiagnosis(
                        input = input,
                        protocolEngine = if (isConnected) protocolEngine else null,
                        caruspexRepository = caruspexRepository,
                        hondaDatabaseStore = hondaDatabaseStore,
                        obdbRepository = obdbRepository,
                        opendbcRepository = opendbcRepository,
                        mechObdiumRepository = mechObdiumRepository,
                        connectorLibsRepository = connectorLibsRepository,
                        obdexRepository = obdexRepository,
                        onProgress = { progress ->
                            _oneClickReport.value = progress
                        },
                    )
                }
                _oneClickReport.value = finalReport
                finalReport.refreshedEcuInfo?.let { _ecuInfo.value = it }
                finalReport.refreshedDtcs?.let { if (it.isNotEmpty() || isConnected) _dtcs.value = it }
                finalReport.refreshedFullScanReport?.let { _fullScanReport.value = it }
                finalReport.refreshedDpfSnapshot?.let { _dpfSnapshot.value = it }
                _oneClickExtAiContext.value = finalReport.buildExternalAiContextBlock()
                obdSessionLogger.log("ONE_CLICK", "Finished: score=${finalReport.masterScore}/100 flag=${finalReport.pitWallFlag.name} dtcs=${finalReport.matchedDtcCodes.size}")
                _uiMessages.tryEmit("14-Stage Master Diagnosis done: ${finalReport.masterScore}/100 (${finalReport.pitWallFlag.label})")
            }
            try {
                if (isConnected) {
                    withExclusiveObdBus { runBody() }
                } else {
                    runBody()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                obdSessionLogger.log("ONE_CLICK_ERR", e.localizedMessage ?: "unknown error")
                _oneClickReport.value = _oneClickReport.value?.copy(isRunning = false)
                _uiMessages.tryEmit("One-Click Diagnosis error: ${e.localizedMessage ?: "unknown error"}")
            } finally {
                oneClickDiagJob = null
            }
        }
    }

    fun closeVehicle360() {
        _isVehicle360Open.value = false
    }

    fun refreshVehicle360Dossier() {
        viewModelScope.launch {
            _isBuildingVehicle360.value = true
            try {
                val prof = vehicleProfile.value
                val det = _detectedVehicle.value
                val ecuVin = _ecuInfo.value?.vinInfo?.vin.orEmpty()
                val effectiveVin = ecuVin.ifBlank { prof.vin }
                val detTitle = det.displayTitle.takeUnless { it == "Undetected Vehicle" }.orEmpty()
                val effectiveLabel = detTitle.ifBlank {
                    listOf(prof.year, prof.make, prof.model)
                        .filter { it.isNotBlank() }.joinToString(" ").trim()
                }
                val effModel = det.model.ifBlank { prof.model }
                val matchingBatteryTest = savedBatteryTests.value.firstOrNull { t ->
                    t.vehicleLabel.isNotBlank() && effectiveLabel.isNotBlank() && (
                        t.vehicleLabel.equals(effectiveLabel, ignoreCase = true) ||
                            (effModel.isNotBlank() && t.vehicleLabel.contains(effModel, ignoreCase = true))
                        )
                }
                val manualChunks = runCatching { repository.getAllManualChunks() }.getOrDefault(emptyList())
                val snap = _snapshot.value
                val anoms = _anomalies.value
                val tpmsValues = _tpmsUiState.value.readings.values
                val tpmsAvg = tpmsValues.map { it.pressurePsi }.average().takeIf { !it.isNaN() }
                val tpmsLow = tpmsValues.count { it.isLeaking || it.isFastLeak || it.pressurePsi < 28.0 }
                val toolSnap = com.example.openobd.domain.intelligence.Vehicle360ToolSnapshot(
                    isObdConnected = _connectionState.value.state == ConnectionState.CONNECTED,
                    isSimulator = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR,
                    rpm = snap?.rpm,
                    speedKmh = snap?.speedKmh,
                    coolantTempC = snap?.coolantTempC,
                    voltageV = snap?.voltageV,
                    stftPercent = snap?.stftPercent,
                    ltftPercent = snap?.ltftPercent,
                    mafGramsPerSec = snap?.mafGramsPerSec,
                    instantLPer100km = _fuelEconomy.value.instantLPer100km,
                    anomalyCount = anoms.size,
                    anomalySummary = anoms.take(3).joinToString("; ") { it.title },
                    dynoPeakWhp = _livePowerPeak.value.peakWheelHp.takeIf { it > 0.0 },
                    dynoPeakTqNm = _livePowerPeak.value.peakWheelTorqueNm.takeIf { it > 0.0 },
                    dragBestZeroTo100Sec = _dragState.value.splits.zeroTo100KmhSec,
                    dragBestQuarterSec = _dragState.value.splits.quarterMileSec,
                    gForcePeakG = _gForceUiState.value.peaks.maxCombinedG.takeIf { it > 0f }?.toDouble(),
                    egtPeakC = _egtUiState.value.latest?.egtC,
                    egtBoostPsi = _egtUiState.value.latest?.boostPsi,
                    acousticSplDb = _acousticUiState.value.latestFrame?.estimatedSplDb,
                    acousticFindingsCount = _acousticUiState.value.findings.size,
                    batterySohPct = matchingBatteryTest?.sohPct,
                    batteryVerdict = matchingBatteryTest?.overallVerdict?.label.orEmpty(),
                    tpmsAvgPsi = tpmsAvg,
                    tpmsLowCount = tpmsLow,
                    dpfSootPct = _dpfSnapshot.value?.sootLoadPct,
                    dpfAshGrams = _dpfSnapshot.value?.ashMassGrams,
                    fullScanModulesCount = _fullScanReport.value?.modules?.size ?: 0,
                    fullScanHealthScore = _fullScanReport.value?.let { rep -> rep.healthScore.takeIf { rep.modules.isNotEmpty() } },
                )
                val cachedVpic = if (effectiveVin.length == 17) nhtsaVpicRepository.lookupCachedVin(effectiveVin) else null
                val dossier = com.example.openobd.domain.intelligence.Vehicle360Synthesizer.buildDossier(
                    input = com.example.openobd.domain.intelligence.Vehicle360BundleInput(
                        vehicleLabel = effectiveLabel,
                        vin = effectiveVin,
                        activeDtcs = _dtcs.value,
                        manualChunks = manualChunks,
                        liveToolSnapshot = toolSnap,
                        savedExternalAi = savedExternalAiResults.value,
                        isMilFlashing = _ecuInfo.value?.milReadiness?.milOn == true && _dtcs.value.any { it.code.startsWith("P030") },
                        hasRedWarningLight = _dtcs.value.any { it.code in setOf("P0217", "P0524", "P1326") || it.code.startsWith("B00") },
                    ),
                    caruspexRepository = caruspexRepository,
                    hondaDatabaseStore = hondaDatabaseStore,
                    obdbRepository = obdbRepository,
                    opendbcRepository = opendbcRepository,
                    mechObdiumRepository = mechObdiumRepository,
                    cachedVpicResult = cachedVpic,
                    connectorLibsRepository = connectorLibsRepository,
                    obdexRepository = obdexRepository,
                )
                _vehicle360Dossier.value = dossier
            } finally {
                _isBuildingVehicle360.value = false
            }
        }
    }

    fun updateExternalAiDraftText(text: String) {
        _externalAiDraftText.value = text
        _externalAiDraftError.value = null
    }

    fun updateExternalAiDraftSource(source: String) {
        _externalAiDraftSourceApp.value = source
    }

    fun parseExternalAiDraft(queryHint: String = "", vehicleLabel: String = "", sourceApp: String = "") {
        val src = sourceApp.ifBlank { _externalAiDraftSourceApp.value }
        val res = com.example.openobd.domain.ai.ExternalAiResultParser.parse(
            rawText = _externalAiDraftText.value,
            queryHint = queryHint,
            vehicleLabel = vehicleLabel.ifBlank { vehicleProfile.value.displayTitle() },
            sourceAppHint = src,
        )
        res.onSuccess {
            _externalAiDraftParsed.value = it
            _externalAiDraftError.value = null
        }.onFailure { err ->
            _externalAiDraftParsed.value = null
            _externalAiDraftError.value = err.message ?: "Could not parse pasted text."
        }
    }

    fun clearExternalAiDraft() {
        _externalAiDraftText.value = ""
        _externalAiDraftParsed.value = null
        _externalAiDraftError.value = null
    }

    fun saveExternalAiDraftResult(
        vehicleLabel: String,
        vinMasked: String,
        dtcCode: String,
        mode: com.example.openobd.domain.ai.ExternalAiSearchMode,
        query: String,
    ) {
        val parsed = _externalAiDraftParsed.value ?: return
        val raw = _externalAiDraftText.value
        viewModelScope.launch {
            repository.saveExternalAiResult(
                vehicleLabel = vehicleLabel,
                vinPrefix = vinMasked,
                dtcCode = dtcCode,
                searchMode = mode.name,
                sourceApp = parsed.sourceApp.ifBlank { _externalAiDraftSourceApp.value },
                userQuery = query,
                rawResponse = raw,
                parsed = parsed,
            )
            clearExternalAiDraft()
            _uiMessages.tryEmit("Saved External AI result offline to Vehicle 360° Dossier")
            refreshVehicle360Dossier()
        }
    }

    fun toggleExternalAiChecklist(id: Long, checkedSteps: Set<Int>) {
        viewModelScope.launch {
            repository.updateExternalAiChecklist(id, checkedSteps)
        }
    }

    fun deleteExternalAiResult(id: Long) {
        viewModelScope.launch {
            repository.deleteExternalAiResult(id)
            _uiMessages.tryEmit("Deleted saved External AI result")
            refreshVehicle360Dossier()
        }
    }

    fun handleIncomingSharedText(sharedText: String, sourceHint: String = "Shared AI Reply") {
        val cleaned = sharedText.trim()
        if (cleaned.length < 10) return
        _externalAiDraftText.value = cleaned
        _externalAiDraftSourceApp.value = sourceHint
        val parsed = com.example.openobd.domain.ai.ExternalAiResultParser.parse(
            rawText = cleaned,
            vehicleLabel = vehicleProfile.value.displayTitle(),
            sourceAppHint = sourceHint,
        )
        parsed.onSuccess {
            _externalAiDraftParsed.value = it
            _externalAiDraftError.value = null
        }.onFailure { err ->
            _externalAiDraftParsed.value = null
            _externalAiDraftError.value = err.message
        }
        openVehicle360(
            tab = com.example.openobd.ui.intelligence.Vehicle360Tab.EXTERNAL_AI,
            focusDtc = parsed.getOrNull()?.mentionedDtcs?.firstOrNull().orEmpty(),
        )
        _uiMessages.tryEmit("Imported shared reply — review & tap Save to Dossier")
    }

    fun toggleImmersiveFullScreen() {
        val next = !settingsRepository.settings.value.immersiveFullScreen
        settingsRepository.setImmersiveFullScreen(next)
        _uiMessages.tryEmit(if (next) "Full-Screen ON — swipe from edge or tap EXIT FS" else "Full-Screen OFF")
    }

    fun setImmersiveFullScreen(enabled: Boolean) {
        settingsRepository.setImmersiveFullScreen(enabled)
    }

    fun setKeepScreenAwake(enabled: Boolean) {
        settingsRepository.setKeepScreenAwake(enabled)
    }

    fun toggleKeepScreenAwake() {
        val next = !settingsRepository.settings.value.keepScreenAwake
        settingsRepository.setKeepScreenAwake(next)
        _uiMessages.tryEmit(if (next) "Always-On Screen ON — display stays awake" else "Always-On Screen OFF — normal screen timeout")
    }

    fun toggleSimpleMode() {
        val next = !settingsRepository.settings.value.simpleModeEnabled
        settingsRepository.setSimpleModeEnabled(next)
        _uiMessages.tryEmit(
            if (next) "Simple Mode ON — clean layout, plain English, Pro tools inside Tools menu."
            else "Pro Mode ON — showing all engineering shortcuts & technical details."
        )
    }

    fun setSimpleModeEnabled(enabled: Boolean) {
        settingsRepository.setSimpleModeEnabled(enabled)
    }

    fun openToolHub() {
        _isToolHubOpen.value = true
    }

    fun closeToolHub() {
        _isToolHubOpen.value = false
    }

    fun openLiveCaptureGuide(targetDevice: ObdDevice? = null) {
        _isToolHubOpen.value = false
        _liveCaptureTargetDevice.value = targetDevice ?: _connectionState.value.activeDevice
        _isLiveCaptureOpen.value = true
    }

    fun closeLiveCaptureGuide() {
        _isLiveCaptureOpen.value = false
    }

    fun stopLiveProtocolCapture() {
        liveCaptureJob?.cancel()
        liveCaptureJob = null
        _liveCaptureReport.value = _liveCaptureReport.value?.copy(isRunning = false, completedAtMs = System.currentTimeMillis())
        manualTerminalPause = false
        syncPollingPausedFlag()
        _uiMessages.tryEmit("Live capture stopped.")
    }

    fun runLiveProtocolCapture() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter (or Demo Mode) before running live capture.")
            return
        }
        val active = _connectionState.value.activeDevice ?: return
        val isSim = active.transportType == TransportType.SIMULATOR
        liveCaptureJob?.cancel()
        val frames = mutableListOf<com.example.openobd.domain.obd.CaptureFrameEntry>()
        val checks = mutableListOf<com.example.openobd.domain.obd.SensorDecodeCheck>()
        val pidMasks = mutableListOf<String>()
        val supportedPids = mutableSetOf<Int>()
        val startMs = System.currentTimeMillis()
        val initial = com.example.openobd.domain.obd.LiveCaptureReport(
            startedAtMs = startMs,
            isRunning = true,
            adapterName = active.name,
            transportLabel = active.transportType.label,
            isSimulator = isSim,
            bleDiagnostics = _bleDiagnostics.value,
        )
        _liveCaptureReport.value = initial

        liveCaptureJob = viewModelScope.launch(Dispatchers.IO) {
            manualTerminalPause = true
            syncPollingPausedFlag()
            var fw = _connectionState.value.initReport?.adapterVersion ?: "ELM327"
            var rawAtdpn = ""
            var rawAtdp = ""
            var battV: Double? = null
            try {
                suspend fun exec(cmd: String, timeoutMs: Long = 2_200L): Pair<String, Long> {
                    val t0 = System.currentTimeMillis()
                    val reply = protocolEngine.sendCommand(cmd, timeoutMs = timeoutMs, retries = 0)
                    val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    val st = com.example.openobd.domain.obd.LiveCaptureProtocolAnalyzer.classifyReplyStatus(reply)
                    frames.add(com.example.openobd.domain.obd.CaptureFrameEntry(System.currentTimeMillis(), cmd, reply, dt, st))
                    return reply to dt
                }

                val (ati, _) = exec("ATI", 2_500L)
                if (ati.isNotBlank() && ati != "TIMEOUT" && ati != "NO DATA") {
                    fw = ati.replace('\n', ' ').trim()
                }
                val (atrv, _) = exec("ATRV", 1_800L)
                battV = com.example.openobd.domain.obd.ObdPidRegistry.parseAtrvVoltage(atrv)
                val (dpn, _) = exec("ATDPN", 1_800L)
                rawAtdpn = dpn
                val (dp, _) = exec("ATDP", 1_800L)
                rawAtdp = dp
                val protoSpec = com.example.openobd.domain.obd.LiveCaptureProtocolAnalyzer.decodeProtocolCode(rawAtdpn, rawAtdp)

                val (m00, _) = exec("0100", 2_500L)
                pidMasks.add(m00.replace('\n', ' ').trim())
                supportedPids.addAll(com.example.openobd.domain.obd.ObdPidRegistry.parseSupportedPidsBitmask(0x00, m00))
                if (0x20 in supportedPids) {
                    val (m20, _) = exec("0120", 2_200L)
                    pidMasks.add(m20.replace('\n', ' ').trim())
                    supportedPids.addAll(com.example.openobd.domain.obd.ObdPidRegistry.parseSupportedPidsBitmask(0x20, m20))
                }
                if (0x40 in supportedPids) {
                    val (m40, _) = exec("0140", 2_200L)
                    pidMasks.add(m40.replace('\n', ' ').trim())
                    supportedPids.addAll(com.example.openobd.domain.obd.ObdPidRegistry.parseSupportedPidsBitmask(0x40, m40))
                }

                fun publish(running: Boolean) {
                    _liveCaptureReport.value = com.example.openobd.domain.obd.LiveCaptureReport(
                        startedAtMs = startMs,
                        completedAtMs = if (running) null else System.currentTimeMillis(),
                        isRunning = running,
                        adapterName = active.name,
                        transportLabel = active.transportType.label,
                        isSimulator = isSim,
                        adapterVersion = fw,
                        batteryVoltageV = battV,
                        protocolSpec = protoSpec,
                        supportedPidCount = supportedPids.size,
                        supportedPidsHex = pidMasks.toList(),
                        bleDiagnostics = _bleDiagnostics.value,
                        frames = frames.toList(),
                        sensorChecks = checks.toList(),
                    )
                }
                publish(running = true)

                val unitSys = settings.value.unitSystem
                for (pid in com.example.openobd.domain.obd.PidId.entries) {
                    if (!isActive) break
                    val (raw, dt) = exec(pid.command, 2_200L)
                    checks.add(
                        com.example.openobd.domain.obd.LiveCaptureProtocolAnalyzer.auditSensorResponse(
                            pid = pid,
                            rawReply = raw,
                            latencyMs = dt,
                            unitSystem = unitSys,
                        )
                    )
                    publish(running = true)
                }
                publish(running = false)
                _uiMessages.tryEmit(
                    "Live capture done: ${checks.count { it.verdict == com.example.openobd.domain.obd.AuditVerdict.PASS }}/${checks.size} PIDs verified (${protoSpec.name})."
                )
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (t: Throwable) {
                _liveCaptureReport.value = _liveCaptureReport.value?.copy(
                    isRunning = false,
                    completedAtMs = System.currentTimeMillis(),
                    summaryNote = "Capture error: ${t.localizedMessage ?: "unknown"}",
                )
                _uiMessages.tryEmit("Live capture error: ${t.localizedMessage ?: "failed"}")
            } finally {
                manualTerminalPause = false
                syncPollingPausedFlag()
            }
        }
    }

    fun openDashboardCustomizer() {
        _isToolHubOpen.value = false
        _currentTab.value = AppTab.DASHBOARD
        _dashboardCustomizerRequest.value += 1
    }

    fun consumeDashboardCustomizerRequest() {
        _dashboardCustomizerRequest.value = 0
    }

    fun setShowOverLockScreen(enabled: Boolean) {
        settingsRepository.setShowOverLockScreen(enabled)
    }

    fun setTouchLockHoldMs(holdMs: Int) {
        settingsRepository.setTouchLockHoldMs(holdMs)
    }

    fun lockScreen() {
        _isScreenLocked.value = true
        val sec = String.format(java.util.Locale.US, "%.1fs", settingsRepository.settings.value.touchLockHoldMs / 1000f)
        _uiMessages.tryEmit("Touch locked — hold the lock pill $sec to unlock")
    }

    fun unlockScreen() {
        _isScreenLocked.value = false
        _uiMessages.tryEmit("Screen unlocked")
    }

    fun analyzeMotorsportDtcOffline(
        code: String,
        vehicleLabel: String,
        milFlashing: Boolean,
        redWarning: Boolean,
    ) {
        viewModelScope.launch {
            _isAnalyzingMotorsportDtc.value = true
            _motorsportAiState.value = com.example.openobd.domain.dtc.MotorsportAiState.Idle
            val chunks = runCatching { repository.getAllManualChunks() }.getOrDefault(emptyList())
            val report = com.example.openobd.domain.dtc.MotorsportDtcAnalyst.analyzeOffline(
                rawCode = code,
                vehicleLabel = vehicleLabel,
                activeDtcs = _dtcs.value,
                snapshot = _snapshot.value,
                manualChunks = chunks,
                isMilFlashing = milFlashing,
                hasRedWarningLight = redWarning,
                caruspexRepository = caruspexRepository,
                hondaDatabaseStore = hondaDatabaseStore,
                obdbRepository = obdbRepository,
                opendbcRepository = opendbcRepository,
                mechObdiumRepository = mechObdiumRepository,
                connectorLibsRepository = connectorLibsRepository,
                obdexRepository = obdexRepository,
            )
            _motorsportDtcReport.value = report
            _isAnalyzingMotorsportDtc.value = false
        }
    }

    fun enhanceMotorsportDtcWithAi() {
        val base = _motorsportDtcReport.value ?: return
        if (_motorsportAiState.value is com.example.openobd.domain.dtc.MotorsportAiState.Loading) return
        viewModelScope.launch {
            _motorsportAiState.value = com.example.openobd.domain.dtc.MotorsportAiState.Loading("Synthesizing pit-wall fix plan…")
            val (updated, state) = com.example.openobd.domain.dtc.MotorsportAiEnhancer.enhance(
                baseReport = base,
                router = aiRouter,
                vehicleProfile = vehicleProfile.value,
                unitSystem = settingsRepository.settings.value.unitSystem,
                activeDtcs = _dtcs.value,
                snapshot = _snapshot.value,
                onStatus = { s ->
                    _motorsportAiState.value = com.example.openobd.domain.dtc.MotorsportAiState.Loading(s)
                },
            )
            _motorsportDtcReport.value = updated
            _motorsportAiState.value = state
        }
    }

    fun attachSnifferDbc(name: String) {
        viewModelScope.launch {
            val loaded = opendbcRepository.loadDbc(name)
            if (loaded != null) {
                _activeSnifferDbc.value = loaded
                opendbcRepository.setActiveSnifferDbc(loaded.name)
            } else {
                _uiMessages.tryEmit("Unable to load DBC '$name' for CAN sniffer.")
            }
        }
    }

    fun findMatchingDbcForObdb(obdbRepo: String): String? {
        val entries = _opendbcEntries.value
        if (entries.isEmpty()) return null
        val (make, model) = com.example.openobd.data.obdb.ObdbRepository.splitMakeModel(obdbRepo)
        val hint = listOf(make, model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { obdbRepo.replace('-', ' ') }
        return com.example.openobd.domain.bridge.UnifiedVehicleLibraryBridge.matchVehicle(
            vehicleLabel = hint,
            obdbCatalog = emptyList(),
            dbcEntries = entries,
            maxPerLibrary = 1,
        ).dbcMatches.firstOrNull()?.name
    }

    fun runObdbLiveRead(command: com.example.openobd.domain.obdb.ObdbCommandDef) {
        if (_isReadingObdbLive.value) return
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an ELM327 adapter to read ${command.requestHex} live.")
            return
        }
        viewModelScope.launch {
            _isReadingObdbLive.value = true
            obdSessionLogger.log("OBDB_READ", "Executing read-only OBDb ${command.requestHex} (hdr=${command.hdr})")
            try {
                val res = withExclusiveObdBus {
                    protocolEngine.executeObdbCommandReadOnly(command)
                }
                _obdbLiveReadResult.value = res
                obdSessionLogger.log("OBDB_READ", res.error ?: "Decoded ${res.readings.size} signal(s) from ${command.requestHex}")
                _uiMessages.tryEmit(res.error ?: "Decoded ${res.readings.size} signal(s) from ${command.requestHex}")
            } finally {
                _isReadingObdbLive.value = false
            }
        }
    }

    fun runHondaVcanProbe() {
        if (_isProbingHonda.value) return
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an ELM327 adapter to run a live 29-bit Honda VCAN probe.")
            return
        }
        viewModelScope.launch {
            _isProbingHonda.value = true
            obdSessionLogger.log("HDS_VCAN", "Starting read-only 29-bit Honda VCAN probe")
            try {
                val report = withExclusiveObdBus {
                    protocolEngine.probeHondaVcanReadOnly()
                }
                _hondaLiveProbeReport.value = report
                // Merge discovered Honda VCAN DTCs into _dtcs so all modules collate them cleanly
                val merged = _dtcs.value.toMutableList()
                var added = 0
                report.ecus.forEach { ecu ->
                    val sysLabel = ecu.matchedSystemTypes.firstOrNull() ?: "VCAN 0x${ecu.address.toString(16).uppercase(java.util.Locale.US)}"
                    ecu.dtcs.forEach { rec ->
                        val cleanCode = rec.code.trim().uppercase(java.util.Locale.US)
                        if (cleanCode.isNotEmpty() && merged.none { it.code.equals(cleanCode, ignoreCase = true) }) {
                            val (sys, desc) = com.example.openobd.domain.obd.DtcDecoder.lookup(cleanCode, "Honda")
                            merged.add(DtcRecord(code = cleanCode, mode = com.example.openobd.domain.obd.DtcMode.STORED_03, description = desc, system = "$sysLabel · $sys"))
                            added++
                        }
                    }
                }
                if (added > 0) _dtcs.value = merged
                obdSessionLogger.log("HDS_VCAN", "Done: ${report.summary} (addedDtc=$added)")
                _uiMessages.tryEmit(report.summary)
            } finally {
                _isProbingHonda.value = false
            }
        }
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
                    val sampleLines = if (isSim) {
                        val snap = _snapshot.value
                        val rpmRaw = ((snap?.rpm ?: 850.0) * 4.0).toInt().coerceIn(0, 0xFFFF)
                        val spdRaw = (snap?.speedKmh ?: 0.0).toInt().coerceIn(0, 0xFF)
                        val ectRaw = ((snap?.coolantTempC ?: 88.0) + 40.0).toInt().coerceIn(0, 0xFF)
                        val pick = total % 4
                        listOf(
                            when (pick) {
                                0 -> "7E804410C%04X000000".format(java.util.Locale.US, rpmRaw)
                                1 -> "7E803410D%02X00000000".format(java.util.Locale.US, spdRaw)
                                2 -> "7E8034105%02X00000000".format(java.util.Locale.US, ectRaw)
                                else -> "7C80462F01001000000"
                            }
                        )
                    } else {
                        val resp = withExclusiveObdBus {
                            try {
                                protocolEngine.executeTerminalCommand("ATH1", timeoutMs = 1_000L, allowWrite = false)
                                protocolEngine.executeTerminalCommand("ATMA", timeoutMs = 1_500L, allowWrite = false).second
                            } finally {
                                protocolEngine.abortAndRestoreAfterMonitor()
                            }
                        }
                        resp.lines().map { it.trim() }.filter { it.length >= 5 }
                    }
                    val f = filterId.trim().uppercase(java.util.Locale.US)
                    var appendedAny = false
                    val newBatch = mutableListOf<CanFrame>()
                    for (line in sampleLines) {
                        val parsed = CanFrameParser.parseMonitorLine(line, latestById) ?: continue
                        latestById[parsed.arbId] = parsed
                        if (f.isEmpty() || parsed.arbId.contains(f)) {
                            total++
                            newBatch.add(parsed)
                            appendedAny = true
                        }
                    }
                    if (appendedAny) {
                        val updated = (_canFrames.value + newBatch).takeLast(180)
                        _canFrames.value = updated
                        val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000.0).coerceAtLeast(0.25)
                        _canStats.value = CanCaptureStats(
                            totalFrames = total,
                            uniqueIds = latestById.size,
                            framesPerSec = total / elapsedSec,
                        )
                    }
                    delay(if (isSim) 240L else 350L)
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

    fun importCandumpLogText(rawText: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val dbc = _activeSnifferDbc.value
            val summary = com.example.openobd.domain.pro.SlcanAndCandumpParser.importLogText(rawText, dbc)
            if (summary.frames.isEmpty()) {
                _uiMessages.tryEmit("No valid SLCAN, candump, or ELM327 CAN lines found.")
                return@launch
            }
            _canFrames.value = summary.frames
            _canStats.value = CanCaptureStats(
                totalFrames = summary.frames.size,
                uniqueIds = summary.frames.map { it.arbId }.distinct().size,
                framesPerSec = 0.0,
            )
            val srcNote = buildList {
                if (summary.slcanCount > 0) add("${summary.slcanCount} SLCAN")
                if (summary.candumpCount > 0) add("${summary.candumpCount} candump")
                if (summary.elmCount > 0) add("${summary.elmCount} ELM")
            }.joinToString(" + ")
            val dbcNote = if (dbc != null) " · ${summary.decodedCount} decoded via ${dbc.name}" else ""
            val uniqueHexIds = summary.frames.map { it.arbId }.distinct()
            val fpMatch = runCatching {
                opendbcRepository.fingerprintCanIds(
                    observedHexIds = uniqueHexIds,
                    makeHint = _detectedVehicle.value.make.ifBlank { vehicleProfile.value.make },
                    fuelHintTokens = _detectedVehicle.value.fuelType.hintTokens(),
                    limit = 1,
                ).firstOrNull()
            }.getOrNull()
            if (fpMatch != null) {
                _lastDbcFingerprintMatch.value = fpMatch
                if (dbc == null && fpMatch.confidencePct >= 55) {
                    opendbcRepository.loadDbc(fpMatch.entry.name)?.let { loadedDbc ->
                        _activeSnifferDbc.value = loadedDbc
                        opendbcRepository.setActiveSnifferDbc(loadedDbc.name)
                    }
                }
                refreshVehicleAutoDetection(silent = true)
            }
            val fpNote = fpMatch?.let { " · CAN match: ${it.entry.name} (${it.confidencePct}%)" }.orEmpty()
            _uiMessages.tryEmit("Imported ${summary.frames.size} frame(s) ($srcNote)$dbcNote$fpNote")
        }
    }

    fun importCandumpLogUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText().take(400_000)
                }.orEmpty()
            }.getOrDefault("")
            if (text.isBlank()) {
                _uiMessages.tryEmit("Could not read selected CAN log file.")
            } else {
                importCandumpLogText(text)
            }
        }
    }

    fun replayDbcSampleFrames() {
        viewModelScope.launch(Dispatchers.IO) {
            var dbc = _activeSnifferDbc.value
            if (dbc == null) {
                val hint = "${vehicleProfile.value.make} ${vehicleProfile.value.model}".trim()
                val entry = (if (hint.isNotBlank()) opendbcRepository.findMatchingEntries(hint, limit = 1, fuelHintTokens = _detectedVehicle.value.fuelType.hintTokens()).firstOrNull() else null)
                    ?: opendbcRepository.loadIndex().entries.firstOrNull { com.example.openobd.domain.opendbc.OpendbcFingerprinter.isVehicleDbc(it) }
                if (entry != null) {
                    dbc = opendbcRepository.loadDbc(entry.name)
                    if (dbc != null) {
                        _activeSnifferDbc.value = dbc
                        opendbcRepository.setActiveSnifferDbc(dbc.name)
                    }
                }
            }
            val loaded = dbc ?: run {
                _uiMessages.tryEmit("No opendbc DBC available — attach one first.")
                return@launch
            }
            val sampleLog = com.example.openobd.domain.pro.SlcanAndCandumpParser.buildSampleCandumpForDbc(loaded, maxMessages = 10)
            importCandumpLogText(sampleLog)
        }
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
            acquireExclusiveObdBus()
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
                releaseExclusiveObdBus()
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
            return withExclusiveObdBus { protocolEngine.executeTerminalCommand(hexOrAt, allowWrite = false).second.trim() }
        }

        override suspend fun readDtcsSummary(): String {
            if (_connectionState.value.state != ConnectionState.CONNECTED) return "ERROR: NOT CONNECTED"
            val list = withExclusiveObdBus { protocolEngine.readAllDtcs() }
            if (protocolEngine.lastDtcReadLinkLost) return "ERROR: LINK LOST"
            _dtcs.value = list
            return if (list.isEmpty()) "0 DTCs" else list.joinToString(", ") { it.code }
        }

        override suspend fun clearDtcsGuarded(): String {
            if (_lockState.value.dtcClearLocked) return "BLOCKED: DTC Clear Lock is ON"
            if (_connectionState.value.state != ConnectionState.CONNECTED) return "ERROR: NOT CONNECTED"
            val (rep, after, _) = withExclusiveObdBus {
                protocolEngine.performFullDtcCleanupAndSync(clearLocked = _lockState.value.dtcClearLocked) {}
            }
            if (!protocolEngine.lastDtcReadLinkLost) {
                _dtcs.value = after
            }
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
            acquireExclusiveObdBus()
            _isBusyPro.value = true
            try {
                delay(120L)
                val report = withContext(Dispatchers.IO) {
                    AutomationEngine.runPlugin(plugin, buildScriptBridge())
                }
                _lastPluginReport.value = report
                _uiMessages.tryEmit("Plugin complete: ${report.passedCount}/${report.results.size} passed")
            } finally {
                releaseExclusiveObdBus()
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
            acquireExclusiveObdBus()
            _isBusyPro.value = true
            try {
                val echoed = PyCliLogLine("> ${script.lines().firstOrNull().orEmpty()}", isInput = true)
                val out = withContext(Dispatchers.IO) {
                    AutomationEngine.executePyScript(script, buildScriptBridge())
                }
                _pyCliLogs.value = (_pyCliLogs.value + echoed + out).takeLast(100)
            } finally {
                releaseExclusiveObdBus()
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
            _isBusyDpf.value = true
            try {
                val info = _ecuInfo.value
                val snap = withContext(Dispatchers.IO) {
                    withExclusiveObdBus {
                        delay(140L)
                        protocolEngine.readDpfSnapshot(
                            knownFuelTypeLabel = info?.fuelTypeLabel,
                            knownCompressionIgnition = info?.milReadiness?.compressionIgnition == true,
                        )
                    }
                }
                _dpfSnapshot.value = snap
                obdSessionLogger.log("DPF_SCAN", "supported=${snap.supported} soot=${snap.sootLoadPct} level=${snap.healthLevel.name}")
                if (!silent) {
                    val sootText = snap.sootLoadPct?.let { "${it.toInt()}% soot" } ?: snap.healthLevel.label
                    _uiMessages.tryEmit(
                        if (snap.supported) "DPF updated — $sootText (${snap.healthLevel.label})"
                        else "No DPF / particulate filter detected on this vehicle"
                    )
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                obdSessionLogger.log("DPF_ERR", t.localizedMessage ?: "adapter error")
                if (!silent) {
                    _uiMessages.tryEmit("DPF scan failed: ${t.localizedMessage ?: "adapter error"}")
                }
            } finally {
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
            _isBusyDpf.value = true
            _dpfCleanupReport.value = null
            _dpfCleanupSteps.value = emptyList()
            obdSessionLogger.log("DPF_REGEN", "Starting DPF regeneration request")
            try {
                val liveSnap = _snapshot.value
                val (report, updatedDtcs, freshSnap) = withContext(Dispatchers.IO) {
                    withExclusiveObdBus {
                        delay(160L)
                        val rep = protocolEngine.executeDpfRegeneration(
                            settingsLocked = _lockState.value.ecuSettingsLocked,
                            coolantTempC = liveSnap?.coolantTempC,
                            speedKmh = liveSnap?.speedKmh,
                            batteryVoltageV = liveSnap?.voltageV,
                            activeDtcs = _dtcs.value,
                            knownFuelTypeLabel = _ecuInfo.value?.fuelTypeLabel,
                            knownCompressionIgnition = _ecuInfo.value?.milReadiness?.compressionIgnition,
                            onStepProgress = { steps, dpf ->
                                _dpfCleanupSteps.value = steps
                                if (dpf != null) _dpfSnapshot.value = dpf
                            },
                        )
                        val dtcRefresh = protocolEngine.readAllDtcs()
                        val snapRefresh = if (_connectionState.value.state == ConnectionState.CONNECTED && !protocolEngine.lastDtcReadLinkLost) {
                            val supported = _connectionState.value.initReport?.supportedPids ?: emptySet()
                            protocolEngine.pollSnapshot(supported)
                        } else null
                        Triple(rep, dtcRefresh, snapRefresh)
                    }
                }
                _dpfCleanupReport.value = report
                if (!protocolEngine.lastDtcReadLinkLost) {
                    _dtcs.value = updatedDtcs
                }
                if (freshSnap != null) _snapshot.value = freshSnap
                obdSessionLogger.log("DPF_REGEN", "Finished: ${report.summary}")
                _uiMessages.tryEmit(report.summary)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                obdSessionLogger.log("DPF_ERR", "Regen failed: ${t.localizedMessage ?: "adapter error"}")
                _uiMessages.tryEmit("DPF regen error: ${t.localizedMessage ?: "adapter error"}")
            } finally {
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
            acquireExclusiveObdBus()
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
                if (t is kotlinx.coroutines.CancellationException) throw t
                _uiMessages.tryEmit("DPF reset failed: ${t.localizedMessage ?: "adapter error"}")
            } finally {
                releaseExclusiveObdBus()
                _isBusyDpf.value = false
            }
            if (ok) {
                refreshDpfStatus(silent = true)
            }
        }
    }

    // --- Automated Full-Vehicle Multi-ECU DTC Scan ---
    private val _selectedScanProfile = MutableStateFlow(com.example.openobd.domain.obd.EcuScanProfile.STANDARD_ISO)
    val selectedScanProfile: StateFlow<com.example.openobd.domain.obd.EcuScanProfile> = _selectedScanProfile.asStateFlow()

    fun selectScanProfile(profile: com.example.openobd.domain.obd.EcuScanProfile) {
        _selectedScanProfile.value = profile
    }

    fun openFullScanScreen() {
        val suggested = com.example.openobd.domain.obd.EcuScanProfile.suggestForVehicle(vehicleProfile.value.displayTitle())
        if (_selectedScanProfile.value == com.example.openobd.domain.obd.EcuScanProfile.STANDARD_ISO &&
            suggested != com.example.openobd.domain.obd.EcuScanProfile.STANDARD_ISO
        ) {
            _selectedScanProfile.value = suggested
        }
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
        val activeProfile = _selectedScanProfile.value
        viewModelScope.launch {
            _isBusyDtc.value = true
            obdSessionLogger.log("FULL_SCAN", "Starting full ECU scan profile=${activeProfile.shortLabel} (${activeProfile.modules.size} modules)")
            try {
                val vehicleLabel = "${vehicleProfile.value.displayTitle()} (${activeProfile.shortLabel})"
                val protocol = _ecuInfo.value?.protocolName
                    ?: _connectionState.value.initReport?.protocolDescription
                    ?: "AUTO"
                val report = withContext(Dispatchers.IO) {
                    withExclusiveObdBus {
                        delay(180L) // allow active poll frame to drain cleanly
                        protocolEngine.runFullVehicleDtcScan(
                            vehicleLabel = vehicleLabel,
                            protocolName = protocol,
                            modules = activeProfile.modules,
                            onProgress = { progress ->
                                _fullScanReport.value = progress
                            },
                        )
                    }
                }
                _fullScanReport.value = report
                // Collate ALL responding ECU findings (ECM + TCM + ABS + SRS + EPS + HVAC + BMS + BCM + IPC) into _dtcs
                val collated = report.allFindings.map { f ->
                    val taggedSys = if (f.moduleId == "ECM") f.dtc.system else "${f.moduleId} · ${f.dtc.system}"
                    f.dtc.copy(system = taggedSys)
                }.distinctBy { "${it.code.uppercase(java.util.Locale.US)}:${it.mode.name}:${it.system}" }
                _dtcs.value = collated
                obdSessionLogger.log("FULL_SCAN", "Completed: ${report.allFindings.size} fault(s), ${report.respondingCount}/${activeProfile.modules.size} ECUs")
                _uiMessages.tryEmit("Full scan (${activeProfile.shortLabel}) complete: ${report.allFindings.size} fault(s) across ${report.respondingCount}/${activeProfile.modules.size} ECUs")
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                obdSessionLogger.log("FULL_SCAN_ERR", t.localizedMessage ?: "adapter error")
                _fullScanReport.value = _fullScanReport.value?.copy(isScanning = false)
                _uiMessages.tryEmit("Full scan failed: ${t.localizedMessage ?: "adapter error"}")
            } finally {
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
            obdSessionLogger.log("SENSOR_SCAN", "Starting all-units sensor discovery scan")
            try {
                val vehicleLabel = vehicleProfile.value.displayTitle()
                val protocol = _ecuInfo.value?.protocolName
                    ?: _connectionState.value.initReport?.protocolDescription
                    ?: "AUTO"
                val report = withContext(Dispatchers.IO) {
                    withExclusiveObdBus {
                        delay(180L) // let active polling frame drain cleanly
                        protocolEngine.scanAllUnitsAndSensors(
                            vehicleLabel = vehicleLabel,
                            protocolName = protocol,
                            unitSystem = settings.value.unitSystem,
                            onProgress = { progress ->
                                _allSensorsReport.value = progress
                            },
                        )
                    }
                }
                _allSensorsReport.value = report
                obdSessionLogger.log("SENSOR_SCAN", "Done: ${report.decodedSensors.size} decoded, ${report.undecodedSensors.size} undecoded across ${report.respondingUnits.size} units")
                _uiMessages.tryEmit(
                    "Sensor scan complete: ${report.decodedSensors.size} decoded · ${report.undecodedSensors.size} undecoded across ${report.respondingUnits.size} units"
                )
            } catch (t: Throwable) {
                _allSensorsReport.value = _allSensorsReport.value?.copy(isScanning = false)
                if (t is kotlinx.coroutines.CancellationException) throw t
                obdSessionLogger.log("SENSOR_SCAN_ERR", t.localizedMessage ?: "bus error")
                _uiMessages.tryEmit("Sensor scan failed: ${t.localizedMessage ?: "bus error"}")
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
        if (liveCaptureJob?.isActive != true) {
            manualTerminalPause = false
            syncPollingPausedFlag()
        }
    }

    fun setPollingPausedForTerminal(paused: Boolean) {
        manualTerminalPause = paused
        syncPollingPausedFlag()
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
        val trimmedRaw = rawCommand.trim()
        if (trimmedRaw.isEmpty()) return
        if (trimmedRaw.contains('\r') || trimmedRaw.contains('\n')) {
            val msg = "Blocked: multi-line terminal commands containing CR/LF are not allowed."
            obdSessionLogger.log("TERMINAL_BLOCK", msg)
            appendTerminalEntry(TerminalEntryKind.WARNING, msg)
            return
        }
        val cmd = trimmedRaw.uppercase(java.util.Locale.US).replace(Regex("\\s+"), "")
        if (cmd.isEmpty()) return
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            appendTerminalEntry(TerminalEntryKind.WARNING, "Not connected — connect an adapter or launch the Simulator first.")
            return
        }
        val isDtcClear = cmd.startsWith("04") || cmd.startsWith("14")
        val isEcuWrite = cmd.startsWith("08") || cmd.startsWith("2E") || cmd.startsWith("2F") ||
            cmd.startsWith("30") || cmd.startsWith("31") || cmd.startsWith("11") || cmd.startsWith("27") ||
            cmd.startsWith("34") || cmd.startsWith("35") || cmd.startsWith("36") ||
            cmd.startsWith("37") || cmd.startsWith("3B") || cmd.startsWith("3D") || cmd.startsWith("28") ||
            (cmd.startsWith("85") && !cmd.startsWith("8501") && !cmd.startsWith("8581")) ||
            cmd.startsWith("1002") || cmd.startsWith("1082") ||
            cmd.startsWith("ATPP") || cmd == "ATD" || cmd.startsWith("ATWM")
        if (isDtcClear && _lockState.value.dtcClearLocked) {
            val msg = "Blocked: DTC Clear Safety Lock is ON — unlock it in ECU Controls or Settings before sending $cmd."
            obdSessionLogger.log("TERMINAL_BLOCK", msg)
            appendTerminalEntry(TerminalEntryKind.WARNING, msg)
            _uiMessages.tryEmit("DTC Clear Lock is ON — unlock first")
            return
        }
        if (isEcuWrite && _lockState.value.ecuSettingsLocked) {
            val msg = "Blocked: ECU Settings Safety Lock is ON — unlock it in ECU Controls before sending $cmd."
            obdSessionLogger.log("TERMINAL_BLOCK", msg)
            appendTerminalEntry(TerminalEntryKind.WARNING, msg)
            _uiMessages.tryEmit("ECU Settings Lock is ON — unlock first")
            return
        }
        val allowWrite = (isDtcClear && !_lockState.value.dtcClearLocked) || (isEcuWrite && !_lockState.value.ecuSettingsLocked)
        viewModelScope.launch {
            _isRunningTerminalCommand.value = true
            _terminalHistory.value = (listOf(cmd) + _terminalHistory.value.filterNot { it == cmd }).take(16)
            appendTerminalEntry(TerminalEntryKind.TX, cmd)
            obdSessionLogger.log("TERMINAL_TX", "$cmd (allowWrite=$allowWrite)")
            try {
                val (tx, rx) = withExclusiveObdBus {
                    withContext(Dispatchers.IO) {
                        protocolEngine.executeTerminalCommand(cmd, allowWrite = allowWrite)
                    }
                }
                val hint = ObdCommandCatalog.decodeResponseAssistant(tx, rx)
                val hasNegativeResponse = rx.lines().any { line ->
                    val compact = line.replace(Regex("\\s+"), "").uppercase(java.util.Locale.US)
                    Regex("^(?:[0-9A-F]{3}|[0-9A-F]{8})?(?:03)?7F[0-9A-F]{4}(?:00|AA|55)*$").matches(compact)
                }
                val isErr = rx.isBlank() ||
                    rx.contains("ERROR", ignoreCase = true) ||
                    rx.contains("UNABLE", ignoreCase = true) ||
                    rx.contains("NO DATA", ignoreCase = true) ||
                    rx.contains("DISCONNECTED", ignoreCase = true) ||
                    rx.contains("BLOCKED", ignoreCase = true) ||
                    hasNegativeResponse
                appendTerminalEntry(
                    kind = if (isErr) TerminalEntryKind.ERROR else TerminalEntryKind.RX,
                    text = rx.ifBlank { "(no response / timeout)" },
                    decodedHint = hint,
                    pairedTx = tx,
                )
                if (isDtcClear && !isErr) {
                    refreshDtcs(saveToHistory = false)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                appendTerminalEntry(TerminalEntryKind.ERROR, "Command failed: ${e.message ?: "bus error"}", pairedTx = cmd)
            } finally {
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

    // --- Custom OBD-II PID Command Editor ---
    fun openCustomPidEditor() {
        _isCustomPidEditorOpen.value = true
    }

    fun closeCustomPidEditor() {
        stopCustomPidPolling()
        _isCustomPidEditorOpen.value = false
    }

    // --- Engine Oil ("Mobil") Change Check & Car Model Capacity ---
    private val _transientOilCarId = MutableStateFlow<String?>(null)
    val transientOilCarId: StateFlow<String?> = _transientOilCarId.asStateFlow()
    private val _transientOilEstimatedSpec = MutableStateFlow<com.example.openobd.domain.oil.CarOilSpec?>(null)
    val transientOilEstimatedSpec: StateFlow<com.example.openobd.domain.oil.CarOilSpec?> = _transientOilEstimatedSpec.asStateFlow()
    private val _oilMatchSource = MutableStateFlow(com.example.openobd.domain.oil.OilSpecMatchSource.CATALOG_DEFAULT)
    val oilMatchSource: StateFlow<com.example.openobd.domain.oil.OilSpecMatchSource> = _oilMatchSource.asStateFlow()
    private val _oilMatchDetail = MutableStateFlow("")
    private val _oilCarResetGuide = MutableStateFlow<com.example.openobd.domain.caruspex.CaruspexServiceGuide?>(null)
    private var oilManualCarLockedForSession = false
    private var lastOilProbeMs = 0L
    private var lastOilProbeTransport: ObdTransport? = null

    fun openOilCheck() {
        _isOilCheckOpen.value = true
        autoSyncOilProfileFromVehicle(forceAllowAuto = false)
        recomputeOilAssessment()
        val isConn = _connectionState.value.state == ConnectionState.CONNECTED
        val probeStale = lastOilProbeTransport !== activeTransport ||
            _oilProbeResult.value.supportedSensorCount == 0 ||
            (System.currentTimeMillis() - lastOilProbeMs) > 30_000L
        if (isConn && probeStale) {
            runLiveOilSensorCheck()
        }
    }

    fun resyncAndRunOilCheck() {
        oilManualCarLockedForSession = false
        if (_connectionState.value.state == ConnectionState.CONNECTED) {
            refreshVehicleAutoDetection(silent = true)
        }
        autoSyncOilProfileFromVehicle(forceAllowAuto = true)
        runLiveOilSensorCheck()
        _uiMessages.tryEmit("Re-fetching vehicle details, fuel type & all oil sensors…")
    }

    private fun autoSyncOilProfileFromVehicle(forceAllowAuto: Boolean = false) {
        val oilProf = settings.value.oilServiceProfile
        if (!forceAllowAuto && oilManualCarLockedForSession) {
            recomputeOilAssessment()
            return
        }
        val isConn = _connectionState.value.state == ConnectionState.CONNECTED
        val prof = vehicleProfile.value
        val ecu = _ecuInfo.value
        val ecuVin = ecu?.vinInfo
        val detected = _detectedVehicle.value
        val cpxEngineHint = _car3dCaruspexEngineText.value
        val detectGenSnapshot = autoDetectGen.get()
        val transportSnapshot = activeTransport

        if (!isConn && oilProf.useCustomCar) {
            _transientOilCarId.value = null
            _transientOilEstimatedSpec.value = null
            _oilMatchSource.value = com.example.openobd.domain.oil.OilSpecMatchSource.MANUAL_CUSTOM
            _oilMatchDetail.value = "Using saved custom oil specification."
            loadOilResetGuideAsync(oilProf.customMake, oilProf.customModel, detectGenSnapshot, transportSnapshot)
            recomputeOilAssessment()
            return
        }

        val fuelHint = detected.fuelType.takeUnless {
            it == com.example.openobd.domain.obd.DetectedFuelType.UNKNOWN
        }?.toOilFuelType()
            ?: _oilProbeResult.value.fuelTypeLabel?.let {
                com.example.openobd.domain.obd.DetectedFuelType.fromObdFuelLabel(it)?.toOilFuelType()
            }

        if (isConn) {
            viewModelScope.launch {
                val syncResult = withContext(Dispatchers.IO) {
                    val vinStr = ecuVin?.vin?.takeIf { it.isNotBlank() } ?: detected.vin.ifBlank { prof.vin }
                    val cpx = if (vinStr.length >= 3) {
                        runCatching { caruspexRepository.decodeVin(vinStr) }.getOrNull()
                    } else null
                    val liveMake = cpx?.matchedGeneration?.brand?.takeIf { it.isNotBlank() }
                        ?: cpx?.brands?.substringBefore(',')?.trim()?.takeIf { it.isNotBlank() }
                        ?: detected.make.takeIf { it.isNotBlank() }
                        ?: com.example.openobd.domain.obd.VehicleAutoClassifier.normalizeBrandName(ecuVin?.manufacturer.orEmpty()).takeIf { it.isNotBlank() }
                        ?: prof.make.trim()
                    val liveModel = cpx?.matchedGeneration?.model?.takeIf { it.isNotBlank() }
                        ?: detected.model.takeIf { it.isNotBlank() }
                        ?: prof.model.trim()
                    val liveYear = cpx?.modelYear?.toString()?.takeIf { it.isNotBlank() }
                        ?: detected.year.takeIf { it.isNotBlank() }
                        ?: ecuVin?.modelYear?.takeIf { it.isNotBlank() }
                        ?: prof.year.trim()
                    val liveEngine = cpxEngineHint.takeIf { it.isNotBlank() }
                        ?: detected.engineHint.takeIf { it.isNotBlank() }
                        ?: prof.engine.trim()

                    val catalogMatch = com.example.openobd.domain.oil.CarOilCapacityCatalog.findMatchForVehicle(
                        make = liveMake,
                        model = liveModel,
                        engine = liveEngine,
                        fuelTypeHint = fuelHint,
                        year = liveYear,
                    )
                    val guide = fetchOilResetGuide(liveMake, liveModel)
                    if (catalogMatch != null) {
                        val src = if (cpx?.matchedGeneration != null || vinStr.length >= 11) {
                            com.example.openobd.domain.oil.OilSpecMatchSource.LIVE_VIN_CARUSPEX
                        } else {
                            com.example.openobd.domain.oil.OilSpecMatchSource.CONNECTED_PROFILE
                        }
                        val detail = buildString {
                            append("Matched ")
                            append(listOf(liveYear, liveMake, liveModel).filter { it.isNotBlank() }.joinToString(" "))
                            if (fuelHint != null) append(" · ${fuelHint.shortLabel}")
                            if (vinStr.isNotBlank()) append(" · VIN ${vinStr.take(8)}…")
                        }
                        Triple(catalogMatch to null, src to detail, guide)
                    } else if (liveMake.isNotBlank() || liveModel.isNotBlank() || fuelHint != null || vinStr.isNotBlank()) {
                        val dispOverride = if (_userDisplacementOverride.value) {
                            settings.value.dynoConfig.engineDisplacementL.takeIf { it in 0.5..8.5 }
                        } else null
                        val est = com.example.openobd.domain.oil.CarOilCapacityCatalog.buildEstimatedSpec(
                            make = liveMake.ifBlank { "OBD Vehicle" },
                            model = liveModel.ifBlank { if (vinStr.isNotBlank()) "VIN ${vinStr.take(8)}" else "Detected" },
                            year = liveYear,
                            engineHint = liveEngine,
                            fuelType = fuelHint ?: com.example.openobd.domain.oil.OilFuelType.PETROL,
                            displacementLiters = dispOverride,
                        )
                        val detail = "Not in static catalog — estimated from ${listOfNotNull(liveMake.takeIf { it.isNotBlank() }, liveModel.takeIf { it.isNotBlank() }, fuelHint?.shortLabel).joinToString(" · ")}."
                        Triple(null to est, com.example.openobd.domain.oil.OilSpecMatchSource.ECU_ESTIMATE to detail, guide)
                    } else {
                        Triple(null to null, com.example.openobd.domain.oil.OilSpecMatchSource.CATALOG_DEFAULT to "Waiting for ECU VIN / fuel PID response.", guide)
                    }
                }
                if (detectGenSnapshot != autoDetectGen.get() || activeTransport !== transportSnapshot) return@launch
                if (!forceAllowAuto && oilManualCarLockedForSession) return@launch
                val (matchPair, srcPair, guide) = syncResult
                _transientOilCarId.value = matchPair.first?.id
                _transientOilEstimatedSpec.value = matchPair.second
                _oilMatchSource.value = srcPair.first
                _oilMatchDetail.value = srcPair.second
                _oilCarResetGuide.value = guide
                recomputeOilAssessment()
            }
        } else {
            // Offline: match saved VehicleProfile if set, else reflect stored selection/default
            if (prof.make.isNotBlank() || prof.model.isNotBlank()) {
                val matched = com.example.openobd.domain.oil.CarOilCapacityCatalog.findMatchForVehicle(
                    make = prof.make,
                    model = prof.model,
                    engine = prof.engine,
                    fuelTypeHint = fuelHint,
                    year = prof.year,
                )
                if (matched != null) {
                    _transientOilCarId.value = matched.id
                    _transientOilEstimatedSpec.value = null
                    _oilMatchSource.value = com.example.openobd.domain.oil.OilSpecMatchSource.CONNECTED_PROFILE
                    _oilMatchDetail.value = "Matched from saved profile: ${prof.displayTitle()}"
                    loadOilResetGuideAsync(matched.make, matched.model, detectGenSnapshot, transportSnapshot)
                    recomputeOilAssessment()
                    return
                }
            }
            val sel = oilProf.resolveSpec()
            _transientOilCarId.value = null
            _transientOilEstimatedSpec.value = null
            _oilMatchSource.value = if (oilProf.selectedCarId == com.example.openobd.domain.oil.CarOilCapacityCatalog.defaultSpec().id &&
                prof.make.isBlank() && prof.model.isBlank()
            ) {
                com.example.openobd.domain.oil.OilSpecMatchSource.CATALOG_DEFAULT
            } else {
                com.example.openobd.domain.oil.OilSpecMatchSource.MANUAL_SELECTION
            }
            _oilMatchDetail.value = if (_oilMatchSource.value == com.example.openobd.domain.oil.OilSpecMatchSource.CATALOG_DEFAULT) {
                "Connect OBD or tap Change to pick your car."
            } else {
                "Using selected catalog car."
            }
            loadOilResetGuideAsync(sel.make, sel.model, detectGenSnapshot, transportSnapshot)
            recomputeOilAssessment()
        }
    }

    private suspend fun fetchOilResetGuide(make: String, model: String): com.example.openobd.domain.caruspex.CaruspexServiceGuide? {
        if (make.isBlank() && model.isBlank()) return null
        return runCatching {
            val q = listOf(model, make).filter { it.isNotBlank() }.joinToString(" ")
            val list = caruspexRepository.searchServiceGuides(q, brandFilter = make.ifBlank { "ALL" })
            list.firstOrNull { g ->
                val mkOk = make.isBlank() || g.brand.contains(make, ignoreCase = true) || make.contains(g.brand, ignoreCase = true)
                val modelToken = model.substringBefore(' ').trim()
                val mdOk = modelToken.isNotBlank() && (
                    g.model.contains(modelToken, ignoreCase = true) ||
                        model.contains(g.model.substringBefore(' '), ignoreCase = true)
                    )
                mkOk && mdOk
            }
        }.getOrNull()
    }

    private fun loadOilResetGuideAsync(make: String, model: String, genSnap: Int, transportSnap: ObdTransport?) {
        if (make.isBlank() && model.isBlank()) return
        viewModelScope.launch {
            val guide = withContext(Dispatchers.IO) { fetchOilResetGuide(make, model) }
            if (genSnap == autoDetectGen.get() && activeTransport === transportSnap) {
                _oilCarResetGuide.value = guide
                recomputeOilAssessment()
            }
        }
    }

    fun closeOilCheck() {
        _isOilCheckOpen.value = false
    }

    private fun recomputeOilAssessment(probeOverride: com.example.openobd.domain.oil.OilSensorProbeResult? = null) {
        val rawProfile = settings.value.oilServiceProfile
        val profile = _transientOilCarId.value?.takeIf { !rawProfile.useCustomCar }
            ?.let { rawProfile.copy(selectedCarId = it, useCustomCar = false) }
            ?: rawProfile
        val specOverride = if (!oilManualCarLockedForSession || _transientOilEstimatedSpec.value != null) {
            _transientOilEstimatedSpec.value
        } else null
        val probe = probeOverride ?: _oilProbeResult.value
        val detected = _detectedVehicle.value
        val extraLibs = buildList {
            if (_hondaLiveProbeReport.value != null && detected.isHondaPlatform) add("Honda HDS (live)")
            if (_obdbLiveReadResult.value?.readings?.isNotEmpty() == true && detected.matchedObdbRepo != null) {
                add("OBDb (${detected.matchedObdbRepo})")
            }
            if (_lastDbcFingerprintMatch.value != null && detected.matchedDbcName != null) {
                add("OpenDBC (${detected.matchedDbcName})")
            }
            if (_oilCarResetGuide.value != null) add("Caruspex Service Guide")
        }
        _oilAssessment.value = com.example.openobd.domain.oil.OilHealthEngine.assess(
            profile = profile,
            probe = probe,
            specOverride = specOverride,
            matchSource = _oilMatchSource.value,
            matchDetail = _oilMatchDetail.value,
            caruspexResetGuide = _oilCarResetGuide.value,
            extraDataSources = extraLibs,
        )
    }

    fun selectCarOilSpec(carId: String) {
        oilManualCarLockedForSession = true
        _transientOilCarId.value = null
        _transientOilEstimatedSpec.value = null
        _oilMatchSource.value = com.example.openobd.domain.oil.OilSpecMatchSource.MANUAL_SELECTION
        _oilMatchDetail.value = "Manually selected from oil capacity catalog."
        val current = settings.value.oilServiceProfile
        val updated = current.copy(selectedCarId = carId, useCustomCar = false)
        settingsRepository.updateOilServiceProfile(updated)
        val spec = updated.resolveSpec()
        loadOilResetGuideAsync(spec.make, spec.model, autoDetectGen.get(), activeTransport)
        recomputeOilAssessment()
        _uiMessages.tryEmit("Selected ${spec.displayTitle} — ${spec.formatQuantityWithFilter()}")
    }

    fun saveCustomOilCarSpec(
        make: String,
        model: String,
        engine: String,
        capacityWithFilterL: Double,
        capacityWithoutFilterL: Double,
        viscosity: String,
        specStandard: String,
        intervalKm: Int,
        intervalMonths: Int,
        fuelType: com.example.openobd.domain.oil.OilFuelType = com.example.openobd.domain.oil.OilFuelType.PETROL,
    ) {
        oilManualCarLockedForSession = true
        _transientOilCarId.value = null
        _transientOilEstimatedSpec.value = null
        _oilMatchSource.value = com.example.openobd.domain.oil.OilSpecMatchSource.MANUAL_CUSTOM
        _oilMatchDetail.value = "User-entered custom specification."
        val current = settings.value.oilServiceProfile
        val isEv = !fuelType.hasEngineOil
        val safeWith = if (isEv) 0.0 else capacityWithFilterL.coerceIn(1.5, 16.0)
        val safeWithout = if (isEv) 0.0 else capacityWithoutFilterL.coerceIn(1.2, safeWith)
        val updated = current.copy(
            useCustomCar = true,
            customMake = make.trim().ifBlank { "Custom" },
            customModel = model.trim().ifBlank { "Vehicle" },
            customEngine = engine.trim(),
            customFuelType = fuelType,
            customCapacityWithFilterL = safeWith,
            customCapacityWithoutFilterL = safeWithout,
            customViscosity = viscosity.trim().ifBlank { if (isEv) "EV Gear Fluid" else "0W-20" },
            customSpecStandard = specStandard.trim().ifBlank { if (isEv) "OEM EV Fluid" else "API SP" },
            customIntervalKm = intervalKm.coerceIn(3_000, if (isEv) 150_000 else 30_000),
            customIntervalMonths = intervalMonths.coerceIn(3, if (isEv) 120 else 24),
        )
        settingsRepository.updateOilServiceProfile(updated)
        recomputeOilAssessment()
        _uiMessages.tryEmit("Saved custom oil spec: ${updated.resolveSpec().displayTitle}")
    }

    fun updateOilDrivingCondition(condition: com.example.openobd.domain.oil.OilDrivingCondition) {
        val updated = settings.value.oilServiceProfile.copy(drivingCondition = condition)
        settingsRepository.updateOilServiceProfile(updated)
        recomputeOilAssessment()
    }

    fun updateOilOdometers(lastChangeKm: Int, currentKm: Int) {
        val updated = settings.value.oilServiceProfile.copy(
            lastChangeOdometerKm = lastChangeKm.coerceAtLeast(0),
            currentOdometerKm = currentKm.coerceAtLeast(0),
        )
        settingsRepository.updateOilServiceProfile(updated)
        recomputeOilAssessment()
    }

    fun updateOilLastChangeDate(dateMs: Long) {
        val updated = settings.value.oilServiceProfile.copy(lastChangeDateMs = dateMs.coerceAtLeast(0L))
        settingsRepository.updateOilServiceProfile(updated)
        recomputeOilAssessment()
    }

    fun markOilChangedToday(odometerKm: Int) {
        val safeOdo = odometerKm.coerceAtLeast(0)
        val updated = settings.value.oilServiceProfile.copy(
            lastChangeOdometerKm = safeOdo,
            currentOdometerKm = maxOf(safeOdo, settings.value.oilServiceProfile.currentOdometerKm),
            lastChangeDateMs = System.currentTimeMillis(),
            lastOilTempPeakC = null,
        )
        settingsRepository.updateOilServiceProfile(updated)
        recomputeOilAssessment()
        _uiMessages.tryEmit("Oil change recorded! Timer & interval reset.")
    }

    fun runLiveOilSensorCheck() {
        if (_isProbingOilSensors.value) return
        viewModelScope.launch {
            _isProbingOilSensors.value = true
            try {
                val activeDtcCodes = _dtcs.value.map { it.code }
                val makeHint = _detectedVehicle.value.make.ifBlank { vehicleProfile.value.make }
                val dpfSnap = _dpfSnapshot.value
                val probe = if (_connectionState.value.state == ConnectionState.CONNECTED) {
                    val supported = _connectionState.value.initReport?.supportedPids.orEmpty() +
                        _ecuInfo.value?.supportedMode01Pids.orEmpty()
                    withContext(Dispatchers.IO) {
                        withExclusiveObdBus {
                            protocolEngine.probeOilHealthSensors(
                                supportedPids = supported,
                                activeDtcCodes = activeDtcCodes,
                                vehicleMakeHint = makeHint,
                                dpfSnapshot = dpfSnap,
                            )
                        }
                    }
                } else {
                    val snap = _snapshot.value
                    val upperDtcs = activeDtcCodes.map { it.trim().uppercase(java.util.Locale.US) }.distinct()
                    com.example.openobd.domain.oil.OilSensorProbeResult(
                        coolantTempC = snap?.coolantTempC,
                        rpm = snap?.rpm,
                        engineLoadPercent = snap?.engineLoadPercent,
                        stftPercent = snap?.stftPercent,
                        ltftPercent = snap?.ltftPercent,
                        dpfSootLoadPct = dpfSnap?.sootLoadPct,
                        dpfAshLoadPct = dpfSnap?.computedAshLoadPct,
                        dpfRegenActive = dpfSnap?.regenActive ?: false,
                        dpfDiffPressureKpa = dpfSnap?.diffPressureKpa,
                        activeOilDtcs = upperDtcs.filter {
                            it in com.example.openobd.domain.oil.OilHealthEngine.RELATED_OIL_DTCS ||
                                it in com.example.openobd.domain.oil.OilHealthEngine.CRITICAL_OIL_DTCS
                        },
                        criticalOilDtcs = upperDtcs.filter {
                            it in com.example.openobd.domain.oil.OilHealthEngine.CRITICAL_OIL_DTCS
                        },
                        misfireDtcs = upperDtcs.filter { it in com.example.openobd.domain.oil.OilHealthEngine.MISFIRE_DTCS },
                        thermostatDtcs = upperDtcs.filter { it in com.example.openobd.domain.oil.OilHealthEngine.THERMOSTAT_DTCS },
                        dpfDtcs = upperDtcs.filter { it in com.example.openobd.domain.oil.OilHealthEngine.DPF_OIL_DTCS },
                        sourceLabel = if (snap != null) "Last Live Snapshot (Disconnected)" else "Offline / Manual",
                    )
                }
                _oilProbeResult.value = probe
                lastOilProbeMs = System.currentTimeMillis()
                lastOilProbeTransport = activeTransport
                val cur = settings.value.oilServiceProfile
                val newPeak = listOfNotNull(cur.lastOilTempPeakC, probe.oilTempC).maxOrNull()
                val updated = cur.copy(
                    lastOilTempPeakC = newPeak,
                    totalSensorChecks = cur.totalSensorChecks + 1,
                    currentOdometerKm = probe.odometerKm?.let { Math.round(it).toInt() }
                        ?.takeIf { it > 0 } ?: cur.currentOdometerKm,
                )
                settingsRepository.updateOilServiceProfile(updated)
                if (!probe.fuelTypeLabel.isNullOrBlank() && _detectedVehicle.value.fuelType == com.example.openobd.domain.obd.DetectedFuelType.UNKNOWN) {
                    refreshVehicleAutoDetection(silent = true)
                }
                autoSyncOilProfileFromVehicle(forceAllowAuto = false)
                recomputeOilAssessment(probe)
                obdSessionLogger.log("OIL_CHECK", "Checked ${probe.supportedSensorCount}/${probe.totalProbedCount} oil sensors (${probe.sourceLabel})")
                _uiMessages.tryEmit(
                    "Oil check complete (${probe.supportedSensorCount}/${probe.totalProbedCount} sensors)"
                )
            } finally {
                _isProbingOilSensors.value = false
            }
        }
    }

    fun setCustomPidPollIntervalMs(intervalMs: Long) {
        _customPidPollIntervalMs.value = intervalMs.coerceIn(500L, 5_000L)
    }

    fun saveCustomPid(def: com.example.openobd.domain.obd.CustomPidDefinition) {
        val errors = com.example.openobd.domain.obd.CustomPidProtocolParser.validate(def)
        if (errors.isNotEmpty()) {
            _uiMessages.tryEmit(errors.first())
            return
        }
        viewModelScope.launch {
            runCatching { repository.saveCustomPid(def) }
                .onSuccess {
                    _uiMessages.tryEmit(if (def.id == 0L) "Added custom PID: ${def.name}" else "Updated ${def.name}")
                }
                .onFailure { _uiMessages.tryEmit("Failed to save PID: ${it.message}") }
        }
    }

    fun addCustomPidPreset(preset: com.example.openobd.domain.obd.CustomPidPreset) {
        viewModelScope.launch {
            val existing = customPids.value.any {
                it.normalizedCommand == com.example.openobd.domain.obd.CustomPidProtocolParser.normalizeHex(preset.commandHex) &&
                    it.normalizedHeader == com.example.openobd.domain.obd.CustomPidProtocolParser.normalizeHex(preset.headerHex)
            }
            if (existing) {
                _uiMessages.tryEmit("${preset.name} is already in your list")
                return@launch
            }
            runCatching { repository.saveCustomPid(preset.toDefinition()) }
                .onSuccess { _uiMessages.tryEmit("Added preset: ${preset.name}") }
                .onFailure { _uiMessages.tryEmit("Failed to add preset: ${it.message}") }
        }
    }

    fun toggleCustomPidEnabled(pid: com.example.openobd.domain.obd.CustomPidDefinition, enabled: Boolean) {
        if (enabled && pid.isWriteService) {
            _uiMessages.tryEmit("Write/security commands cannot be auto-polled. Use single Test only if intended.")
            return
        }
        viewModelScope.launch {
            repository.setCustomPidEnabled(pid.id, enabled)
        }
    }

    fun deleteCustomPid(id: Long) {
        viewModelScope.launch {
            repository.deleteCustomPid(id)
            _customPidReadings.value = _customPidReadings.value - id
            _uiMessages.tryEmit("Removed custom PID")
        }
    }

    fun exportCustomPidsJson(): String {
        return com.example.openobd.domain.obd.CustomPidJsonCodec.encode(customPids.value)
    }

    fun importCustomPidsJson(rawJson: String) {
        com.example.openobd.domain.obd.CustomPidJsonCodec.decode(rawJson).fold(
            onSuccess = { list ->
                viewModelScope.launch {
                    var added = 0
                    for (item in list) {
                        if (com.example.openobd.domain.obd.CustomPidProtocolParser.validate(item).isEmpty()) {
                            repository.saveCustomPid(item)
                            added++
                        }
                    }
                    _uiMessages.tryEmit(
                        if (added > 0) "Imported $added custom PID(s)" else "No valid PIDs found in JSON"
                    )
                }
            },
            onFailure = { err ->
                _uiMessages.tryEmit("Import error: ${err.message ?: "invalid JSON"}")
            },
        )
    }

    fun testCustomPidOnce(
        def: com.example.openobd.domain.obd.CustomPidDefinition,
        onResult: ((com.example.openobd.domain.obd.CustomPidReading) -> Unit)? = null,
    ) {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            val offline = com.example.openobd.domain.obd.CustomPidReading(
                pidId = def.id,
                rawResponse = "",
                extractedBytesHex = "",
                value = null,
                formattedValue = "--",
                errorMessage = "Connect an OBD adapter or start Demo Mode first",
            )
            onResult?.invoke(offline)
            _uiMessages.tryEmit("Not connected — connect an adapter or Demo Mode to poll PIDs.")
            return
        }
        viewModelScope.launch {
            _customPidBusyId.value = def.id
            acquireExclusiveObdBus()
            try {
                val prevHist = if (def.id > 0L) _customPidReadings.value[def.id]?.history.orEmpty() else emptyList()
                val reading = withContext(Dispatchers.IO) {
                    protocolEngine.pollCustomPid(def, previousHistory = prevHist, timeoutMs = 2_400L)
                }
                if (def.id > 0L) {
                    _customPidReadings.value = _customPidReadings.value + (def.id to reading)
                }
                onResult?.invoke(reading)
            } finally {
                releaseExclusiveObdBus()
                _customPidBusyId.value = null
            }
        }
    }

    fun pollAllEnabledCustomPidsOnce() {
        val enabled = customPids.value.filter { it.enabled && !it.isWriteService }
        if (enabled.isEmpty()) {
            _uiMessages.tryEmit("Enable at least one read-only custom PID first")
            return
        }
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Not connected — connect an adapter or Demo Mode first.")
            return
        }
        viewModelScope.launch {
            acquireExclusiveObdBus()
            try {
                for (pid in enabled) {
                    if (_connectionState.value.state != ConnectionState.CONNECTED) break
                    _customPidBusyId.value = pid.id
                    val prevHist = _customPidReadings.value[pid.id]?.history.orEmpty()
                    val reading = withContext(Dispatchers.IO) {
                        protocolEngine.pollCustomPid(pid, previousHistory = prevHist, timeoutMs = 2_000L)
                    }
                    _customPidReadings.value = _customPidReadings.value + (pid.id to reading)
                }
            } finally {
                _customPidBusyId.value = null
                releaseExclusiveObdBus()
            }
        }
    }

    fun startCustomPidPolling() {
        if (_isCustomPidPolling.value) return
        val hasEnabled = customPids.value.any { it.enabled && !it.isWriteService }
        if (!hasEnabled) {
            _uiMessages.tryEmit("Enable at least one read-only custom PID to start live polling.")
            return
        }
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an OBD adapter or Demo Mode before polling.")
            return
        }
        _isCustomPidPolling.value = true
        if (customPidHoldsBus.compareAndSet(false, true)) {
            acquireExclusiveObdBus()
        }
        customPidPollingJob?.cancel()
        lateinit var launchedJob: Job
        launchedJob = viewModelScope.launch(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                while (isActive && _connectionState.value.state == ConnectionState.CONNECTED) {
                    val activeList = customPids.value.filter { it.enabled && !it.isWriteService }
                    if (activeList.isEmpty()) {
                        delay(500L)
                        continue
                    }
                    for (pid in activeList) {
                        if (!isActive || _connectionState.value.state != ConnectionState.CONNECTED) break
                        _customPidBusyId.value = pid.id
                        val prevHist = _customPidReadings.value[pid.id]?.history.orEmpty()
                        val reading = runCatching {
                            protocolEngine.pollCustomPid(pid, previousHistory = prevHist, timeoutMs = 1_800L)
                        }.getOrElse { ex ->
                            if (ex is kotlinx.coroutines.CancellationException) throw ex
                            com.example.openobd.domain.obd.CustomPidReading(
                                pidId = pid.id,
                                rawResponse = "",
                                extractedBytesHex = "",
                                value = null,
                                formattedValue = "--",
                                errorMessage = ex.message ?: "Poll failed",
                                history = prevHist,
                            )
                        }
                        _customPidReadings.value = _customPidReadings.value + (pid.id to reading)
                        delay(60L)
                    }
                    _customPidBusyId.value = null
                    delay(_customPidPollIntervalMs.value)
                }
            } finally {
                // Only clear shared polling state and release bus if we are still the active polling job
                if (customPidPollingJob === launchedJob) {
                    _customPidBusyId.value = null
                    _isCustomPidPolling.value = false
                    if (customPidHoldsBus.compareAndSet(true, false)) {
                        releaseExclusiveObdBus()
                    }
                }
            }
        }
        customPidPollingJob = launchedJob
        launchedJob.start()
    }

    fun stopCustomPidPolling() {
        customPidPollingJob?.cancel()
        customPidPollingJob = null
        _customPidBusyId.value = null
        _isCustomPidPolling.value = false
        if (customPidHoldsBus.compareAndSet(true, false)) {
            releaseExclusiveObdBus()
        }
    }

    fun openDtcDatabase(initialQuery: String = "") {
        _dtcDatabaseInitialQuery.value = initialQuery.trim().uppercase()
        _isEcuScreenOpen.value = false
        _isDtcDatabaseOpen.value = true
    }

    fun closeDtcDatabase() {
        _isDtcDatabaseOpen.value = false
    }

    fun toggleDtcBookmark(code: String) {
        val norm = code.trim().uppercase()
        val current = _bookmarkedDtcCodes.value
        val updated = if (norm in current) current - norm else current + norm
        _bookmarkedDtcCodes.value = updated
        dtcBookmarkPrefs.edit().putStringSet("codes", updated).apply()
        _uiMessages.tryEmit(if (norm in updated) "Saved $norm offline" else "Removed $norm from saved codes")
    }

    fun showUiMessage(message: String) {
        _uiMessages.tryEmit(message)
    }

    fun requestDtcAiAdviceForEntry(entry: com.example.openobd.domain.obd.DtcEntry) {
        val ctx = com.example.openobd.domain.ai.DtcAiLookupContext.fromEntry(
            entry = entry,
            vehicleLabel = vehicleProfile.value.displayTitle(),
        )
        fetchDtcAiAdvice(ctx)
    }

    fun requestDtcAiAdviceForStructure(structure: com.example.openobd.domain.obd.DtcCodeStructure) {
        val ctx = com.example.openobd.domain.ai.DtcAiLookupContext.fromStructure(
            structure = structure,
            vehicleLabel = vehicleProfile.value.displayTitle(),
        )
        fetchDtcAiAdvice(ctx)
    }

    private fun fetchDtcAiAdvice(ctx: com.example.openobd.domain.ai.DtcAiLookupContext) {
        val current = _dtcAiAdviceMap.value[ctx.cacheKey]
        if (current is com.example.openobd.domain.ai.DtcAiAdvisorState.Loading) return
        viewModelScope.launch {
            _dtcAiAdviceMap.value = _dtcAiAdviceMap.value + (
                ctx.cacheKey to com.example.openobd.domain.ai.DtcAiAdvisorState.Loading("Preparing ${ctx.code} repair & cost guide…")
            )
            val result = aiRouter.explainDtcForLookup(
                dtcContext = ctx,
                vehicleProfile = vehicleProfile.value,
                unitSystem = settings.value.unitSystem,
                onStatus = { status ->
                    _dtcAiAdviceMap.value = _dtcAiAdviceMap.value + (
                        ctx.cacheKey to com.example.openobd.domain.ai.DtcAiAdvisorState.Loading(status)
                    )
                },
            )
            _dtcAiAdviceMap.value = _dtcAiAdviceMap.value + (ctx.cacheKey to result)
        }
    }

    fun openAiSettingsFromDtcDatabase() {
        _isDtcDatabaseOpen.value = false
        _currentTab.value = AppTab.SETTINGS
    }

    fun openAiSettingsFromManuals() {
        _currentTab.value = AppTab.SETTINGS
    }

    // --- KONNWEI & Open-Hardware Battery Tester ---
    fun openBatteryTester() {
        _isEcuScreenOpen.value = false
        _isBatteryTesterOpen.value = true
    }

    fun closeBatteryTester() {
        _isBatteryTesterOpen.value = false
    }

    fun startBatteryBleScan() {
        batteryClient.startScan()
    }

    fun stopBatteryBleScan() {
        batteryClient.stopScan()
    }

    fun connectBatteryBleDevice(device: com.example.openobd.domain.battery.DiscoveredBatteryDevice) {
        stopBatterySyntheticFeed()
        batteryStartMs = System.currentTimeMillis()
        _batteryUiState.value = _batteryUiState.value.copy(
            connectedDeviceName = device.name,
            connectedDeviceAddress = device.address,
            activeProtocol = device.protocolHint,
            liveWaveform = emptyList(),
            healthResult = null,
            crankingResult = null,
            chargingResult = null,
        )
        batteryClient.connect(device)
    }

    fun startBatteryObdFeed() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an OBD-II adapter or Simulator first.")
            return
        }
        batteryClient.disconnect()
        stopBatterySyntheticFeed()
        batteryStartMs = System.currentTimeMillis()
        _batteryUiState.value = _batteryUiState.value.copy(
            connectionStatus = com.example.openobd.domain.battery.BatteryConnectionStatus.OBD_FEED,
            connectedDeviceName = _connectionState.value.activeDevice?.name ?: "OBD-II Adapter",
            connectedDeviceAddress = "ELM327 ATRV+0142",
            activeProtocol = com.example.openobd.domain.battery.BatteryProtocolKind.OBD_ADAPTER_FEED,
            statusMessage = "OBD-II direct mode active — reading pin-16 (ATRV), ECU (0142), RPM (010C), and harness ΔV.",
            liveWaveform = emptyList(),
            healthResult = null,
            crankingResult = null,
            chargingResult = null,
        )
        batteryFeedJob = viewModelScope.launch(Dispatchers.IO) {
            var tick = 0
            while (isActive && _connectionState.value.state == ConnectionState.CONNECTED) {
                if (_batteryUiState.value.isRunningTest || _isPollingPausedForTerminal.value) {
                    delay(300L)
                    continue
                }
                val snap = _snapshot.value
                // Reuse live polled voltage instead of colliding with pollingJob over Bluetooth ATRV.
                // Preserve distinct ATRV vs 0142 voltages from the last explicit BMS probe rather than
                // fabricating harnessDropV = 0.0 from a single polled source.
                val existing = _batteryUiState.value.obdBatterySnapshot
                val pin16V = snap?.voltageV ?: existing?.adapterPin16VoltageV
                val ecuV = existing?.ecuModuleVoltageV
                val rpm = snap?.rpm?.toInt()
                val ambC = snap?.intakeAirTempC
                val dropV = if (existing?.adapterPin16VoltageV != null && existing.ecuModuleVoltageV != null) {
                    com.example.openobd.domain.battery.ObdBatteryParser.computeHarnessDropV(
                        existing.adapterPin16VoltageV,
                        existing.ecuModuleVoltageV,
                    )
                } else null
                val primaryV = pin16V ?: ecuV
                if (primaryV != null && primaryV in 4.0..20.0) {
                    val obdSnap = com.example.openobd.domain.battery.ObdBatterySnapshot(
                        adapterPin16VoltageV = pin16V,
                        ecuModuleVoltageV = ecuV,
                        harnessDropV = dropV,
                        engineRpm = rpm,
                        ambientTempC = ambC,
                        bmsSocPct = _batteryUiState.value.obdBatterySnapshot?.bmsSocPct,
                        bmsTempC = _batteryUiState.value.obdBatterySnapshot?.bmsTempC,
                        bmsModuleFound = _batteryUiState.value.obdBatterySnapshot?.bmsModuleFound == true,
                        enginePhaseLabel = com.example.openobd.domain.battery.ObdBatteryParser.classifyEnginePhase(rpm, primaryV),
                        bmsProbeSummary = _batteryUiState.value.obdBatterySnapshot?.bmsProbeSummary.orEmpty(),
                    )
                    _batteryUiState.value = _batteryUiState.value.copy(
                        obdBatterySnapshot = obdSnap,
                        config = if (ambC != null) _batteryUiState.value.config.copy(ambientTempC = ambC) else _batteryUiState.value.config,
                    )
                    appendBatteryReading(
                        com.example.openobd.domain.battery.LiveBatteryReading(
                            voltageV = primaryV,
                            temperatureC = ambC ?: _batteryUiState.value.config.ambientTempC,
                            reportedSocPct = obdSnap.bmsSocPct,
                            protocolKind = com.example.openobd.domain.battery.BatteryProtocolKind.OBD_ADAPTER_FEED,
                            rawFrame = com.example.openobd.domain.battery.ObdBatteryParser.formatSnapshotRaw(obdSnap),
                        )
                    )
                }
                tick++
                delay(450L)
            }
        }
    }

    fun probeObdBatteryAndBms() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an OBD-II adapter or Simulator first.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _batteryUiState.value = _batteryUiState.value.copy(
                isRunningTest = true,
                activeTestProgress = "Probing OBD-II ATRV, 0142, 0146, and UDS BMS DIDs…",
            )
            obdSessionLogger.log("BATT_PROBE", "Starting read-only OBD Battery/BMS probe")
            val (obdSnap, linkLost, summary) = withExclusiveObdBus {
                protocolEngine.probeBatteryBmsReadOnly()
            }
            if (linkLost || obdSnap == null) {
                obdSessionLogger.log("BATT_PROBE_ERR", summary)
                _batteryUiState.value = _batteryUiState.value.copy(
                    isRunningTest = false,
                    activeTestProgress = null,
                    statusMessage = summary,
                )
                _uiMessages.tryEmit(summary)
                return@launch
            }
            val primaryV = obdSnap.adapterPin16VoltageV ?: obdSnap.ecuModuleVoltageV
            if (primaryV != null) {
                appendBatteryReading(
                    com.example.openobd.domain.battery.LiveBatteryReading(
                        voltageV = primaryV,
                        temperatureC = obdSnap.bmsTempC ?: obdSnap.ambientTempC ?: _batteryUiState.value.config.ambientTempC,
                        reportedSocPct = obdSnap.bmsSocPct,
                        protocolKind = com.example.openobd.domain.battery.BatteryProtocolKind.OBD_ADAPTER_FEED,
                        rawFrame = com.example.openobd.domain.battery.ObdBatteryParser.formatSnapshotRaw(obdSnap),
                    )
                )
            }
            obdSessionLogger.log("BATT_PROBE", summary)
            _batteryUiState.value = _batteryUiState.value.copy(
                obdBatterySnapshot = obdSnap,
                isRunningTest = false,
                activeTestProgress = null,
                statusMessage = summary,
            )
            _uiMessages.tryEmit(summary)
        }
    }

    fun startBatterySimulation() {
        if (rejectSimIfRealVehicleConnected("Battery")) return
        batteryClient.disconnect()
        stopBatterySyntheticFeed()
        batteryStartMs = System.currentTimeMillis()
        _batteryUiState.value = _batteryUiState.value.copy(
            connectionStatus = com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING,
            connectedDeviceName = "KONNWEI BK200 (Bench Sim)",
            connectedDeviceAddress = "SIM-00:00:00",
            activeProtocol = com.example.openobd.domain.battery.BatteryProtocolKind.SIMULATION,
            statusMessage = "Safety Simulation Mode active — streaming realistic 12V battery curves.",
            liveWaveform = emptyList(),
            healthResult = null,
            crankingResult = null,
            chargingResult = null,
        )
        batteryFeedJob = viewModelScope.launch {
            var tick = 0
            while (isActive) {
                val cfg = _batteryUiState.value.config
                val wave = kotlin.math.sin(tick * 0.45) * 0.03
                val v = (cfg.chemistry.nominalFullV - 0.14 + wave).coerceIn(11.6, 13.8)
                appendBatteryReading(
                    com.example.openobd.domain.battery.LiveBatteryReading(
                        voltageV = v,
                        currentA = -0.18 + kotlin.math.sin(tick * 0.3) * 0.04,
                        temperatureC = cfg.ambientTempC,
                        resistanceMohm = com.example.openobd.domain.battery.BatteryTestAnalyzer.baselineHealthyResistanceMohm(cfg) * 1.08,
                        protocolKind = com.example.openobd.domain.battery.BatteryProtocolKind.SIMULATION,
                        rawFrame = """{"v":${"%.2f".format(java.util.Locale.US, v)},"i":-0.18,"t":${cfg.ambientTempC}}""",
                    )
                )
                tick++
                delay(450L)
            }
        }
    }

    fun disconnectBatteryHardware() {
        stopBatterySyntheticFeed()
        batteryTestJob?.cancel()
        batteryTestJob = null
        batteryClient.disconnect()
        _batteryUiState.value = _batteryUiState.value.copy(
            connectionStatus = com.example.openobd.domain.battery.BatteryConnectionStatus.DISCONNECTED,
            connectedDeviceName = "",
            connectedDeviceAddress = "",
            liveReading = null,
            liveWaveform = emptyList(),
            isRunningTest = false,
            activeTestProgress = null,
            statusMessage = "Disconnected.",
        )
    }

    private fun stopBatterySyntheticFeed() {
        batteryFeedJob?.cancel()
        batteryFeedJob = null
    }

    fun updateBatteryConfig(config: com.example.openobd.domain.battery.BatteryConfig) {
        _batteryUiState.value = _batteryUiState.value.copy(config = config)
    }

    fun evaluateBatteryParasiticDraw(drawMa: Double, ahCapacity: Double) {
        val res = com.example.openobd.domain.battery.BatteryTestAnalyzer.evaluateParasiticDraw(drawMa, ahCapacity)
        _batteryUiState.value = _batteryUiState.value.copy(parasiticDrawResult = res)
        _uiMessages.tryEmit("Parasitic draw: ${res.verdictLabel} (${res.drawMa.toInt()} mA)")
    }

    fun evaluateBatteryCableDrop(dropV: Double, loadAmps: Double?) {
        val res = com.example.openobd.domain.battery.BatteryTestAnalyzer.evaluateCableVoltageDrop(dropV, loadAmps)
        _batteryUiState.value = _batteryUiState.value.copy(cableDropResult = res)
        _uiMessages.tryEmit("Cable drop: ${res.verdictLabel} (${"%.2f".format(java.util.Locale.US, res.dropVoltageV)} V)")
    }

    fun toggleBmsChecklistItem(id: String) {
        val cur = _batteryUiState.value.bmsChecklistDoneIds
        val next = if (id in cur) cur - id else cur + id
        _batteryUiState.value = _batteryUiState.value.copy(bmsChecklistDoneIds = next)
    }

    fun runFullBatterySuite() {
        if (_batteryUiState.value.isRunningTest) return
        batteryTestJob?.cancel()
        batteryTestJob = viewModelScope.launch {
            runBatteryHealthInternal()
            delay(350L)
            runBatteryCrankingInternal()
            delay(350L)
            runBatteryChargingInternal()
            _uiMessages.tryEmit("Full battery suite completed (Health → Cranking → Charging).")
        }
    }

    private fun appendBatteryReading(reading: com.example.openobd.domain.battery.LiveBatteryReading) {
        val sample = com.example.openobd.domain.battery.BatteryWaveformSample(
            offsetMs = (System.currentTimeMillis() - batteryStartMs).coerceAtLeast(0L),
            voltageV = reading.voltageV,
            currentA = reading.currentA,
            temperatureC = reading.temperatureC,
            resistanceMohm = reading.resistanceMohm,
        )
        _batteryUiState.value = _batteryUiState.value.copy(
            liveReading = reading,
            liveWaveform = (_batteryUiState.value.liveWaveform + sample).takeLast(120),
        )
        // If standalone BLE clamp / INA226 is connected without OBD polling, keep live amp bar updating too!
        val battStatus = _batteryUiState.value.connectionStatus
        val standaloneClamp = _connectionState.value.state != ConnectionState.CONNECTED &&
            (battStatus == com.example.openobd.domain.battery.BatteryConnectionStatus.CONNECTED ||
                battStatus == com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING)
        if (standaloneClamp) {
            val isSim = battStatus == com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING
            val curState = _batteryUiState.value
            val p = com.example.openobd.domain.car3d.Car3dTelemetryAssembler.estimateModulePower(
                snapshot = null,
                batteryUiState = curState,
                detectedVehicle = _detectedVehicle.value,
                fullScanReport = _fullScanReport.value,
                gForceUiState = _gForceUiState.value,
                isConnected = true,
                isSimulated = isSim,
                accessoryLoads = _accessoryLoadState.value,
            )
            viewModelScope.launch(Dispatchers.IO) {
                electricalMonitorController.onTelemetrySample(
                    power = p,
                    rpm = null,
                    vehicleLabel = currentVehicleDisplayLabel(isSim),
                    vin = vehicleProfile.value.vin,
                    protocolName = curState.activeProtocol.shortLabel,
                    fuelType = _detectedVehicle.value.fuelType,
                    batteryConfig = curState.config,
                    measuredClampBatteryA = reading.currentA?.takeIf { !isSim },
                    measuredResistanceMohm = reading.resistanceMohm ?: curState.healthResult?.internalResistanceMohm,
                    socHintPct = reading.reportedSocPct ?: curState.healthResult?.socPct,
                    resetBannerSeen = false,
                    isSimulated = isSim,
                    nowMs = reading.timestampMs,
                )
            }
        }
    }

    fun runBatteryHealthTest() {
        if (_batteryUiState.value.isRunningTest) return
        batteryTestJob?.cancel()
        batteryTestJob = viewModelScope.launch { runBatteryHealthInternal() }
    }

    private suspend fun runBatteryHealthInternal() {
        val isObd = _batteryUiState.value.connectionStatus == com.example.openobd.domain.battery.BatteryConnectionStatus.OBD_FEED
        _batteryUiState.value = _batteryUiState.value.copy(
            isRunningTest = true,
            activeTestProgress = if (isObd) "Sampling OBD-II ATRV + PID 0142 resting voltage…" else "Sampling resting OCV & internal resistance…",
        )
        val obdSamples = mutableListOf<com.example.openobd.domain.battery.BatteryWaveformSample>()
        if (isObd && _connectionState.value.state == ConnectionState.CONNECTED) {
            acquireExclusiveObdBus()
            try {
                withContext(Dispatchers.IO) {
                    val start = System.currentTimeMillis()
                    repeat(6) {
                        val rawV = protocolEngine.executeTerminalCommand("ATRV").second
                        val v = com.example.openobd.domain.battery.ObdBatteryParser.parseAtrvVoltage(rawV)
                            ?: _snapshot.value?.voltageV
                        if (v != null) {
                            obdSamples.add(com.example.openobd.domain.battery.BatteryWaveformSample(System.currentTimeMillis() - start, v))
                            appendBatteryReading(
                                com.example.openobd.domain.battery.LiveBatteryReading(
                                    voltageV = v,
                                    protocolKind = com.example.openobd.domain.battery.BatteryProtocolKind.OBD_ADAPTER_FEED,
                                    rawFrame = "ATRV:${"%.2f".format(java.util.Locale.US, v)}V",
                                )
                            )
                        }
                        delay(180L)
                    }
                }
            } finally {
                releaseExclusiveObdBus()
            }
        } else {
            delay(1100L)
        }
        val st = _batteryUiState.value
        val sampleSource = if (obdSamples.isNotEmpty()) obdSamples else st.liveWaveform.takeLast(16)
        val health = com.example.openobd.domain.battery.BatteryTestAnalyzer.evaluateBatteryHealth(
            samples = sampleSource,
            config = st.config,
            reportedResistanceMohm = st.liveReading?.resistanceMohm,
            reportedCca = st.liveReading?.reportedCca,
            reportedSohPct = st.liveReading?.reportedSohPct,
            reportedSocPct = st.liveReading?.reportedSocPct ?: st.obdBatterySnapshot?.bmsSocPct,
        )
        _batteryUiState.value = _batteryUiState.value.copy(
            isRunningTest = false,
            activeTestProgress = null,
            healthResult = health,
        )
        _uiMessages.tryEmit("Health test done: ${health.verdict.label} (${health.sohPct.toInt()}% SOH)")
    }

    fun runBatteryCrankingTest() {
        if (_batteryUiState.value.isRunningTest) return
        batteryTestJob?.cancel()
        batteryTestJob = viewModelScope.launch { runBatteryCrankingInternal() }
    }

    private suspend fun runBatteryCrankingInternal() {
        val status = _batteryUiState.value.connectionStatus
        val isSim = status == com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING
        val isObd = status == com.example.openobd.domain.battery.BatteryConnectionStatus.OBD_FEED
        _batteryUiState.value = _batteryUiState.value.copy(
            isRunningTest = true,
            activeTestProgress = when {
                isSim -> "Simulating starter cranking sag waveform…"
                isObd -> "High-speed OBD ATRV burst — start engine now…"
                else -> "Start the engine now — capturing cranking voltage sag…"
            },
        )
        val capture = mutableListOf<com.example.openobd.domain.battery.BatteryWaveformSample>()
        if (isSim) {
            val baseV = _batteryUiState.value.config.chemistry.nominalFullV - 0.12
            val pattern = listOf(baseV, baseV - 0.1, 10.65, 9.95, 10.18, 10.42, 10.85, 11.4, 12.1, 13.7, 14.15)
            pattern.forEachIndexed { i, v ->
                val r = com.example.openobd.domain.battery.LiveBatteryReading(
                    voltageV = v,
                    currentA = if (i in 2..6) 185.0 else 0.0,
                    protocolKind = com.example.openobd.domain.battery.BatteryProtocolKind.SIMULATION,
                    rawFrame = """{"v":${"%.2f".format(java.util.Locale.US, v)},"i":${if (i in 2..6) 185 else 0}}""",
                )
                appendBatteryReading(r)
                capture.add(com.example.openobd.domain.battery.BatteryWaveformSample(i * 220L, v, r.currentA))
                delay(180L)
            }
        } else if (isObd && _connectionState.value.state == ConnectionState.CONNECTED) {
            acquireExclusiveObdBus()
            try {
                withContext(Dispatchers.IO) {
                    val start = System.currentTimeMillis()
                    repeat(28) {
                        val raw = protocolEngine.executeTerminalCommand("ATRV").second
                        val v = com.example.openobd.domain.battery.ObdBatteryParser.parseAtrvVoltage(raw)
                            ?: _snapshot.value?.voltageV
                        if (v != null) {
                            val s = com.example.openobd.domain.battery.BatteryWaveformSample(System.currentTimeMillis() - start, v)
                            capture.add(s)
                            appendBatteryReading(
                                com.example.openobd.domain.battery.LiveBatteryReading(
                                    voltageV = v,
                                    protocolKind = com.example.openobd.domain.battery.BatteryProtocolKind.OBD_ADAPTER_FEED,
                                    rawFrame = "CRANK-ATRV:${"%.2f".format(java.util.Locale.US, v)}V",
                                )
                            )
                        }
                        delay(110L)
                    }
                }
            } finally {
                releaseExclusiveObdBus()
            }
        } else {
            val start = System.currentTimeMillis()
            repeat(20) {
                _batteryUiState.value.liveReading?.let { live ->
                    capture.add(
                        com.example.openobd.domain.battery.BatteryWaveformSample(
                            offsetMs = System.currentTimeMillis() - start,
                            voltageV = live.voltageV,
                            currentA = live.currentA,
                        )
                    )
                }
                delay(200L)
            }
        }
        val result = com.example.openobd.domain.battery.BatteryTestAnalyzer.evaluateCrankingTest(capture)
        val hasRealCurr = !isSim && !isObd && capture.any { it.currentA != null }
        val elecNow = liveElectricalSnapshot.value
        val crankEv = electricalMonitorController.recordManualCrankCapture(
            vehicleLabel = currentVehicleDisplayLabel(isSim = isSim),
            vin = _ecuInfo.value?.vinInfo?.vin?.takeIf { it.isNotBlank() } ?: vehicleProfile.value.vin,
            adapterName = _batteryUiState.value.connectedDeviceName.ifBlank { _connectionState.value.activeDevice?.name.orEmpty() },
            protocolName = _ecuInfo.value?.protocolName ?: _connectionState.value.initReport?.protocolDescription.orEmpty(),
            samples = capture,
            batteryConfig = _batteryUiState.value.config,
            measuredResistanceMohm = _batteryUiState.value.healthResult?.internalResistanceMohm,
            fuelType = _detectedVehicle.value.fuelType,
            isSimulated = isSim,
            hasMeasuredCurrent = hasRealCurr,
            postAltGenAmpsA = elecNow.ampsGeneratedA,
            postLoadUsedAmpsA = elecNow.ampsUsedA,
        )
        _batteryUiState.value = _batteryUiState.value.copy(
            isRunningTest = false,
            activeTestProgress = null,
            crankingResult = result.copy(
                peakCrankAmpsA = crankEv.peakCrankAmpsA,
                avgCrankAmpsA = crankEv.avgCrankAmpsA,
                crankMahUsed = crankEv.crankMahUsed,
                ampBasisBadge = crankEv.basis.badge,
            ),
        )
        _uiMessages.tryEmit(
            "Crank test saved: ${crankEv.cause.label} · ${"%.2f".format(java.util.Locale.US, result.minVoltageV)}V min · ~${crankEv.peakCrankAmpsA.toInt()}A (${crankEv.basis.badge})"
        )
    }

    fun runBatteryChargingTest() {
        if (_batteryUiState.value.isRunningTest) return
        batteryTestJob?.cancel()
        batteryTestJob = viewModelScope.launch { runBatteryChargingInternal() }
    }

    private suspend fun runBatteryChargingInternal() {
        val status = _batteryUiState.value.connectionStatus
        val isSim = status == com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING
        val isObd = status == com.example.openobd.domain.battery.BatteryConnectionStatus.OBD_FEED
        _batteryUiState.value = _batteryUiState.value.copy(
            isRunningTest = true,
            activeTestProgress = when {
                isSim -> "Simulating alternator idle & 2,500 RPM ripple…"
                isObd -> "OBD ATRV burst — idle, then hold 2,000–2,500 RPM…"
                else -> "Hold engine at 2,000–2,500 RPM to measure charging & ripple…"
            },
        )
        val idle = mutableListOf<com.example.openobd.domain.battery.BatteryWaveformSample>()
        val loaded = mutableListOf<com.example.openobd.domain.battery.BatteryWaveformSample>()
        if (isSim) {
            repeat(6) { i ->
                val v = 14.12 + kotlin.math.sin(i * 1.1) * 0.04
                appendBatteryReading(
                    com.example.openobd.domain.battery.LiveBatteryReading(
                        voltageV = v,
                        currentA = 14.5,
                        protocolKind = com.example.openobd.domain.battery.BatteryProtocolKind.SIMULATION,
                    )
                )
                idle.add(com.example.openobd.domain.battery.BatteryWaveformSample(i * 200L, v, 14.5))
                delay(140L)
            }
            repeat(8) { i ->
                val v = 14.32 + kotlin.math.sin(i * 1.8) * 0.08
                appendBatteryReading(
                    com.example.openobd.domain.battery.LiveBatteryReading(
                        voltageV = v,
                        currentA = 22.0,
                        protocolKind = com.example.openobd.domain.battery.BatteryProtocolKind.SIMULATION,
                    )
                )
                loaded.add(com.example.openobd.domain.battery.BatteryWaveformSample((i + 6) * 200L, v, 22.0))
                delay(140L)
            }
        } else if (isObd && _connectionState.value.state == ConnectionState.CONNECTED) {
            acquireExclusiveObdBus()
            try {
                withContext(Dispatchers.IO) {
                    val start = System.currentTimeMillis()
                    repeat(10) {
                        val v = com.example.openobd.domain.battery.ObdBatteryParser.parseAtrvVoltage(
                            protocolEngine.executeTerminalCommand("ATRV").second
                        ) ?: _snapshot.value?.voltageV
                        if (v != null) {
                            idle.add(com.example.openobd.domain.battery.BatteryWaveformSample(System.currentTimeMillis() - start, v))
                            appendBatteryReading(
                                com.example.openobd.domain.battery.LiveBatteryReading(
                                    voltageV = v,
                                    protocolKind = com.example.openobd.domain.battery.BatteryProtocolKind.OBD_ADAPTER_FEED,
                                    rawFrame = "CHG-IDLE:${"%.2f".format(java.util.Locale.US, v)}V",
                                )
                            )
                        }
                        delay(150L)
                    }
                    _batteryUiState.value = _batteryUiState.value.copy(activeTestProgress = "Now hold 2,000–2,500 RPM (measuring ripple)…")
                    repeat(14) {
                        val v = com.example.openobd.domain.battery.ObdBatteryParser.parseAtrvVoltage(
                            protocolEngine.executeTerminalCommand("ATRV").second
                        ) ?: _snapshot.value?.voltageV
                        if (v != null) {
                            loaded.add(com.example.openobd.domain.battery.BatteryWaveformSample(System.currentTimeMillis() - start, v))
                            appendBatteryReading(
                                com.example.openobd.domain.battery.LiveBatteryReading(
                                    voltageV = v,
                                    protocolKind = com.example.openobd.domain.battery.BatteryProtocolKind.OBD_ADAPTER_FEED,
                                    rawFrame = "CHG-LOAD:${"%.2f".format(java.util.Locale.US, v)}V",
                                )
                            )
                        }
                        delay(130L)
                    }
                }
            } finally {
                releaseExclusiveObdBus()
            }
        } else {
            val start = System.currentTimeMillis()
            repeat(8) {
                _batteryUiState.value.liveReading?.let { live ->
                    idle.add(com.example.openobd.domain.battery.BatteryWaveformSample(System.currentTimeMillis() - start, live.voltageV))
                }
                delay(200L)
            }
            repeat(10) {
                _batteryUiState.value.liveReading?.let { live ->
                    loaded.add(com.example.openobd.domain.battery.BatteryWaveformSample(System.currentTimeMillis() - start, live.voltageV))
                }
                delay(200L)
            }
        }
        val result = com.example.openobd.domain.battery.BatteryTestAnalyzer.evaluateChargingTest(idle, loaded, _batteryUiState.value.config)
        _batteryUiState.value = _batteryUiState.value.copy(
            isRunningTest = false,
            activeTestProgress = null,
            chargingResult = result,
        )
        _uiMessages.tryEmit("Charging test: ${result.verdictLabel} (${result.rippleMv.toInt()} mV ripple)")
    }

    // --- TPMS & Load-Based Tire Pressure Actions ---
    private fun recomputeTpmsState(
        state: com.example.openobd.domain.tpms.TpmsUiState,
        nowMs: Long = System.currentTimeMillis(),
    ): com.example.openobd.domain.tpms.TpmsUiState {
        val breakdown = com.example.openobd.domain.tpms.TirePressureCalculator.calculate(state.loadConfig)
        val recs = com.example.openobd.domain.tpms.TirePressureCalculator.evaluateWheels(
            readings = state.readings,
            breakdown = breakdown,
            monitoringConfig = state.monitoringConfig,
            nowMs = nowMs,
            savedSensors = state.savedSensors,
        )
        val discrepancies = com.example.openobd.domain.tpms.TirePressureCalculator.detectDiscrepancies(
            readings = state.readings,
            savedSensors = state.savedSensors,
            wheelRecs = recs,
            breakdown = breakdown,
            monitoringConfig = state.monitoringConfig,
            nowMs = nowMs,
            loadConfig = state.loadConfig,
            obdVehicleContext = state.obdVehicleContext,
        )
        return state.copy(
            discrepancies = discrepancies,
            lastMonitorTickMs = nowMs,
        )
    }

    private fun buildTpmsObdVehicleContext(
        prev: com.example.openobd.domain.tpms.TpmsObdVehicleContext = com.example.openobd.domain.tpms.TpmsObdVehicleContext(),
    ): com.example.openobd.domain.tpms.TpmsObdVehicleContext {
        val connected = _connectionState.value.state == ConnectionState.CONNECTED
        val profile = vehicleProfile.value
        val ecu = _ecuInfo.value
        val snap = _snapshot.value
        val vin = profile.vin.ifBlank { ecu?.vinInfo?.vin.orEmpty() }
        val year = profile.year.ifBlank { ecu?.vinInfo?.modelYear.orEmpty() }
        val make = profile.make.ifBlank { ecu?.vinInfo?.manufacturer.orEmpty() }
        return com.example.openobd.domain.tpms.TpmsObdVehicleContext(
            isObdConnected = connected,
            vin = vin,
            year = year,
            make = make,
            model = profile.model,
            engine = profile.engine,
            obdFuelType = ecu?.fuelTypeLabel.orEmpty(),
            obdProtocol = ecu?.protocolName.orEmpty().takeUnless { it == "AUTO" }.orEmpty(),
            ecuName = ecu?.ecuName.orEmpty(),
            liveAmbientTempC = if (connected) prev.liveAmbientTempC else null,
            liveIntakeTempC = if (connected) snap?.intakeAirTempC else null,
            liveFuelLevelPct = if (connected) prev.liveFuelLevelPct else null,
            liveSpeedKmh = if (connected) snap?.speedKmh ?: prev.liveSpeedKmh else null,
            liveCoolantTempC = if (connected) snap?.coolantTempC else null,
            liveBatteryVoltageV = if (connected) snap?.voltageV ?: ecu?.batteryVoltageV else null,
            lastSyncedAtMs = if (connected) prev.lastSyncedAtMs else 0L,
        )
    }

    private fun refreshTpmsObdVehicleContext() {
        val cur = _tpmsUiState.value
        val nextCtx = buildTpmsObdVehicleContext(cur.obdVehicleContext)
        if (nextCtx == cur.obdVehicleContext) return
        val nextLoad = if (nextCtx.isObdConnected && cur.monitoringConfig.autoSyncObdVehicleDetails) {
            var lc = cur.loadConfig
            nextCtx.effectiveAmbientTempC?.let { lc = lc.copy(ambientTempC = it) }
            nextCtx.liveFuelLevelPct?.let { lc = lc.copy(fuelFillPct = it) }
            com.example.openobd.domain.tpms.TpmsUnitConverter.mapFuelTypeFromObdLabel(nextCtx.obdFuelType)?.let {
                lc = lc.copy(fuelType = it)
            }
            lc
        } else {
            cur.loadConfig
        }
        val next = cur.copy(obdVehicleContext = nextCtx, loadConfig = nextLoad)
        _tpmsUiState.value = if (_isTpmsOpen.value || cur.monitoringConfig.continuousMonitorEnabled || cur.readings.isNotEmpty()) {
            recomputeTpmsState(next)
        } else {
            next
        }
    }

    private fun parsePid0DSpeedKmh(raw: String): Double? {
        val up = raw.uppercase(java.util.Locale.US)
        if (up.contains("NO DATA") || up.contains("ERROR")) return null
        val tokens = up.replace("\r", " ").replace("\n", " ").replace(">", " ")
            .split(Regex("\\s+"))
            .filter { it.length == 2 && it.all { c -> c in '0'..'9' || c in 'A'..'F' } }
        val idx = tokens.indexOf("41")
        if (idx < 0 || idx + 2 >= tokens.size || tokens[idx + 1] != "0D") return null
        return tokens[idx + 2].toIntOrNull(16)?.toDouble()
    }

    fun syncObdVehicleDetailsForTpms(silent: Boolean = false) {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            if (!silent) {
                _uiMessages.tryEmit("Connect an OBD-II adapter to sync live vehicle details.")
            }
            return
        }
        if (_tpmsUiState.value.isSyncingObdVehicle) return
        viewModelScope.launch(Dispatchers.IO) {
            _tpmsUiState.value = _tpmsUiState.value.copy(isSyncingObdVehicle = true)
            acquireExclusiveObdBus()
            var polledAmbC: Double? = null
            var polledFuelPct: Int? = null
            var polledSpeedKmh: Double? = null
            var disconnected = false
            try {
                val ambRx = protocolEngine.executeTerminalCommand("0146").second.trim()
                if (ambRx.equals("DISCONNECTED", ignoreCase = true)) {
                    disconnected = true
                } else {
                    polledAmbC = com.example.openobd.domain.battery.ObdBatteryParser.parsePid46AmbientTempC(ambRx)
                }
                if (!disconnected) {
                    val fuelRx = protocolEngine.executeTerminalCommand("012F").second.trim()
                    if (fuelRx.equals("DISCONNECTED", ignoreCase = true)) {
                        disconnected = true
                    } else {
                        polledFuelPct = com.example.openobd.domain.tpms.TpmsUnitConverter.parsePid2FFuelLevelPct(fuelRx)
                    }
                }
                if (!disconnected) {
                    val spdRx = protocolEngine.executeTerminalCommand("010D").second.trim()
                    if (spdRx.equals("DISCONNECTED", ignoreCase = true)) {
                        disconnected = true
                    } else {
                        polledSpeedKmh = parsePid0DSpeedKmh(spdRx)
                    }
                }
            } finally {
                releaseExclusiveObdBus()
            }
            if (disconnected) {
                _tpmsUiState.value = _tpmsUiState.value.copy(isSyncingObdVehicle = false)
                if (!silent) _uiMessages.tryEmit("OBD link lost while syncing vehicle details.")
                return@launch
            }
            if (_ecuInfo.value?.vinInfo != null && vehicleProfile.value.vin.isBlank()) {
                syncVinToVehicleProfile(silent = true)
            }
            val now = System.currentTimeMillis()
            // Re-read the latest state after async OBD/VIN queries so concurrent edits or BLE packets are preserved
            val cur = _tpmsUiState.value
            val mergedPrev = cur.obdVehicleContext.copy(
                liveAmbientTempC = polledAmbC ?: cur.obdVehicleContext.liveAmbientTempC,
                liveFuelLevelPct = polledFuelPct ?: cur.obdVehicleContext.liveFuelLevelPct,
                liveSpeedKmh = polledSpeedKmh ?: cur.obdVehicleContext.liveSpeedKmh,
                lastSyncedAtMs = now,
            )
            val nextCtx = buildTpmsObdVehicleContext(mergedPrev)
            val nextLoad = if (cur.monitoringConfig.autoSyncObdVehicleDetails) {
                var lc = cur.loadConfig
                nextCtx.effectiveAmbientTempC?.let { lc = lc.copy(ambientTempC = it) }
                nextCtx.liveFuelLevelPct?.let { lc = lc.copy(fuelFillPct = it) }
                com.example.openobd.domain.tpms.TpmsUnitConverter.mapFuelTypeFromObdLabel(nextCtx.obdFuelType)?.let {
                    lc = lc.copy(fuelType = it)
                }
                lc
            } else {
                cur.loadConfig
            }
            val syncedParts = buildList {
                if (polledAmbC != null) add("ambient ${com.example.openobd.domain.tpms.TpmsUnitConverter.formatTemp(polledAmbC, cur.monitoringConfig.tempUnit)}")
                if (polledFuelPct != null) add("fuel $polledFuelPct%")
                if (polledSpeedKmh != null) add("speed ${com.example.openobd.domain.tpms.TpmsUnitConverter.formatSpeed(polledSpeedKmh, cur.monitoringConfig.massUnit == com.example.openobd.domain.tpms.TpmsMassUnit.LB)}")
            }
            val msg = if (syncedParts.isNotEmpty()) {
                "OBD vehicle details synced: ${syncedParts.joinToString(", ")}"
            } else {
                "OBD queried (PIDs 0146/012F/010D not supported by this ECU)."
            }
            _tpmsUiState.value = recomputeTpmsState(
                cur.copy(
                    isSyncingObdVehicle = false,
                    obdVehicleContext = nextCtx,
                    loadConfig = nextLoad,
                    statusMessage = msg,
                ),
                nowMs = now,
            )
            if (!silent) _uiMessages.tryEmit(msg)
        }
    }

    fun saveCarDetailsFromTpms(
        profile: VehicleProfile,
        loadConfig: com.example.openobd.domain.tpms.TireLoadConfig,
        spareTargetPsi: Double,
        spareEnabled: Boolean,
    ) {
        val sanitizedProfile = profile.copy(
            year = profile.year.trim(),
            make = profile.make.trim(),
            model = profile.model.trim(),
            engine = profile.engine.trim(),
            vin = profile.vin.trim().uppercase(java.util.Locale.US),
            notes = profile.notes.trim(),
        )
        val sanitizedLoad = loadConfig.copy(
            curbWeightKg = loadConfig.curbWeightKg.coerceIn(600.0, 4500.0),
            placardFrontPsi = loadConfig.placardFrontPsi.coerceIn(20.0, 80.0),
            placardRearPsi = loadConfig.placardRearPsi.coerceIn(20.0, 80.0),
            tireLoadIndex = loadConfig.tireLoadIndex.coerceIn(82, 120),
            maxSidewallColdPsi = loadConfig.maxSidewallColdPsi.coerceIn(32.0, 80.0),
            fuelTankLiters = loadConfig.fuelTankLiters.coerceIn(0.0, 180.0),
            fuelFillPct = loadConfig.fuelFillPct.coerceIn(0, 100),
            tireSizeCode = loadConfig.tireSizeCode.trim().uppercase(java.util.Locale.US),
            minTreadDepthMm = loadConfig.minTreadDepthMm.coerceIn(1.6, 8.0),
            measuredTreadDepthMm = loadConfig.measuredTreadDepthMm?.coerceIn(0.0, 14.0),
        )
        saveVehicleProfile(sanitizedProfile)
        settingsRepository.updateTpmsLoadConfig(sanitizedLoad)
        val nextMon = _tpmsUiState.value.monitoringConfig.copy(
            spareEnabled = spareEnabled,
            spareTargetPsi = spareTargetPsi.coerceIn(20.0, 80.0),
        )
        settingsRepository.updateTpmsMonitoringConfig(nextMon)

        val cur = _tpmsUiState.value
        val nextCtx = cur.obdVehicleContext.copy(
            vin = sanitizedProfile.vin.ifBlank { cur.obdVehicleContext.vin },
            year = sanitizedProfile.year.ifBlank { cur.obdVehicleContext.year },
            make = sanitizedProfile.make.ifBlank { cur.obdVehicleContext.make },
            model = sanitizedProfile.model.ifBlank { cur.obdVehicleContext.model },
            engine = sanitizedProfile.engine.ifBlank { cur.obdVehicleContext.engine },
        )
        _tpmsUiState.value = recomputeTpmsState(
            cur.copy(
                loadConfig = sanitizedLoad,
                monitoringConfig = nextMon,
                obdVehicleContext = nextCtx,
                statusMessage = "Car & tire details saved securely (${nextCtx.displayTitle()}).",
            )
        )
        _uiMessages.tryEmit("Saved car details securely")
    }

    private fun ensureTpmsMonitorTickerRunning() {
        if (tpmsMonitorTickerJob?.isActive == true) return
        tpmsMonitorTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                val cur = _tpmsUiState.value
                val shouldTick = _isTpmsOpen.value ||
                    cur.monitoringConfig.continuousMonitorEnabled ||
                    cur.readings.isNotEmpty()
                if (shouldTick) {
                    _tpmsUiState.value = recomputeTpmsState(cur)
                }
            }
        }
    }

    fun openTpmsScreen() {
        val dyno = settingsRepository.settings.value.dynoConfig
        val mappedDrivetrain = when (dyno.drivetrain) {
            com.example.openobd.domain.dyno.DynoDrivetrain.FWD -> com.example.openobd.domain.tpms.DrivetrainLayout.FWD
            com.example.openobd.domain.dyno.DynoDrivetrain.RWD -> com.example.openobd.domain.tpms.DrivetrainLayout.RWD
            com.example.openobd.domain.dyno.DynoDrivetrain.AWD -> com.example.openobd.domain.tpms.DrivetrainLayout.AWD
            com.example.openobd.domain.dyno.DynoDrivetrain.EV -> com.example.openobd.domain.tpms.DrivetrainLayout.EV
            com.example.openobd.domain.dyno.DynoDrivetrain.CUSTOM -> com.example.openobd.domain.tpms.DrivetrainLayout.AWD
        }
        val savedLoad = settingsRepository.settings.value.tpmsLoadConfig
        val monCfg = settingsRepository.settings.value.tpmsMonitoringConfig
        val cur = _tpmsUiState.value
        val nextCtx = buildTpmsObdVehicleContext(cur.obdVehicleContext)
        val baseLoad = savedLoad ?: cur.loadConfig.copy(
            curbWeightKg = dyno.curbWeightKg,
            drivetrain = mappedDrivetrain,
        )
        val syncedLoad = if (nextCtx.isObdConnected && monCfg.autoSyncObdVehicleDetails) {
            var lc = baseLoad
            nextCtx.effectiveAmbientTempC?.let { lc = lc.copy(ambientTempC = it) }
            nextCtx.liveFuelLevelPct?.let { lc = lc.copy(fuelFillPct = it) }
            com.example.openobd.domain.tpms.TpmsUnitConverter.mapFuelTypeFromObdLabel(nextCtx.obdFuelType)?.let {
                lc = lc.copy(fuelType = it)
            }
            lc
        } else {
            baseLoad
        }
        val updated = cur.copy(
            loadConfig = syncedLoad,
            obdVehicleContext = nextCtx,
            monitoringConfig = monCfg,
            isStorageEncrypted = settingsRepository.settings.value.isKeyStorageEncrypted,
        )
        _tpmsUiState.value = recomputeTpmsState(updated)
        _isTpmsOpen.value = true
        ensureTpmsMonitorTickerRunning()
        if (nextCtx.isObdConnected && monCfg.autoSyncObdVehicleDetails &&
            (System.currentTimeMillis() - nextCtx.lastSyncedAtMs) > 60_000L
        ) {
            syncObdVehicleDetailsForTpms(silent = true)
        }
        val curSaved = settingsRepository.settings.value.savedTpmsSensors
        if ((monCfg.continuousMonitorEnabled || curSaved.isNotEmpty()) &&
            _tpmsUiState.value.connectionStatus == com.example.openobd.domain.tpms.TpmsConnectionStatus.DISCONNECTED &&
            tpmsClient.hasBlePermissions()
        ) {
            tpmsClient.updateSavedSensors(curSaved)
            tpmsClient.setShowAllNearbyBle(_tpmsUiState.value.showAllNearbyBle)
            tpmsClient.setContinuousMonitorEnabled(monCfg.continuousMonitorEnabled)
            tpmsClient.startScan(clearPrevious = false)
        }
    }

    fun closeTpmsScreen() {
        _isTpmsOpen.value = false
        if (!_tpmsUiState.value.monitoringConfig.continuousMonitorEnabled &&
            _tpmsUiState.value.connectionStatus == com.example.openobd.domain.tpms.TpmsConnectionStatus.SCANNING
        ) {
            tpmsClient.stopScan()
        }
    }

    fun startTpmsBleScan() {
        tpmsSimJob?.cancel()
        tpmsSimJob = null
        val cur = _tpmsUiState.value
        tpmsClient.updateSavedSensors(cur.savedSensors)
        tpmsClient.setShowAllNearbyBle(cur.showAllNearbyBle)
        tpmsClient.setContinuousMonitorEnabled(cur.monitoringConfig.continuousMonitorEnabled)
        _tpmsUiState.value = cur.copy(
            connectionStatus = com.example.openobd.domain.tpms.TpmsConnectionStatus.SCANNING,
        )
        ensureTpmsMonitorTickerRunning()
        tpmsClient.startScan(clearPrevious = false)
    }

    fun stopTpmsBleScan() {
        tpmsClient.stopScan()
    }

    fun setTpmsShowAllNearby(enabled: Boolean) {
        _tpmsUiState.value = _tpmsUiState.value.copy(showAllNearbyBle = enabled)
        tpmsClient.setShowAllNearbyBle(enabled)
    }

    fun updateTpmsMonitoringConfig(config: com.example.openobd.domain.tpms.TpmsMonitoringConfig) {
        val sanitized = config.copy(
            spareTargetPsi = config.spareTargetPsi.coerceIn(20.0, 80.0),
            maxPressureDeltaPsi = config.maxPressureDeltaPsi.coerceIn(1.0, 15.0),
            maxTempDeltaC = config.maxTempDeltaC.coerceIn(3.0, 35.0),
            maxTireTempC = config.maxTireTempC.coerceIn(45.0, 110.0),
            lowPressureWarnDeltaPsi = config.lowPressureWarnDeltaPsi.coerceIn(1.5, 20.0),
            highPressureWarnDeltaPsi = config.highPressureWarnDeltaPsi.coerceIn(1.5, 20.0),
            staleTimeoutSec = config.staleTimeoutSec.coerceIn(15, 3600),
            lowBatteryThresholdPct = config.lowBatteryThresholdPct.coerceIn(5, 50),
        )
        settingsRepository.updateTpmsMonitoringConfig(sanitized)
        tpmsClient.setContinuousMonitorEnabled(sanitized.continuousMonitorEnabled)
        tpmsClient.setShowAllNearbyBle(sanitized.autoIncludeAllBleSensors)
        val next = _tpmsUiState.value.copy(
            monitoringConfig = sanitized,
            showAllNearbyBle = sanitized.autoIncludeAllBleSensors,
        )
        _tpmsUiState.value = recomputeTpmsState(next)
        if (sanitized.continuousMonitorEnabled) {
            ensureTpmsMonitorTickerRunning()
        }
    }

    fun addOrUpdateSavedTpmsSensor(
        address: String,
        name: String,
        position: com.example.openobd.domain.tpms.TirePosition,
        sensorId: String = "",
        isReceiverGatt: Boolean = false,
        decoderProfile: com.example.openobd.domain.tpms.TpmsDecoderProfile = com.example.openobd.domain.tpms.TpmsDecoderProfile.AUTO,
        pressureOffsetPsi: Double = 0.0,
        tempOffsetC: Double = 0.0,
        notes: String = "",
        enabled: Boolean = true,
        previousAddress: String? = null,
        swapIfOccupied: Boolean = true,
        aesKeyHex: String = "",
    ): Boolean {
        val norm = com.example.openobd.domain.tpms.TpmsProtocolParser.normalizeTpmsAddressOrId(address)
            ?: return false
        val cleanName = name.trim().ifBlank { "TPMS ${position.shortLabel}" }
        val cleanId = sensorId.trim().uppercase(java.util.Locale.US)
        val clampedPOff = pressureOffsetPsi.coerceIn(-15.0, 15.0)
        val clampedTOff = tempOffsetC.coerceIn(-25.0, 25.0)
        val cleanNotes = notes.trim().take(160)
        val cleanAesKey = com.example.openobd.domain.tpms.TpmsProtocolParser.normalizeAes128KeyHex(aesKeyHex)
        val existing = _tpmsUiState.value.savedSensors
        val matchAddr = previousAddress?.takeIf { it.isNotBlank() } ?: norm
        val prior = existing.firstOrNull {
            it.address.equals(matchAddr, ignoreCase = true) ||
                it.address.equals(norm, ignoreCase = true) ||
                (!isReceiverGatt && !it.isReceiverGatt && cleanId.isNotBlank() && it.sensorId.equals(cleanId, ignoreCase = true))
        }
        val withoutTarget = existing.filterNot {
            it.address.equals(matchAddr, ignoreCase = true) ||
                it.address.equals(norm, ignoreCase = true) ||
                (!isReceiverGatt && !it.isReceiverGatt && cleanId.isNotBlank() && it.sensorId.equals(cleanId, ignoreCase = true))
        }

        var swapMsg = ""
        var swappedOccupant: com.example.openobd.domain.tpms.SavedTpmsSensor? = null
        var swappedDestPos: com.example.openobd.domain.tpms.TirePosition? = null
        val adjustedOthers = if (!isReceiverGatt && swapIfOccupied) {
            val occupant = withoutTarget.firstOrNull { !it.isReceiverGatt && it.position == position }
            if (occupant != null) {
                val occupiedNow = (withoutTarget.filterNot { it.address.equals(occupant.address, ignoreCase = true) }
                    .filter { !it.isReceiverGatt }
                    .map { it.position } + position).toSet()
                val destPos = prior?.position?.takeIf { it != position }
                    ?: com.example.openobd.domain.tpms.TirePosition.entries.firstOrNull { it !in occupiedNow }
                    ?: occupant.position
                swappedOccupant = occupant
                swappedDestPos = destPos
                swapMsg = if (destPos != occupant.position) " (swapped ${occupant.name} → ${destPos.shortLabel})" else ""
                withoutTarget.map {
                    if (it.address.equals(occupant.address, ignoreCase = true)) it.copy(position = destPos) else it
                }
            } else {
                withoutTarget
            }
        } else {
            withoutTarget
        }

        val provisionalMatch = _tpmsUiState.value.discoveredDevices.firstOrNull { d ->
            com.example.openobd.domain.tpms.TpmsProtocolParser.resolveSavedSensor(
                listOf(
                    com.example.openobd.domain.tpms.SavedTpmsSensor(
                        address = norm,
                        name = cleanName,
                        sensorId = cleanId.ifBlank { if (!norm.contains(":")) norm else prior?.sensorId.orEmpty() },
                        position = position,
                    ),
                ),
                d.address,
                d.previewSensorId,
            ) != null
        }
        val effectiveRawHex = provisionalMatch?.rawPreviewHex.orEmpty().ifBlank { prior?.lastRawHex.orEmpty() }
        val effectiveCompanyId = provisionalMatch?.previewCompanyId
            ?: provisionalMatch?.mfgCompanyIds?.firstOrNull()
            ?: prior?.lastMfgCompanyId
        val effectiveUuids = provisionalMatch?.serviceUuids.orEmpty().ifEmpty { prior?.lastServiceUuids.orEmpty() }

        var newEntry = com.example.openobd.domain.tpms.SavedTpmsSensor(
            address = norm,
            name = cleanName,
            sensorId = cleanId.ifBlank {
                provisionalMatch?.previewSensorId?.takeIf { it.isNotBlank() }
                    ?: if (!norm.contains(":")) norm else prior?.sensorId.orEmpty()
            },
            position = position,
            isReceiverGatt = isReceiverGatt,
            lastSeenMs = provisionalMatch?.lastSeenMs ?: prior?.lastSeenMs,
            lastPressurePsi = prior?.lastPressurePsi,
            lastTempC = prior?.lastTempC,
            lastBatteryPct = prior?.lastBatteryPct,
            decoderProfile = decoderProfile,
            pressureOffsetPsi = clampedPOff,
            tempOffsetC = clampedTOff,
            notes = cleanNotes,
            enabled = enabled,
            lastRssi = provisionalMatch?.rssi ?: prior?.lastRssi,
            lastRawHex = effectiveRawHex,
            lastDecoderUsed = prior?.lastDecoderUsed.orEmpty(),
            lastMfgCompanyId = effectiveCompanyId,
            lastServiceUuids = effectiveUuids,
            aesKeyHex = if (previousAddress != null) cleanAesKey else cleanAesKey.ifEmpty { prior?.aesKeyHex.orEmpty() },
        )

        // Keep live readings strictly synchronized with updated/swapped/paused wheel mappings.
        val nextReadings = _tpmsUiState.value.readings.toMutableMap()
        if (!isReceiverGatt) {
            // Clear synthetic demo readings once the user starts configuring real sensors
            if (nextReadings.values.any { it.sourceLabel == "SIM" }) {
                nextReadings.entries.removeAll { it.value.sourceLabel == "SIM" }
            }
            if (swappedOccupant != null && swappedDestPos != null && swappedDestPos != position) {
                val rPrior = prior?.let { nextReadings[it.position] }
                val rOcc = nextReadings[position]
                if (rOcc != null) {
                    nextReadings[swappedDestPos] = rOcc.copy(position = swappedDestPos)
                } else {
                    nextReadings.remove(swappedDestPos)
                }
                if (prior != null && prior.position != position) {
                    if (rPrior != null) nextReadings[position] = rPrior.copy(position = position) else nextReadings.remove(position)
                } else {
                    nextReadings.remove(position)
                }
            } else if (prior != null && prior.position != position) {
                val rPrior = nextReadings.remove(prior.position)
                if (rPrior != null) nextReadings[position] = rPrior.copy(position = position)
            }
            if (!enabled) {
                nextReadings.remove(position)
            } else {
                // Always re-decode effectiveRawHex with the chosen decoderProfile so profile changes
                // immediately replace or clear stale readings instead of reusing an old profile's preview.
                val seededRaw: com.example.openobd.domain.tpms.TpmsSensorReading? = when {
                    effectiveRawHex.isNotBlank() -> {
                        val rawBytes = Regex("[0-9a-fA-F]{2}")
                            .findAll(effectiveRawHex)
                            .map { it.value.toInt(16).toByte() }
                            .toList()
                            .toByteArray()
                        com.example.openobd.domain.tpms.TpmsProtocolParser.parseManufacturerAdvertisement(
                            bytes = rawBytes,
                            deviceAddress = provisionalMatch?.address ?: newEntry.address,
                            forcedProfile = decoderProfile,
                            companyId = effectiveCompanyId,
                            deviceName = provisionalMatch?.name ?: cleanName,
                            serviceUuids = effectiveUuids,
                            aesKeyHex = newEntry.aesKeyHex,
                            rawAdHex = provisionalMatch?.rawAdHex.orEmpty(),
                        )?.copy(
                            rssi = provisionalMatch?.rssi ?: prior?.lastRssi,
                            timestampMs = provisionalMatch?.lastSeenMs ?: prior?.lastSeenMs ?: System.currentTimeMillis(),
                            rawFrame = effectiveRawHex,
                        )
                    }
                    provisionalMatch != null &&
                        provisionalMatch.previewPsi != null &&
                        provisionalMatch.previewTempC != null &&
                        (prior == null || prior.decoderProfile == decoderProfile) -> {
                        com.example.openobd.domain.tpms.TpmsSensorReading(
                            position = position,
                            sensorId = provisionalMatch.previewSensorId.ifBlank { newEntry.sensorId },
                            pressurePsi = provisionalMatch.previewPsi,
                            temperatureC = provisionalMatch.previewTempC,
                            batteryPct = provisionalMatch.previewBatteryPct,
                            sourceLabel = "BLE-ADV",
                            rawFrame = provisionalMatch.rawPreviewHex,
                            timestampMs = provisionalMatch.lastSeenMs,
                            deviceAddress = provisionalMatch.address,
                            decoderUsed = provisionalMatch.previewDecoder,
                            rssi = provisionalMatch.rssi,
                        )
                    }
                    else -> null
                }
                if (seededRaw != null) {
                    val calibrated = com.example.openobd.domain.tpms.TpmsProtocolParser.applySensorCalibration(
                        seededRaw,
                        newEntry,
                        newEntry.address,
                    )
                    nextReadings[position] = calibrated
                    newEntry = newEntry.copy(
                        lastPressurePsi = calibrated.pressurePsi,
                        lastTempC = calibrated.temperatureC,
                        lastBatteryPct = calibrated.batteryPct ?: newEntry.lastBatteryPct,
                        lastDecoderUsed = calibrated.decoderUsed.ifBlank { newEntry.lastDecoderUsed },
                        lastSeenMs = calibrated.timestampMs,
                        sensorId = calibrated.sensorId.ifBlank { newEntry.sensorId },
                    )
                } else if (effectiveRawHex.isNotBlank() || (prior != null && prior.decoderProfile != decoderProfile)) {
                    // Profile change or raw payload failed to decode — purge stale numbers from old profile.
                    nextReadings.remove(position)
                    newEntry = newEntry.copy(
                        lastPressurePsi = null,
                        lastTempC = null,
                        lastBatteryPct = null,
                        lastDecoderUsed = "",
                    )
                }
            }
        }
        val sorted = (adjustedOthers + newEntry).sortedBy { it.position.ordinal }
        settingsRepository.updateSavedTpmsSensors(sorted)
        tpmsClient.updateSavedSensors(sorted)

        val wasReceiver = prior?.isReceiverGatt == true
        val statusNow = _tpmsUiState.value.connectionStatus
        val scanningNow = _tpmsUiState.value.isScanning
        val shouldResumeScan = !isReceiverGatt && enabled && tpmsClient.hasBlePermissions() && (
            wasReceiver ||
                statusNow == com.example.openobd.domain.tpms.TpmsConnectionStatus.CONNECTING ||
                statusNow == com.example.openobd.domain.tpms.TpmsConnectionStatus.ERROR ||
                (!scanningNow && statusNow == com.example.openobd.domain.tpms.TpmsConnectionStatus.DISCONNECTED)
            )
        val hasReadingNow = !isReceiverGatt && nextReadings.containsKey(position)
        val savedStatusMsg = when {
            !enabled -> "Saved $cleanName ($norm) on ${position.shortLabel} (paused)."
            isReceiverGatt -> "Saved dedicated GATT bridge $cleanName ($norm)$swapMsg."
            hasReadingNow -> "Saved $cleanName ($norm) on ${position.shortLabel}$swapMsg — live data active."
            shouldResumeScan -> "Saved $cleanName ($norm) on ${position.shortLabel}$swapMsg — scanning for live packets…"
            else -> "Saved $cleanName ($norm) on ${position.shortLabel}$swapMsg."
        }
        val nextState = _tpmsUiState.value.copy(
            savedSensors = sorted,
            readings = nextReadings,
            statusMessage = savedStatusMsg,
        )
        _tpmsUiState.value = recomputeTpmsState(nextState)
        if (shouldResumeScan) {
            ensureTpmsMonitorTickerRunning()
            tpmsClient.cancelPendingLinkAndScan()
        }
        _uiMessages.tryEmit("Saved $cleanName on ${position.shortLabel}$swapMsg")
        return true
    }

    fun reassignOrSwapSavedTpmsSensor(
        address: String,
        targetPosition: com.example.openobd.domain.tpms.TirePosition,
    ) {
        val sensor = _tpmsUiState.value.savedSensors.firstOrNull {
            it.address.equals(address, ignoreCase = true)
        } ?: return
        if (sensor.position == targetPosition) return
        addOrUpdateSavedTpmsSensor(
            address = sensor.address,
            name = sensor.name,
            position = targetPosition,
            sensorId = sensor.sensorId,
            isReceiverGatt = sensor.isReceiverGatt,
            decoderProfile = sensor.decoderProfile,
            pressureOffsetPsi = sensor.pressureOffsetPsi,
            tempOffsetC = sensor.tempOffsetC,
            notes = sensor.notes,
            enabled = sensor.enabled,
            previousAddress = sensor.address,
            swapIfOccupied = true,
        )
    }

    fun toggleSavedTpmsSensorEnabled(address: String) {
        val cur = _tpmsUiState.value
        val target = cur.savedSensors.firstOrNull { it.address.equals(address, ignoreCase = true) } ?: return
        val nextEnabled = !target.enabled
        val nextReadings = cur.readings.toMutableMap()
        var updatedTarget = target.copy(enabled = nextEnabled)

        if (!nextEnabled) {
            nextReadings.remove(target.position)
        } else if (!target.isReceiverGatt) {
            val discMatch = cur.discoveredDevices.firstOrNull { d ->
                com.example.openobd.domain.tpms.TpmsProtocolParser.resolveSavedSensor(
                    listOf(target),
                    d.address,
                    d.previewSensorId,
                ) != null
            }
            val effectiveRawHex = discMatch?.rawPreviewHex.orEmpty().ifBlank { target.lastRawHex }
            if (effectiveRawHex.isNotBlank()) {
                val rawBytes = Regex("[0-9a-fA-F]{2}")
                    .findAll(effectiveRawHex)
                    .map { it.value.toInt(16).toByte() }
                    .toList()
                    .toByteArray()
                val decoded = com.example.openobd.domain.tpms.TpmsProtocolParser.parseManufacturerAdvertisement(
                    bytes = rawBytes,
                    deviceAddress = discMatch?.address ?: target.address,
                    forcedProfile = target.decoderProfile,
                    companyId = discMatch?.previewCompanyId
                        ?: discMatch?.mfgCompanyIds?.firstOrNull()
                        ?: target.lastMfgCompanyId,
                    deviceName = discMatch?.name ?: target.name,
                    serviceUuids = discMatch?.serviceUuids.orEmpty().ifEmpty { target.lastServiceUuids },
                )?.copy(
                    rssi = discMatch?.rssi ?: target.lastRssi,
                    timestampMs = discMatch?.lastSeenMs ?: target.lastSeenMs ?: System.currentTimeMillis(),
                    rawFrame = effectiveRawHex,
                )
                if (decoded != null) {
                    val calibrated = com.example.openobd.domain.tpms.TpmsProtocolParser.applySensorCalibration(
                        decoded,
                        updatedTarget,
                        updatedTarget.address,
                    )
                    nextReadings[target.position] = calibrated
                    updatedTarget = updatedTarget.copy(
                        lastPressurePsi = calibrated.pressurePsi,
                        lastTempC = calibrated.temperatureC,
                        lastBatteryPct = calibrated.batteryPct ?: updatedTarget.lastBatteryPct,
                        lastDecoderUsed = calibrated.decoderUsed.ifBlank { updatedTarget.lastDecoderUsed },
                        lastSeenMs = calibrated.timestampMs,
                        lastRawHex = effectiveRawHex,
                    )
                }
            }
        }

        val updated = cur.savedSensors.map {
            if (it.address.equals(address, ignoreCase = true)) updatedTarget else it
        }
        settingsRepository.updateSavedTpmsSensors(updated)
        tpmsClient.updateSavedSensors(updated)
        _tpmsUiState.value = recomputeTpmsState(
            cur.copy(
                savedSensors = updated,
                readings = nextReadings,
                statusMessage = "${if (nextEnabled) "Enabled" else "Paused"} ${target.name} (${target.position.shortLabel}).",
            )
        )
    }

    private fun retainTpmsDebugPackets(
        existing: List<com.example.openobd.domain.tpms.TpmsDebugPacket>,
        next: com.example.openobd.domain.tpms.TpmsDebugPacket,
    ): List<com.example.openobd.domain.tpms.TpmsDebugPacket> {
        fun isPriority(p: com.example.openobd.domain.tpms.TpmsDebugPacket): Boolean =
            p.decodedOk || p.mappedPosition != null ||
                p.sourceType.startsWith("GATT") || p.sourceType == "USB-BT" ||
                p.note.contains("Encrypted", ignoreCase = true) ||
                p.note.contains("AES", ignoreCase = true) ||
                p.note.contains("Known TPMS", ignoreCase = true)
        val combined = existing + next
        val priority = combined.filter(::isPriority).takeLast(120)
        val priorityIds = priority.mapTo(HashSet(priority.size)) { it.id }
        val other = combined.filter { it.id !in priorityIds }.takeLast(120)
        return (priority + other).sortedBy { it.id }
    }

    fun clearTpmsDebugPackets() {
        _tpmsUiState.value = _tpmsUiState.value.copy(debugPackets = emptyList())
    }

    fun removeSavedTpmsSensor(address: String) {
        val cur = _tpmsUiState.value
        val removed = cur.savedSensors.firstOrNull {
            it.address.equals(address, ignoreCase = true)
        }
        val updated = cur.savedSensors.filterNot {
            it.address.equals(address, ignoreCase = true)
        }
        settingsRepository.updateSavedTpmsSensors(updated)
        tpmsClient.updateSavedSensors(updated)
        val nextReadings = if (removed != null) {
            cur.readings.filterValues { reading ->
                com.example.openobd.domain.tpms.TpmsProtocolParser.resolveSavedSensor(
                    listOf(removed),
                    reading.deviceAddress,
                    reading.sensorId,
                ) == null && !(reading.position == removed.position && reading.sourceLabel == "BLE-ADV")
            }
        } else {
            cur.readings
        }
        _tpmsUiState.value = recomputeTpmsState(
            cur.copy(
                savedSensors = updated,
                readings = nextReadings,
                statusMessage = "Removed saved TPMS sensor ($address).",
            )
        )
    }

    fun clearTpmsReadingForWheel(pos: com.example.openobd.domain.tpms.TirePosition) {
        val cur = _tpmsUiState.value
        val updatedSaved = cur.savedSensors.map { s ->
            if (!s.isReceiverGatt && s.position == pos) {
                s.copy(
                    lastPressurePsi = null,
                    lastTempC = null,
                    lastBatteryPct = null,
                    lastSeenMs = null,
                    lastDecoderUsed = "",
                )
            } else {
                s
            }
        }
        if (updatedSaved != cur.savedSensors) {
            settingsRepository.updateSavedTpmsSensors(updatedSaved)
            tpmsClient.updateSavedSensors(updatedSaved)
        }
        val next = cur.copy(
            readings = cur.readings - pos,
            savedSensors = updatedSaved,
        )
        _tpmsUiState.value = recomputeTpmsState(next)
    }

    fun exportTpmsBackupJson(): String {
        val st = _tpmsUiState.value
        return com.example.openobd.domain.tpms.SavedTpmsSensorsCodec.encodeBackup(
            sensors = st.savedSensors,
            config = st.monitoringConfig,
            loadConfig = st.loadConfig,
        )
    }

    fun importTpmsBackupJson(rawJson: String): Boolean {
        val bundle = com.example.openobd.domain.tpms.SavedTpmsSensorsCodec.decodeBackup(rawJson)
        val sensors = bundle?.sensors ?: com.example.openobd.domain.tpms.SavedTpmsSensorsCodec.decode(rawJson)
        if (bundle == null && sensors.isEmpty()) {
            _uiMessages.tryEmit("Invalid TPMS backup JSON.")
            return false
        }
        val validSensors = sensors.mapNotNull { s ->
            val norm = com.example.openobd.domain.tpms.TpmsProtocolParser.normalizeTpmsAddressOrId(s.address) ?: return@mapNotNull null
            s.copy(
                address = norm,
                name = s.name.trim().ifBlank { "TPMS ${s.position.shortLabel}" },
                pressureOffsetPsi = s.pressureOffsetPsi.coerceIn(-15.0, 15.0),
                tempOffsetC = s.tempOffsetC.coerceIn(-25.0, 25.0),
                notes = s.notes.trim().take(160),
            )
        }.sortedBy { it.position.ordinal }
        val nextCfg = bundle?.monitoringConfig ?: _tpmsUiState.value.monitoringConfig
        val nextLoad = bundle?.loadConfig ?: _tpmsUiState.value.loadConfig
        settingsRepository.updateSavedTpmsSensors(validSensors)
        settingsRepository.updateTpmsMonitoringConfig(nextCfg)
        if (bundle?.loadConfig != null) {
            settingsRepository.updateTpmsLoadConfig(nextLoad)
        }
        tpmsClient.updateSavedSensors(validSensors)
        tpmsClient.setContinuousMonitorEnabled(nextCfg.continuousMonitorEnabled)
        tpmsClient.setShowAllNearbyBle(nextCfg.autoIncludeAllBleSensors)
        _tpmsUiState.value = recomputeTpmsState(
            _tpmsUiState.value.copy(
                savedSensors = validSensors,
                monitoringConfig = nextCfg,
                loadConfig = nextLoad,
                showAllNearbyBle = nextCfg.autoIncludeAllBleSensors,
                statusMessage = "Restored ${validSensors.size} TPMS sensor(s), monitor rules, and vehicle tire config securely.",
            )
        )
        _uiMessages.tryEmit("Imported ${validSensors.size} TPMS sensor(s)")
        return true
    }

    fun relinkSavedTpmsSensors(target: com.example.openobd.domain.tpms.SavedTpmsSensor? = null) {
        tpmsSimJob?.cancel()
        tpmsSimJob = null
        val saved = _tpmsUiState.value.savedSensors.filter { it.enabled }
        if (saved.isEmpty()) {
            startTpmsBleScan()
            return
        }
        tpmsClient.updateSavedSensors(_tpmsUiState.value.savedSensors)
        if (target != null && target.isReceiverGatt && target.address.contains(":")) {
            tpmsClient.connectReceiver(
                com.example.openobd.domain.tpms.DiscoveredTpmsDevice(
                    id = target.address,
                    name = target.name,
                    address = target.address,
                    isReceiverGatt = true,
                    isLikelyTpms = true,
                )
            )
            return
        }
        val hasPassiveWheelSensor = saved.any { !it.isReceiverGatt }
        val firstReceiver = saved.firstOrNull { it.isReceiverGatt && it.address.contains(":") }
        if (firstReceiver != null && target == null && !hasPassiveWheelSensor) {
            tpmsClient.connectReceiver(
                com.example.openobd.domain.tpms.DiscoveredTpmsDevice(
                    id = firstReceiver.address,
                    name = firstReceiver.name,
                    address = firstReceiver.address,
                    isReceiverGatt = true,
                    isLikelyTpms = true,
                )
            )
        } else {
            _tpmsUiState.value = _tpmsUiState.value.copy(
                connectionStatus = com.example.openobd.domain.tpms.TpmsConnectionStatus.SCANNING,
                statusMessage = "Listening for ${saved.count { !it.isReceiverGatt }.coerceAtLeast(1)} enabled TPMS sensor(s)…",
            )
            ensureTpmsMonitorTickerRunning()
            tpmsClient.cancelPendingLinkAndScan()
        }
    }

    fun connectTpmsReceiver(device: com.example.openobd.domain.tpms.DiscoveredTpmsDevice) {
        tpmsSimJob?.cancel()
        tpmsSimJob = null
        tpmsClient.connectReceiver(device)
    }

    fun probeObdTpms() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an OBD-II adapter first to probe factory TPMS ECUs.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _tpmsUiState.value = _tpmsUiState.value.copy(
                isProbingObd = true,
                statusMessage = "Probing OBD-II / UDS TPMS ECU headers (7E0/726/750/7C0/730)…",
            )
            obdSessionLogger.log("TPMS_PROBE", "Starting read-only OBD-UDS TPMS probe")
            val result = withExclusiveObdBus {
                protocolEngine.probeTpmsDidReadOnly()
            }
            val probe = when {
                result.linkLost -> com.example.openobd.domain.tpms.TpmsObdProbeResult(
                    ecuResponded = false,
                    summary = "OBD link lost during TPMS probe — reconnect your adapter and try again.",
                    rawDetails = result.logs,
                )
                result.skippedNote.isNotBlank() -> com.example.openobd.domain.tpms.TpmsObdProbeResult(
                    ecuResponded = false,
                    summary = result.skippedNote,
                    rawDetails = result.logs,
                )
                result.foundWheels.isNotEmpty() -> com.example.openobd.domain.tpms.TpmsObdProbeResult(
                    ecuResponded = true,
                    summary = "Factory TPMS module responded on ${result.foundModule} with ${result.foundWheels.size} live wheel pressures.",
                    moduleName = result.foundModule,
                    decodedWheelPressuresPsi = result.foundWheels,
                    rawDetails = result.logs,
                )
                else -> com.example.openobd.domain.tpms.TpmsObdProbeResult(
                    ecuResponded = false,
                    summary = "No direct OBD-II TPMS pressure DIDs responded. Vehicle may use indirect ABS TPMS or require BLE valve sensors.",
                    rawDetails = result.logs,
                )
            }
            val nextReadings = if (result.foundWheels.isNotEmpty()) {
                _tpmsUiState.value.readings + result.foundWheels.map { (pos, psi) ->
                    pos to com.example.openobd.domain.tpms.TpmsSensorReading(
                        position = pos,
                        sensorId = "OBD-${pos.shortLabel}",
                        pressurePsi = psi,
                        temperatureC = _snapshot.value?.intakeAirTempC ?: 24.0,
                        sourceLabel = "OBD-UDS",
                        rawFrame = result.foundModule,
                        decoderUsed = "OBD-UDS",
                    )
                }
            } else {
                _tpmsUiState.value.readings
            }
            obdSessionLogger.log("TPMS_PROBE", probe.summary)
            _tpmsUiState.value = recomputeTpmsState(
                _tpmsUiState.value.copy(
                    isProbingObd = false,
                    obdProbeResult = probe,
                    readings = nextReadings,
                    connectionStatus = if (result.foundWheels.isNotEmpty()) {
                        com.example.openobd.domain.tpms.TpmsConnectionStatus.CONNECTED_OBD
                    } else {
                        _tpmsUiState.value.connectionStatus
                    },
                    statusMessage = probe.summary,
                    rawLogLines = (_tpmsUiState.value.rawLogLines + result.logs).takeLast(80),
                )
            )
            _uiMessages.tryEmit(probe.summary)
        }
    }

    fun startTpmsSimulation() {
        if (rejectSimIfRealVehicleConnected("TPMS")) return
        tpmsClient.disconnect()
        tpmsSimJob?.cancel()
        val wheelCount = if (_tpmsUiState.value.monitoringConfig.spareEnabled) 5 else 4
        _tpmsUiState.value = _tpmsUiState.value.copy(
            connectionStatus = com.example.openobd.domain.tpms.TpmsConnectionStatus.SIMULATING,
            statusMessage = "Safety Simulation Mode active — streaming $wheelCount-wheel TPMS telemetry.",
        )
        tpmsSimJob = viewModelScope.launch {
            var tick = 0
            while (isActive) {
                val cur = _tpmsUiState.value
                val baseF = cur.loadConfig.placardFrontPsi
                val baseR = cur.loadConfig.placardRearPsi
                val spareTarget = cur.monitoringConfig.spareTargetPsi
                val wave = kotlin.math.sin(tick * 0.25) * 0.2
                val readings = buildMap {
                    put(
                        com.example.openobd.domain.tpms.TirePosition.FL,
                        com.example.openobd.domain.tpms.TpmsSensorReading(
                            position = com.example.openobd.domain.tpms.TirePosition.FL,
                            sensorId = "A10F21",
                            pressurePsi = baseF + 0.1 + wave,
                            temperatureC = 28.0 + (tick % 4),
                            batteryPct = 92,
                            sourceLabel = "SIM",
                            decoderUsed = "SIM-5W",
                        ),
                    )
                    put(
                        com.example.openobd.domain.tpms.TirePosition.FR,
                        com.example.openobd.domain.tpms.TpmsSensorReading(
                            position = com.example.openobd.domain.tpms.TirePosition.FR,
                            sensorId = "A10F22",
                            pressurePsi = baseF - 0.3 + wave,
                            temperatureC = 29.0 + (tick % 3),
                            batteryPct = 88,
                            sourceLabel = "SIM",
                            decoderUsed = "SIM-5W",
                        ),
                    )
                    put(
                        com.example.openobd.domain.tpms.TirePosition.RL,
                        com.example.openobd.domain.tpms.TpmsSensorReading(
                            position = com.example.openobd.domain.tpms.TirePosition.RL,
                            sensorId = "B20C11",
                            pressurePsi = baseR - 3.6 + wave,
                            temperatureC = 26.0,
                            batteryPct = 76,
                            sourceLabel = "SIM",
                            decoderUsed = "SIM-5W",
                        ),
                    )
                    put(
                        com.example.openobd.domain.tpms.TirePosition.RR,
                        com.example.openobd.domain.tpms.TpmsSensorReading(
                            position = com.example.openobd.domain.tpms.TirePosition.RR,
                            sensorId = "B20C12",
                            pressurePsi = baseR + 0.4 + wave,
                            temperatureC = 27.0,
                            batteryPct = 18,
                            sourceLabel = "SIM",
                            decoderUsed = "SIM-5W",
                        ),
                    )
                    if (cur.monitoringConfig.spareEnabled) {
                        put(
                            com.example.openobd.domain.tpms.TirePosition.SPARE,
                            com.example.openobd.domain.tpms.TpmsSensorReading(
                                position = com.example.openobd.domain.tpms.TirePosition.SPARE,
                                sensorId = "SP05EE",
                                pressurePsi = (spareTarget - 5.2 + wave).coerceAtLeast(15.0),
                                temperatureC = 24.0,
                                batteryPct = 84,
                                sourceLabel = "SIM",
                                decoderUsed = "SIM-5W",
                            ),
                        )
                    }
                }
                _tpmsUiState.value = recomputeTpmsState(cur.copy(readings = readings))
                tick++
                delay(1200L)
            }
        }
    }

    fun disconnectTpms() {
        tpmsSimJob?.cancel()
        tpmsSimJob = null
        tpmsClient.disconnect()
        _tpmsUiState.value = recomputeTpmsState(
            _tpmsUiState.value.copy(
                connectionStatus = com.example.openobd.domain.tpms.TpmsConnectionStatus.DISCONNECTED,
                statusMessage = "TPMS disconnected.",
            )
        )
    }

    fun updateTireLoadConfig(config: com.example.openobd.domain.tpms.TireLoadConfig) {
        settingsRepository.updateTpmsLoadConfig(config)
        _tpmsUiState.value = recomputeTpmsState(_tpmsUiState.value.copy(loadConfig = config))
    }

    fun swapTpmsWheels(a: com.example.openobd.domain.tpms.TirePosition, b: com.example.openobd.domain.tpms.TirePosition) {
        val cur = _tpmsUiState.value.readings.toMutableMap()
        val rA = cur[a]
        val rB = cur[b]
        if (rA != null) cur[b] = rA.copy(position = b) else cur.remove(b)
        if (rB != null) cur[a] = rB.copy(position = a) else cur.remove(a)
        val swappedSaved = _tpmsUiState.value.savedSensors.map { s ->
            when (s.position) {
                a -> s.copy(position = b)
                b -> s.copy(position = a)
                else -> s
            }
        }.sortedBy { it.position.ordinal }
        if (swappedSaved != _tpmsUiState.value.savedSensors) {
            settingsRepository.updateSavedTpmsSensors(swappedSaved)
            tpmsClient.updateSavedSensors(swappedSaved)
        }
        _tpmsUiState.value = recomputeTpmsState(
            _tpmsUiState.value.copy(
                readings = cur,
                savedSensors = swappedSaved,
                statusMessage = "Swapped ${a.shortLabel} ↔ ${b.shortLabel}.",
            )
        )
    }

    fun sendBatteryRawCommand(cmd: String) {
        val sent = batteryClient.sendRawCommand(cmd)
        if (!sent) _uiMessages.tryEmit("No writable BLE characteristic connected.")
    }

    fun saveCurrentBatteryTest(note: String) {
        val st = _batteryUiState.value
        val health = st.healthResult ?: com.example.openobd.domain.battery.BatteryTestAnalyzer.evaluateBatteryHealth(
            samples = st.liveWaveform,
            config = st.config,
            reportedResistanceMohm = st.liveReading?.resistanceMohm,
            reportedCca = st.liveReading?.reportedCca,
        )
        val type = when {
            st.healthResult != null && (st.crankingResult != null || st.chargingResult != null) ->
                com.example.openobd.domain.battery.BatteryTestType.FULL_SUITE
            st.crankingResult != null && st.healthResult == null -> com.example.openobd.domain.battery.BatteryTestType.CRANKING
            st.chargingResult != null && st.healthResult == null -> com.example.openobd.domain.battery.BatteryTestType.CHARGING
            else -> com.example.openobd.domain.battery.BatteryTestType.HEALTH
        }
        val test = com.example.openobd.domain.battery.SavedBatteryTest(
            timestampMs = System.currentTimeMillis(),
            vehicleLabel = vehicleProfile.value.displayTitle(),
            hardwareName = st.connectedDeviceName.ifBlank { "Manual / OBD" },
            protocolKind = st.activeProtocol,
            testType = type,
            chemistry = st.config.chemistry,
            standard = st.config.standard,
            ratedCca = st.config.ratedValue,
            ambientTempC = st.config.ambientTempC,
            restingVoltageV = health.restingVoltageV,
            socPct = health.socPct,
            sohPct = health.sohPct,
            measuredCca = health.measuredCca,
            internalResistanceMohm = health.internalResistanceMohm,
            crankingMinV = st.crankingResult?.minVoltageV,
            crankingDurationMs = st.crankingResult?.durationMs,
            crankingVerdict = st.crankingResult?.verdictLabel.orEmpty(),
            chargingIdleV = st.chargingResult?.idleVoltageV,
            chargingLoadedV = st.chargingResult?.loadedVoltageV,
            rippleMv = st.chargingResult?.rippleMv,
            chargingVerdict = st.chargingResult?.verdictLabel.orEmpty(),
            overallVerdict = health.verdict,
            notes = note.trim(),
            isSimulated = st.connectionStatus == com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING,
            waveform = st.liveWaveform.takeLast(80),
        )
        viewModelScope.launch {
            val id = repository.saveBatteryTest(test)
            _batteryUiState.value = _batteryUiState.value.copy(lastSavedTestId = id)
            _uiMessages.tryEmit("Battery report saved to database (#$id)")
        }
    }

    fun deleteBatteryTest(testId: Long) {
        viewModelScope.launch {
            repository.deleteBatteryTest(testId)
            _uiMessages.tryEmit("Deleted battery test #$testId")
        }
    }

    private val prettyExportJson = kotlinx.serialization.json.Json { prettyPrint = true }

    fun exportBatteryTestsUri(asJson: Boolean): Pair<Uri, String>? {
        val list = savedBatteryTests.value
        if (list.isEmpty()) {
            _uiMessages.tryEmit("No saved battery tests to export yet.")
            return null
        }
        val ext = if (asJson) "json" else "csv"
        val content = if (asJson) {
            prettyExportJson.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(com.example.openobd.domain.battery.SavedBatteryTest.serializer()),
                list,
            )
        } else {
            buildString {
                appendLine(com.example.openobd.domain.battery.SavedBatteryTest.CSV_HEADER)
                list.forEach { appendLine(it.toCsvRow()) }
            }
        }
        return writeExportCacheFile("battery_tests_${System.currentTimeMillis()}.$ext", content)
    }

    fun verifyDtcWithGoogleSearch(entry: com.example.openobd.domain.obd.DtcEntry) {
        val cacheKey = "${entry.code.uppercase()}:${entry.manufacturer.name}"
        val extra = "${entry.manufacturer.displayName} · ${entry.system} · Local definition: ${entry.title}"
        runDtcVerification(cacheKey, "${entry.code} ${entry.manufacturer.displayName} ${entry.title}", extra)
    }

    fun verifyStructureWithGoogleSearch(structure: com.example.openobd.domain.obd.DtcCodeStructure) {
        val cacheKey = "${structure.normalizedCode}:STRUCTURE"
        val extra = "${structure.categoryLabel}; ${structure.scope.label}; subsystem: ${structure.subsystemLabel}"
        runDtcVerification(cacheKey, "${structure.normalizedCode} ${structure.scope.shortLabel} DTC", extra)
    }

    private fun runDtcVerification(cacheKey: String, query: String, extraContext: String) {
        if (_dtcVerificationMap.value[cacheKey] is com.example.openobd.domain.ai.OfficialVerificationState.Loading) return
        viewModelScope.launch {
            _dtcVerificationMap.value = _dtcVerificationMap.value + (
                cacheKey to com.example.openobd.domain.ai.OfficialVerificationState.Loading("Searching official OEM & NHTSA portals…")
            )
            val result = aiRouter.verifyWithGoogleSearch(
                query = query,
                mode = com.example.openobd.domain.ai.GroundingVerificationMode.DTC,
                vehicleLabel = vehicleProfile.value.displayTitle(),
                extraContext = extraContext,
                onStatus = { status ->
                    _dtcVerificationMap.value = _dtcVerificationMap.value + (
                        cacheKey to com.example.openobd.domain.ai.OfficialVerificationState.Loading(status)
                    )
                },
            )
            _dtcVerificationMap.value = _dtcVerificationMap.value + (cacheKey to result)
        }
    }

    fun verifySpecOrDtcWithGoogleSearch(
        query: String,
        mode: com.example.openobd.domain.ai.GroundingVerificationMode,
    ) {
        if (_specVerificationState.value is com.example.openobd.domain.ai.OfficialVerificationState.Loading) return
        val clean = query.trim()
        if (clean.isEmpty()) {
            _specVerificationState.value = com.example.openobd.domain.ai.OfficialVerificationState.Idle
            _uiMessages.tryEmit("Enter a DTC code or technical spec (e.g., lug nut torque, oil capacity, P0171).")
            return
        }
        viewModelScope.launch {
            _specVerificationState.value = com.example.openobd.domain.ai.OfficialVerificationState.Loading(
                "Searching official portals for \"$clean\"…"
            )
            val extra = buildString {
                if (_dtcs.value.isNotEmpty()) append("Active DTCs: ${_dtcs.value.joinToString(", ") { it.code }}")
            }
            val result = aiRouter.verifyWithGoogleSearch(
                query = clean,
                mode = mode,
                vehicleLabel = vehicleProfile.value.displayTitle(),
                extraContext = extra,
                onStatus = { status ->
                    _specVerificationState.value = com.example.openobd.domain.ai.OfficialVerificationState.Loading(status)
                },
            )
            _specVerificationState.value = result
        }
    }

    fun askAiFromWorkbench(prompt: String, badge: String) {
        _isTerminalOpen.value = false
        _isEcuScreenOpen.value = false
        _isAllSensorsOpen.value = false
        _isDtcDatabaseOpen.value = false
        _isFullScanOpen.value = false
        _isMotorsportDtcOpen.value = false
        _isOneClickDiagOpen.value = false
        _isVehicle360Open.value = false
        _isHondaSuiteOpen.value = false
        _isCaruspexOpen.value = false
        _isObdbOpen.value = false
        _isOpendbcOpen.value = false
        manualTerminalPause = false
        syncPollingPausedFlag()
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
            acquireExclusiveObdBus()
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
                releaseExclusiveObdBus()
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
            acquireExclusiveObdBus()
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
                releaseExclusiveObdBus()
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
            acquireExclusiveObdBus()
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
                releaseExclusiveObdBus()
            }
        }
    }

    fun setManualFuelOverride(fuelType: com.example.openobd.domain.obd.DetectedFuelType?) {
        val clean = fuelType?.takeUnless { it == com.example.openobd.domain.obd.DetectedFuelType.UNKNOWN }
        _manualFuelOverride.value = clean
        obdSessionLogger.log("FUEL_OVERRIDE", "Manual fuel override=${clean?.name ?: "AUTO"}")
        refreshVehicleAutoDetection(silent = false)
    }

    /**
     * Runs the unified vehicle & fuel classifier across OBD Mode 0151/0101/0152/015B, VIN,
     * Caruspex `powertrainMask`, OBDb catalog, and OpenDBC CAN fingerprint, then applies
     * fuel-specific thresholds & formulas across all telemetry and diagnostic engines.
     */
    fun refreshVehicleAutoDetection(silent: Boolean = true) {
        val ecu = _ecuInfo.value
        val supported = _connectionState.value.initReport?.supportedPids.orEmpty() +
            ecu?.supportedMode01Pids.orEmpty()
        val savedProf = vehicleProfile.value
        val manual = _manualFuelOverride.value
        val hasDpfData = _dpfSnapshot.value?.let { it.isDieselEngine || it.sootLoadPct != null || it.diffPressureKpa != null } == true
        val fpMatch = _lastDbcFingerprintMatch.value

        val gen = autoDetectGen.incrementAndGet()
        autoDetectJob?.cancel()
        autoDetectJob = viewModelScope.launch {
            val (result, cpxEngine) = withContext(Dispatchers.IO) {
                val vinStr = ecu?.vinInfo?.vin?.takeIf { it.isNotBlank() } ?: savedProf.vin
                val cpx = if (vinStr.length >= 3) {
                    runCatching { caruspexRepository.decodeVin(vinStr) }.getOrNull()
                } else null
                val preResult = com.example.openobd.domain.obd.VehicleAutoClassifier.classify(
                    ecuInfo = ecu,
                    supportedPids = supported,
                    caruspexResult = cpx,
                    savedProfile = savedProf,
                    manualFuelOverride = manual,
                    hasActiveDpfData = hasDpfData,
                )
                val labelForLibs = preResult.displayTitle.takeUnless { it == "Undetected Vehicle" }.orEmpty()
                val obdbMatches = if (labelForLibs.isNotBlank()) {
                    runCatching {
                        val catalog = obdbRepository.loadCatalog().vehicles
                        val dbcs = opendbcRepository.loadIndex().entries
                        val gens = caruspexRepository.searchGenerations(labelForLibs, limit = 5)
                        val aliases = caruspexRepository.loadObdbAliases()
                        val bridge = com.example.openobd.domain.bridge.UnifiedVehicleLibraryBridge.matchVehicle(
                            vehicleLabel = labelForLibs,
                            obdbCatalog = catalog,
                            dbcEntries = dbcs,
                            caruspexGenerations = gens,
                            obdbAliases = aliases,
                            fuelHintTokens = preResult.fuelType.hintTokens(),
                            maxPerLibrary = 3,
                        )
                        Triple(bridge.obdbMatches, bridge.dbcMatches.firstOrNull(), bridge.caruspexGenerations.firstOrNull())
                    }.getOrNull()
                } else null

                val classified = com.example.openobd.domain.obd.VehicleAutoClassifier.classify(
                    ecuInfo = ecu,
                    supportedPids = supported,
                    caruspexResult = cpx,
                    savedProfile = savedProf,
                    matchedObdbRepos = obdbMatches?.first.orEmpty(),
                    matchedDbc = obdbMatches?.second,
                    fingerprintMatch = fpMatch,
                    manualFuelOverride = manual,
                    hasActiveDpfData = hasDpfData,
                )
                val engText = (obdbMatches?.third?.engines ?: cpx?.matchedGeneration?.engines)?.let { eng ->
                    if (classified.fuelType.isCompressionIgnition) eng.diesel.ifBlank { eng.petrol }
                    else eng.petrol.ifBlank { eng.diesel }
                }.orEmpty()
                classified to engText
            }
            if (gen != autoDetectGen.get()) return@launch
            _car3dCaruspexEngineText.value = cpxEngine
            _detectedVehicle.value = result
            applyDetectedVehicleToEngines(result)
            if (!silent) {
                _uiMessages.tryEmit("Vehicle mode: ${result.vehicleTypeLabel} (${result.fuelConfidencePct}% confidence)")
            }
        }
    }

    private fun applyDetectedVehicleToEngines(result: com.example.openobd.domain.obd.VehicleDetectionResult) {
        val fuel = result.fuelType
        if (fuel != com.example.openobd.domain.obd.DetectedFuelType.UNKNOWN) {
            anomalyDetector.setFuelType(fuel)
            val disp = settings.value.dynoConfig.engineDisplacementL.takeIf { it in 0.5..8.5 } ?: 1.8
            fuelEconomyEngine.configureForFuel(
                stoichAfr = fuel.stoichAfr,
                fuelDensityGramsPerLiter = fuel.densityGramsPerLiter,
                displacementLiters = disp,
                isDiesel = fuel.isCompressionIgnition,
                isElectric = fuel == com.example.openobd.domain.obd.DetectedFuelType.EV,
                isHybrid = fuel.isHybrid,
            )
            _livePowerFuelProfile.value = fuel.toPowerFuelProfile()
            _egtUiState.update { it.copy(fuelType = fuel.toEgtFuelType()) }
            _tpmsUiState.update { cur ->
                if (cur.monitoringConfig.autoSyncObdVehicleDetails) {
                    cur.copy(loadConfig = cur.loadConfig.copy(fuelType = fuel.toTpmsFuelType()))
                } else cur
            }
        }
        // Automatically sync Engine Oil Check ("Mobil") capacity, fuel science & reset guide to the live car!
        autoSyncOilProfileFromVehicle(forceAllowAuto = false)
        if (result.scanProfile != com.example.openobd.domain.obd.EcuScanProfile.STANDARD_ISO &&
            _selectedScanProfile.value == com.example.openobd.domain.obd.EcuScanProfile.STANDARD_ISO
        ) {
            _selectedScanProfile.value = result.scanProfile
        }
        obdSessionLogger.log(
            "DETECT",
            "vehicle='${result.displayTitle}' fuel=${fuel.name}(${result.fuelConfidencePct}%) profile=${result.scanProfile.name} dbc=${result.matchedDbcName ?: "-"}",
        )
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
                    withExclusiveObdBus {
                        protocolEngine.readDeepEcuInfo(
                            adapterVersion = _connectionState.value.initReport?.adapterVersion ?: "ELM327",
                            supportedMode01Pids = _connectionState.value.initReport?.supportedPids ?: emptySet(),
                        )
                    }
                }
                _ecuInfo.value = info
                refreshVehicleAutoDetection(silent = true)
                val isDiesel = info.milReadiness?.compressionIgnition == true ||
                    info.fuelTypeLabel.orEmpty().contains("diesel", ignoreCase = true)
                if (isDiesel) {
                    refreshDpfStatus(silent = true)
                }
                val isRealHw = _connectionState.value.activeDevice?.transportType != TransportType.SIMULATOR
                if (autoSyncProfile && isRealHw && info.vinInfo != null &&
                    (vehicleProfile.value.vin.isBlank() ||
                        vehicleProfile.value.vin != info.vinInfo.vin ||
                        (vehicleProfile.value.engine.isBlank() && !info.fuelTypeLabel.isNullOrBlank()))
                ) {
                    syncVinToVehicleProfile(silent = true)
                } else if (!autoSyncProfile) {
                    val directFuel = com.example.openobd.domain.obd.DetectedFuelType.fromObdFuelLabel(info.fuelTypeLabel)
                        ?: if (info.milReadiness?.compressionIgnition == true) {
                            com.example.openobd.domain.obd.DetectedFuelType.DIESEL
                        } else {
                            _manualFuelOverride.value
                        }
                    val fuelBadge = directFuel?.takeUnless {
                        it == com.example.openobd.domain.obd.DetectedFuelType.UNKNOWN
                    }?.shortBadge?.let { " · $it" }.orEmpty()
                    _uiMessages.tryEmit(
                        info.vinInfo?.let { "ECU synced — ${it.shortSummary}$fuelBadge (${it.vin})" }
                            ?: "ECU settings refreshed (${info.protocolName})$fuelBadge"
                    )
                }
            } finally {
                _isReadingEcu.value = false
            }
        }
    }

    fun syncVinToVehicleProfile(silent: Boolean = false) {
        val ecu = _ecuInfo.value ?: return
        val vin = ecu.vinInfo ?: return
        val fuelLabel = ecu.fuelTypeLabel
        val current = vehicleProfile.value
        val vinChanged = current.vin.isNotBlank() && !current.vin.equals(vin.vin, ignoreCase = true)
        viewModelScope.launch {
            val cpx = runCatching { caruspexRepository.decodeVin(vin.vin) }.getOrNull()
            val rawMake = cpx?.matchedGeneration?.brand?.takeIf { it.isNotBlank() }
                ?: cpx?.brands?.substringBefore(',')?.trim()?.takeIf { it.isNotBlank() }
                ?: vin.manufacturer
            val newMake = com.example.openobd.domain.obd.VehicleAutoClassifier.normalizeBrandName(rawMake)
            val newModel = cpx?.matchedGeneration?.model.orEmpty()
            val newYear = cpx?.modelYear?.toString() ?: vin.modelYear.orEmpty()
            // Preserve existing engine/model/year hints when VIN hasn't changed; replace cleanly when VIN changes.
            val resolvedEngine = when {
                !fuelLabel.isNullOrBlank() && (vinChanged || current.engine.isBlank()) -> fuelLabel
                vinChanged -> ""
                else -> current.engine
            }
            val updated = current.copy(
                vin = vin.vin,
                make = if (vinChanged) newMake else current.make.ifBlank { newMake },
                model = if (vinChanged) newModel else current.model.ifBlank { newModel },
                year = if (vinChanged) newYear else current.year.ifBlank { newYear },
                engine = resolvedEngine,
            )
            // Keep simulator demo VIN ephemeral — never persist simulated Honda Accord into Room!
            val isSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
            if (!isSim) {
                repository.saveVehicleProfile(updated)
            }
            val suggested = com.example.openobd.domain.obd.EcuScanProfile.suggestForVehicle(
                listOf(updated.make, updated.model).filter { it.isNotBlank() }.joinToString(" "),
                wmi = vin.wmi,
            )
            if (vinChanged || _selectedScanProfile.value == com.example.openobd.domain.obd.EcuScanProfile.STANDARD_ISO) {
                _selectedScanProfile.value = suggested
            }
            refreshVehicleAutoDetection(silent = true)
            if (_isVehicle360Open.value) refreshVehicle360Dossier()
            if (!silent) {
                val label = listOf(updated.year, updated.make, updated.model).filter { it.isNotBlank() }.joinToString(" ")
                _uiMessages.tryEmit(if (isSim) "Synced demo $label for this session only" else "Synced $label & VIN across all tools")
            }
        }
    }

    fun clearDtcsConfirmed() {
        if (refreshIntegrityReport().shouldLockSensitiveActions) {
            obdSessionLogger.log("SEC_LOCK", "Blocked clearDtcsConfirmed: compromised APK integrity")
            _uiMessages.tryEmit("Security lock: tampered, hooked, or debugged release APK detected.")
            return
        }
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or start Demo Mode first to clear fault codes.")
            return
        }
        obdSessionLogger.log("DTC_CLEAR", "User confirmed Clear DTCs (locked=${_lockState.value.dtcClearLocked})")
        viewModelScope.launch {
            _isBusyDtc.value = true
            _cleanupProgress.value = emptyList()
            try {
                val (report, afterDtcs, deepAfter) = withExclusiveObdBus {
                    withContext(Dispatchers.IO) {
                        protocolEngine.performFullDtcCleanupAndSync(
                            clearLocked = _lockState.value.dtcClearLocked,
                            onProgress = { steps -> _cleanupProgress.value = steps },
                        )
                    }
                }
                obdSessionLogger.log("DTC_CLEAR_RES", "${report.outcome.name}: ${report.summary}")
                _cleanupReport.value = report
                if (!protocolEngine.lastDtcReadLinkLost) {
                    _dtcs.value = afterDtcs
                }
                if (deepAfter != null) {
                    _ecuInfo.value = deepAfter
                }
                // Reset stale anomaly state & re-poll fresh ECU telemetry after successful clear
                if (!protocolEngine.lastDtcReadLinkLost &&
                    (report.outcome == com.example.openobd.domain.obd.DtcCleanupOutcome.VERIFIED_CLEAN ||
                        report.outcome == com.example.openobd.domain.obd.DtcCleanupOutcome.PERMANENT_REMAIN)
                ) {
                    anomalyDetector.reset()
                    _anomalies.value = emptyList()
                    _sessionPeaks.value = emptyMap()
                    val supported = _connectionState.value.initReport?.supportedPids ?: emptySet()
                    val freshSnap = withExclusiveObdBus {
                        withContext(Dispatchers.IO) { protocolEngine.pollSnapshot(supported) }
                    }
                    _snapshot.value = freshSnap
                    _anomalies.value = anomalyDetector.ingest(freshSnap)
                }
                _uiMessages.tryEmit(report.summary)
            } finally {
                _isBusyDtc.value = false
            }
        }
    }

    fun clearUdsModuleDtcs(module: com.example.openobd.domain.obd.EcuModuleTarget) {
        if (refreshIntegrityReport().shouldLockSensitiveActions) {
            obdSessionLogger.log("SEC_LOCK", "Blocked clearUdsModuleDtcs: compromised APK integrity")
            _uiMessages.tryEmit("Security lock: tampered, hooked, or debugged release APK detected.")
            return
        }
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or Demo Mode first.")
            return
        }
        if (_lockState.value.dtcClearLocked) {
            _uiMessages.tryEmit("DTC Clear Safety Lock is ON — unlock it first to clear ${module.id}.")
            return
        }
        viewModelScope.launch {
            _isBusyDtc.value = true
            var shouldRescan = false
            try {
                val (ok, msg) = withExclusiveObdBus {
                    withContext(Dispatchers.IO) {
                        protocolEngine.clearUdsModuleDtcs(
                            txHeader = module.txHeader,
                            rxHeader = module.rxHeader,
                            clearLocked = _lockState.value.dtcClearLocked,
                        )
                    }
                }
                obdSessionLogger.log("DTC_CLEAR_MOD", "${module.id} ok=$ok msg=$msg")
                _uiMessages.tryEmit(msg)
                if (ok) {
                    refreshDtcs(saveToHistory = false)
                    shouldRescan = true
                }
            } finally {
                _isBusyDtc.value = false
            }
            if (shouldRescan) {
                startFullVehicleScan()
            }
        }
    }

    fun clearAllScannedUdsDtcs() {
        if (refreshIntegrityReport().shouldLockSensitiveActions) {
            obdSessionLogger.log("SEC_LOCK", "Blocked clearAllScannedUdsDtcs: compromised APK integrity")
            _uiMessages.tryEmit("Security lock: tampered, hooked, or debugged release APK detected.")
            return
        }
        val report = _fullScanReport.value ?: return
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or Demo Mode first.")
            return
        }
        if (_lockState.value.dtcClearLocked) {
            _uiMessages.tryEmit("DTC Clear Safety Lock is ON — unlock it first.")
            return
        }
        val targets = report.modules
            .filter { it.status == com.example.openobd.domain.obd.EcuModuleScanStatus.FAULTS_FOUND }
            .map { it.module }
        if (targets.isEmpty()) {
            clearDtcsConfirmed()
            return
        }
        viewModelScope.launch {
            _isBusyDtc.value = true
            var shouldRescan = false
            try {
                var cleared = 0
                val failures = mutableListOf<String>()
                withExclusiveObdBus {
                    withContext(Dispatchers.IO) {
                        for (mod in targets) {
                            val (ok, msg) = protocolEngine.clearUdsModuleDtcs(
                                txHeader = mod.txHeader,
                                rxHeader = mod.rxHeader,
                                clearLocked = _lockState.value.dtcClearLocked,
                            )
                            if (ok) cleared++ else failures.add("${mod.id}: $msg")
                        }
                    }
                }
                obdSessionLogger.log("DTC_CLEAR_ALL_UDS", "cleared=$cleared/${targets.size} fails=${failures.size}")
                val summary = if (failures.isEmpty()) {
                    "Cleared fault memory on $cleared/${targets.size} ECU module(s)."
                } else {
                    "Cleared $cleared/${targets.size} module(s). Issues: ${failures.first()}"
                }
                _uiMessages.tryEmit(summary)
                refreshDtcs(saveToHistory = false)
                shouldRescan = cleared > 0
            } finally {
                _isBusyDtc.value = false
            }
            if (shouldRescan) {
                startFullVehicleScan()
            }
        }
    }

    fun setDtcClearLocked(locked: Boolean) {
        if (!locked && refreshIntegrityReport().shouldLockSensitiveActions) {
            obdSessionLogger.log("SEC_LOCK", "Blocked DTC lock disable: compromised APK integrity")
            _uiMessages.tryEmit("Security lock: cannot disable DTC safety lock on a tampered/debugged release APK.")
            return
        }
        settingsRepository.setDtcClearLocked(locked)
        obdSessionLogger.log("LOCK", "dtcClearLocked=$locked")
        _lockState.value = _lockState.value.copy(
            dtcClearLocked = locked,
            lastActionMessage = if (locked) "DTC Clear Lock enabled" else "DTC Clear Lock disabled — Mode 04 / UDS 14 clear allowed",
        )
    }

    fun setEcuSettingsLocked(locked: Boolean) {
        obdSessionLogger.log("LOCK", "ecuSettingsLocked=$locked")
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
                val (cap, locked) = withExclusiveObdBus {
                    withContext(Dispatchers.IO) { protocolEngine.probeBodyLockCapability() }
                }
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
        if (_lockState.value.ecuSettingsLocked) {
            _uiMessages.tryEmit("Unlock 'ECU Settings Safety Lock' first to send BCM commands.")
            return
        }
        val isSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
        viewModelScope.launch {
            _lockState.value = _lockState.value.copy(isBusy = true)
            try {
                val cmd = if (lock) "2FF0100301" else "2FF0100300"
                val ack = if (lock) "6FF0100301" else "6FF0100300"
                val (ok, raw) = withExclusiveObdBus {
                    withContext(Dispatchers.IO) {
                        protocolEngine.sendBodyControlCommand(cmd, ack, settingsLocked = _lockState.value.ecuSettingsLocked)
                    }
                }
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
        if (_lockState.value.ecuSettingsLocked) {
            _uiMessages.tryEmit("Unlock 'ECU Settings Safety Lock' first to send BCM commands.")
            return
        }
        viewModelScope.launch {
            _lockState.value = _lockState.value.copy(isBusy = true)
            try {
                val cmd = if (enabled) "2EF02001" else "2EF02000"
                val (ok, raw) = withExclusiveObdBus {
                    withContext(Dispatchers.IO) {
                        protocolEngine.sendBodyControlCommand(cmd, "6EF020", settingsLocked = _lockState.value.ecuSettingsLocked)
                    }
                }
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
        if (_lockState.value.ecuSettingsLocked) {
            _uiMessages.tryEmit("Unlock 'ECU Settings Safety Lock' first to send BCM commands.")
            return
        }
        viewModelScope.launch {
            _lockState.value = _lockState.value.copy(isBusy = true)
            try {
                val cmd = if (enabled) "2EF02101" else "2EF02100"
                val (ok, raw) = withExclusiveObdBus {
                    withContext(Dispatchers.IO) {
                        protocolEngine.sendBodyControlCommand(cmd, "6EF021", settingsLocked = _lockState.value.ecuSettingsLocked)
                    }
                }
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
                val updated = withExclusiveObdBus {
                    withContext(Dispatchers.IO) { protocolEngine.setProtocolOption(option) }
                }
                mutateConnectionState { it.copy(initReport = updated) }
                startPolling(updated.supportedPids)
                val deep = withExclusiveObdBus {
                    withContext(Dispatchers.IO) {
                        protocolEngine.readDeepEcuInfo(
                            adapterVersion = updated.adapterVersion,
                            supportedMode01Pids = updated.supportedPids,
                        )
                    }
                }
                _ecuInfo.value = deep.copy(protocolCode = option.code)
                refreshVehicleAutoDetection(silent = true)
                if (deep.vinInfo != null && _connectionState.value.activeDevice?.transportType != TransportType.SIMULATOR) {
                    syncVinToVehicleProfile(silent = true)
                }
                if (deep.milReadiness?.compressionIgnition == true ||
                    deep.fuelTypeLabel.orEmpty().contains("diesel", ignoreCase = true)
                ) {
                    refreshDpfStatus(silent = true)
                }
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
        if (manualImportJob?.isActive == true) {
            _uiMessages.tryEmit("A manual import is already in progress…")
            return
        }
        manualImportJob = viewModelScope.launch {
            try {
                _manualImportStatus.value = "Starting import…"
                val payload = manualImporter.importDocument(uri) { progress ->
                    _manualImportStatus.value = progress
                }
                repository.saveImportedManual(payload)
                _manualImportStatus.value = null
                val truncNote = payload.truncatedFromPages?.let { " (first 250 of $it pages)" }.orEmpty()
                _uiMessages.tryEmit("Indexed ${payload.title} (${payload.pageCount} pages, ${payload.chunks.size} sections)$truncNote")
                if (lastManualSearchQuery.isNotBlank()) {
                    searchManuals(lastManualSearchQuery)
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) {
                    _manualImportStatus.value = null
                    throw t
                }
                val errMsg = t.localizedMessage ?: "Manual import failed"
                _manualImportStatus.value = "ERROR: $errMsg"
                _uiMessages.tryEmit(errMsg)
            }
        }
    }

    fun deleteManual(docId: Long) {
        viewModelScope.launch {
            repository.deleteManual(docId)
            if (lastManualSearchQuery.isNotBlank()) {
                searchManuals(lastManualSearchQuery)
            } else {
                _manualSearchResults.value = emptyList()
            }
            _uiMessages.tryEmit("Manual removed from library")
        }
    }

    fun searchManuals(query: String) {
        lastManualSearchQuery = query
        manualSearchJob?.cancel()
        val clean = query.trim()
        if (clean.isBlank()) {
            _manualSearchResults.value = emptyList()
            return
        }
        manualSearchJob = viewModelScope.launch(Dispatchers.IO) {
            val allChunks = repository.getAllManualChunks()
            val hits = ManualRetriever.retrieve(
                query = clean,
                dtcCodes = ManualRetriever.extractDtcTokens(clean),
                anomalyTitles = emptyList(),
                chunks = allChunks,
                maxResults = 8,
            )
            _manualSearchResults.value = hits
        }
    }

    // --- Broken-Part Camera & Photo Attachments ---
    fun openPartCamera() {
        _partScanState.value = com.example.openobd.domain.ai.PartScanUiState.Idle
        _isCameraOpen.value = true
    }

    fun closePartCamera() {
        _isCameraOpen.value = false
        _partScanState.value = com.example.openobd.domain.ai.PartScanUiState.Idle
    }

    fun resetPartScanState() {
        _partScanState.value = com.example.openobd.domain.ai.PartScanUiState.Idle
    }

    fun openAiSettingsFromCamera() {
        _isCameraOpen.value = false
        _currentTab.value = AppTab.SETTINGS
    }

    fun scanPartWithGemini(uri: Uri, userNote: String) {
        if (_partScanState.value is com.example.openobd.domain.ai.PartScanUiState.Analyzing) return
        viewModelScope.launch {
            _partScanState.value = com.example.openobd.domain.ai.PartScanUiState.Analyzing("Preparing photo for Gemini Vision…")
            try {
                val attachment = imageProcessor.prepareAttachment(uri, "Camera Part Scan")
                val result = aiRouter.analyzePartStandalone(
                    image = attachment,
                    vehicleLabel = vehicleProfile.value.displayTitle(),
                    dtcCodes = _dtcs.value.map { it.code },
                    userNote = userNote,
                    onStatus = { status ->
                        _partScanState.value = com.example.openobd.domain.ai.PartScanUiState.Analyzing(status)
                    },
                )
                _partScanState.value = result
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _partScanState.value = com.example.openobd.domain.ai.PartScanUiState.Error(
                    t.localizedMessage ?: "Failed to process captured photo"
                )
            }
        }
    }

    fun continuePartToManualGuide(
        uri: Uri,
        userNote: String,
        identified: com.example.openobd.domain.ai.PartIdentificationResult?,
    ) {
        _isCameraOpen.value = false
        _currentTab.value = AppTab.AI_MECHANIC
        viewModelScope.launch {
            try {
                val attachment = imageProcessor.prepareAttachment(uri, "Camera Part Scan")
                _aiState.value = _aiState.value.copy(pendingImage = attachment, errorText = null)
                val prompt = buildString {
                    if (identified != null) {
                        append("Provide step-by-step inspection and replacement instructions for the identified ${identified.partName}")
                        if (identified.partNumberMarking.isNotBlank()) append(" (stamped ${identified.partNumberMarking})")
                        append(". ")
                    } else {
                        append("Identify this broken vehicle component, suggest replacement part numbers, and match it against my official repair manuals. ")
                    }
                    if (userNote.isNotBlank()) append("User note: $userNote")
                }
                sendAiMessage(prompt.trim(), startNewSession = true, badge = "Part Scan")
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _uiMessages.tryEmit(t.localizedMessage ?: "Failed to process captured photo")
            }
        }
    }

    fun analyzeCapturedPart(uri: Uri, userNote: String) {
        continuePartToManualGuide(uri, userNote, null)
    }

    fun attachPhotoFromUri(uri: Uri, label: String = "Part Photo") {
        viewModelScope.launch {
            try {
                val attachment = imageProcessor.prepareAttachment(uri, label)
                _aiState.value = _aiState.value.copy(pendingImage = attachment, errorText = null)
                _uiMessages.tryEmit("Part photo attached — tap Send to identify & guide repair")
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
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

            val existingSessionId = _activeSessionId.value
            val sessionId = if (startNewSession || existingSessionId == null) {
                repository.createChatSession(
                    title = promptText.take(48),
                    vehicleLabel = vehicleProfile.value.displayTitle(),
                    backendLabel = backend.badgeLabel,
                    contextBadge = ctxBadge,
                ).also { _activeSessionId.value = it }
            } else {
                existingSessionId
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

            val crossLibSummary = buildString {
                _vehicle360Dossier.value?.let { d ->
                    append(d.buildExternalAiContextBlock().take(2000))
                } ?: run {
                    _oneClickReport.value?.let { r -> append(r.buildExternalAiContextBlock().take(2000)) }
                    _fullScanReport.value?.let { fs ->
                        if (fs.modules.isNotEmpty()) {
                            appendLine("Multi-ECU Scan: ${fs.respondingCount}/${fs.modules.size} ECUs · Health ${fs.healthScore}/100 · Faults: ${fs.allFindings.take(6).joinToString(", ") { "${it.moduleId}:${it.dtc.code}" }}")
                        }
                    }
                    _hondaLiveProbeReport.value?.takeIf { it.summary.isNotBlank() }?.let { appendLine("Honda VCAN: ${it.summary}") }
                }
            }.trim().takeIf { it.isNotEmpty() }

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
                crossLibraryContext = crossLibSummary,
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

    private fun stopGpsIfUnused() {
        val tollActive = settings.value.tollSessionState.isActive
        if (!_isDragSuiteOpen.value && !_isDynoOpen.value && !_isTollMonitorOpen.value && !_isPerfHubOpen.value && !tollActive) {
            gpsTracker.stopTracking()
        }
    }

    fun closeDragSuite() {
        _isDragSuiteOpen.value = false
        dragSimJob?.cancel()
        dragSimJob = null
        stopGpsIfUnused()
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
        stopGpsIfUnused()
    }

    // --- Safe Pace Guard (Average-Speed Toll Corridor Monitor + Live Road Intelligence) ---
    fun openTollMonitor() {
        _isTollMonitorOpen.value = true
        gpsTracker.refreshProviderFlags()
        if (gpsTracker.hasLocationPermission()) {
            gpsTracker.startTracking()
        }
        val persistedAnalysis = settings.value.tollSessionState.lastRouteAnalysis
        if (persistedAnalysis != null && _paceAdvisorState.value.routeAnalysis == null) {
            val dgRepo = com.example.openobd.data.deargormint.DearGormintRepository.getInstance(getApplication())
            val resolver = dgRepo.resolver()
            val curState = _paceAdvisorState.value
            val enrichedGates = if (persistedAnalysis.tollGates.any { it.authorityName.isBlank() }) {
                com.example.openobd.domain.deargormint.DearGormintTollEnricher.enrichTollGates(
                    gates = persistedAnalysis.tollGates,
                    resolver = resolver,
                    fallbackHighwayClass = curState.liveRoadAhead.highwayClass.ifBlank { "trunk" },
                    fallbackArea = curState.liveRoadAhead.areaLabel.ifBlank { curState.originInfo?.areaLabel.orEmpty() },
                    fallbackRegion = curState.liveRoadAhead.regionLabel.ifBlank { curState.originInfo?.regionLabel.orEmpty() },
                )
            } else {
                persistedAnalysis.tollGates
            }
            val enrichedAnalysis = persistedAnalysis.copy(tollGates = enrichedGates)
            val fix = gpsTracker.status.value.latestFix
            val liveProg = if (fix?.latitude != null && fix.longitude != null) {
                com.example.openobd.domain.toll.RoadTimingAnalyzer.computeLiveNavProgress(
                    fix.latitude, fix.longitude, fix.speedKmh, enrichedAnalysis,
                )
            } else null
            _paceAdvisorState.value = _paceAdvisorState.value.copy(
                routeAnalysis = enrichedAnalysis,
                routeOptions = listOf(enrichedAnalysis),
                selectedRouteIndex = 0,
                liveNavProgress = liveProg,
                selectedDestination = enrichedAnalysis.destination,
                destinationQuery = enrichedAnalysis.destination.name,
            )
        }
        recomputeTollMetrics()
        ensureTripRecorderCollecting()
        refreshDearGormintState()
        refreshLiveOriginAndRoad(force = false)
        ensureTollTicker()
    }

    private fun refreshDearGormintState(statusMsg: String? = null) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val app = getApplication<android.app.Application>()
            val dgRepo = com.example.openobd.data.deargormint.DearGormintRepository.getInstance(app)
            val recCtrl = com.example.openobd.data.location.TripTelemetryRecorderController.getInstance(app)
            val cur = _paceAdvisorState.value
            val resolver = dgRepo.resolver()
            val roadName = cur.liveRoadAhead.currentRoadName
                .ifBlank { cur.tripRecorder.autoDetectedRoadName }
                .ifBlank { cur.originInfo?.roadName.orEmpty() }
            val hwClass = cur.liveRoadAhead.highwayClass
                .ifBlank { cur.tripRecorder.autoDetectedHighwayClass }
                .ifBlank { cur.originInfo?.highwayType.orEmpty() }
            val area = cur.liveRoadAhead.areaLabel.ifBlank { cur.originInfo?.areaLabel.orEmpty() }
            val region = cur.liveRoadAhead.regionLabel.ifBlank { cur.originInfo?.regionLabel.orEmpty() }
            val authority = resolver.resolve(roadName, hwClass, area, region)
            val events = recCtrl.loadAllMotionEvents()
            val marks = dgRepo.loadMarks()
            val spots = com.example.openobd.domain.deargormint.DearGormintBillingEngine.buildSpots(events, marks)
            val distKm = cur.tripRecorder.gpsTotalDistanceKm.coerceAtLeast(settings.value.tollSessionState.gpsDistanceDrivenKm)
            val routeGates = (cur.routeAnalysis ?: settings.value.tollSessionState.lastRouteAnalysis)?.tollGates.orEmpty()
            val sectionBumpStats = com.example.openobd.domain.deargormint.DearGormintTollEnricher.computeSectionBumpStats(routeGates, spots)
            val tollSummary = if (routeGates.isNotEmpty()) {
                val names = routeGates.take(4).joinToString(" → ") { it.name.take(26) }
                val more = if (routeGates.size > 4) " (+${routeGates.size - 4} more)" else ""
                val help = routeGates.firstOrNull { it.authorityPhone.isNotBlank() }?.let {
                    " (${it.authorityName.substringBefore('(').trim()} ${it.authorityPhone})"
                }.orEmpty()
                "$names$more$help"
            } else ""
            val invoice = com.example.openobd.domain.deargormint.DearGormintBillingEngine.computeInvoice(
                spots = spots,
                distanceKm = distKm,
                roadName = roadName,
                areaLabel = listOfNotNull(area.takeIf { it.isNotBlank() }, region.takeIf { it.isNotBlank() }).joinToString(" · "),
                authority = authority,
            ).copy(tollCorridorSummary = tollSummary)
            val savedInvoices = dgRepo.loadInvoices()
            val allTimeBill = savedInvoices.sumOf { it.totalBillRs.toLong() }
            val allTimeJolts = savedInvoices.sumOf { (it.minorCount + it.majorCount + it.severeCount).toLong() }
            val cfg = dgRepo.loadConfig()
            _paceAdvisorState.value = _paceAdvisorState.value.copy(
                tollSectionBumpStats = sectionBumpStats,
                dearGormint = _paceAdvisorState.value.dearGormint.copy(
                    config = cfg,
                    currentInvoice = invoice,
                    currentAuthority = authority,
                    rideSpots = spots,
                    manualMarks = marks,
                    savedInvoices = savedInvoices,
                    allTimeBillRs = allTimeBill,
                    allTimeJolts = allTimeJolts,
                    directoryVersion = resolver.version,
                    statusMessage = statusMsg ?: _paceAdvisorState.value.dearGormint.statusMessage,
                ),
            )
        }
    }

    private fun ensureTripRecorderCollecting() {
        val controller = com.example.openobd.data.location.TripTelemetryRecorderController.getInstance(getApplication())
        controller.updateSettingsContext(
            forceOffline = settings.value.forceOfflineMode,
            bufferSec = settings.value.tollSessionState.safetyBufferSeconds,
        )
        if (recorderCollectJob?.isActive == true) return
        recorderCollectJob = viewModelScope.launch {
            controller.state.collect { rec ->
                _paceAdvisorState.value = _paceAdvisorState.value.copy(tripRecorder = rec)
                rec.statusNotice?.let { note ->
                    if (note != _tollNotice.value) _tollNotice.value = note
                }
            }
        }
    }

    fun closeTollMonitor() {
        _isTollMonitorOpen.value = false
        paceSearchJob?.cancel()
        paceSearchJob = null
        if (!settings.value.tollSessionState.isActive) {
            tollTickerJob?.cancel()
            tollTickerJob = null
            paceOriginJob?.cancel()
            paceLiveRoadJob?.cancel()
        }
        stopGpsIfUnused()
    }

    fun onTollLocationPermissionUpdated() {
        gpsTracker.refreshProviderFlags()
        if (gpsTracker.hasLocationPermission()) {
            gpsTracker.startTracking()
        }
        recomputeTollMetrics()
        refreshLiveOriginAndRoad(force = true)
        ensureTollTicker()
    }

    fun onPaceGuardAction(action: com.example.openobd.ui.toll.PaceGuardAction) {
        when (action) {
            com.example.openobd.ui.toll.PaceGuardAction.RefreshLiveLocation -> {
                gpsTracker.refreshProviderFlags()
                if (gpsTracker.hasLocationPermission()) {
                    gpsTracker.startTracking()
                }
                refreshLiveOriginAndRoad(force = true)
            }
            is com.example.openobd.ui.toll.PaceGuardAction.DestinationQueryChanged -> {
                val q = action.query
                _paceAdvisorState.value = _paceAdvisorState.value.copy(
                    destinationQuery = q,
                    selectedDestination = if (q == _paceAdvisorState.value.selectedDestination?.name) _paceAdvisorState.value.selectedDestination else null,
                    routeError = null,
                )
                paceSearchJob?.cancel()
                if (q.trim().length < 2) {
                    _paceAdvisorState.value = _paceAdvisorState.value.copy(
                        suggestions = emptyList(),
                        isSearchingDestinations = false,
                    )
                    return
                }
                paceSearchJob = viewModelScope.launch {
                    delay(320L)
                    _paceAdvisorState.value = _paceAdvisorState.value.copy(isSearchingDestinations = true)
                    val fix = gpsTracker.status.value.latestFix
                    val results = runCatching {
                        com.example.openobd.data.location.OnlineRoadIntelligenceClient.searchDestinations(
                            query = q,
                            biasLat = fix?.latitude,
                            biasLon = fix?.longitude,
                            forceOffline = settings.value.forceOfflineMode,
                        )
                    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                        .getOrDefault(emptyList())
                    _paceAdvisorState.value = _paceAdvisorState.value.copy(
                        suggestions = results,
                        isSearchingDestinations = false,
                    )
                }
            }
            is com.example.openobd.ui.toll.PaceGuardAction.SelectDestination -> {
                paceSearchJob?.cancel()
                val dest = action.destination
                _paceAdvisorState.value = _paceAdvisorState.value.copy(
                    selectedDestination = dest,
                    destinationQuery = dest.name,
                    suggestions = emptyList(),
                    isSearchingDestinations = false,
                    routeError = null,
                )
                saveRecentPaceDestination(dest)
                analyzePaceRouteTo(dest)
            }
            com.example.openobd.ui.toll.PaceGuardAction.ClearDestination -> {
                paceSearchJob?.cancel()
                _paceAdvisorState.value = _paceAdvisorState.value.copy(
                    destinationQuery = "",
                    selectedDestination = null,
                    suggestions = emptyList(),
                    isSearchingDestinations = false,
                    routeError = null,
                )
            }
            com.example.openobd.ui.toll.PaceGuardAction.AnalyzeCurrentDestination -> {
                val adv = _paceAdvisorState.value
                val target = adv.selectedDestination ?: adv.suggestions.firstOrNull()
                if (target != null) {
                    paceSearchJob?.cancel()
                    _paceAdvisorState.value = adv.copy(
                        selectedDestination = target,
                        destinationQuery = target.name,
                        suggestions = emptyList(),
                    )
                    saveRecentPaceDestination(target)
                    analyzePaceRouteTo(target)
                } else {
                    val q = adv.destinationQuery.trim()
                    if (q.length < 2) {
                        _paceAdvisorState.value = adv.copy(routeError = "Type a destination name or paste a Google Maps link first.")
                        return
                    }
                    paceAnalyzeJob?.cancel()
                    paceAnalyzeJob = viewModelScope.launch {
                        _paceAdvisorState.value = _paceAdvisorState.value.copy(
                            isAnalyzingRoute = true,
                            analyzeProgressLabel = "Searching \"$q\"…",
                            routeError = null,
                        )
                        val fix = gpsTracker.status.value.latestFix
                        val results = runCatching {
                            com.example.openobd.data.location.OnlineRoadIntelligenceClient.searchDestinations(
                                query = q,
                                biasLat = fix?.latitude,
                                biasLon = fix?.longitude,
                                forceOffline = settings.value.forceOfflineMode,
                            )
                        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                            .getOrDefault(emptyList())
                        val first = results.firstOrNull()
                        if (first == null) {
                            _paceAdvisorState.value = _paceAdvisorState.value.copy(
                                isAnalyzingRoute = false,
                                analyzeProgressLabel = "",
                                routeError = if (settings.value.forceOfflineMode) {
                                    "Offline Mode is on — paste a 'lat, lon' coordinate or disable Force Offline Mode in Settings."
                                } else {
                                    "No matching place found for \"$q\". Try adding the city name or paste a Google Maps link."
                                },
                            )
                            return@launch
                        }
                        _paceAdvisorState.value = _paceAdvisorState.value.copy(
                            selectedDestination = first,
                            destinationQuery = first.name,
                            suggestions = emptyList(),
                        )
                        saveRecentPaceDestination(first)
                        analyzePaceRouteToInternal(first)
                    }
                }
            }
            com.example.openobd.ui.toll.PaceGuardAction.ClearRouteAnalysis -> {
                _paceAdvisorState.value = _paceAdvisorState.value.copy(
                    routeAnalysis = null,
                    routeOptions = emptyList(),
                    selectedRouteIndex = 0,
                    liveNavProgress = null,
                    selectedLimiter = null,
                    routeError = null,
                )
                settingsRepository.updateTollSessionState(settings.value.tollSessionState.copy(lastRouteAnalysis = null))
            }
            is com.example.openobd.ui.toll.PaceGuardAction.SetPresetsSheetVisible -> {
                _paceAdvisorState.value = _paceAdvisorState.value.copy(showPresetsSheet = action.visible)
            }
            is com.example.openobd.ui.toll.PaceGuardAction.RemoveRecentDestination -> {
                val cur = settings.value.tollSessionState
                val updated = cur.recentDestinations.filterNot {
                    it.name == action.destination.name && kotlin.math.abs(it.lat - action.destination.lat) < 0.0005
                }
                settingsRepository.updateTollSessionState(cur.copy(recentDestinations = updated))
            }
            is com.example.openobd.ui.toll.PaceGuardAction.SelectRouteOption -> {
                val opts = _paceAdvisorState.value.routeOptions
                val chosen = opts.getOrNull(action.index) ?: return
                val fix = gpsTracker.status.value.latestFix
                val liveProg = if (fix?.latitude != null && fix.longitude != null) {
                    com.example.openobd.domain.toll.RoadTimingAnalyzer.computeLiveNavProgress(
                        fix.latitude, fix.longitude, fix.speedKmh, chosen,
                    )
                } else null
                val corridor = com.example.openobd.domain.toll.RoadTimingAnalyzer.toTollCorridor(chosen)
                val bumpStats = com.example.openobd.domain.deargormint.DearGormintTollEnricher.computeSectionBumpStats(
                    chosen.tollGates,
                    _paceAdvisorState.value.dearGormint.rideSpots,
                )
                _paceAdvisorState.value = _paceAdvisorState.value.copy(
                    selectedRouteIndex = action.index,
                    routeAnalysis = chosen,
                    liveNavProgress = liveProg,
                    selectedLimiter = null,
                    selectedTollGate = null,
                    tollSectionBumpStats = bumpStats,
                )
                settingsRepository.updateTollSessionState(
                    settings.value.tollSessionState.copy(
                        activeCorridor = corridor,
                        lastRouteAnalysis = chosen,
                    ),
                )
                _tollNotice.value = "Switched to ${chosen.routeLabel}: ${String.format(java.util.Locale.US, "%.1f", chosen.roadDistanceKm)} km · Safe ETA ${com.example.openobd.domain.toll.TollTimeCheckEngine.formatDurationMmSs(chosen.timings.realisticSafePaceSec)}"
                recomputeTollMetrics()
            }
            is com.example.openobd.ui.toll.PaceGuardAction.TogglePreferTollRoads -> {
                val enabled = action.enabled
                val cur = _paceAdvisorState.value
                val existingOpts = cur.routeOptions
                if (existingOpts.isNotEmpty()) {
                    val reordered = com.example.openobd.domain.toll.RoadTimingAnalyzer.labelRouteOptions(
                        existingOpts,
                        preferTollRoads = enabled,
                    )
                    val chosen = reordered.first()
                    val hasTollAlt = reordered.any { it.hasTollRoad || it.expresswayCoveragePct >= 30 }
                    val notice = if (enabled && !hasTollAlt) {
                        "No toll/expressway road found on current routes — checking toll waypoint if available, otherwise keeping fastest."
                    } else null
                    val fix = gpsTracker.status.value.latestFix
                    val liveProg = if (fix?.latitude != null && fix.longitude != null) {
                        com.example.openobd.domain.toll.RoadTimingAnalyzer.computeLiveNavProgress(
                            fix.latitude, fix.longitude, fix.speedKmh, chosen,
                        )
                    } else null
                    val bumpStats = com.example.openobd.domain.deargormint.DearGormintTollEnricher.computeSectionBumpStats(
                        chosen.tollGates,
                        cur.dearGormint.rideSpots,
                    )
                    val corridor = com.example.openobd.domain.toll.RoadTimingAnalyzer.toTollCorridor(chosen)
                    _paceAdvisorState.value = cur.copy(
                        preferTollRoads = enabled,
                        routeOptions = reordered,
                        selectedRouteIndex = 0,
                        routeAnalysis = chosen,
                        liveNavProgress = liveProg,
                        selectedTollGate = null,
                        selectedLimiter = null,
                        tollSectionBumpStats = bumpStats,
                        tollPreferenceNotice = notice,
                    )
                    settingsRepository.updateTollSessionState(
                        settings.value.tollSessionState.copy(
                            activeCorridor = corridor,
                            lastRouteAnalysis = chosen,
                        ),
                    )
                    _tollNotice.value = if (enabled && hasTollAlt) {
                        "Toll/Expressway priority ON · Selected ${chosen.routeLabel} (${chosen.tollGates.size} toll gate${if (chosen.tollGates.size == 1) "" else "s"})"
                    } else if (!enabled) {
                        "Fastest route priority active · Selected ${chosen.routeLabel}"
                    } else {
                        "Searching for a toll/expressway option…"
                    }
                    recomputeTollMetrics()
                    if (enabled && !hasTollAlt) {
                        val dest = cur.selectedDestination ?: chosen.destination
                        analyzePaceRouteTo(dest)
                    }
                } else {
                    _paceAdvisorState.value = cur.copy(
                        preferTollRoads = enabled,
                        tollPreferenceNotice = null,
                    )
                    _tollNotice.value = if (enabled) {
                        "Toll / Expressway Only ON — fastest toll route will be selected automatically."
                    } else {
                        "Fastest route priority active."
                    }
                }
            }
            is com.example.openobd.ui.toll.PaceGuardAction.SelectTollGate -> {
                _paceAdvisorState.value = _paceAdvisorState.value.copy(
                    selectedTollGate = action.gate,
                    selectedLimiter = if (action.gate != null) null else _paceAdvisorState.value.selectedLimiter,
                )
            }
            is com.example.openobd.ui.toll.PaceGuardAction.SelectDetailTab -> {
                _paceAdvisorState.value = _paceAdvisorState.value.copy(detailTab = action.tab)
            }
            is com.example.openobd.ui.toll.PaceGuardAction.SelectLimiter -> {
                _paceAdvisorState.value = _paceAdvisorState.value.copy(
                    selectedLimiter = action.limiter,
                    selectedTollGate = if (action.limiter != null) null else _paceAdvisorState.value.selectedTollGate,
                )
            }
            com.example.openobd.ui.toll.PaceGuardAction.RerouteFromCurrentGps -> {
                val dest = _paceAdvisorState.value.selectedDestination
                    ?: _paceAdvisorState.value.routeAnalysis?.destination
                if (dest != null) {
                    refreshLiveOriginAndRoad(force = true)
                    analyzePaceRouteTo(dest)
                }
            }
            is com.example.openobd.ui.toll.PaceGuardAction.SetRecorderEnabled -> {
                ensureTripRecorderCollecting()
                val controller = com.example.openobd.data.location.TripTelemetryRecorderController.getInstance(getApplication())
                val cur = _paceAdvisorState.value
                controller.updateSettingsContext(settings.value.forceOfflineMode, settings.value.tollSessionState.safetyBufferSeconds)
                controller.updateRoadContext(
                    roadName = cur.liveRoadAhead.currentRoadName.ifBlank { cur.originInfo?.roadName.orEmpty() },
                    highwayClass = cur.liveRoadAhead.highwayClass.ifBlank { cur.originInfo?.highwayType.orEmpty() },
                    speedLimitKmh = cur.liveRoadAhead.speedLimitKmh,
                    countryCode = cur.originInfo?.countryCode,
                    routeAnalysis = cur.routeAnalysis,
                )
                controller.setEnabled(action.enabled)
            }
            com.example.openobd.ui.toll.PaceGuardAction.MarkTollPassedNow -> {
                val fix = gpsTracker.status.value.latestFix
                com.example.openobd.data.location.TripTelemetryRecorderController.getInstance(getApplication())
                    .markManualTollPassed(fix?.latitude, fix?.longitude)
            }
            is com.example.openobd.ui.toll.PaceGuardAction.SetBumpSensitivity -> {
                com.example.openobd.data.location.TripTelemetryRecorderController.getInstance(getApplication())
                    .setBumpSensitivity(action.sensitivity)
            }
            com.example.openobd.ui.toll.PaceGuardAction.RefreshUpcomingTolls -> {
                val gps = gpsTracker.status.value
                com.example.openobd.data.location.TripTelemetryRecorderController.getInstance(getApplication())
                    .refreshUpcomingTollsNow(gps.latestFix?.latitude, gps.latestFix?.longitude, gps.lastBearingDeg)
            }
            is com.example.openobd.ui.toll.PaceGuardAction.ExportTripData -> {
                com.example.openobd.data.location.TripTelemetryRecorderController.getInstance(getApplication())
                    .exportData(action.format, action.shareViaSheet)
            }
            com.example.openobd.ui.toll.PaceGuardAction.ClearRecordedTripData -> {
                com.example.openobd.data.location.TripTelemetryRecorderController.getInstance(getApplication())
                    .clearAllRecordedData()
            }
            com.example.openobd.ui.toll.PaceGuardAction.DismissRecorderNotices -> {
                com.example.openobd.data.location.TripTelemetryRecorderController.getInstance(getApplication())
                    .dismissNotices()
            }
            com.example.openobd.ui.toll.PaceGuardAction.RefreshDearGormint -> {
                refreshDearGormintState()
            }
            is com.example.openobd.ui.toll.PaceGuardAction.AddManualPotholeMark -> {
                val app = getApplication<android.app.Application>()
                val fix = gpsTracker.status.value.latestFix
                val cur = _paceAdvisorState.value
                val lat = fix?.latitude ?: settings.value.tollSessionState.lastLat
                val lon = fix?.longitude ?: settings.value.tollSessionState.lastLon
                if (lat == null || lon == null) {
                    refreshDearGormintState("Waiting for GPS lock to pin this pothole.")
                    return
                }
                val mark = com.example.openobd.domain.deargormint.ManualPotholeMark(
                    id = "pm-${System.currentTimeMillis()}",
                    timestampMs = System.currentTimeMillis(),
                    lat = lat,
                    lon = lon,
                    roadName = cur.liveRoadAhead.currentRoadName.ifBlank { cur.tripRecorder.autoDetectedRoadName },
                    note = action.note,
                    photoPath = action.photoPath,
                    severity = action.severity,
                )
                com.example.openobd.data.deargormint.DearGormintRepository.getInstance(app).appendMark(mark)
                refreshDearGormintState("Pothole marked (${action.severity.label} +₹${action.severity.rateRs})${if (action.photoPath != null) " with photo" else ""}.")
            }
            com.example.openobd.ui.toll.PaceGuardAction.SaveCurrentDearGormintInvoice -> {
                val inv = _paceAdvisorState.value.dearGormint.currentInvoice ?: return
                com.example.openobd.data.deargormint.DearGormintRepository.getInstance(getApplication()).saveInvoice(inv)
                refreshDearGormintState("Saved Ride Bill ${inv.reportId} (₹${inv.totalBillRs}) to History.")
            }
            is com.example.openobd.ui.toll.PaceGuardAction.DraftDearGormintEmail -> {
                val target = action.invoice ?: _paceAdvisorState.value.dearGormint.currentInvoice ?: return
                val spots = if (action.invoice != null && action.invoice.reportId != _paceAdvisorState.value.dearGormint.currentInvoice?.reportId) {
                    action.invoice.worstSpots
                } else {
                    _paceAdvisorState.value.dearGormint.rideSpots
                }
                val ok = com.example.openobd.data.deargormint.DearGormintRepository.getInstance(getApplication())
                    .launchOfficeEmailDraft(target, spots)
                if (!ok) refreshDearGormintState("No email app available to open the draft.")
            }
            is com.example.openobd.ui.toll.PaceGuardAction.DeleteDearGormintInvoice -> {
                com.example.openobd.data.deargormint.DearGormintRepository.getInstance(getApplication())
                    .deleteInvoice(action.reportId)
                refreshDearGormintState("Deleted ${action.reportId}.")
            }
            is com.example.openobd.ui.toll.PaceGuardAction.SetDearGormintSharing -> {
                val repo = com.example.openobd.data.deargormint.DearGormintRepository.getInstance(getApplication())
                repo.saveConfig(repo.loadConfig().copy(anonymousSharingEnabled = action.enabled))
                refreshDearGormintState(
                    if (action.enabled) "Anonymous pothole sharing enabled (opt-in)."
                    else "Anonymous sharing turned OFF — data stays on device.",
                )
            }
            is com.example.openobd.ui.toll.PaceGuardAction.SetDearGormintApiBaseUrl -> {
                val repo = com.example.openobd.data.deargormint.DearGormintRepository.getInstance(getApplication())
                repo.saveConfig(repo.loadConfig().copy(apiBaseUrl = action.url.trim()))
                refreshDearGormintState(
                    if (action.url.isBlank()) "Cleared API URL — using offline directory + deargormint.com/map."
                    else "Saved API base URL.",
                )
            }
            com.example.openobd.ui.toll.PaceGuardAction.SyncDearGormintRemote -> {
                viewModelScope.launch {
                    val repo = com.example.openobd.data.deargormint.DearGormintRepository.getInstance(getApplication())
                    val cfg = repo.loadConfig()
                    val fix = gpsTracker.status.value.latestFix
                    val lat = fix?.latitude ?: settings.value.tollSessionState.lastLat ?: 12.9716
                    val lon = fix?.longitude ?: settings.value.tollSessionState.lastLon ?: 77.5946
                    _paceAdvisorState.value = _paceAdvisorState.value.copy(
                        dearGormint = _paceAdvisorState.value.dearGormint.copy(isSyncing = true),
                    )
                    val stats = repo.fetchRemoteStats(cfg.apiBaseUrl, settings.value.forceOfflineMode)
                    val pins = repo.fetchRemotePotholes(cfg.apiBaseUrl, lat - 0.15, lon - 0.15, lat + 0.15, lon + 0.15, 12, settings.value.forceOfflineMode)
                    _paceAdvisorState.value = _paceAdvisorState.value.copy(
                        dearGormint = _paceAdvisorState.value.dearGormint.copy(
                            isSyncing = false,
                            remoteStats = stats,
                            remotePotholes = pins,
                            statusMessage = if (stats != null || pins.isNotEmpty()) {
                                "Synced ${pins.size} pothole pins${stats?.let { " · ${it.potholes} total on server" }.orEmpty()}."
                            } else {
                                "Could not reach configured API — verify base URL or browse deargormint.com/map."
                            },
                        ),
                    )
                }
            }
            com.example.openobd.ui.toll.PaceGuardAction.UploadCurrentRideToDearGormint -> {
                val dg = _paceAdvisorState.value.dearGormint
                val inv = dg.currentInvoice ?: return
                viewModelScope.launch {
                    val repo = com.example.openobd.data.deargormint.DearGormintRepository.getInstance(getApplication())
                    _paceAdvisorState.value = _paceAdvisorState.value.copy(
                        dearGormint = _paceAdvisorState.value.dearGormint.copy(isSyncing = true),
                    )
                    val (_, msg) = repo.uploadAnonymousRideJolts(dg.config, inv, dg.rideSpots, settings.value.forceOfflineMode)
                    _paceAdvisorState.value = _paceAdvisorState.value.copy(
                        dearGormint = _paceAdvisorState.value.dearGormint.copy(isSyncing = false, statusMessage = msg),
                    )
                }
            }
            is com.example.openobd.ui.toll.PaceGuardAction.VerifyRemotePothole -> {
                val dg = _paceAdvisorState.value.dearGormint
                viewModelScope.launch {
                    val repo = com.example.openobd.data.deargormint.DearGormintRepository.getInstance(getApplication())
                    val newStatus = repo.verifyPotholeStatus(dg.config.apiBaseUrl, action.id, action.stillThere, settings.value.forceOfflineMode)
                    refreshDearGormintState(
                        if (newStatus != null) "Updated spot status → $newStatus."
                        else "Verification failed — check API connectivity.",
                    )
                }
            }
        }
    }

    private fun saveRecentPaceDestination(dest: com.example.openobd.domain.toll.PaceDestination) {
        val cur = settings.value.tollSessionState
        val deduped = (listOf(dest) + cur.recentDestinations.filterNot {
            it.name.equals(dest.name, ignoreCase = true) ||
                com.example.openobd.domain.toll.TollGeoUtils.haversineKm(it.lat, it.lon, dest.lat, dest.lon) < 0.1
        }).take(8)
        settingsRepository.updateTollSessionState(cur.copy(recentDestinations = deduped))
    }

    private fun analyzePaceRouteTo(dest: com.example.openobd.domain.toll.PaceDestination) {
        paceAnalyzeJob?.cancel()
        paceAnalyzeJob = viewModelScope.launch {
            analyzePaceRouteToInternal(dest)
        }
    }

    private suspend fun analyzePaceRouteToInternal(dest: com.example.openobd.domain.toll.PaceDestination) {
        val gps = gpsTracker.status.value
        val fix = gps.latestFix
        val curSession = settings.value.tollSessionState
        val originLat = fix?.latitude ?: curSession.lastLat
        val originLon = fix?.longitude ?: curSession.lastLon
        if (originLat == null || originLon == null || !com.example.openobd.domain.toll.TollGeoUtils.isValidCoord(originLat, originLon)) {
            _paceAdvisorState.value = _paceAdvisorState.value.copy(
                isAnalyzingRoute = false,
                analyzeProgressLabel = "",
                routeError = "Waiting for live GPS fix. Grant Location access or step outdoors, then tap Analyze again.",
            )
            return
        }

        _paceAdvisorState.value = _paceAdvisorState.value.copy(
            isAnalyzingRoute = true,
            analyzeProgressLabel = "Resolving current location…",
            routeError = null,
        )

        val originInfo = _paceAdvisorState.value.originInfo?.takeIf {
            com.example.openobd.domain.toll.TollGeoUtils.haversineKm(it.lat, it.lon, originLat, originLon) < 0.3
        } ?: com.example.openobd.data.location.OnlineRoadIntelligenceClient.reverseGeocode(
            context = getApplication(),
            lat = originLat,
            lon = originLon,
            forceOffline = settings.value.forceOfflineMode,
        ).also { resolved ->
            _paceAdvisorState.value = _paceAdvisorState.value.copy(originInfo = resolved)
        }

        val wantToll = _paceAdvisorState.value.preferTollRoads
        val rawRouteOptions = com.example.openobd.data.location.OnlineRoadIntelligenceClient.analyzeRoutesOnline(
            originName = originInfo.displayName,
            originLat = originLat,
            originLon = originLon,
            originIsLiveGps = fix != null,
            originCountryCode = originInfo.countryCode,
            destination = dest,
            safetyBufferSeconds = curSession.safetyBufferSeconds,
            forceOffline = settings.value.forceOfflineMode,
            preferTollRoads = wantToll,
            onProgress = { label ->
                _paceAdvisorState.value = _paceAdvisorState.value.copy(analyzeProgressLabel = label)
            },
        )

        val dgRepo = com.example.openobd.data.deargormint.DearGormintRepository.getInstance(getApplication())
        val resolver = dgRepo.resolver()
        val routeOptions = rawRouteOptions.map { opt ->
            val dominantHw = opt.segments.maxByOrNull { it.distanceKm }?.highwayClass ?: originInfo.highwayType.orEmpty()
            val enrichedGates = com.example.openobd.domain.deargormint.DearGormintTollEnricher.enrichTollGates(
                gates = opt.tollGates,
                resolver = resolver,
                fallbackHighwayClass = dominantHw,
                fallbackArea = originInfo.areaLabel,
                fallbackRegion = originInfo.regionLabel,
            )
            opt.copy(tollGates = enrichedGates)
        }

        val analysis = routeOptions.first()
        val hasTollOpt = routeOptions.any { it.hasTollRoad || it.expresswayCoveragePct >= 30 }
        val tollNotice = if (wantToll && !hasTollOpt) {
            "No toll/expressway route found for this trip — showing fastest available route."
        } else null
        val rideSpots = _paceAdvisorState.value.dearGormint.rideSpots
        val bumpStats = com.example.openobd.domain.deargormint.DearGormintTollEnricher.computeSectionBumpStats(
            analysis.tollGates,
            rideSpots,
        )
        val liveProg = com.example.openobd.domain.toll.RoadTimingAnalyzer.computeLiveNavProgress(
            lat = originLat,
            lon = originLon,
            liveSpeedKmh = fix?.speedKmh ?: 0.0,
            analysis = analysis,
        )
        val corridor = com.example.openobd.domain.toll.RoadTimingAnalyzer.toTollCorridor(analysis)
        _paceAdvisorState.value = _paceAdvisorState.value.copy(
            isAnalyzingRoute = false,
            analyzeProgressLabel = "",
            routeAnalysis = analysis,
            routeOptions = routeOptions,
            selectedRouteIndex = 0,
            liveNavProgress = liveProg,
            selectedLimiter = null,
            selectedTollGate = null,
            tollSectionBumpStats = bumpStats,
            tollPreferenceNotice = tollNotice,
            detailTab = com.example.openobd.domain.toll.PaceDetailTab.SUMMARY,
            routeError = null,
        )
        val updatedSession = settings.value.tollSessionState.copy(
            activeCorridor = corridor,
            isActive = false,
            gateACrossedAtMs = 0L,
            gpsDistanceDrivenKm = 0.0,
            lastLat = originLat,
            lastLon = originLon,
            trailPoints = emptyList(),
            lastRouteAnalysis = analysis,
        )
        settingsRepository.updateTollSessionState(updatedSession)
        val altTxt = if (routeOptions.size > 1) "${routeOptions.size} routes · " else ""
        _tollNotice.value = when {
            analysis.isOfflineFallback ->
                "Offline route estimate ready (${String.format(java.util.Locale.US, "%.1f", analysis.roadDistanceKm)} km)."
            "OSM Overpass" !in analysis.dataSources ->
                "${altTxt}Route ready (${String.format(java.util.Locale.US, "%.1f", analysis.roadDistanceKm)} km, nat'l rules) · Safe ETA ${com.example.openobd.domain.toll.TollTimeCheckEngine.formatDurationMmSs(analysis.timings.realisticSafePaceSec)}"
            else ->
                "${altTxt}Analyzed ${String.format(java.util.Locale.US, "%.1f", analysis.roadDistanceKm)} km · ${analysis.limiters.size} limiter(s) · Safe ETA ${com.example.openobd.domain.toll.TollTimeCheckEngine.formatDurationMmSs(analysis.timings.realisticSafePaceSec)}"
        }
        recomputeTollMetrics()
        com.example.openobd.data.location.TripTelemetryRecorderController.getInstance(getApplication())
            .updateRoadContext(
                roadName = _paceAdvisorState.value.liveRoadAhead.currentRoadName.ifBlank { originInfo.roadName.orEmpty() },
                highwayClass = _paceAdvisorState.value.liveRoadAhead.highwayClass.ifBlank { originInfo.highwayType.orEmpty() },
                speedLimitKmh = _paceAdvisorState.value.liveRoadAhead.speedLimitKmh,
                countryCode = originInfo.countryCode,
                routeAnalysis = analysis,
            )
    }

    private fun refreshLiveOriginAndRoad(force: Boolean) {
        val fix = gpsTracker.status.value.latestFix ?: return
        val lat = fix.latitude ?: return
        val lon = fix.longitude ?: return
        val nowMs = System.currentTimeMillis()
        val liveSpeed = fix.speedKmh.coerceAtLeast(_snapshot.value?.speedKmh ?: 0.0)
        val forceOffline = settings.value.forceOfflineMode

        val movedOriginKm = if (lastOriginGeocodeLat != null && lastOriginGeocodeLon != null) {
            com.example.openobd.domain.toll.TollGeoUtils.haversineKm(lastOriginGeocodeLat ?: lat, lastOriginGeocodeLon ?: lon, lat, lon)
        } else Double.MAX_VALUE
        if (force || movedOriginKm >= 0.25 || (nowMs - lastOriginGeocodeMs) >= 60_000L) {
            if (paceOriginJob?.isActive != true || force) {
                paceOriginJob?.cancel()
                lastOriginGeocodeLat = lat
                lastOriginGeocodeLon = lon
                lastOriginGeocodeMs = nowMs
                paceOriginJob = viewModelScope.launch {
                    _paceAdvisorState.value = _paceAdvisorState.value.copy(isResolvingOrigin = true)
                    val info = runCatching {
                        com.example.openobd.data.location.OnlineRoadIntelligenceClient.reverseGeocode(
                            context = getApplication(),
                            lat = lat,
                            lon = lon,
                            forceOffline = forceOffline,
                        )
                    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                        .getOrNull()
                    _paceAdvisorState.value = _paceAdvisorState.value.copy(
                        originInfo = info ?: _paceAdvisorState.value.originInfo,
                        isResolvingOrigin = false,
                    )
                }
            }
        }

        val movedAheadKm = if (lastLiveAheadLat != null && lastLiveAheadLon != null) {
            com.example.openobd.domain.toll.TollGeoUtils.haversineKm(lastLiveAheadLat ?: lat, lastLiveAheadLon ?: lon, lat, lon)
        } else Double.MAX_VALUE
        if (force || movedAheadKm >= 0.25 || (nowMs - lastLiveAheadMs) >= 20_000L) {
            if ((paceLiveRoadJob?.isActive != true || force) && !_paceAdvisorState.value.isAnalyzingRoute) {
                paceLiveRoadJob?.cancel()
                lastLiveAheadLat = lat
                lastLiveAheadLon = lon
                lastLiveAheadMs = nowMs
                paceLiveRoadJob = viewModelScope.launch {
                    _paceAdvisorState.value = _paceAdvisorState.value.copy(
                        liveRoadAhead = _paceAdvisorState.value.liveRoadAhead.copy(isLoading = true),
                    )
                    val curOrigin = _paceAdvisorState.value.originInfo
                    val ahead = runCatching {
                        com.example.openobd.data.location.OnlineRoadIntelligenceClient.fetchLiveRoadAhead(
                            lat = lat,
                            lon = lon,
                            countryCode = curOrigin?.countryCode,
                            liveSpeedKmh = liveSpeed,
                            originRoadName = curOrigin?.roadName,
                            originHighwayType = curOrigin?.highwayType,
                            originAreaLabel = curOrigin?.areaLabel.orEmpty(),
                            originRegionLabel = curOrigin?.regionLabel.orEmpty(),
                            forceOffline = forceOffline,
                        )
                    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                        .getOrNull()
                    if (ahead != null) {
                        _paceAdvisorState.value = _paceAdvisorState.value.copy(liveRoadAhead = ahead)
                        com.example.openobd.data.location.TripTelemetryRecorderController.getInstance(getApplication())
                            .updateRoadContext(
                                roadName = ahead.currentRoadName,
                                highwayClass = ahead.highwayClass,
                                speedLimitKmh = ahead.speedLimitKmh,
                                countryCode = curOrigin?.countryCode,
                                routeAnalysis = _paceAdvisorState.value.routeAnalysis,
                            )
                    } else {
                        _paceAdvisorState.value = _paceAdvisorState.value.copy(
                            liveRoadAhead = _paceAdvisorState.value.liveRoadAhead.copy(isLoading = false),
                        )
                    }
                }
            }
        }
    }

    fun dismissTollNotice() {
        _tollNotice.value = null
    }

    fun dismissTollTripSummary() {
        val current = settings.value.tollSessionState
        if (current.lastTripSummary != null) {
            settingsRepository.updateTollSessionState(current.copy(lastTripSummary = null))
            recomputeTollMetrics()
        }
    }

    fun selectTollCorridor(corridor: com.example.openobd.domain.toll.TollCorridor) {
        val current = settings.value.tollSessionState
        val isDifferent = current.activeCorridor.id != corridor.id
        val next = if (isDifferent) {
            tollEarlyWarnedForRun = false
            tollWrongDirWarnedForRun = false
            tollClearedNotifiedForRun = false
            current.copy(
                activeCorridor = corridor,
                isActive = false,
                gateACrossedAtMs = 0L,
                gpsDistanceDrivenKm = 0.0,
                maxSpeedRecordedKmh = 0.0,
                overLimitDurationSec = 0.0,
                totalPausedSec = 0.0,
                sampleCount = 0,
                lastAlertStage = "",
                trailPoints = emptyList(),
                lastRouteAnalysis = null,
            )
        } else {
            current.copy(activeCorridor = corridor)
        }
        if (isDifferent) {
            _paceAdvisorState.value = _paceAdvisorState.value.copy(
                routeAnalysis = null,
                routeOptions = emptyList(),
                selectedRouteIndex = 0,
                liveNavProgress = null,
                selectedLimiter = null,
            )
        }
        settingsRepository.updateTollSessionState(next)
        recomputeTollMetrics()
    }

    fun reverseActiveTollCorridor() {
        val current = settings.value.tollSessionState
        selectTollCorridor(current.activeCorridor.reverse())
        _tollNotice.value = "Corridor reversed: ${settings.value.tollSessionState.activeCorridor.gateA.name} → ${settings.value.tollSessionState.activeCorridor.gateB.name}."
    }

    fun startTollSessionAtGateA() {
        val current = settings.value.tollSessionState
        val err = current.activeCorridor.validate()
        if (err != null) {
            _tollNotice.value = err
            return
        }
        gpsTracker.refreshProviderFlags()
        if (gpsTracker.hasLocationPermission()) {
            gpsTracker.startTracking()
        }
        val nowMs = System.currentTimeMillis()
        val fix = gpsTracker.status.value.latestFix
        val initialTrail = if (fix?.latitude != null && fix.longitude != null) {
            listOf(
                com.example.openobd.domain.toll.TollTrailPoint(
                    lat = fix.latitude,
                    lon = fix.longitude,
                    speedKmh = fix.speedKmh,
                    timestampMs = nowMs,
                )
            )
        } else emptyList()
        tollEarlyWarnedForRun = false
        tollWrongDirWarnedForRun = false
        tollClearedNotifiedForRun = false
        val next = current.copy(
            isActive = true,
            gateACrossedAtMs = nowMs,
            lastLat = fix?.latitude,
            lastLon = fix?.longitude,
            lastFixAtMs = fix?.timestampMs ?: 0L,
            gpsDistanceDrivenKm = 0.0,
            maxSpeedRecordedKmh = fix?.speedKmh ?: 0.0,
            overLimitDurationSec = 0.0,
            totalPausedSec = 0.0,
            sampleCount = if (fix != null) 1 else 0,
            lastAlertStage = "",
            trailPoints = initialTrail,
            lastTripSummary = null,
        )
        settingsRepository.updateTollSessionState(next)
        tollLastPersistMs = nowMs
        _tollNotice.value = "Tracking started at ${next.activeCorridor.gateA.name}."
        recomputeTollMetrics()
        ensureTollTicker()
    }

    fun stopTollSession(completedByArrival: Boolean = false) {
        val current = settings.value.tollSessionState
        val metrics = _tollMetrics.value
        val nowMs = System.currentTimeMillis()
        val summary = if (current.isActive && (current.gpsDistanceDrivenKm >= 0.4 || (metrics?.elapsedSec ?: 0.0) >= 30.0)) {
            val elapsed = ((nowMs - current.gateACrossedAtMs).coerceAtLeast(0L)) / 1000.0
            val dist = metrics?.drivenDistanceKm?.coerceAtLeast(current.gpsDistanceDrivenKm) ?: current.gpsDistanceDrivenKm
            val minSafe = metrics?.minLegalTravelSec
                ?: ((current.activeCorridor.roadDistanceKm / current.activeCorridor.speedLimitKmh.coerceAtLeast(20.0)) * 3600.0 + current.safetyBufferSeconds)
            val avg = if (elapsed >= 5.0 && dist >= 0.05) (dist / (elapsed / 3600.0)).coerceIn(0.0, 350.0) else 0.0
            val within = if (completedByArrival) {
                elapsed >= minSafe - 1.0 && avg <= current.activeCorridor.speedLimitKmh + 0.5
            } else {
                avg <= current.activeCorridor.speedLimitKmh + 0.5
            }
            com.example.openobd.domain.toll.TollTripSummary(
                corridorName = current.activeCorridor.name,
                gateAName = current.activeCorridor.gateA.name,
                gateBName = current.activeCorridor.gateB.name,
                distanceKm = dist,
                elapsedSec = elapsed,
                minSafeTravelSec = minSafe,
                avgSpeedKmh = avg,
                speedLimitKmh = current.activeCorridor.speedLimitKmh,
                maxSpeedKmh = current.maxSpeedRecordedKmh,
                pausedSec = current.totalPausedSec,
                completedWithinLimit = within,
                completedAtMs = nowMs,
            )
        } else current.lastTripSummary

        tollLastStopAtMs = nowMs
        tollEarlyWarnedForRun = false
        tollWrongDirWarnedForRun = false
        tollClearedNotifiedForRun = false
        settingsRepository.updateTollSessionState(
            current.copy(
                isActive = false,
                trailPoints = emptyList(),
                lastAlertStage = "",
                lastTripSummary = summary,
            )
        )
        if (!_isTollMonitorOpen.value) {
            tollTickerJob?.cancel()
            tollTickerJob = null
        }
        stopGpsIfUnused()
        recomputeTollMetrics()
        if (completedByArrival && summary != null) {
            _tollNotice.value = if (summary.completedWithinLimit) {
                "Arrived at ${current.activeCorridor.gateB.name} — within safe corridor average!"
            } else {
                "Arrived at ${current.activeCorridor.gateB.name} ahead of minimum corridor window."
            }
            alertNotifier.notifyAlert(
                toneStyle = com.example.openobd.domain.alerts.AlertToneStyle.CHIME,
                audioEnabled = true,
                hapticEnabled = true,
                scope = viewModelScope,
            )
        }
    }

    fun saveCustomTollCorridor(corridor: com.example.openobd.domain.toll.TollCorridor): String? {
        val err = corridor.validate()
        if (err != null) return err
        val list = settings.value.customTollCorridors.toMutableList()
        val existingIdx = list.indexOfFirst { it.id == corridor.id }
        val normalized = corridor.copy(isCustom = true)
        if (existingIdx >= 0) {
            list[existingIdx] = normalized
        } else {
            list.add(0, normalized)
        }
        settingsRepository.updateCustomTollCorridors(list)
        selectTollCorridor(normalized)
        _tollNotice.value = "Saved custom corridor: ${normalized.name}."
        return null
    }

    fun deleteCustomTollCorridor(id: String) {
        val updated = settings.value.customTollCorridors.filterNot { it.id == id }
        settingsRepository.updateCustomTollCorridors(updated)
        if (settings.value.tollSessionState.activeCorridor.id.removeSuffix("-rev") == id) {
            selectTollCorridor(com.example.openobd.domain.toll.TollCorridorCatalog.defaultCorridor())
        }
    }

    fun updateTollSafetyBuffer(seconds: Int) {
        val safe = seconds.coerceIn(0, 600)
        val current = settings.value.tollSessionState
        val oldBuf = current.safetyBufferSeconds
        val updatedAnalysis = _paceAdvisorState.value.routeAnalysis?.let { a ->
            val delta = (safe - oldBuf).toLong()
            val nextReal = (a.timings.realisticSafePaceSec + delta).coerceAtLeast(a.timings.legalMinimumSec)
            val restStops = (nextReal / 7_200L).toInt().coerceAtLeast(0)
            val breakMin = restStops * 15
            val totalWithBreaks = nextReal + (breakMin * 60L)
            val nextCruise = if (nextReal > 0L) (a.roadDistanceKm / (nextReal / 3600.0)).coerceIn(15.0, a.effectiveAvgSpeedLimitKmh) else a.timings.suggestedCruiseKmh
            a.copy(
                timings = a.timings.copy(
                    realisticSafePaceSec = nextReal,
                    suggestedCruiseKmh = nextCruise,
                    recommendedRestStops = restStops,
                    restBreakMinutes = breakMin,
                    totalWithBreaksSec = totalWithBreaks,
                    etaWallClockEpochMs = System.currentTimeMillis() + totalWithBreaks * 1000L,
                ),
            )
        }
        if (updatedAnalysis != null) {
            val curOpts = _paceAdvisorState.value.routeOptions
            val selIdx = _paceAdvisorState.value.selectedRouteIndex
            val nextOpts = curOpts.mapIndexed { idx, r -> if (idx == selIdx) updatedAnalysis else r }
            _paceAdvisorState.value = _paceAdvisorState.value.copy(
                routeAnalysis = updatedAnalysis,
                routeOptions = if (nextOpts.isNotEmpty()) nextOpts else listOf(updatedAnalysis),
            )
        }
        settingsRepository.updateTollSessionState(
            current.copy(
                safetyBufferSeconds = safe,
                lastRouteAnalysis = updatedAnalysis ?: current.lastRouteAnalysis,
            ),
        )
        recomputeTollMetrics()
    }

    fun setTollAutoCrossGateA(enabled: Boolean) {
        val current = settings.value.tollSessionState
        settingsRepository.updateTollSessionState(current.copy(autoCrossGateA = enabled))
        recomputeTollMetrics()
    }

    fun updateTollCorridorOverrides(distanceKm: Double, speedLimitKmh: Double): String? {
        val current = settings.value.tollSessionState
        val updated = current.activeCorridor.copy(
            roadDistanceKm = distanceKm,
            speedLimitKmh = speedLimitKmh,
        )
        val err = updated.validate()
        if (err != null) return err
        settingsRepository.updateTollSessionState(current.copy(activeCorridor = updated))
        if (updated.isCustom) {
            val baseId = updated.id.removeSuffix("-rev")
            val customList = settings.value.customTollCorridors.map { c ->
                if (c.id == baseId) {
                    if (updated.id.endsWith("-rev")) c.copy(roadDistanceKm = distanceKm, speedLimitKmh = speedLimitKmh)
                    else updated
                } else c
            }
            settingsRepository.updateCustomTollCorridors(customList)
        }
        recomputeTollMetrics()
        return null
    }

    fun resolveTollGateLabel(lat: Double, lon: Double, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val label = com.example.openobd.data.location.GateGeocoderHelper.resolvePlaceLabel(
                getApplication(),
                lat,
                lon,
            )
            onResult(label)
        }
    }

    private fun ensureTollTicker() {
        if (tollTickerJob?.isActive == true) return
        tollTickerJob = viewModelScope.launch {
            while (_isTollMonitorOpen.value || settings.value.tollSessionState.isActive) {
                tickTollSession()
                delay(1_000L)
            }
        }
    }

    private fun tickTollSession() {
        val nowMs = System.currentTimeMillis()
        val gps = gpsTracker.status.value
        val fix = gps.latestFix
        val fixAgeMs = fix?.let { (nowMs - it.timestampMs).coerceAtLeast(0L) }
        val isFixFresh = fix != null && fixAgeMs != null && fixAgeMs <= com.example.openobd.domain.toll.TollTimeCheckEngine.GPS_STALE_MS
        val obdSpeed = _snapshot.value?.speedKmh
        val liveSpeed = when {
            isFixFresh -> fix.speedKmh
            obdSpeed != null -> obdSpeed
            fix != null -> fix.speedKmh
            else -> 0.0
        }

        var session = settings.value.tollSessionState

        // Refresh live road name, posted limit & upcoming limiters (throttled internally)
        if (_isTollMonitorOpen.value && fix != null) {
            refreshLiveOriginAndRoad(force = false)
        }
        val curAhead = _paceAdvisorState.value.liveRoadAhead
        val curAnalysis = _paceAdvisorState.value.routeAnalysis ?: session.lastRouteAnalysis
        val nextNavProgress = if (curAnalysis != null && fix?.latitude != null && fix.longitude != null) {
            com.example.openobd.domain.toll.RoadTimingAnalyzer.computeLiveNavProgress(
                lat = fix.latitude,
                lon = fix.longitude,
                liveSpeedKmh = liveSpeed,
                analysis = curAnalysis,
            )
        } else null
        if (curAhead.speedLimitKmh != null) {
            val (isOver, overBy) = com.example.openobd.domain.toll.RoadTimingAnalyzer.evaluateLiveOverspeed(
                curAhead.speedLimitKmh, liveSpeed,
            )
            if (isOver != curAhead.isOverCurrentLimit || kotlin.math.abs(overBy - curAhead.overspeedKmh) >= 0.5 || nextNavProgress != null) {
                _paceAdvisorState.value = _paceAdvisorState.value.copy(
                    liveRoadAhead = curAhead.copy(isOverCurrentLimit = isOver, overspeedKmh = overBy),
                    liveNavProgress = nextNavProgress ?: _paceAdvisorState.value.liveNavProgress,
                )
            }
        } else if (nextNavProgress != null) {
            _paceAdvisorState.value = _paceAdvisorState.value.copy(liveNavProgress = nextNavProgress)
        }

        // Auto-start when passing near Gate A with a fresh accurate fix (with 60s cooldown after stop)
        if (!session.isActive && session.autoCrossGateA && isFixFresh && fix.latitude != null && fix.longitude != null &&
            fix.accuracyM <= 35f && (nowMs - tollLastStopAtMs) > 60_000L
        ) {
            val distA = com.example.openobd.domain.toll.TollGeoUtils.haversineKm(
                fix.latitude, fix.longitude,
                session.activeCorridor.gateA.lat, session.activeCorridor.gateA.lon,
            )
            if (distA <= com.example.openobd.domain.toll.TollTimeCheckEngine.GATE_A_AUTO_RADIUS_KM) {
                startTollSessionAtGateA()
                return
            }
        }

        if (session.isActive) {
            var updated = session
            // Track paused / rest-stop time when nearly stationary
            if (liveSpeed < 3.0) {
                updated = updated.copy(totalPausedSec = updated.totalPausedSec + 1.0)
            }
            if (liveSpeed > updated.maxSpeedRecordedKmh && liveSpeed < 350.0) {
                updated = updated.copy(maxSpeedRecordedKmh = liveSpeed)
            }
            if (liveSpeed > updated.activeCorridor.speedLimitKmh + 1.0) {
                updated = updated.copy(overLimitDurationSec = updated.overLimitDurationSec + 1.0)
            }

            // Accumulate filtered GPS distance and breadcrumb trail when new hardware fix arrives
            if (isFixFresh && fix.latitude != null && fix.longitude != null &&
                fix.timestampMs > session.lastFixAtMs && fix.accuracyM <= 65f
            ) {
                val prevLat = session.lastLat
                val prevLon = session.lastLon
                val stepKm = if (prevLat != null && prevLon != null) {
                    com.example.openobd.domain.toll.TollGeoUtils.haversineKm(prevLat, prevLon, fix.latitude, fix.longitude)
                } else 0.0
                val isValidStep = stepKm in 0.008..0.5
                val nextDriven = if (isValidStep) updated.gpsDistanceDrivenKm + stepKm else updated.gpsDistanceDrivenKm

                val lastTrail = updated.trailPoints.lastOrNull()
                val shouldAppendTrail = lastTrail == null ||
                    (fix.timestampMs - lastTrail.timestampMs) >= 5_000L ||
                    com.example.openobd.domain.toll.TollGeoUtils.haversineKm(
                        lastTrail.lat, lastTrail.lon, fix.latitude, fix.longitude
                    ) >= 0.08
                val nextTrail = if (shouldAppendTrail) {
                    (updated.trailPoints + com.example.openobd.domain.toll.TollTrailPoint(
                        lat = fix.latitude,
                        lon = fix.longitude,
                        speedKmh = liveSpeed,
                        timestampMs = fix.timestampMs,
                        limitKmh = curAhead.speedLimitKmh ?: nextNavProgress?.currentSegmentLimitKmh,
                    )).takeLast(120)
                } else updated.trailPoints

                updated = updated.copy(
                    lastLat = if (prevLat == null || isValidStep) fix.latitude else prevLat,
                    lastLon = if (prevLon == null || isValidStep) fix.longitude else prevLon,
                    lastFixAtMs = fix.timestampMs,
                    gpsDistanceDrivenKm = nextDriven,
                    sampleCount = updated.sampleCount + 1,
                    trailPoints = nextTrail,
                )
            }

            session = updated
            if ((nowMs - tollLastPersistMs) >= 10_000L) {
                settingsRepository.updateTollSessionState(session)
                tollLastPersistMs = nowMs
            } else {
                // Keep metrics accurate between periodic disk writes
                val metrics = computeTollMetricsInternal(session, gps, fix, fixAgeMs, liveSpeed, obdSpeed, nowMs)
                _tollMetrics.value = metrics
                handleTollAlertsAndArrival(session, metrics, nowMs)
                return
            }
        }

        val metrics = computeTollMetricsInternal(session, gps, fix, fixAgeMs, liveSpeed, obdSpeed, nowMs)
        _tollMetrics.value = metrics
        if (session.isActive) {
            handleTollAlertsAndArrival(session, metrics, nowMs)
        }
    }

    private fun handleTollAlertsAndArrival(
        session: com.example.openobd.domain.toll.TollSessionState,
        metrics: com.example.openobd.domain.toll.TollTimeCheckMetrics,
        nowMs: Long,
    ) {
        // Automatic arrival completion when reaching Gate B plaza after driving most of the corridor
        val minDrivenForArrival = session.activeCorridor.roadDistanceKm * 0.65
        if (metrics.isAtGateB && metrics.drivenDistanceKm >= minDrivenForArrival && metrics.elapsedSec >= 30.0) {
            stopTollSession(completedByArrival = true)
            return
        }
        if (metrics.status == com.example.openobd.domain.toll.TollWaitStatus.WRONG_DIRECTION && !tollWrongDirWarnedForRun) {
            tollWrongDirWarnedForRun = true
            _tollNotice.value = "Heading away from ${session.activeCorridor.gateB.name} — tap Reverse A↔B if returning."
            alertNotifier.notifyAlert(
                toneStyle = com.example.openobd.domain.alerts.AlertToneStyle.BEEP,
                audioEnabled = true,
                hapticEnabled = true,
                scope = viewModelScope,
            )
        }
        if (metrics.isApproachingGateB && metrics.waitBeforeCrossingSec > 30L && !tollEarlyWarnedForRun) {
            tollEarlyWarnedForRun = true
            _tollNotice.value = "Approaching ${session.activeCorridor.gateB.name} early — rest ~${com.example.openobd.domain.toll.TollTimeCheckEngine.formatDurationMmSs(metrics.waitBeforeCrossingSec)} before exit."
            alertNotifier.notifyAlert(
                toneStyle = com.example.openobd.domain.alerts.AlertToneStyle.BEEP,
                audioEnabled = true,
                hapticEnabled = true,
                scope = viewModelScope,
            )
        }
        if (metrics.status == com.example.openobd.domain.toll.TollWaitStatus.LEGAL_TO_CROSS_NOW && !tollClearedNotifiedForRun) {
            tollClearedNotifiedForRun = true
            _tollNotice.value = "Minimum corridor travel time completed — clear to exit ${session.activeCorridor.gateB.name}."
            alertNotifier.notifyAlert(
                toneStyle = com.example.openobd.domain.alerts.AlertToneStyle.CHIME,
                audioEnabled = true,
                hapticEnabled = true,
                scope = viewModelScope,
            )
            // Persist cleared state right away
            if ((nowMs - tollLastPersistMs) > 2_000L) {
                settingsRepository.updateTollSessionState(session.copy(lastAlertStage = "CLEARED"))
                tollLastPersistMs = nowMs
            }
        }
    }

    private fun computeTollMetricsInternal(
        session: com.example.openobd.domain.toll.TollSessionState,
        gps: GpsTrackerStatus,
        fix: com.example.openobd.domain.drag.GpsSpeedFix?,
        fixAgeMs: Long?,
        liveSpeed: Double,
        obdSpeed: Double?,
        nowMs: Long,
    ): com.example.openobd.domain.toll.TollTimeCheckMetrics {
        val isFixFresh = fix != null && fixAgeMs != null && fixAgeMs <= com.example.openobd.domain.toll.TollTimeCheckEngine.GPS_STALE_MS
        return com.example.openobd.domain.toll.TollTimeCheckEngine.computeMetrics(
            session = session,
            liveLat = fix?.latitude ?: session.lastLat,
            liveLon = fix?.longitude ?: session.lastLon,
            liveSpeedKmh = liveSpeed,
            nowMs = nowMs,
            gpsSpeedKmh = fix?.speedKmh,
            obdSpeedKmh = obdSpeed,
            gpsAccuracyM = fix?.accuracyM,
            gpsFixAgeMs = fixAgeMs,
            gpsProviderSource = gps.providerSource,
            gpsIsMock = gps.isMockLocation,
            liveBearingDeg = gps.lastBearingDeg,
            hasLocationPermission = gps.hasPermission,
            isLocationProviderEnabled = gps.isProviderEnabled,
        )
    }

    private fun recomputeTollMetrics() {
        val nowMs = System.currentTimeMillis()
        val gps = gpsTracker.status.value
        val fix = gps.latestFix
        val fixAgeMs = fix?.let { (nowMs - it.timestampMs).coerceAtLeast(0L) }
        val isFixFresh = fix != null && fixAgeMs != null && fixAgeMs <= com.example.openobd.domain.toll.TollTimeCheckEngine.GPS_STALE_MS
        val obdSpeed = _snapshot.value?.speedKmh
        val liveSpeed = when {
            isFixFresh -> fix.speedKmh
            obdSpeed != null -> obdSpeed
            fix != null -> fix.speedKmh
            else -> 0.0
        }
        _tollMetrics.value = computeTollMetricsInternal(
            settings.value.tollSessionState,
            gps,
            fix,
            fixAgeMs,
            liveSpeed,
            obdSpeed,
            nowMs,
        )
    }

    // --- G-Force Accelerometer Visualization Gauge ---
    fun openGForceScreen() {
        _isGForceOpen.value = true
        if (!_gForceUiState.value.isSimulating) {
            gForceTracker.start()
        }
    }

    fun closeGForceScreen() {
        _isGForceOpen.value = false
        gForceSimJob?.cancel()
        gForceSimJob = null
        _gForceUiState.value = _gForceUiState.value.copy(isSimulating = false, isLive = false)
        if (!_isPerfHubOpen.value) {
            gForceTracker.stop()
        }
    }

    fun setGForceRange(range: com.example.openobd.domain.gforce.GForceRange) {
        _gForceUiState.value = _gForceUiState.value.copy(range = range)
    }

    fun setGForceMountMode(mode: com.example.openobd.domain.gforce.GForceMountMode) {
        gForceProcessor.setMountMode(mode)
        _gForceUiState.value = _gForceUiState.value.copy(
            mountMode = mode,
            calibration = gForceProcessor.getCalibration(),
        )
    }

    fun setGForceFilterMode(mode: com.example.openobd.domain.gforce.GForceFilterMode) {
        gForceProcessor.setFilterMode(mode)
        _gForceUiState.value = _gForceUiState.value.copy(filterMode = mode)
    }

    fun toggleGForcePeakPolygon() {
        _gForceUiState.value = _gForceUiState.value.copy(showPeakPolygon = !_gForceUiState.value.showPeakPolygon)
    }

    fun toggleGForceInvertLateral() {
        val next = !_gForceUiState.value.invertLateralAxis
        gForceProcessor.setInvertLateral(next)
        _gForceUiState.value = _gForceUiState.value.copy(invertLateralAxis = next)
    }

    fun calibrateGForceZero() {
        val cal = gForceProcessor.calibrateZero()
        _gForceUiState.value = _gForceUiState.value.copy(
            calibration = cal,
            currentLateralG = 0f,
            currentLongitudinalG = 0f,
            currentCombinedG = 0f,
            maneuver = com.example.openobd.domain.gforce.DrivingManeuver.CRUISE,
        )
        showUiMessage("G-force sensor zeroed at current mount angle.")
    }

    fun resetGForcePeaks() {
        gForceProcessor.resetPeaks()
        gForceLogBuffer.reset()
        _gForceLogCount.value = 0
        _gForceUiState.value = _gForceUiState.value.copy(
            peaks = gForceProcessor.getPeaks(),
            trail = emptyList(),
            waveform = emptyList(),
        )
    }

    fun toggleGForceSimulation() {
        if (gForceSimJob?.isActive == true) {
            gForceSimJob?.cancel()
            gForceSimJob = null
            _gForceUiState.value = _gForceUiState.value.copy(isSimulating = false)
            if (_isGForceOpen.value || _isPerfHubOpen.value) gForceTracker.start()
            return
        }
        if (rejectSimIfRealVehicleConnected("G-Force")) return
        gForceTracker.stop()
        _gForceUiState.value = _gForceUiState.value.copy(
            isSimulating = true,
            isLive = false,
            sampleRateHz = 25f,
        )
        gForceSimJob = viewModelScope.launch {
            var tick = 0
            while (isActive) {
                val t = tick * 0.04
                // Synthetic spirited cornering, trail braking, and launch exit loop
                val phase = (t % 12.0)
                val (lat, lon) = when {
                    phase < 2.2 -> {
                        val p = phase / 2.2
                        0.08 * kotlin.math.sin(p * Math.PI) to 0.72 * kotlin.math.sin(p * Math.PI)
                    }
                    phase < 4.5 -> {
                        val p = (phase - 2.2) / 2.3
                        (-0.65 * kotlin.math.sin(p * Math.PI)) to (-0.88 * kotlin.math.sin(p * Math.PI * 0.9))
                    }
                    phase < 7.2 -> {
                        val p = (phase - 4.5) / 2.7
                        (-0.98 * kotlin.math.sin(p * Math.PI)) to (0.18 * kotlin.math.sin(p * Math.PI))
                    }
                    phase < 9.8 -> {
                        val p = (phase - 7.2) / 2.6
                        (0.92 * kotlin.math.sin(p * Math.PI)) to (-0.52 * kotlin.math.cos(p * Math.PI))
                    }
                    else -> {
                        val p = (phase - 9.8) / 2.2
                        (0.12 * kotlin.math.sin(p * Math.PI)) to (0.45 * kotlin.math.sin(p * Math.PI))
                    }
                }
                val sample = gForceProcessor.ingestCalibratedG(
                    rawLateralG = lat.toFloat(),
                    rawLongitudinalG = lon.toFloat(),
                    timestampMs = System.currentTimeMillis(),
                )
                publishGForceSample(sample, 25f)
                tick++
                delay(40L)
            }
        }
    }

    private fun publishGForceSample(sample: com.example.openobd.domain.gforce.GForceSample, hz: Float) {
        _gForceLogCount.value = gForceLogBuffer.ingest(sample)
        val maneuver = com.example.openobd.domain.gforce.GForceProcessor.classifyManeuver(
            sample.lateralG,
            sample.longitudinalG,
        )
        _gForceUiState.value = _gForceUiState.value.copy(
            currentLateralG = sample.lateralG,
            currentLongitudinalG = sample.longitudinalG,
            currentCombinedG = sample.combinedG,
            maneuver = maneuver,
            peaks = gForceProcessor.getPeaks(),
            trail = gForceProcessor.trailSnapshot(),
            waveform = gForceProcessor.waveformSnapshot(),
            sampleRateHz = hz,
        )
    }

    // --- EGT Live Telemetry Monitor & Turbine Efficiency Calculator ---
    fun openEgtScreen() {
        _isEgtScreenOpen.value = true
        val connected = _connectionState.value.state == ConnectionState.CONNECTED
        _egtUiState.value = _egtUiState.value.copy(isObdConnected = connected)
        val snap = _snapshot.value
        if (connected && snap != null && !_egtUiState.value.isSimulating) {
            val cur = _egtUiState.value
            val sample = egtCalculator.calculate(
                snapshot = snap,
                bundle = cur.sensorBundle,
                fuelType = cur.fuelType,
                config = cur.turbineConfig,
                isSimulation = false,
            )
            _egtUiState.value = cur.copy(
                latest = sample,
                history = egtCalculator.historySnapshot(),
                peaks = egtCalculator.peakSummary(),
            )
        }
    }

    fun closeEgtScreen() {
        _isEgtScreenOpen.value = false
        egtSimJob?.cancel()
        egtSimJob = null
        _egtUiState.value = _egtUiState.value.copy(isSimulating = false)
    }

    // --- One-Window Adaptive Drive Cockpit ---
    fun openCockpitScreen() {
        _isCockpitOpen.value = true
    }

    fun closeCockpitScreen() {
        _isCockpitOpen.value = false
    }

    // --- Electrical Wiring Check, Bus Mapping & Open-Source Diagram Collage ---
    fun openWiringScreen() {
        _isWiringScreenOpen.value = true
        if (!wiringBoardLoaded) {
            wiringBoardLoaded = true
            viewModelScope.launch {
                val board = wiringRepository.loadBoard()
                _wiringUiState.value = _wiringUiState.value.copy(
                    savedDiagrams = board.savedDiagrams,
                    dmmValues = board.dmmValues,
                    continuity = board.continuity,
                )
            }
        }
    }

    fun closeWiringScreen() {
        _isWiringScreenOpen.value = false
    }

    fun searchWiringDiagrams(query: String) {
        val cleaned = query.trim().ifBlank { "OBD2 pinout diagram" }
        _wiringUiState.value = _wiringUiState.value.copy(
            searchQuery = cleaned,
            isSearching = true,
            searchError = null,
        )
        viewModelScope.launch {
            wiringRepository.searchOpenSourceDiagrams(cleaned)
                .onSuccess { results ->
                    _wiringUiState.value = _wiringUiState.value.copy(
                        isSearching = false,
                        searchResults = results,
                        searchError = null,
                    )
                }
                .onFailure { err ->
                    _wiringUiState.value = _wiringUiState.value.copy(
                        isSearching = false,
                        searchError = err.message ?: "Unable to reach Wikimedia Commons.",
                    )
                }
        }
    }

    fun saveWiringSearchResult(
        result: com.example.openobd.domain.wiring.WiringSearchResult,
        tag: com.example.openobd.domain.wiring.WiringCircuitTag,
    ) {
        viewModelScope.launch {
            val item = com.example.openobd.domain.wiring.WiringDiagramItem(
                id = java.util.UUID.randomUUID().toString(),
                title = result.title,
                uriOrUrl = result.imageUrl,
                thumbnailUrl = result.thumbnailUrl,
                sourceName = "Wikimedia Commons",
                license = result.license,
                attribution = result.author,
                circuitTag = tag,
                note = result.description,
                isRemote = true,
            )
            val updated = wiringRepository.saveDiagram(item)
            _wiringUiState.value = _wiringUiState.value.copy(savedDiagrams = updated)
            _uiMessages.tryEmit("Saved \"${result.title}\" to Diagram Collage")
        }
    }

    fun importWiringImages(
        uris: List<Uri>,
        tag: com.example.openobd.domain.wiring.WiringCircuitTag,
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val updated = wiringRepository.importLocalImages(uris, tag)
            _wiringUiState.value = _wiringUiState.value.copy(savedDiagrams = updated)
            _uiMessages.tryEmit("Added ${uris.size} photo(s) to Diagram Collage")
        }
    }

    fun removeWiringDiagram(id: String) {
        viewModelScope.launch {
            val updated = wiringRepository.removeDiagram(id)
            _wiringUiState.value = _wiringUiState.value.copy(savedDiagrams = updated)
        }
    }

    fun saveWiringDmmValue(stepId: String, value: Double?) {
        viewModelScope.launch {
            val updated = wiringRepository.saveDmmValue(stepId, value)
            _wiringUiState.value = _wiringUiState.value.copy(dmmValues = updated)
        }
    }

    fun setContinuityScenario(scenario: com.example.openobd.domain.wiring.ContinuityTestScenario) {
        val next = _wiringUiState.value.continuity.copy(activeScenarioId = scenario.id)
        _wiringUiState.value = _wiringUiState.value.copy(continuity = next)
        viewModelScope.launch { wiringRepository.saveContinuityState(next) }
    }

    fun saveContinuityStepReading(stepId: String, value: Double?) {
        val cur = _wiringUiState.value.continuity
        val updatedReadings = cur.stepReadings.toMutableMap().apply {
            if (value == null) remove(stepId) else put(stepId, value)
        }
        val updatedCompleted = if (value != null) {
            (cur.completedStepIds + stepId).distinct()
        } else {
            cur.completedStepIds.filterNot { it == stepId }
        }
        val next = cur.copy(stepReadings = updatedReadings, completedStepIds = updatedCompleted)
        _wiringUiState.value = _wiringUiState.value.copy(continuity = next)
        viewModelScope.launch { wiringRepository.saveContinuityState(next) }
    }

    fun saveContinuityBranchReading(sensorName: String, value: Double?) {
        val cur = _wiringUiState.value.continuity
        val updatedBranches = cur.branchReadings.toMutableMap().apply {
            if (value == null) remove(sensorName) else put(sensorName, value)
        }
        val next = cur.copy(branchReadings = updatedBranches)
        _wiringUiState.value = _wiringUiState.value.copy(continuity = next)
        viewModelScope.launch { wiringRepository.saveContinuityState(next) }
    }

    fun resetContinuityScenario(scenario: com.example.openobd.domain.wiring.ContinuityTestScenario) {
        val cur = _wiringUiState.value.continuity
        val scenarioStepIds = com.example.openobd.domain.wiring.ContinuityTestEngine
            .stepsFor(scenario)
            .map { it.id }
            .toSet()
        val next = cur.copy(
            stepReadings = cur.stepReadings.filterKeys { it !in scenarioStepIds },
            completedStepIds = cur.completedStepIds.filterNot { it in scenarioStepIds },
            branchReadings = if (scenario == com.example.openobd.domain.wiring.ContinuityTestScenario.SENSOR_REF_5V) {
                emptyMap()
            } else {
                cur.branchReadings
            },
        )
        _wiringUiState.value = _wiringUiState.value.copy(continuity = next)
        viewModelScope.launch { wiringRepository.saveContinuityState(next) }
        _uiMessages.tryEmit("Reset ${scenario.shortLabel} readings")
    }

    // --- Vehicle Noise & Multi-Microphone Acoustic Diagnostic Analyzer ---
    fun openAcousticScreen() {
        _isAcousticOpen.value = true
        acousticManager.refreshDevices()
        _acousticUiState.value = _acousticUiState.value.copy(
            hasMicPermission = acousticManager.hasRecordPermission(),
            availableMics = acousticManager.devices.value,
        )
    }

    fun openCarXRay(initialPart: com.example.openobd.domain.car3d.Car3dPartId? = null) {
        _isCarXRayOpen.value = true
        if (initialPart != null) _selectedCar3dPartId.value = initialPart
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { obdexRepository.ensureLoaded() }
        }
        acousticManager.refreshDevices()
        _acousticUiState.value = _acousticUiState.value.copy(
            hasMicPermission = acousticManager.hasRecordPermission(),
            availableMics = acousticManager.devices.value,
        )
        if (_alwaysOnNoiseMapping.value && acousticManager.hasRecordPermission() && !_acousticUiState.value.isCapturing && !_acousticUiState.value.isSimulating) {
            startAcousticCapture()
        }
        // Hydrate Caruspex engine code/spec text whenever the vehicle identity changes
        val vinStr = _ecuInfo.value?.vinInfo?.vin?.takeIf { it.isNotBlank() } ?: vehicleProfile.value.vin
        val label = _detectedVehicle.value.displayTitle.takeUnless { it == "Undetected Vehicle" }
            ?: vehicleProfile.value.displayTitle().takeIf { it != "Vehicle not set" }
            ?: ""
        val hydrateKey = "$vinStr|$label|${_detectedVehicle.value.fuelType.name}"
        if (hydrateKey != lastCar3dHydrateKey || _car3dCaruspexEngineText.value.isBlank()) {
            lastCar3dHydrateKey = hydrateKey
            _car3dCaruspexEngineText.value = ""
            if (vinStr.length >= 3 || label.isNotBlank()) {
                viewModelScope.launch(Dispatchers.IO) {
                    val isDiesel = _detectedVehicle.value.fuelType.isCompressionIgnition
                    val fromVin = if (vinStr.length >= 3) {
                        runCatching { caruspexRepository.decodeVin(vinStr).matchedGeneration?.engines }.getOrNull()
                    } else null
                    val eng = fromVin ?: if (label.isNotBlank()) {
                        runCatching { caruspexRepository.searchGenerations(label, limit = 1).firstOrNull()?.engines }.getOrNull()
                    } else null
                    val picked = eng?.let {
                        if (isDiesel) it.diesel.ifBlank { it.petrol } else it.petrol.ifBlank { it.diesel }
                    }.orEmpty()
                    if (picked.isNotBlank() && lastCar3dHydrateKey == hydrateKey) {
                        _car3dCaruspexEngineText.value = picked
                    }
                }
            }
        }
    }

    fun closeCarXRay() {
        _isCarXRayOpen.value = false
    }

    fun openFogVision() {
        _isFogVisionOpen.value = true
    }

    fun closeFogVision() {
        _isFogVisionOpen.value = false
    }

    fun selectFogVisionPreset(preset: com.example.openobd.domain.fogvision.FogVisionPreset) {
        val current = settingsRepository.settings.value.fogVisionConfig
        val nextParams = preset.defaultParams ?: current.params
        settingsRepository.updateFogVisionConfig(
            current.copy(preset = preset, params = nextParams),
        )
    }

    fun updateFogVisionParam(key: String, value: Float) {
        val current = settingsRepository.settings.value.fogVisionConfig
        settingsRepository.updateFogVisionConfig(
            current.copy(
                preset = com.example.openobd.domain.fogvision.FogVisionPreset.CUSTOM,
                params = current.params.withParam(key, value),
            ),
        )
    }

    fun updateFogVisionSplit(split: Float) {
        val current = settingsRepository.settings.value.fogVisionConfig
        settingsRepository.updateFogVisionConfig(
            current.copy(split = com.example.openobd.domain.fogvision.FogVisionMath.clampSplit(split)),
        )
    }

    fun toggleFogVisionObdHud() {
        val current = settingsRepository.settings.value.fogVisionConfig
        settingsRepository.updateFogVisionConfig(
            current.copy(showObdHudOverlay = !current.showObdHudOverlay),
        )
    }

    fun resetFogVisionParams() {
        val current = settingsRepository.settings.value.fogVisionConfig
        val defaultPreset = com.example.openobd.domain.fogvision.FogVisionPreset.DENSE_FOG
        settingsRepository.updateFogVisionConfig(
            current.copy(
                preset = defaultPreset,
                params = defaultPreset.defaultParams ?: com.example.openobd.domain.fogvision.FogVisionParams.DEFAULT,
                split = 0.5f,
            ),
        )
    }

    fun updateFogVisionMount(mount: com.example.openobd.domain.fogvision.FogVisionMountTransform) {
        val current = settingsRepository.settings.value.fogVisionConfig
        settingsRepository.updateFogVisionConfig(current.copy(mountTransform = mount.normalized()))
    }

    fun selectFogVisionCameraId(cameraId: String?) {
        val current = settingsRepository.settings.value.fogVisionConfig
        settingsRepository.updateFogVisionConfig(current.copy(preferredCameraId = cameraId))
    }

    fun saveFogVisionWifiCamera(profile: com.example.openobd.domain.fogvision.WifiCameraProfile) {
        val current = settingsRepository.settings.value.fogVisionConfig
        val updated = (listOf(profile) + current.savedWifiCameras.filterNot { it.id == profile.id }).take(12)
        settingsRepository.updateFogVisionConfig(
            current.copy(savedWifiCameras = updated, lastWifiCameraId = profile.id),
        )
    }

    fun deleteFogVisionWifiCamera(id: String) {
        val current = settingsRepository.settings.value.fogVisionConfig
        val updated = current.savedWifiCameras.filterNot { it.id == id }
        val nextLast = if (current.lastWifiCameraId == id) updated.firstOrNull()?.id else current.lastWifiCameraId
        settingsRepository.updateFogVisionConfig(
            current.copy(savedWifiCameras = updated, lastWifiCameraId = nextLast),
        )
    }

    fun selectFogVisionWifiCamera(id: String?) {
        val current = settingsRepository.settings.value.fogVisionConfig
        settingsRepository.updateFogVisionConfig(current.copy(lastWifiCameraId = id))
    }

    // --- Crankshaft-inspired Android Auto Head Unit ---
    fun openAndroidAuto() {
        _isAndroidAutoOpen.value = true
        androidAutoController.refreshUsbPhones()
        androidAutoController.updateDayNightState()
        syncAndroidAutoSensors()
    }

    fun closeAndroidAuto() {
        _isAndroidAutoOpen.value = false
    }

    fun updateAndroidAutoConfig(config: com.example.openobd.domain.androidauto.AndroidAutoConfig) {
        settingsRepository.updateAndroidAutoConfig(config)
        androidAutoController.updateDayNightState()
    }

    fun syncAndroidAutoSensors() {
        val snap = _snapshot.value
        val fix = gpsStatus.value.latestFix
        val conn = _connectionState.value
        val isRealConnected = conn.state == ConnectionState.CONNECTED
        androidAutoController.updateSensorSnapshot(
            com.example.openobd.domain.androidauto.AaSensorSnapshot(
                speedKmh = snap?.speedKmh ?: fix?.speedKmh,
                rpm = snap?.rpm,
                ambientTempC = snap?.intakeAirTempC,
                parkingBrake = (snap?.speedKmh ?: fix?.speedKmh ?: 0.0) < 1.0 && isRealConnected,
                gearCode = if ((snap?.speedKmh ?: fix?.speedKmh ?: 0.0) < 1.0) {
                    com.example.openobd.domain.androidauto.AapConstants.GEAR_PARK
                } else {
                    com.example.openobd.domain.androidauto.AapConstants.GEAR_DRIVE
                },
                drivingStatus = if ((snap?.speedKmh ?: fix?.speedKmh ?: 0.0) > 10.0) {
                    com.example.openobd.domain.androidauto.AapConstants.DRIVE_STATUS_NO_VIDEO
                } else {
                    com.example.openobd.domain.androidauto.AapConstants.DRIVE_STATUS_UNRESTRICTED
                },
                latitude = fix?.latitude,
                longitude = fix?.longitude,
                accuracyM = fix?.accuracyM,
                altitudeM = fix?.altitudeM,
                obdConnected = isRealConnected,
                sourceLabel = if (isRealConnected) {
                    conn.activeDevice?.name ?: "Live OBD"
                } else if (fix != null) {
                    "GPS only"
                } else {
                    "No live vehicle"
                },
            ),
        )
    }

    // --- Open-Mechanic (MIT) & OBDium (GPL-3.0) Offline Unified Dataset ---
    fun openMechObdium(initialQuery: String = "") {
        _mechObdiumInitialQuery.value = initialQuery.trim()
        _isMechObdiumOpen.value = true
        viewModelScope.launch {
            mechObdiumRepository.ensureLoaded()
            _mechObdiumStats.value = mechObdiumRepository.stats()
        }
    }

    fun closeMechObdium() {
        _isMechObdiumOpen.value = false
    }

    fun importAllObdiumModelPids() {
        viewModelScope.launch {
            mechObdiumRepository.ensureLoaded()
            val all = mechObdiumRepository.getAllModelPids()
            val existingCmds = customPids.value.map { it.normalizedCommand }.toMutableSet()
            var saved = 0
            for (pid in all) {
                val def = com.example.openobd.domain.mechobdium.OpenMechanicObdiumSyncEngine.toCustomPidDefinition(pid)
                if (existingCmds.add(def.normalizedCommand) &&
                    com.example.openobd.domain.obd.CustomPidProtocolParser.validate(def).isEmpty()
                ) {
                    runCatching { repository.saveCustomPid(def) }.onSuccess { saved++ }
                }
            }
            _uiMessages.tryEmit(
                if (saved > 0) "Synced $saved new OBDium GME PID(s) into Custom PIDs."
                else "All ${all.size} OBDium GME PIDs are already synced."
            )
        }
    }

    fun importObdiumModelPid(pid: com.example.openobd.domain.mechobdium.ObdiumModelPid) {
        viewModelScope.launch {
            val def = com.example.openobd.domain.mechobdium.OpenMechanicObdiumSyncEngine.toCustomPidDefinition(pid)
            val errors = com.example.openobd.domain.obd.CustomPidProtocolParser.validate(def)
            if (errors.isNotEmpty()) {
                _uiMessages.tryEmit("Invalid PID ${pid.pid}: ${errors.first()}")
                return@launch
            }
            runCatching { repository.saveCustomPid(def) }
                .onSuccess { _uiMessages.tryEmit("Added ${pid.pid} (${pid.description}) to Custom PIDs.") }
                .onFailure { _uiMessages.tryEmit("Failed to add ${pid.pid}: ${it.message}") }
        }
    }

    // --- NHTSA vPIC API (Free Gov VIN/WMI) & iFixit API 2.0 Repair Guides ---
    fun openVpicGuides() {
        _isVpicGuidesOpen.value = true
        viewModelScope.launch {
            val cachedVins = nhtsaVpicRepository.listCachedVins()
            val dbStatus = nhtsaVpicRepository.offlineDbStatus()
            val cachedGuides = repairGuideRepository.listCachedGuides()
            _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(
                cachedVins = cachedVins,
                offlineDbStatus = dbStatus,
                cachedGuides = cachedGuides,
            )
        }
    }

    fun closeVpicGuides() {
        _isVpicGuidesOpen.value = false
    }

    fun decodeVpicVin(rawVin: String, forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(isLoadingVin = true, vinError = null)
            nhtsaVpicRepository.decodeVin(rawVin, forceRefresh).fold(
                onSuccess = { res ->
                    _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(
                        isLoadingVin = false,
                        vinResult = res,
                        cachedVins = nhtsaVpicRepository.listCachedVins(),
                    )
                },
                onFailure = { err ->
                    _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(
                        isLoadingVin = false,
                        vinError = err.message ?: "VIN decode failed",
                    )
                },
            )
        }
    }

    fun decodeVpicWmi(rawWmi: String) {
        viewModelScope.launch {
            _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(isLoadingVin = true, vinError = null)
            nhtsaVpicRepository.decodeWmi(rawWmi).fold(
                onSuccess = { list ->
                    _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(
                        isLoadingVin = false,
                        wmiResults = list,
                        vinError = if (list.isEmpty()) "No WMI matches found for '$rawWmi'." else null,
                    )
                },
                onFailure = { err ->
                    _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(isLoadingVin = false, vinError = err.message)
                },
            )
        }
    }

    fun fetchVpicModels(make: String, year: Int) {
        viewModelScope.launch {
            _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(isLoadingVin = true, vinError = null)
            nhtsaVpicRepository.getModelsForMakeYear(make, year).fold(
                onSuccess = { list ->
                    _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(
                        isLoadingVin = false,
                        modelResults = list,
                        vinError = if (list.isEmpty()) "No models returned for $year $make." else null,
                    )
                },
                onFailure = { err ->
                    _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(isLoadingVin = false, vinError = err.message)
                },
            )
        }
    }

    fun applyVpicToVehicleProfile(res: com.example.openobd.domain.vpic.NhtsaVpicVinResult) {
        viewModelScope.launch {
            val cur = vehicleProfile.value
            val updated = cur.copy(
                vin = res.vin.ifBlank { cur.vin },
                year = res.modelYear.ifBlank { cur.year },
                make = res.make.ifBlank { cur.make },
                model = res.model.ifBlank { cur.model },
                engine = res.engineSummary.ifBlank { cur.engine },
            )
            repository.saveVehicleProfile(updated)
            _uiMessages.tryEmit("Applied NHTSA vPIC specs: ${res.displayTitle}")
        }
    }

    fun importVpicOfflineDb(uri: android.net.Uri) {
        viewModelScope.launch {
            nhtsaVpicRepository.importOfflineSqliteDb(uri).fold(
                onSuccess = { status ->
                    _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(offlineDbStatus = status)
                    _uiMessages.tryEmit("Imported offline vPIC SQLite (${status.sizeBytes / 1024} KB, ${status.detectedTables.size} tables).")
                },
                onFailure = { err ->
                    _uiMessages.tryEmit("Offline DB import failed: ${err.message}")
                },
            )
        }
    }

    fun removeVpicOfflineDb() {
        viewModelScope.launch {
            nhtsaVpicRepository.removeOfflineSqliteDb()
            _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(
                offlineDbStatus = com.example.openobd.domain.vpic.NhtsaOfflineDbStatus(),
            )
            _uiMessages.tryEmit("Removed local vPIC SQLite database.")
        }
    }

    fun clearVpicCache() {
        viewModelScope.launch {
            nhtsaVpicRepository.clearCache()
            _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(cachedVins = emptyList())
            _uiMessages.tryEmit("Cleared NHTSA vPIC cache.")
        }
    }

    fun searchRepairGuides(query: String, forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(isLoadingGuides = true, guideError = null)
            repairGuideRepository.searchGuides(query, forceRefresh).fold(
                onSuccess = { list ->
                    _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(
                        isLoadingGuides = false,
                        guideResults = list,
                        guideError = if (list.isEmpty()) "No repair guides matched '$query'." else null,
                    )
                },
                onFailure = { err ->
                    _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(
                        isLoadingGuides = false,
                        guideError = err.message ?: "Guide search failed",
                    )
                },
            )
        }
    }

    fun openRepairGuideDetail(guideId: Long, forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(isLoadingGuideDetail = true, guideError = null)
            repairGuideRepository.getGuideDetail(guideId, forceRefresh).fold(
                onSuccess = { detail ->
                    _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(
                        isLoadingGuideDetail = false,
                        selectedGuide = detail,
                        cachedGuides = repairGuideRepository.listCachedGuides(),
                    )
                },
                onFailure = { err ->
                    _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(
                        isLoadingGuideDetail = false,
                        guideError = err.message ?: "Failed to load guide #$guideId",
                    )
                },
            )
        }
    }

    fun closeRepairGuideDetail() {
        _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(selectedGuide = null)
    }

    fun clearRepairGuidesCache() {
        viewModelScope.launch {
            repairGuideRepository.clearCache()
            _vpicGuidesUiState.value = _vpicGuidesUiState.value.copy(cachedGuides = emptyList())
            _uiMessages.tryEmit("Cleared cached repair guides.")
        }
    }

    fun saveRepairGuideApiConfig(apiKey: String, baseUrl: String) {
        settingsRepository.updateRepairGuideConfig(apiKey, baseUrl)
        _uiMessages.tryEmit("Saved Repair Guide API settings.")
    }

    // --- Collated 3-Lib Connector Hub (Wal33D + gor3a + MeterApp) ---
    fun openConnectorHub() {
        _isConnectorHubOpen.value = true
        refreshCollatedReport()
    }

    fun closeConnectorHub() {
        _isConnectorHubOpen.value = false
    }

    fun refreshCollatedReport() {
        collatedReportJob?.cancel()
        collatedReportJob = viewModelScope.launch {
            _collatedReportUiState.value = _collatedReportUiState.value.copy(isLoading = true, error = null)
            runCatching {
                withContext(Dispatchers.IO) {
                    connectorLibsRepository.ensureLoaded()
                    runCatching { mechObdiumRepository.ensureLoaded() }
                    runCatching { obdexRepository.ensureLoaded() }
                    val stats = connectorLibsRepository.stats()
                    val moStats = mechObdiumRepository.stats()
                    val oxStats = obdexRepository.stats()
                    val prof = vehicleProfile.value
                    val det = _detectedVehicle.value
                    val ecuVin = _ecuInfo.value?.vinInfo?.vin.orEmpty()
                    val effectiveVin = ecuVin.ifBlank { prof.vin }.trim().uppercase(java.util.Locale.US)
                    val detTitle = det.displayTitle.takeUnless { it == "Undetected Vehicle" }.orEmpty()
                    val effectiveLabel = detTitle.ifBlank {
                        listOf(prof.year, prof.make, prof.model).filter { it.isNotBlank() }.joinToString(" ").trim()
                    }
                    val (splitMake, splitModel) = com.example.openobd.domain.bridge.VehicleMakeNormalizer.splitMakeAndModel(effectiveLabel)
                    val rawMake = det.make.ifBlank { prof.make }.ifBlank { splitMake }.trim()
                    val rawModel = det.model.ifBlank { prof.model }.ifBlank { splitModel }.trim()
                    val (normMake, normModel) = com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine
                        .normalizeQueryMakeAndModel(rawMake, rawModel)

                    // 1. Caruspex offline VIN decode (ISO 3779 WMI + matched generation)
                    val vinDecode = if (effectiveVin.isNotEmpty()) {
                        runCatching { caruspexRepository.decodeVin(effectiveVin) }.getOrNull()
                    } else null
                    val vinGen = vinDecode?.matchedGeneration
                    val effMake = (vinGen?.brand ?: normMake.ifBlank { vinDecode?.brands?.substringBefore(',')?.trim().orEmpty() }).trim()
                    val effModel = (vinGen?.model ?: normModel).trim()
                    val effYear = vinDecode?.modelYear
                        ?: det.year.toIntOrNull()
                        ?: prof.year.toIntOrNull()
                        ?: com.example.openobd.domain.bridge.VehicleMakeNormalizer.extractYear(effectiveLabel)
                    val lookupLabel = listOfNotNull(effYear?.toString(), effMake, effModel)
                        .filter { it.isNotBlank() }.joinToString(" ").ifBlank { effectiveLabel }
                    val isHonda = det.isHondaPlatform ||
                        effMake.contains("honda", ignoreCase = true) ||
                        effMake.contains("acura", ignoreCase = true) ||
                        rawMake.contains("honda", ignoreCase = true)

                    val isConnected = _connectionState.value.state == ConnectionState.CONNECTED
                    val isSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
                    val snap = _snapshot.value
                    val cachedVpic = if (effectiveVin.length == 17) nhtsaVpicRepository.lookupCachedVin(effectiveVin) else null

                    // 2. Caruspex full intelligence (generations, socket, UDS ECUs, recalls, PID packs, service resets, aliases)
                    val cpxGens = runCatching {
                        val fromVin = vinGen?.let { listOf(it) }.orEmpty()
                        val byLabel = if (lookupLabel.isNotBlank()) {
                            caruspexRepository.searchGenerations(lookupLabel, brandFilter = if (effMake.length >= 2) effMake else "ALL", limit = 80)
                        } else emptyList()
                        val byMake = if (byLabel.isEmpty() && effMake.length >= 2) {
                            caruspexRepository.searchGenerations(effMake, brandFilter = effMake, limit = 80)
                        } else emptyList()
                        val combined = (fromVin + byLabel + byMake).distinctBy { it.key }
                        if (effYear != null && effYear > 1900) {
                            val exact = combined.filter { g ->
                                val yf = if (g.yearFrom > 0) g.yearFrom else 1900
                                val yt = if (g.yearTo > 0) g.yearTo else 2100
                                effYear in yf..yt
                            }
                            val ordered = if (exact.isNotEmpty()) {
                                exact.sortedByDescending { it.socketSpot != null }
                            } else {
                                combined.sortedBy { g ->
                                    val yf = if (g.yearFrom > 0) g.yearFrom else 1900
                                    val yt = if (g.yearTo > 0) g.yearTo else 2100
                                    when {
                                        effYear < yf -> yf - effYear
                                        effYear > yt -> effYear - yt
                                        else -> 0
                                    }
                                }
                            }
                            (fromVin + ordered).distinctBy { it.key }.take(5)
                        } else {
                            combined.take(5)
                        }
                    }.getOrDefault(emptyList())
                    val cpxTop = cpxGens.firstOrNull()
                    val cpxSocketSpot = cpxGens.firstOrNull { it.socketSpot != null }?.socketSpot?.label.orEmpty()
                    val cpxVinSummary = vinDecode?.let { vd ->
                        listOfNotNull(
                            vd.manufacturer.takeIf { it.isNotBlank() },
                            vd.country.takeIf { it.isNotBlank() },
                            vd.modelYear?.let { "MY $it" },
                            vd.modelCodeHint.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                    }.orEmpty()
                    val recallBrand = com.example.openobd.domain.bridge.VehicleMakeNormalizer.canonicalRecallBrand(effMake)
                    val recalls = if (recallBrand.length >= 2) {
                        runCatching {
                            caruspexRepository.loadRecallsForBrand(recallBrand, effModel.substringBefore(' ').trim(), effYear ?: 0, limit = 25)
                                .distinctBy { (_, r) ->
                                    val key = r.number.trim().ifBlank { r.text.trim().take(48) }
                                    "${r.authorityLabel}|$key".uppercase(java.util.Locale.US)
                                }
                                .take(10)
                        }.getOrDefault(emptyList())
                    } else emptyList()
                    val cpxEcus = if (effMake.length >= 2) {
                        runCatching { caruspexRepository.loadEcusForBrand(effMake) }.getOrDefault(emptyList())
                    } else emptyList()
                    val cpxPidPacks = runCatching {
                        val p = caruspexRepository.searchPidPacks(lookupLabel)
                        if (p.isNotEmpty()) p else if (effMake.length >= 2) caruspexRepository.searchPidPacks(effMake) else emptyList()
                    }.getOrDefault(emptyList())
                    val cpxResets = if (effMake.length >= 2) {
                        runCatching {
                            val r = caruspexRepository.searchServiceGuides(effModel.ifBlank { effMake }, brandFilter = effMake)
                            val raw = if (r.isNotEmpty()) r else caruspexRepository.searchServiceGuides("", brandFilter = effMake)
                            raw.distinctBy {
                                "${it.brand}|${it.model}|${it.resets.ifBlank { "Service Reset" }}".lowercase(java.util.Locale.US)
                            }.take(4)
                        }.getOrDefault(emptyList())
                    } else emptyList()
                    val obdbAliases = runCatching { caruspexRepository.loadObdbAliases() }.getOrDefault(emptyList())

                    // 3. 4-Way Unified Bridge -> OBDb repos & live v3 PIDs + commaai/opendbc DBCs & CAN messages
                    val obdbCatalog = runCatching { obdbRepository.loadCatalog().vehicles }.getOrDefault(emptyList())
                    val dbcIndex = runCatching { opendbcRepository.loadIndex().entries }.getOrDefault(emptyList())
                    val bridge = com.example.openobd.domain.bridge.UnifiedVehicleLibraryBridge.matchVehicle(
                        vehicleLabel = lookupLabel.ifBlank { effMake },
                        obdbCatalog = obdbCatalog,
                        dbcEntries = dbcIndex,
                        caruspexGenerations = cpxGens,
                        caruspexPidPacks = cpxPidPacks,
                        obdbAliases = obdbAliases,
                        modelYear = effYear,
                        maxPerLibrary = 5,
                    )
                    val obdbRepos = (listOfNotNull(det.matchedObdbRepo?.takeIf { it.isNotBlank() }) + bridge.obdbMatches.map { it.repo })
                        .distinct().take(5)
                    val obdbPids = mutableListOf<String>()
                    for (repoName in obdbRepos.take(2)) {
                        val ss = runCatching {
                            if (effYear != null) obdbRepository.loadBestSignalSetForYear(repoName, effYear)
                            else obdbRepository.loadSignalSet(repoName)
                        }.getOrNull() ?: continue
                        for (cmd in ss.commands.take(12)) {
                            val sig = cmd.signals.firstOrNull() ?: continue
                            obdbPids += "${sig.name.ifBlank { sig.id }} [${cmd.requestHex}]${sig.fmt.unit.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()}"
                            if (obdbPids.size >= 8) break
                        }
                        if (obdbPids.size >= 8) break
                    }
                    val dbcMatches = bridge.dbcMatches.take(4)
                    val dbcLabels = (listOfNotNull(det.matchedDbcName?.takeIf { it.isNotBlank() }) +
                        dbcMatches.map { "${it.name} (${it.msgCount} msgs / ${it.sigCount} sigs)" }).distinct().take(4)
                    val dbcSampleMsgs = mutableListOf<String>()
                    val topDbcName = dbcMatches.firstOrNull()?.name ?: det.matchedDbcName.orEmpty()
                    if (topDbcName.isNotBlank()) {
                        runCatching {
                            opendbcRepository.loadDbc(topDbcName)?.messagesByAddress?.values?.take(6)?.forEach {
                                dbcSampleMsgs += "${it.addressHex} ${it.name}"
                            }
                        }
                    }

                    // 4. Honda HDS 36K systems & CAN rules
                    val hondaSystemCount = if (isHonda) {
                        runCatching { hondaDatabaseStore.systems(query = "").size }.getOrDefault(0)
                    } else 0
                    val hondaCanRuleCount = if (isHonda) {
                        runCatching { hondaDatabaseStore.canRules().values.sumOf { it.size } }.getOrDefault(0)
                    } else 0

                    // 5. OBDex live PID validation + cached DIY guides + PDF manuals + Vital trips
                    val obdexPidOut = if (isConnected || isSim) {
                        com.example.openobd.domain.obdex.ObdexMapper.validateLiveSnapshot(snap, obdexRepository.pidSpecsMap()).count { !it.inRange }
                    } else 0
                    val cachedGuideCount = runCatching { repairGuideRepository.listCachedGuides().size }.getOrDefault(0)
                    val manualChunkCount = runCatching { repository.getAllManualChunks().size }.getOrDefault(0)
                    val vitalTripCount = runCatching { repository.countVitalTrips() }.getOrDefault(0)

                    val detectedFuel = det.fuelType.label.takeUnless {
                        it.isBlank() || it.contains("Unknown", ignoreCase = true) || it.contains("Detecting", ignoreCase = true)
                    } ?: _ecuInfo.value?.fuelTypeLabel?.takeUnless {
                        it.isBlank() || it.contains("Unknown", ignoreCase = true) || it.contains("Detecting", ignoreCase = true)
                    }.orEmpty()
                    val dispHint = Regex("""(\d\.\d)\s*[Ll]""").find(prof.engine.ifBlank { cachedVpic?.engineSummary.orEmpty() })
                        ?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                    val cylHint = Regex("""(\d)\s*-?\s*cyl""", RegexOption.IGNORE_CASE)
                        .find(prof.engine.ifBlank { cachedVpic?.engineSummary.orEmpty() })
                        ?.groupValues?.getOrNull(1)?.toIntOrNull()

                    val meterMatches = if (effMake.length >= 2) {
                        connectorLibsRepository.matchMeterApp(effMake, effModel, effYear, limit = 6)
                    } else emptyList()
                    val gorMatches = if (effMake.length >= 2) {
                        connectorLibsRepository.findGor3aEngines(
                            makeHint = effMake,
                            modelHint = effModel,
                            year = effYear,
                            fuelHint = detectedFuel,
                            displacementCcHint = dispHint?.let { (it * 1000.0).toInt() },
                            cylindersHint = cylHint,
                            limit = 10,
                        )
                    } else emptyList()

                    var obdexDtcHits = 0
                    val collatedDtcs = _dtcs.value.distinctBy { it.code.uppercase(java.util.Locale.US) }.take(12).map { dtc ->
                        val code = dtc.code.uppercase(java.util.Locale.US)
                        val lines = mutableListOf<com.example.openobd.domain.connectors.CollatedDtcSourceLine>()
                        com.example.openobd.domain.obd.DtcDatabase.lookupBest(
                            code,
                            com.example.openobd.domain.obd.DtcManufacturer.fromMakeHint(effMake),
                        )?.let { lines += com.example.openobd.domain.connectors.CollatedDtcSourceLine("Core DB", it.title, it.manufacturer.shortLabel) }
                        runCatching { obdexRepository.lookupDetail(code) }.getOrNull()?.let { od ->
                            obdexDtcHits++
                            lines += com.example.openobd.domain.connectors.CollatedDtcSourceLine("OBDex CC0", od.index.title, od.index.repairBadge)
                        }
                        runCatching { caruspexRepository.enrichDtc(code, effMake) }.getOrNull()?.let { cpx ->
                            if (cpx.description.isNotBlank()) lines += com.example.openobd.domain.connectors.CollatedDtcSourceLine("Caruspex", cpx.description, cpx.severityLabel)
                        }
                        if (isHonda) {
                            runCatching { hondaDatabaseStore.lookupDtc(code).firstOrNull() }.getOrNull()?.let { h ->
                                if (h.description.isNotBlank()) lines += com.example.openobd.domain.connectors.CollatedDtcSourceLine("Honda HDS", h.description, h.system)
                            }
                        }
                        val om = mechObdiumRepository.lookupDtc(code)
                        om?.openMechanic?.let { lines += com.example.openobd.domain.connectors.CollatedDtcSourceLine("Open-Mech", it.description, it.severity) }
                        om?.obdiumDescription?.let { lines += com.example.openobd.domain.connectors.CollatedDtcSourceLine("OBDium", it) }
                        val wal = connectorLibsRepository.lookupWal33d(code, effMake)
                        com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine.collateDtc(
                            code = code,
                            sourceLines = lines,
                            wal33dResult = wal,
                            severityLabel = om?.severity.orEmpty(),
                        )
                    }

                    val telemetryInput = com.example.openobd.domain.connectors.CollatedTelemetryInput(
                        isConnected = isConnected,
                        isSimulator = isSim,
                        detectedFuelLabel = detectedFuel,
                        displacementLitersHint = dispHint,
                        cylinderCountHint = cylHint,
                        liveRpm = snap?.rpm,
                        liveFuelLPer100km = _fuelEconomy.value.instantLPer100km,
                        dynoPeakWhp = _livePowerPeak.value.peakWheelHp.takeIf { it > 0.0 },
                        dynoPeakTorqueNm = _livePowerPeak.value.peakWheelTorqueNm.takeIf { it > 0.0 },
                        bestZeroTo100Sec = _dragState.value.splits.zeroTo100KmhSec,
                        vpicTitle = cachedVpic?.displayTitle.orEmpty(),
                        vpicEngineSummary = cachedVpic?.engineSummary.orEmpty(),
                        vpicPlantSummary = cachedVpic?.plantSummary.orEmpty(),
                        vpicGvwr = cachedVpic?.gvwr.orEmpty(),
                        caruspexVinSummary = cpxVinSummary,
                        caruspexGenTitle = cpxTop?.displayTitle.orEmpty(),
                        caruspexBusConnector = cpxTop?.let { listOf(it.busLabel, it.connectorLabel).filter { s -> s.isNotBlank() }.joinToString(" · ") }.orEmpty(),
                        caruspexSocketSpot = cpxSocketSpot,
                        caruspexEcuCount = cpxEcus.size,
                        caruspexEcuSamples = cpxEcus.take(8).map { "${it.name} (${it.requestHex})" },
                        caruspexRecallCount = recalls.size,
                        caruspexDoNotDriveCount = recalls.count { it.second.doNotDrive },
                        caruspexRecallSamples = recalls.take(4).map { (_, r) ->
                            "${if (r.doNotDrive) "[DO NOT DRIVE] " else ""}${r.authorityLabel} ${r.number}: ${r.text.take(90)}"
                        },
                        caruspexPidPackCount = cpxPidPacks.size,
                        caruspexServiceResets = cpxResets.map { "${it.brand} ${it.model}: ${it.resets.ifBlank { "Service Reset" }}" },
                        hondaMatchedSystemCount = hondaSystemCount,
                        hondaCanRuleCount = hondaCanRuleCount,
                        obdbRepo = obdbRepos.firstOrNull().orEmpty(),
                        obdbMatchedRepos = obdbRepos,
                        obdbRecommendedPids = obdbPids,
                        dbcName = topDbcName,
                        opendbcMatchedDbcs = dbcLabels,
                        opendbcSampleMessages = dbcSampleMsgs,
                        obdexTotalCodes = oxStats.totalCodes,
                        obdexDtcHits = obdexDtcHits,
                        obdexPidOutOfRangeCount = obdexPidOut,
                        mechObdiumUnionDtcs = moStats.unionUniqueDtcCount,
                        mechObdiumGmePids = moStats.obdiumModelPidCount,
                        cachedDiyGuideCount = cachedGuideCount,
                        manualChunkCount = manualChunkCount,
                        vitalTripCount = vitalTripCount,
                        crankEventCount = electricalCrankEvents.value.size,
                        savedExternalAiCount = savedExternalAiResults.value.size,
                    )
                    val report = com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine.buildReport(
                        vehicleLabel = effectiveLabel,
                        vin = effectiveVin,
                        telemetry = telemetryInput,
                        meterAppMatches = meterMatches,
                        gor3aVariants = gorMatches,
                        collatedDtcs = collatedDtcs,
                        stats = stats,
                    )
                    Pair(stats, report)
                }
            }.fold(
                onSuccess = { (stats, report) ->
                    _collatedReportUiState.value = _collatedReportUiState.value.copy(
                        isLoading = false,
                        stats = stats,
                        report = report,
                        error = null,
                    )
                },
                onFailure = { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    _collatedReportUiState.value = _collatedReportUiState.value.copy(
                        isLoading = false,
                        error = err.message ?: "Failed to collate connector libraries.",
                    )
                },
            )
        }
    }

    fun searchWal33dDtcs(query: String, mfrFilter: String) {
        viewModelScope.launch {
            val hits = withContext(Dispatchers.IO) {
                connectorLibsRepository.ensureLoaded()
                connectorLibsRepository.searchWal33d(query, mfrFilter, limit = 100)
            }
            _collatedReportUiState.value = _collatedReportUiState.value.copy(
                stats = connectorLibsRepository.stats(),
                wal33dResults = hits,
            )
        }
    }

    fun searchGor3aEngines(query: String) {
        viewModelScope.launch {
            val hits = withContext(Dispatchers.IO) {
                connectorLibsRepository.ensureLoaded()
                connectorLibsRepository.searchGor3a(query, limit = 80)
            }
            _collatedReportUiState.value = _collatedReportUiState.value.copy(
                stats = connectorLibsRepository.stats(),
                gor3aResults = hits,
            )
        }
    }

    fun searchMeterAppVehicles(query: String, typeFilter: String) {
        viewModelScope.launch {
            val hits = withContext(Dispatchers.IO) {
                connectorLibsRepository.ensureLoaded()
                connectorLibsRepository.searchMeterApp(query, typeFilter, limit = 80)
            }
            _collatedReportUiState.value = _collatedReportUiState.value.copy(
                stats = connectorLibsRepository.stats(),
                meterAppResults = hits,
            )
        }
    }

    fun applyGor3aWeightToDyno(spec: com.example.openobd.domain.connectors.Gor3aEngineSpec) {
        val mass = spec.curbWeightKg ?: return
        val dt = spec.drivetrain.lowercase(java.util.Locale.US).let { d ->
            when {
                spec.fuelType.contains("electric", ignoreCase = true) && !spec.fuelType.contains("hybrid", ignoreCase = true) ->
                    com.example.openobd.domain.dyno.DynoDrivetrain.EV
                d.contains("all") || d.contains("awd") || d.contains("4wd") || d.contains("four") ->
                    com.example.openobd.domain.dyno.DynoDrivetrain.AWD
                d.contains("rear") || d.contains("rwd") ->
                    com.example.openobd.domain.dyno.DynoDrivetrain.RWD
                else -> com.example.openobd.domain.dyno.DynoDrivetrain.FWD
            }
        }
        val cur = settingsRepository.settings.value.dynoConfig
        settingsRepository.updateDynoConfig(
            cur.copy(curbWeightKg = mass.toDouble(), drivetrain = dt),
        )
        _uiMessages.tryEmit("Virtual Dyno updated: $mass kg · ${dt.label} (${spec.make} ${spec.model}).")
    }

    // --- Master Regressive Report, foerbsnavi/OBDex (CC0) & Unified DIY Repair Manual ---
    fun openMasterReport() {
        _isMasterReportOpen.value = true
        refreshMasterRegressiveReport()
    }

    fun closeMasterReport() {
        _isMasterReportOpen.value = false
    }

    fun refreshMasterRegressiveReport() {
        masterReportJob?.cancel()
        masterReportJob = viewModelScope.launch {
            _masterReportUiState.value = _masterReportUiState.value.copy(isLoading = true, error = null)
            runCatching {
                withContext(Dispatchers.IO) {
                    obdexRepository.ensureLoaded()
                    connectorLibsRepository.ensureLoaded()
                    runCatching { mechObdiumRepository.ensureLoaded() }
                    val obdexStats = obdexRepository.stats()
                    val connStats = connectorLibsRepository.stats()
                    val moStats = mechObdiumRepository.stats()

                    val prof = vehicleProfile.value
                    val det = _detectedVehicle.value
                    val ecuVin = _ecuInfo.value?.vinInfo?.vin.orEmpty()
                    val effectiveVin = ecuVin.ifBlank { prof.vin }.trim().uppercase(java.util.Locale.US)
                    val detTitle = det.displayTitle.takeUnless { it == "Undetected Vehicle" }.orEmpty()
                    val effectiveLabel = detTitle.ifBlank {
                        listOf(prof.year, prof.make, prof.model).filter { it.isNotBlank() }.joinToString(" ").trim()
                    }
                    val (splitMake, splitModel) = com.example.openobd.domain.bridge.VehicleMakeNormalizer.splitMakeAndModel(effectiveLabel)
                    val (normMake, normModel) = com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine
                        .normalizeQueryMakeAndModel(det.make.ifBlank { prof.make }.ifBlank { splitMake }, det.model.ifBlank { prof.model }.ifBlank { splitModel })
                    val vinDecode = if (effectiveVin.isNotEmpty()) runCatching { caruspexRepository.decodeVin(effectiveVin) }.getOrNull() else null
                    val effMake = (vinDecode?.matchedGeneration?.brand ?: normMake).trim()
                    val effModel = (vinDecode?.matchedGeneration?.model ?: normModel).trim()
                    val effYear = vinDecode?.modelYear
                        ?: det.year.toIntOrNull()
                        ?: prof.year.toIntOrNull()
                        ?: com.example.openobd.domain.bridge.VehicleMakeNormalizer.extractYear(effectiveLabel)
                    val lookupLabel = listOfNotNull(effYear?.toString(), effMake, effModel).filter { it.isNotBlank() }.joinToString(" ").ifBlank { effectiveLabel }
                    val isHonda = det.isHondaPlatform ||
                        effMake.contains("honda", ignoreCase = true) ||
                        effMake.contains("acura", ignoreCase = true)

                    val isConnected = _connectionState.value.state == ConnectionState.CONNECTED
                    val isSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
                    val snap = _snapshot.value
                    val cachedVpic = if (effectiveVin.length == 17) nhtsaVpicRepository.lookupCachedVin(effectiveVin) else null
                    val cpxGens = runCatching {
                        val fromVin = vinDecode?.matchedGeneration?.let { listOf(it) }.orEmpty()
                        val byLabel = if (lookupLabel.isNotBlank()) {
                            caruspexRepository.searchGenerations(lookupLabel, brandFilter = if (effMake.length >= 2) effMake else "ALL", limit = 60)
                        } else emptyList()
                        val byMake = if (byLabel.isEmpty() && effMake.length >= 2) {
                            caruspexRepository.searchGenerations(effMake, brandFilter = effMake, limit = 60)
                        } else emptyList()
                        val combined = (fromVin + byLabel + byMake).distinctBy { it.key }
                        if (effYear != null && effYear > 1900) {
                            val exact = combined.filter { g ->
                                val yf = if (g.yearFrom > 0) g.yearFrom else 1900
                                val yt = if (g.yearTo > 0) g.yearTo else 2100
                                effYear in yf..yt
                            }
                            (fromVin + exact.ifEmpty { combined }).distinctBy { it.key }.take(3)
                        } else combined.take(3)
                    }.getOrDefault(emptyList())
                    val cpxTop = cpxGens.firstOrNull()
                    val recallBrand = com.example.openobd.domain.bridge.VehicleMakeNormalizer.canonicalRecallBrand(effMake)
                    val recalls = if (recallBrand.length >= 2) {
                        runCatching {
                            caruspexRepository.loadRecallsForBrand(recallBrand, effModel.substringBefore(' ').trim(), effYear ?: 0, limit = 25)
                                .distinctBy { (_, r) ->
                                    val key = r.number.trim().ifBlank { r.text.trim().take(48) }
                                    "${r.authorityLabel}|$key".uppercase(java.util.Locale.US)
                                }
                                .take(10)
                        }.getOrDefault(emptyList())
                    } else emptyList()
                    val dndCount = recalls.count { it.second.doNotDrive }
                    val serviceGuides = if (effMake.length >= 2) {
                        runCatching {
                            val g = caruspexRepository.searchServiceGuides(effModel.ifBlank { effMake }, brandFilter = effMake)
                            val raw = if (g.isNotEmpty()) g else caruspexRepository.searchServiceGuides("", brandFilter = effMake)
                            raw.distinctBy {
                                "${it.brand}|${it.model}|${it.resets.ifBlank { "Service Reset" }}".lowercase(java.util.Locale.US)
                            }.take(6)
                        }.getOrDefault(emptyList())
                    } else emptyList()
                    val cachedGuides = repairGuideRepository.listCachedGuides()
                    val manualChunks = runCatching { repository.getAllManualChunks() }.getOrDefault(emptyList())
                    val manualExcerpts = if (manualChunks.isNotEmpty()) {
                        com.example.openobd.domain.manual.ManualRetriever.retrieve(
                            query = "$effectiveLabel ${_dtcs.value.take(3).joinToString(" ") { it.code }}",
                            dtcCodes = _dtcs.value.map { it.code },
                            anomalyTitles = _anomalies.value.map { it.title },
                            chunks = manualChunks,
                            maxResults = 4,
                        ).map { "[${it.documentTitle} p.${it.pageNumber}] ${it.excerpt.take(220).replace(Regex("\\s+"), " ")}" }
                    } else emptyList()

                    // Multi-trip regressive drift from Room VitalSnapshots
                    val allTrips = runCatching { repository.getAllVitalTrips() }.getOrDefault(emptyList())
                    val vehicleTrips = if (effectiveVin.isNotBlank()) {
                        allTrips.filter { it.vin.equals(effectiveVin, ignoreCase = true) }
                    } else if (effMake.isNotBlank()) {
                        allTrips.filter { it.vehicleLabel.contains(effMake, ignoreCase = true) }
                    } else allTrips
                    val poolTrips = if (vehicleTrips.isNotEmpty()) vehicleTrips else allTrips
                    val regReport = if (poolTrips.size >= 2) {
                        val newest = poolTrips.first()
                        val prior = poolTrips.drop(1)
                        val newSnaps = runCatching { repository.getSnapshotsForTrip(newest.id) }.getOrDefault(emptyList())
                        val priorMap = prior.take(6).associate { t ->
                            t.id to runCatching { repository.getSnapshotsForTrip(t.id) }.getOrDefault(emptyList())
                        }
                        com.example.openobd.domain.vitals.MultiTripDiscrepancyAnalyzer.compareAgainstVehicleHistory(
                            targetTrip = newest,
                            targetSamples = newSnaps,
                            priorTrips = prior.take(6),
                            priorSamplesByTripId = priorMap,
                        )
                    } else null

                    // 3-Lib connector collation (Wal33D + gor3a + MeterApp)
                    val meterMatches = if (effMake.length >= 2) connectorLibsRepository.matchMeterApp(effMake, effModel, effYear, limit = 4) else emptyList()
                    val gorMatches = if (effMake.length >= 2) connectorLibsRepository.findGor3aEngines(effMake, effModel, effYear, limit = 6) else emptyList()
                    val detectedFuel = det.fuelType.label.takeUnless {
                        it.isBlank() || it.contains("Unknown", ignoreCase = true) || it.contains("Detecting", ignoreCase = true)
                    } ?: _ecuInfo.value?.fuelTypeLabel?.takeUnless {
                        it.isBlank() || it.contains("Unknown", ignoreCase = true) || it.contains("Detecting", ignoreCase = true)
                    }.orEmpty()
                    val uniqueDtcs = _dtcs.value.distinctBy { it.code.uppercase(java.util.Locale.US) }.take(12)
                    val masterDtcInputs = uniqueDtcs.map { d ->
                        val code = d.code.uppercase(java.util.Locale.US)
                        val obDetail = obdexRepository.lookupDetail(code)
                        val cpx = runCatching { caruspexRepository.enrichDtc(code, effMake) }.getOrNull()
                        val hHit = if (isHonda) runCatching { hondaDatabaseStore.lookupDtc(code).firstOrNull() }.getOrNull() else null
                        val hHelp = if (hHit != null && hHit.helpKey.isNotBlank()) {
                            runCatching { hondaDatabaseStore.helpText(hHit.helpKey) }.getOrDefault("")
                        } else hHit?.helpText.orEmpty()
                        com.example.openobd.domain.masterreport.MasterDtcInputs(
                            code = code,
                            obdexDetail = obDetail,
                            caruspex = cpx,
                            hondaHdsSummary = hHit?.let { "${it.system} ${it.code} — ${it.description}" }.orEmpty(),
                            hondaHdsHelp = hHelp,
                            wal33d = connectorLibsRepository.lookupWal33d(code, effMake),
                            mechObdium = mechObdiumRepository.lookupDtc(code),
                        )
                    }
                    val collatedDtcs = masterDtcInputs.map { d ->
                        val lines = mutableListOf<com.example.openobd.domain.connectors.CollatedDtcSourceLine>()
                        d.obdexDetail?.let { lines += com.example.openobd.domain.connectors.CollatedDtcSourceLine("OBDex CC0", it.index.title, it.index.repairBadge) }
                        d.caruspex?.let { if (it.description.isNotBlank()) lines += com.example.openobd.domain.connectors.CollatedDtcSourceLine("Caruspex", it.description, it.severityLabel) }
                        d.mechObdium?.openMechanic?.let { lines += com.example.openobd.domain.connectors.CollatedDtcSourceLine("Open-Mech", it.description, it.severity) }
                        d.mechObdium?.obdiumDescription?.let { lines += com.example.openobd.domain.connectors.CollatedDtcSourceLine("OBDium", it) }
                        com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine.collateDtc(d.code, lines, d.wal33d, d.mechObdium?.severity.orEmpty())
                    }
                    val hondaSysCount = if (isHonda) {
                        runCatching { hondaDatabaseStore.systems(query = "").size }.getOrDefault(0)
                    } else 0
                    val collatedConn = com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine.buildReport(
                        vehicleLabel = effectiveLabel,
                        vin = effectiveVin,
                        telemetry = com.example.openobd.domain.connectors.CollatedTelemetryInput(
                            isConnected = isConnected,
                            isSimulator = isSim,
                            detectedFuelLabel = detectedFuel,
                            liveRpm = snap?.rpm,
                            liveFuelLPer100km = _fuelEconomy.value.instantLPer100km,
                            dynoPeakWhp = _livePowerPeak.value.peakWheelHp.takeIf { it > 0.0 },
                            dynoPeakTorqueNm = _livePowerPeak.value.peakWheelTorqueNm.takeIf { it > 0.0 },
                            bestZeroTo100Sec = _dragState.value.splits.zeroTo100KmhSec,
                            vpicTitle = cachedVpic?.displayTitle.orEmpty(),
                            vpicEngineSummary = cachedVpic?.engineSummary.orEmpty(),
                            vpicGvwr = cachedVpic?.gvwr.orEmpty(),
                            caruspexGenTitle = cpxTop?.displayTitle.orEmpty(),
                            caruspexSocketSpot = cpxTop?.socketSpot?.label.orEmpty(),
                            caruspexRecallCount = recalls.size,
                            caruspexDoNotDriveCount = dndCount,
                            hondaMatchedSystemCount = hondaSysCount,
                            obdbRepo = det.matchedObdbRepo.orEmpty(),
                            dbcName = det.matchedDbcName.orEmpty(),
                        ),
                        meterAppMatches = meterMatches,
                        gor3aVariants = gorMatches,
                        collatedDtcs = collatedDtcs,
                        stats = connStats,
                    )

                    val batt = savedBatteryTests.value.firstOrNull()
                    val tpmsVals = _tpmsUiState.value.readings.values
                    val tpmsLow = tpmsVals.count { it.isLeaking || it.isFastLeak || it.pressurePsi < 28.0 }
                    val elec = liveElectricalSnapshot.value
                    val toolDigest = listOf(
                        com.example.openobd.domain.masterreport.MasterToolDigestItem(
                            "Battery & Crank/Amps",
                            batt?.sohPct?.let { "${it.toInt()}% SOH" } ?: (elec.ampsUsedA?.let { "${String.format(java.util.Locale.US, "%.1f A", it)}" } ?: "Offline"),
                            when {
                                batt?.sohPct != null && batt.sohPct < 60 -> "CRIT"
                                batt?.sohPct != null && batt.sohPct < 80 -> "WARN"
                                batt != null || elec.hasLiveVehicle -> "OK"
                                else -> "OFF"
                            },
                            "${electricalCrankEvents.value.size} crank event(s) logged · net ${elec.netBatteryCurrentA?.let { String.format(java.util.Locale.US, "%+.1f A", it) } ?: "—"}",
                        ),
                        com.example.openobd.domain.masterreport.MasterToolDigestItem(
                            "TPMS Tires",
                            if (tpmsVals.isNotEmpty()) "${tpmsVals.size} sensor(s)" else "Offline",
                            if (tpmsLow > 0) "WARN" else if (tpmsVals.isNotEmpty()) "OK" else "OFF",
                            if (tpmsLow > 0) "$tpmsLow low/leaking tire(s)" else "Pair BLE/JK sensors for live PSI",
                        ),
                        com.example.openobd.domain.masterreport.MasterToolDigestItem(
                            "DPF / Emissions",
                            _dpfSnapshot.value?.sootLoadPct?.let { "${it.toInt()}% soot" } ?: "No data",
                            when {
                                (_dpfSnapshot.value?.sootLoadPct ?: 0.0) >= 85.0 -> "CRIT"
                                (_dpfSnapshot.value?.sootLoadPct ?: 0.0) >= 65.0 -> "WARN"
                                _dpfSnapshot.value != null -> "OK"
                                else -> "OFF"
                            },
                            _dpfSnapshot.value?.ashMassGrams?.let { "${it.toInt()} g ash" } ?: "Connect diesel ECU to monitor",
                        ),
                        com.example.openobd.domain.masterreport.MasterToolDigestItem(
                            "Dyno / Drag / G-G",
                            _livePowerPeak.value.peakWheelHp.takeIf { it > 0 }?.let { "${it.toInt()} WHP" } ?: "No pull",
                            if (_livePowerPeak.value.peakWheelHp > 0 || _dragState.value.splits.zeroTo100KmhSec != null) "OK" else "OFF",
                            "0-100: ${_dragState.value.splits.zeroTo100KmhSec?.let { String.format(java.util.Locale.US, "%.2fs", it) } ?: "—"} · Peak G: ${String.format(java.util.Locale.US, "%.2f G", _gForceUiState.value.peaks.maxCombinedG)}",
                        ),
                        com.example.openobd.domain.masterreport.MasterToolDigestItem(
                            "EGT / Turbo / Noise",
                            _egtUiState.value.latest?.egtC?.let { "${it.toInt()} °C" } ?: "No data",
                            if (_egtUiState.value.latest != null || _acousticUiState.value.latestFrame != null) "OK" else "OFF",
                            "NVH: ${_acousticUiState.value.latestFrame?.estimatedSplDb?.let { String.format(java.util.Locale.US, "%.1f dB", it) } ?: "—"} · ${_acousticUiState.value.findings.size} finding(s)",
                        ),
                        com.example.openobd.domain.masterreport.MasterToolDigestItem(
                            "Full Multi-ECU Scan",
                            _fullScanReport.value?.let { "${it.respondingCount} ECUs" } ?: "Not run",
                            when {
                                _fullScanReport.value == null -> "OFF"
                                (_fullScanReport.value?.healthScore ?: 100) < 60 -> "WARN"
                                else -> "OK"
                            },
                            _fullScanReport.value?.let { "Health ${it.healthScore}/100" } ?: "Run 1-Click Diagnosis to sweep ABS/BCM/SRS",
                        ),
                    )

                    val extAi = savedExternalAiResults.value.firstOrNull()
                    val sourceMatrix = listOf(
                        com.example.openobd.domain.masterreport.MasterSourceRow("Live OBD-II Sync", isConnected || isSim, if (isConnected || isSim) "${snap?.rpm?.toInt() ?: 0} RPM · ${snap?.voltageV ?: "—"}V" else "Disconnected", if (isSim) "SIM" else "LIVE"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("Vital Trips Regression", poolTrips.isNotEmpty(), "${poolTrips.size} trip(s) in Room v8", "ROOM"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("Crank Breakout & Amps", elec.hasLiveVehicle || electricalCrankEvents.value.isNotEmpty(), "${electricalCrankEvents.value.size} crank event(s)", elec.basis.name),
                        com.example.openobd.domain.masterreport.MasterSourceRow("OBDex (foerbsnavi)", obdexStats.totalCodes > 0, "${obdexStats.totalCodes} reviewed DTCs · ${obdexStats.pidCount} PIDs", "CC0 1.0"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("Wal33D DTC DB", connStats.wal33dRowCount > 0, "${connStats.wal33dRowCount} rows · ${connStats.wal33dManufacturers} brands", "MIT"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("gor3a Engine Specs", gorMatches.isNotEmpty(), gorMatches.firstOrNull()?.shortSummary ?: "${connStats.gor3aEngineCount} offline engines", "ODbL 1.0"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("MeterApp Global DB", meterMatches.isNotEmpty(), meterMatches.firstOrNull()?.let { "${it.vehicleTypeName} (${it.yearSpanLabel})" } ?: "${connStats.meterAppExpandedRowCount} model-years", "ISC"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("Caruspex Hub", cpxTop != null || recalls.isNotEmpty() || serviceGuides.isNotEmpty(), "${cpxGens.size} gen · ${recalls.size} recall · ${serviceGuides.size} reset", "OFFLINE"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("Honda HDS 36K", isHonda, if (isHonda) "Platform matched (36K DTCs)" else "Ready for Honda/Acura", "OFFLINE"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("Open-Mechanic", moStats.openMechanicDtcCount > 0, "${moStats.openMechanicDtcCount} severity/category DTCs", "MIT"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("OBDium", moStats.obdiumDtcCount > 0, "${moStats.obdiumDtcCount} DTCs · ${moStats.obdiumModelPidCount} GME PIDs", "GPL-3.0"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("OBDb Signalsets", !det.matchedObdbRepo.isNullOrBlank(), det.matchedObdbRepo ?: "No match yet", "CATALOG"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("commaai/opendbc", !det.matchedDbcName.isNullOrBlank(), det.matchedDbcName ?: "No DBC match yet", "DBC"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("NHTSA vPIC", cachedVpic != null, cachedVpic?.displayTitle ?: "Online/cached VIN decode", "GOV API"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("iFixit API 2.0 (DIY)", cachedGuides.isNotEmpty(), "${cachedGuides.size} cached step-by-step guide(s)", "API 2.0"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("User PDF/TXT Manuals", manualChunks.isNotEmpty(), "${manualChunks.size} RAG chunk(s)", "LOCAL"),
                        com.example.openobd.domain.masterreport.MasterSourceRow("External AI Saved", extAi != null, extAi?.parsed?.headline?.take(48) ?: "Ready (zero API key)", "IMPORT"),
                    )

                    val report = com.example.openobd.domain.masterreport.MasterRegressiveReportEngine.build(
                        com.example.openobd.domain.masterreport.MasterReportBundleInput(
                            vehicleLabel = effectiveLabel,
                            vin = effectiveVin,
                            makeHint = effMake,
                            isConnected = isConnected,
                            isSimulator = isSim,
                            isMilFlashing = _ecuInfo.value?.milReadiness?.milOn == true && _dtcs.value.any { it.code.startsWith("P030") },
                            hasRedWarningLight = _dtcs.value.any { it.code in setOf("P0217", "P0524", "P1326") || it.code.startsWith("B00") },
                            liveSnapshot = snap,
                            obdexStats = obdexStats,
                            obdexPidSpecsByKey = obdexRepository.pidSpecsMap(),
                            dtcInputs = masterDtcInputs,
                            collatedConnectorReport = collatedConn,
                            regressionReport = regReport,
                            tripCountForVehicle = poolTrips.size,
                            serviceGuides = serviceGuides,
                            cachedDiyGuides = cachedGuides,
                            userManualExcerpts = manualExcerpts,
                            toolDigest = toolDigest,
                            sourceMatrix = sourceMatrix,
                            dlcSocketHint = cpxTop?.socketSpot?.label.orEmpty(),
                            recallCount = recalls.size,
                            doNotDriveRecallCount = dndCount,
                            externalAiHeadline = extAi?.parsed?.headline.orEmpty(),
                        )
                    )
                    Triple(report, repairManualStore.listManuals(), obdexRepository.allPidSpecs())
                }
            }.fold(
                onSuccess = { (report, saved, pids) ->
                    _masterReportUiState.value = _masterReportUiState.value.copy(
                        isLoading = false,
                        report = report,
                        savedManuals = saved,
                        obdexPids = pids,
                        error = null,
                    )
                },
                onFailure = { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    _masterReportUiState.value = _masterReportUiState.value.copy(
                        isLoading = false,
                        error = err.message ?: "Failed to generate Master Regressive Report.",
                    )
                },
            )
        }
    }

    fun fetchDiyGuidesForManual() {
        viewModelScope.launch {
            _masterReportUiState.value = _masterReportUiState.value.copy(isFetchingDiyGuides = true)
            val prof = vehicleProfile.value
            val queryBase = listOf(prof.year, prof.make, prof.model)
                .filter { it.isNotBlank() && !it.contains("Cars India", ignoreCase = true) }
                .joinToString(" ")
                .ifBlank { "Honda Accord" }
            val topDtc = _dtcs.value.firstOrNull()?.code.orEmpty()
            val q = if (topDtc.isNotBlank()) "$queryBase $topDtc" else "$queryBase oil change"
            repairGuideRepository.searchGuides(q, forceRefresh = false).fold(
                onSuccess = { list ->
                    var fetched = 0
                    for (g in list.take(2)) {
                        if (repairGuideRepository.getGuideDetail(g.guideId, false).isSuccess) fetched++
                    }
                    _uiMessages.tryEmit(
                        if (fetched > 0) "Pulled $fetched DIY repair guide(s) into Repair Manual."
                        else "No iFixit guides matched '$q' — try iFixit Tab."
                    )
                    refreshMasterRegressiveReport()
                },
                onFailure = { err ->
                    _uiMessages.tryEmit("DIY fetch failed: ${err.message}")
                },
            )
            _masterReportUiState.value = _masterReportUiState.value.copy(isFetchingDiyGuides = false)
        }
    }

    fun saveRepairManualOffline(vehicleLabel: String, markdown: String) {
        viewModelScope.launch {
            repairManualStore.saveManual(vehicleLabel, markdown).fold(
                onSuccess = { saved ->
                    _masterReportUiState.value = _masterReportUiState.value.copy(
                        savedManuals = repairManualStore.listManuals(),
                    )
                    _uiMessages.tryEmit("Saved offline manual: ${saved.fileName}")
                },
                onFailure = { err ->
                    _uiMessages.tryEmit("Failed to save manual: ${err.message}")
                },
            )
        }
    }

    fun deleteSavedRepairManual(path: String) {
        viewModelScope.launch {
            repairManualStore.deleteManual(path)
            _masterReportUiState.value = _masterReportUiState.value.copy(
                savedManuals = repairManualStore.listManuals(),
            )
            _uiMessages.tryEmit("Deleted saved manual.")
        }
    }

    fun searchObdexDtcs(query: String, filter: com.example.openobd.domain.obdex.ObdexFilter) {
        viewModelScope.launch {
            val hits = withContext(Dispatchers.IO) {
                obdexRepository.ensureLoaded()
                obdexRepository.searchIndex(query, filter, limit = 100)
            }
            _masterReportUiState.value = _masterReportUiState.value.copy(
                obdexResults = hits,
            )
        }
    }

    fun loadObdexDetail(code: String) {
        viewModelScope.launch {
            if (_masterReportUiState.value.expandedObdexDetail?.index?.code.equals(code, ignoreCase = true)) {
                _masterReportUiState.value = _masterReportUiState.value.copy(expandedObdexDetail = null)
                return@launch
            }
            val detail = obdexRepository.lookupDetail(code)
            _masterReportUiState.value = _masterReportUiState.value.copy(expandedObdexDetail = detail)
        }
    }

    // --- Multi-Trip Vehicle Vital Snapshots, Discrepancy Diff & Storage Manager ---
    fun openVitalSnapshots() {
        _isVitalSnapshotsOpen.value = true
        viewModelScope.launch(Dispatchers.IO) {
            vitalSnapshotController.refreshStorageStats(settingsRepository.settings.value.vitalSnapshotConfig)
        }
    }

    fun closeVitalSnapshots() {
        _isVitalSnapshotsOpen.value = false
    }

    fun refreshVitalStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            vitalSnapshotController.refreshStorageStats(settingsRepository.settings.value.vitalSnapshotConfig)
        }
    }

    fun updateVitalSnapshotConfig(config: com.example.openobd.domain.vitals.VitalLogRetentionConfig) {
        val norm = config.normalized()
        settingsRepository.updateVitalSnapshotConfig(norm)
        viewModelScope.launch(Dispatchers.IO) {
            vitalSnapshotController.refreshStorageStats(norm)
        }
    }

    fun captureManualVitalSnapshot() {
        val snap = _snapshot.value
        val isConnected = _connectionState.value.state == ConnectionState.CONNECTED
        if (!isConnected || snap == null) {
            _uiMessages.tryEmit("Connect to a vehicle first to capture a vital snapshot.")
            return
        }
        val isSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
        val input = buildLiveVitalSample(snap, _anomalies.value, isSim)
        val cfg = settingsRepository.settings.value.vitalSnapshotConfig
        viewModelScope.launch {
            val res = vitalSnapshotController.captureManualSnapshot(input, cfg)
            res.onSuccess {
                _uiMessages.tryEmit("Vital snapshot saved (${com.example.openobd.domain.vitals.VitalStorageMath.formatBytes(it.payloadBytes)}).")
            }.onFailure { err ->
                _uiMessages.tryEmit("Snapshot failed: ${err.message ?: "storage error"}")
            }
        }
    }

    fun compareVitalTrips(baselineTripId: Long, targetTripId: Long) {
        viewModelScope.launch {
            _vitalComparisonReport.value = vitalSnapshotController.compareTrips(baselineTripId, targetTripId)
        }
    }

    fun compareVitalTripAgainstHistory(targetTripId: Long) {
        viewModelScope.launch {
            _vitalComparisonReport.value = vitalSnapshotController.compareAgainstHistory(targetTripId)
        }
    }

    fun loadVitalTripSamples(tripId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            _vitalSelectedTripSamples.value = repository.getSnapshotsForTrip(tripId)
        }
    }

    fun deleteVitalTrip(tripId: Long) {
        viewModelScope.launch {
            vitalSnapshotController.deleteTrip(tripId, settingsRepository.settings.value.vitalSnapshotConfig)
            if (_vitalComparisonReport.value?.baselineTripId == tripId ||
                _vitalComparisonReport.value?.targetTripId == tripId
            ) {
                _vitalComparisonReport.value = null
            }
            _uiMessages.tryEmit("Trip vital log deleted.")
        }
    }

    fun pruneVitalSnapshotsToQuota() {
        viewModelScope.launch {
            val pruned = vitalSnapshotController.pruneToQuota(settingsRepository.settings.value.vitalSnapshotConfig)
            _uiMessages.tryEmit(
                if (pruned > 0) "Pruned $pruned oldest snapshot(s) to fit quota."
                else "Already within storage & row quota.",
            )
        }
    }

    fun clearAllVitalSnapshots() {
        viewModelScope.launch {
            vitalSnapshotController.clearAll(settingsRepository.settings.value.vitalSnapshotConfig)
            _vitalComparisonReport.value = null
            _vitalSelectedTripSamples.value = emptyList()
            _uiMessages.tryEmit("All vital snapshots cleared.")
        }
    }

    suspend fun buildVitalExportIntent(
        tripId: Long? = null,
        asJson: Boolean = false,
        comparisonReport: com.example.openobd.domain.vitals.TripComparisonReport? = null,
    ): android.content.Intent? = vitalSnapshotController.buildExportShareIntent(tripId, asJson, comparisonReport)

    fun openCrankAmpsScreen() {
        _isCrankAmpsOpen.value = true
    }

    fun closeCrankAmpsScreen() {
        _isCrankAmpsOpen.value = false
    }

    fun triggerCrankAndBreakoutTest() {
        if (_connectionState.value.state != ConnectionState.CONNECTED &&
            _batteryUiState.value.connectionStatus != com.example.openobd.domain.battery.BatteryConnectionStatus.CONNECTED &&
            _batteryUiState.value.connectionStatus != com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING
        ) {
            _uiMessages.tryEmit("Connect a vehicle OBD-II adapter, BLE clamp, or Demo Mode first.")
            return
        }
        val prevStatus = _batteryUiState.value.connectionStatus
        if (_connectionState.value.state == ConnectionState.CONNECTED &&
            prevStatus == com.example.openobd.domain.battery.BatteryConnectionStatus.DISCONNECTED
        ) {
            val isSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
            _batteryUiState.value = _batteryUiState.value.copy(
                connectionStatus = if (isSim) com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING else com.example.openobd.domain.battery.BatteryConnectionStatus.OBD_FEED,
                connectedDeviceName = _connectionState.value.activeDevice?.name.orEmpty(),
            )
        }
        runBatteryCrankingTest()
    }

    fun deleteElectricalCrankEvent(id: Long) {
        viewModelScope.launch {
            electricalMonitorController.deleteCrankEvent(id)
            _uiMessages.tryEmit("Crank breakout event deleted.")
        }
    }

    fun deleteElectricalTripSummary(id: Long) {
        viewModelScope.launch {
            electricalMonitorController.deleteTripSummary(id)
            _uiMessages.tryEmit("Electrical trip summary deleted.")
        }
    }

    fun clearAllElectricalLogs() {
        viewModelScope.launch {
            electricalMonitorController.clearAll()
            _uiMessages.tryEmit("All crank breakout & amp trip logs cleared.")
        }
    }

    suspend fun buildElectricalExportIntent(asJson: Boolean, exportTripsCsv: Boolean = false): android.content.Intent? =
        electricalMonitorController.buildExportShareIntent(asJson = asJson, exportTripsCsv = exportTripsCsv)

    private fun currentVehicleDisplayLabel(isSim: Boolean): String {
        val detected = _detectedVehicle.value
        val profile = vehicleProfile.value
        return detected.displayTitle.takeUnless { it == "Undetected Vehicle" || it.isBlank() }
            ?: listOf(profile.year, profile.make, profile.model).filter { it.isNotBlank() }.joinToString(" ").ifBlank {
                if (isSim) "Demo Vehicle" else "Connected Vehicle"
            }
    }

    private fun buildLiveVitalSample(
        snap: VehicleHealthSnapshot,
        alerts: List<AnomalyAlert>,
        isSim: Boolean,
    ): com.example.openobd.data.vitals.LiveVitalSampleInput {
        val detected = _detectedVehicle.value
        val ecu = _ecuInfo.value
        val profile = vehicleProfile.value
        val vehicleLabel = detected.displayTitle.takeUnless { it == "Undetected Vehicle" || it.isBlank() }
            ?: listOf(profile.year, profile.make, profile.model).filter { it.isNotBlank() }.joinToString(" ").ifBlank {
                if (isSim) "Demo Vehicle" else "Connected Vehicle"
            }
        val vin = ecu?.vinInfo?.vin?.takeIf { it.isNotBlank() } ?: profile.vin
        val tpmsReadings = _tpmsUiState.value.readings.values.filter { !it.isStale && it.pressurePsi > 0.0 }
        val steeringDeg = _allSensorsReport.value?.decodedSensors.orEmpty().firstOrNull { rec ->
            val hay = "${rec.unitName} ${rec.label} ${rec.category.name}".lowercase(java.util.Locale.US)
            hay.contains("steer") || hay.contains("sas")
        }?.decodedValue?.replace(Regex("[^0-9.-]"), "")?.toDoubleOrNull()?.takeIf { it in -900.0..900.0 }
        val gpsFix = gpsStatus.value.latestFix
        val dpf = _dpfSnapshot.value
        val egtC = _egtUiState.value.latest?.egtC ?: dpf?.egtBank1TempC
        return com.example.openobd.data.vitals.LiveVitalSampleInput(
            timestampMs = snap.timestampMs,
            vehicleLabel = vehicleLabel,
            vin = vin,
            fuelType = detected.fuelType.name,
            adapterName = _connectionState.value.activeDevice?.name.orEmpty(),
            protocolName = ecu?.protocolName ?: _connectionState.value.initReport?.protocolDescription.orEmpty(),
            isSimulated = isSim,
            rpm = snap.rpm,
            speedKmh = snap.speedKmh,
            coolantTempC = snap.coolantTempC,
            intakeAirTempC = snap.intakeAirTempC,
            mafGramsPerSec = snap.mafGramsPerSec,
            throttlePercent = snap.throttlePercent,
            engineLoadPercent = snap.engineLoadPercent,
            stftPercent = snap.stftPercent,
            ltftPercent = snap.ltftPercent,
            mapKpa = snap.mapKpa,
            voltageV = snap.voltageV,
            egtTempC = egtC,
            dpfSootPct = dpf?.sootLoadPct,
            hvSocPct = ecu?.hybridBatteryPct ?: detected.hybridBatteryPct,
            steeringAngleDeg = steeringDeg,
            tpmsMinPsi = tpmsReadings.minOfOrNull { it.pressurePsi },
            tpmsMaxPsi = tpmsReadings.maxOfOrNull { it.pressurePsi },
            tpmsAlertCount = tpmsReadings.count { it.isLeaking || it.isFastLeak },
            gpsLat = gpsFix?.latitude,
            gpsLon = gpsFix?.longitude,
            dtcCodes = _dtcs.value.map { it.code },
            anomalyCount = alerts.size,
            hasCriticalAnomaly = alerts.any { it.severity == com.example.openobd.domain.anomaly.AnomalySeverity.CRITICAL },
        )
    }

    fun selectCar3dPart(partId: com.example.openobd.domain.car3d.Car3dPartId?) {
        _selectedCar3dPartId.value = partId
    }

    fun toggleCar3dHeadlights() {
        val running = (_snapshot.value?.rpm ?: 0.0) > 350.0 ||
            _detectedVehicle.value.fuelType == com.example.openobd.domain.obd.DetectedFuelType.EV
        _accessoryLoadState.value = _accessoryLoadState.value.let { cur ->
            val currentResolved = cur.headlightsOn ?: running
            cur.copy(headlightsOn = !currentResolved)
        }
    }

    fun toggleCar3dInteriorLights() {
        _accessoryLoadState.value = _accessoryLoadState.value.let { cur ->
            cur.copy(interiorLightsOn = !cur.interiorLightsOn)
        }
    }

    fun toggleCar3dAc() {
        val running = (_snapshot.value?.rpm ?: 0.0) > 350.0 ||
            _detectedVehicle.value.fuelType == com.example.openobd.domain.obd.DetectedFuelType.EV
        val iatC = _snapshot.value?.intakeAirTempC
        _accessoryLoadState.value = _accessoryLoadState.value.let { cur ->
            val currentResolved = cur.acOn ?: (running && (iatC == null || iatC >= 24.0))
            val nextOn = !currentResolved
            cur.copy(
                acOn = nextOn,
                acFanLevel = if (nextOn && cur.acFanLevel == 0) 2 else cur.acFanLevel,
            )
        }
    }

    fun cycleCar3dAcFan() {
        _accessoryLoadState.value = _accessoryLoadState.value.let { cur ->
            val nextLevel = (cur.acFanLevel + 1) % 5 // 0..4
            cur.copy(acFanLevel = nextLevel, acOn = if (nextLevel == 0) false else cur.acOn)
        }
    }

    fun toggleCar3dMultimedia() {
        _accessoryLoadState.value = _accessoryLoadState.value.let { cur ->
            cur.copy(multimediaOn = !cur.multimediaOn)
        }
    }

    fun toggleCar3dRearDefog() {
        _accessoryLoadState.value = _accessoryLoadState.value.let { cur ->
            cur.copy(rearDefogOn = !cur.rearDefogOn)
        }
    }

    fun toggleAlwaysOnNoiseMapping(enable: Boolean? = null) {
        val next = enable ?: !_alwaysOnNoiseMapping.value
        _alwaysOnNoiseMapping.value = next
        if (next) {
            acousticManager.refreshDevices()
            val hasPerm = acousticManager.hasRecordPermission()
            _acousticUiState.value = _acousticUiState.value.copy(
                hasMicPermission = hasPerm,
                availableMics = acousticManager.devices.value,
            )
            if (hasPerm) {
                startAcousticCapture()
            } else {
                _uiMessages.tryEmit("Grant microphone permission to start continuous noise mapping.")
            }
        } else {
            stopAcousticCapture()
        }
    }

    fun clearNoiseEventLog() {
        lastNoiseEventLogByZoneMs.clear()
        _noiseEventLog.value = emptyList()
    }

    fun closeAcousticScreen() {
        _isAcousticOpen.value = false
        if (!_alwaysOnNoiseMapping.value) {
            acousticSimJob?.cancel()
            acousticSimJob = null
            acousticManager.stopCapture()
            _acousticUiState.value = _acousticUiState.value.copy(
                isCapturing = false,
                isSimulating = false,
                parallelActiveCount = 0,
            )
        }
    }

    fun onAcousticPermissionGranted() {
        acousticManager.refreshDevices()
        _acousticUiState.value = _acousticUiState.value.copy(
            hasMicPermission = acousticManager.hasRecordPermission(),
            availableMics = acousticManager.devices.value,
        )
    }

    fun refreshAcousticMics() {
        acousticManager.refreshDevices()
        val count = acousticManager.devices.value.size
        _acousticUiState.value = _acousticUiState.value.copy(
            hasMicPermission = acousticManager.hasRecordPermission(),
            availableMics = acousticManager.devices.value,
            statusMessage = "Detected $count microphone input${if (count == 1) "" else "s"} (built-in, BT, USB, wired).",
        )
    }

    fun toggleAcousticMicSelection(deviceId: Int) {
        acousticManager.toggleDeviceSelection(deviceId)
    }

    fun assignAcousticMicZone(deviceId: Int, zone: com.example.openobd.domain.acoustics.AcousticZone) {
        acousticManager.assignDeviceZone(deviceId, zone)
        _acousticUiState.value = _acousticUiState.value.copy(selectedZone = zone)
    }

    fun selectAcousticZone(zone: com.example.openobd.domain.acoustics.AcousticZone) {
        _acousticUiState.value = _acousticUiState.value.copy(selectedZone = zone)
    }

    fun selectAcousticDriveCondition(condition: com.example.openobd.domain.acoustics.DriveCondition) {
        _acousticUiState.value = _acousticUiState.value.copy(
            driveCondition = condition,
            autoDetectDriveCondition = false,
        )
    }

    fun toggleAcousticAutoDriveCondition() {
        val next = !_acousticUiState.value.autoDetectDriveCondition
        val inferred = if (next) {
            acousticEngine.inferDriveCondition(_snapshot.value, _acousticUiState.value.driveCondition)
        } else {
            _acousticUiState.value.driveCondition
        }
        _acousticUiState.value = _acousticUiState.value.copy(
            autoDetectDriveCondition = next,
            driveCondition = inferred,
        )
    }

    fun startAcousticCapture() {
        if (acousticSimJob?.isActive == true) {
            acousticSimJob?.cancel()
            acousticSimJob = null
            _acousticUiState.value = _acousticUiState.value.copy(isSimulating = false)
        }
        val started = acousticManager.startParallelCapture {
            val snap = _snapshot.value
            val cur = _acousticUiState.value
            val cond = if (cur.autoDetectDriveCondition) {
                acousticEngine.inferDriveCondition(snap, cur.driveCondition)
            } else {
                cur.driveCondition
            }
            Triple(cond, snap?.rpm, snap?.speedKmh)
        }
        _acousticUiState.value = _acousticUiState.value.copy(
            hasMicPermission = acousticManager.hasRecordPermission(),
            isCapturing = started,
            statusMessage = acousticManager.statusMessage.value,
        )
    }

    fun stopAcousticCapture() {
        acousticManager.stopCapture()
        _acousticUiState.value = _acousticUiState.value.copy(
            isCapturing = false,
            parallelActiveCount = 0,
            statusMessage = "Capture paused. Review map or generate diagnostic report.",
        )
    }

    fun toggleAcousticSimulation() {
        if (acousticSimJob?.isActive == true) {
            acousticSimJob?.cancel()
            acousticSimJob = null
            _acousticUiState.value = _acousticUiState.value.copy(
                isSimulating = false,
                statusMessage = "Safety Simulation Mode stopped.",
            )
            return
        }
        if (rejectSimIfRealVehicleConnected("Acoustic")) return
        acousticManager.stopCapture()
        _acousticUiState.value = _acousticUiState.value.copy(
            isCapturing = false,
            isSimulating = true,
            statusMessage = "SAFETY SIMULATION MODE — synthetic multi-zone sweep active.",
        )
        acousticSimJob = viewModelScope.launch(Dispatchers.Default) {
            val scenarios = listOf(
                Triple(
                    com.example.openobd.domain.acoustics.AcousticZone.ENGINE_BAY,
                    com.example.openobd.domain.acoustics.DriveCondition.IDLE_STATIONARY,
                    2250.0, // Belt squeal signature (1.5-3.2 kHz)
                ),
                Triple(
                    com.example.openobd.domain.acoustics.AcousticZone.FRONT_LEFT_WHEEL,
                    com.example.openobd.domain.acoustics.DriveCondition.CRUISING,
                    480.0, // Wheel bearing hum (300-700 Hz)
                ),
                Triple(
                    com.example.openobd.domain.acoustics.AcousticZone.EXHAUST_EXTERIOR,
                    com.example.openobd.domain.acoustics.DriveCondition.ACCELERATING,
                    72.0, // Exhaust leak rumble (20-100 Hz)
                ),
                Triple(
                    com.example.openobd.domain.acoustics.AcousticZone.CABIN_FRONT,
                    com.example.openobd.domain.acoustics.DriveCondition.CRUISING,
                    180.0, // Normal cabin noise
                ),
            )
            var step = 0
            val sr = com.example.openobd.domain.acoustics.AcousticDsp.SAMPLE_RATE_HZ
            val n = com.example.openobd.domain.acoustics.AcousticDsp.FFT_SIZE
            val pcm = ShortArray(n)
            while (isActive) {
                val (zone, cond, freqHz) = scenarios[(step / 5) % scenarios.size]
                val amp = when (zone) {
                    com.example.openobd.domain.acoustics.AcousticZone.CABIN_FRONT -> 0.045
                    com.example.openobd.domain.acoustics.AcousticZone.ENGINE_BAY -> 0.24
                    else -> 0.20
                }
                val rpm = when (cond) {
                    com.example.openobd.domain.acoustics.DriveCondition.IDLE_STATIONARY -> 820.0
                    com.example.openobd.domain.acoustics.DriveCondition.ACCELERATING -> 4200.0
                    else -> 2400.0
                }
                val speed = when (cond) {
                    com.example.openobd.domain.acoustics.DriveCondition.IDLE_STATIONARY -> 0.0
                    com.example.openobd.domain.acoustics.DriveCondition.ACCELERATING -> 86.0
                    else -> 72.0
                }
                val phaseOffset = step * 0.37
                for (i in 0 until n) {
                    val t = i.toDouble() / sr
                    var sig = amp * kotlin.math.sin(2.0 * kotlin.math.PI * freqHz * t + phaseOffset)
                    // Add subtle broadband engine harmonic + floor
                    sig += amp * 0.25 * kotlin.math.sin(2.0 * kotlin.math.PI * (freqHz * 0.5) * t)
                    if (zone == com.example.openobd.domain.acoustics.AcousticZone.ENGINE_BAY && i % 128 in 0..5) {
                        sig += 0.32 * kotlin.math.sin(2.0 * kotlin.math.PI * 210.0 * t) // impulsive knock
                    }
                    pcm[i] = (sig.coerceIn(-0.98, 0.98) * 32767.0).toInt().toShort()
                }
                val frame = com.example.openobd.domain.acoustics.AcousticDsp.analyzePcmFrame(
                    pcm = pcm,
                    sampleCount = n,
                    deviceId = -100 - ((step / 5) % scenarios.size),
                    deviceName = if (zone == com.example.openobd.domain.acoustics.AcousticZone.ENGINE_BAY) "Sim Wireless BT Mic" else "Sim Phone Mic",
                    zone = zone,
                    driveCondition = cond,
                    rpm = rpm,
                    speedKmh = speed,
                    isSimulated = true,
                )
                ingestAcousticFrame(frame, overrideSelectedZone = zone, overrideCondition = cond)
                step++
                delay(240L)
            }
        }
    }

    private fun ingestAcousticFrame(
        frame: com.example.openobd.domain.acoustics.AcousticFrame,
        overrideSelectedZone: com.example.openobd.domain.acoustics.AcousticZone? = null,
        overrideCondition: com.example.openobd.domain.acoustics.DriveCondition? = null,
    ) {
        acousticEngine.ingest(frame)
        val summaries = acousticEngine.buildZoneSummaries()
        val findings = acousticEngine.analyzeFaults(summaries)
        val cur = _acousticUiState.value
        val frameZone = com.example.openobd.domain.acoustics.AcousticZone.entries
            .firstOrNull { it.name == frame.zone } ?: cur.selectedZone
        val zoneSummary = summaries.filter { it.zone == frameZone }.maxByOrNull { it.avgSplDb }
        val zoneSev = zoneSummary?.severity ?: com.example.openobd.domain.acoustics.ZoneSeverity.NORMAL
        val nowMs = frame.timestampMs
        val lastLogMs = lastNoiseEventLogByZoneMs[frameZone.name] ?: 0L
        val isNotableSpike = zoneSev == com.example.openobd.domain.acoustics.ZoneSeverity.ABNORMAL ||
            zoneSev == com.example.openobd.domain.acoustics.ZoneSeverity.ELEVATED
        val minIntervalMs = if (isNotableSpike) 1_600L else 4_000L
        if (nowMs - lastLogMs >= minIntervalMs) {
            lastNoiseEventLogByZoneMs[frameZone.name] = nowMs
            val topFinding = findings.firstOrNull { it.zone == frameZone }
            val entry = com.example.openobd.domain.car3d.AcousticNoiseLogEntry(
                id = noiseEventIdSeq.getAndIncrement(),
                timestampMs = nowMs,
                zone = frameZone,
                splDb = frame.estimatedSplDb,
                dominantHz = frame.dominantFreqHz,
                rpm = frame.rpm,
                speedKmh = frame.speedKmh,
                severity = zoneSev,
                hint = topFinding?.title ?: when {
                    frame.dominantFreqHz in 1500.0..3200.0 -> "Belt / pulley harmonic band"
                    frame.dominantFreqHz in 3200.0..5500.0 -> "Turbo / alternator whine band"
                    frame.dominantFreqHz in 100.0..300.0 -> "Engine / knock / exhaust resonance"
                    frame.dominantFreqHz < 100.0 -> "Low exhaust / road rumble"
                    else -> "${zoneSev.label} zone level"
                },
                isSimulated = frame.isSimulated,
            )
            _noiseEventLog.value = (listOf(entry) + _noiseEventLog.value).take(40)
        }
        _acousticUiState.value = cur.copy(
            selectedZone = overrideSelectedZone ?: cur.selectedZone,
            driveCondition = overrideCondition ?: com.example.openobd.domain.acoustics.DriveCondition.entries
                .firstOrNull { it.name == frame.driveCondition } ?: cur.driveCondition,
            liveFramesByDevice = cur.liveFramesByDevice + (frame.deviceId to frame),
            latestFrame = frame,
            zoneSummaries = summaries,
            findings = findings,
            totalSamplesLogged = acousticEngine.totalSampleCount(),
        )
    }

    fun generateAcousticReport() {
        val report = acousticEngine.generateReport(vehicleProfile.value.displayTitle())
        _acousticUiState.value = _acousticUiState.value.copy(
            report = report,
            zoneSummaries = report.zoneSummaries,
            findings = report.findings,
            statusMessage = "Diagnostic report ready — NVH score ${report.overallScore}/100 (${report.findings.size} finding${if (report.findings.size == 1) "" else "s"}).",
        )
    }

    fun resetAcousticData() {
        acousticEngine.reset()
        lastNoiseEventLogByZoneMs.clear()
        _noiseEventLog.value = emptyList()
        _acousticUiState.value = _acousticUiState.value.copy(
            liveFramesByDevice = emptyMap(),
            latestFrame = null,
            zoneSummaries = emptyList(),
            findings = emptyList(),
            report = null,
            totalSamplesLogged = 0,
            statusMessage = "Acoustic map cleared. Start capture to map vehicle noise again.",
        )
    }

    fun exportAcousticReportCsvUri(
        report: com.example.openobd.domain.acoustics.AcousticDiagnosticReport,
    ): Pair<Uri, String>? {
        return runCatching {
            val safeVehicle = vehicleProfile.value.displayTitle()
                .lowercase(java.util.Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "vehicle" }
            val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                .format(java.util.Date(report.generatedAtMs))
            val fileName = "openobd_acoustics_${safeVehicle}_${stamp}.csv"
            val app = getApplication<Application>()
            val dir = File(app.cacheDir, "telemetry_exports").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeText(report.buildCsv())
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            uri to fileName
        }.onFailure {
            _uiMessages.tryEmit("Acoustic CSV export failed: ${it.localizedMessage ?: "unknown error"}")
        }.getOrNull()
    }

    fun setEgtFuelType(fuelType: com.example.openobd.domain.egt.EgtFuelType) {
        _egtUiState.value = _egtUiState.value.copy(fuelType = fuelType)
    }

    fun updateEgtTurbineConfig(config: com.example.openobd.domain.egt.TurbineCalculatorConfig) {
        val norm = config.normalized()
        _egtUiState.value = _egtUiState.value.copy(turbineConfig = norm)
        val snap = _snapshot.value
        if (snap != null && !_egtUiState.value.isSimulating && _egtUiState.value.isObdConnected) {
            val cur = _egtUiState.value
            val updated = egtCalculator.calculate(snap, cur.sensorBundle, cur.fuelType, norm, isSimulation = false)
            _egtUiState.value = cur.copy(
                latest = updated,
                history = egtCalculator.historySnapshot(),
                peaks = egtCalculator.peakSummary(),
            )
        }
    }

    fun resetEgtPeaks() {
        egtCalculator.reset()
        _egtUiState.value = _egtUiState.value.copy(
            latest = null,
            history = emptyList(),
            peaks = com.example.openobd.domain.egt.EgtPeakSummary(),
        )
    }

    fun toggleEgtSimulation() {
        if (egtSimJob?.isActive == true) {
            egtSimJob?.cancel()
            egtSimJob = null
            _egtUiState.value = _egtUiState.value.copy(
                isSimulating = false,
                statusHint = if (_egtUiState.value.isObdConnected) {
                    "Connected — streaming OBD-II airflow, AFR & thermal estimates."
                } else {
                    "Connect OBD-II adapter or start Safety Sim to monitor EGT & turbine efficiency."
                },
            )
            return
        }
        if (rejectSimIfRealVehicleConnected("EGT")) return
        _egtUiState.value = _egtUiState.value.copy(
            isSimulating = true,
            statusHint = "Safety Simulation Mode active — synthetic boost pull & thermal sweep.",
        )
        egtSimJob = viewModelScope.launch {
            var tick = 0
            while (isActive) {
                val t = tick * 0.2
                val pull = ((kotlin.math.sin(t * 0.55 - 1.2) + 1.0) / 2.0).coerceIn(0.0, 1.0)
                val rpm = 1400.0 + pull * 5100.0
                val load = 22.0 + pull * 76.0
                val mapKpa = 45.0 + pull * 195.0 // up to ~20 psi boost
                val mafGps = 12.0 + pull * 168.0
                val cur = _egtUiState.value
                val lambda = when (cur.fuelType) {
                    com.example.openobd.domain.egt.EgtFuelType.DIESEL -> 2.4 - pull * 1.05
                    else -> 1.01 - pull * 0.14
                }
                val simSnap = VehicleHealthSnapshot(
                    timestampMs = System.currentTimeMillis(),
                    rpm = rpm,
                    speedKmh = 35.0 + pull * 125.0,
                    coolantTempC = 91.0,
                    intakeAirTempC = 28.0 + pull * 16.0,
                    mafGramsPerSec = mafGps,
                    throttlePercent = 12.0 + pull * 88.0,
                    engineLoadPercent = load,
                    mapKpa = mapKpa,
                )
                val simBundle = com.example.openobd.domain.egt.EgtObdSensorBundle(
                    commandedLambda = lambda,
                    baroKpa = 101.3,
                    timingAdvanceDeg = 22.0 - pull * 14.0,
                )
                val sample = egtCalculator.calculate(
                    snapshot = simSnap,
                    bundle = simBundle,
                    fuelType = cur.fuelType,
                    config = cur.turbineConfig,
                    isSimulation = true,
                )
                _egtUiState.value = cur.copy(
                    latest = sample,
                    history = egtCalculator.historySnapshot(),
                    peaks = egtCalculator.peakSummary(),
                    sensorBundle = simBundle,
                )
                tick++
                delay(200L)
            }
        }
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

    fun updateEngineDisplacementL(displacementL: Double) {
        _userDisplacementOverride.value = true
        val current = settings.value.dynoConfig
        updateDynoConfig(current.copy(engineDisplacementL = displacementL.coerceIn(0.6, 8.0)))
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
        if (rejectSimIfRealVehicleConnected("Drag")) return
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
                if (t is kotlinx.coroutines.CancellationException) throw t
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

    fun runExportPairInBackground(
        label: String,
        onReady: (Pair<Uri, String>) -> Unit,
        producer: () -> Pair<Uri, String>?,
    ) {
        viewModelScope.launch {
            val exported = withContext(Dispatchers.IO) {
                try {
                    producer()
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    _uiMessages.tryEmit("Export failed ($label): ${t.localizedMessage ?: "unknown error"}")
                    null
                }
            }
            if (exported != null) {
                onReady(exported)
            }
        }
    }

    fun runExportUriInBackground(
        label: String,
        onReady: (Uri) -> Unit,
        producer: () -> Uri?,
    ) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                try {
                    producer()
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    _uiMessages.tryEmit("Export failed ($label): ${t.localizedMessage ?: "unknown error"}")
                    null
                }
            }
            if (uri != null) {
                onReady(uri)
            }
        }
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

    private fun writeTrackExportFile(
        dataset: com.example.openobd.domain.export.TrackExportDataset,
        format: com.example.openobd.domain.export.SessionExportFormat,
        content: String,
    ): Pair<Uri, String>? {
        return runCatching {
            val nowMs = System.currentTimeMillis()
            val fileName = com.example.openobd.domain.export.TrackSessionExporter.buildFileName(
                dataset = dataset,
                format = format,
                vehicleTitle = vehicleProfile.value.displayTitle(),
                timestampMs = nowMs,
            )
            val app = getApplication<Application>()
            val dir = File(app.cacheDir, "telemetry_exports").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeText(content)
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            uri to fileName
        }.onFailure {
            _uiMessages.tryEmit("Export failed: ${it.localizedMessage ?: "unknown error"}")
        }.getOrNull()
    }

    fun exportLiveDynoUri(
        format: com.example.openobd.domain.export.SessionExportFormat,
    ): Pair<Uri, String>? {
        val samples = _livePowerSamples.value
        if (samples.isEmpty()) {
            _uiMessages.tryEmit("No live dyno samples recorded yet.")
            return null
        }
        val content = com.example.openobd.domain.export.TrackSessionExporter.formatLiveDyno(
            samples = samples,
            peaks = _livePowerPeak.value,
            config = settings.value.dynoConfig,
            fuelProfile = _livePowerFuelProfile.value,
            mode = _livePowerMode.value,
            vehicleTitle = vehicleProfile.value.displayTitle(),
            unitSystem = settings.value.unitSystem,
            format = format,
        )
        return writeTrackExportFile(com.example.openobd.domain.export.TrackExportDataset.LIVE_DYNO, format, content)
    }

    fun exportDragRunJsonUri(run: SavedDragRun): Pair<Uri, String>? {
        val content = com.example.openobd.domain.export.TrackSessionExporter.formatDragRuns(
            runs = listOf(run),
            vehicleTitle = vehicleProfile.value.displayTitle(),
            unitSystem = settings.value.unitSystem,
            format = com.example.openobd.domain.export.SessionExportFormat.JSON,
        )
        return writeTrackExportFile(
            com.example.openobd.domain.export.TrackExportDataset.DRAG_RUNS,
            com.example.openobd.domain.export.SessionExportFormat.JSON,
            content,
        )
    }

    fun exportAllDragRunsUri(
        format: com.example.openobd.domain.export.SessionExportFormat,
    ): Pair<Uri, String>? {
        val runs = savedDragRuns.value
        if (runs.isEmpty()) {
            _uiMessages.tryEmit("No telemetry runs saved yet.")
            return null
        }
        val content = com.example.openobd.domain.export.TrackSessionExporter.formatDragRuns(
            runs = runs,
            vehicleTitle = vehicleProfile.value.displayTitle(),
            unitSystem = settings.value.unitSystem,
            format = format,
        )
        return writeTrackExportFile(com.example.openobd.domain.export.TrackExportDataset.DRAG_RUNS, format, content)
    }

    fun exportGForceSessionUri(
        format: com.example.openobd.domain.export.SessionExportFormat,
    ): Pair<Uri, String>? {
        val samples = gForceLogBuffer.snapshot()
        if (samples.isEmpty()) {
            _uiMessages.tryEmit("No G-force telemetry samples recorded yet.")
            return null
        }
        val cur = _gForceUiState.value
        val content = com.example.openobd.domain.export.TrackSessionExporter.formatGForce(
            samples = samples,
            peaks = cur.peaks,
            mountMode = cur.mountMode,
            filterMode = cur.filterMode,
            calibration = cur.calibration,
            isSimulated = cur.isSimulating,
            vehicleTitle = vehicleProfile.value.displayTitle(),
            format = format,
        )
        return writeTrackExportFile(com.example.openobd.domain.export.TrackExportDataset.G_FORCE_SESSION, format, content)
    }

    fun exportEgtSessionUri(
        format: com.example.openobd.domain.export.SessionExportFormat,
    ): Pair<Uri, String>? {
        val cur = _egtUiState.value
        if (cur.history.isEmpty()) {
            _uiMessages.tryEmit("No EGT telemetry samples recorded yet.")
            return null
        }
        val content = com.example.openobd.domain.export.TrackSessionExporter.formatEgt(
            samples = cur.history,
            peaks = cur.peaks,
            fuelType = cur.fuelType,
            config = cur.turbineConfig,
            isSimulated = cur.isSimulating,
            vehicleTitle = vehicleProfile.value.displayTitle(),
            format = format,
        )
        return writeTrackExportFile(com.example.openobd.domain.export.TrackExportDataset.EGT_SESSION, format, content)
    }

    private fun buildDrumDynoMetadata(
        modeLabel: String,
        isSimulated: Boolean,
        exportedAtMs: Long,
    ): com.example.openobd.domain.dyno.DrumDynoReportMetadata {
        val cfg = settings.value.dynoConfig.normalized()
        return com.example.openobd.domain.dyno.DrumDynoReportMetadata(
            vehicleTitle = vehicleProfile.value.displayTitle(),
            engineDisplacementL = cfg.engineDisplacementL,
            fuelProfileLabel = _livePowerFuelProfile.value.label,
            drivetrainLabel = cfg.drivetrain.label,
            drivetrainLossPct = cfg.effectiveLossPct,
            totalWeightKg = cfg.totalWeightKg,
            saeCorrectionEnabled = cfg.useSaeCorrection,
            unitSystem = settings.value.unitSystem,
            modeLabel = modeLabel,
            isSimulated = isSimulated,
            exportedAtMs = exportedAtMs,
        )
    }

    fun exportDrumDynoCsvUri(
        summary: com.example.openobd.domain.dyno.DrumDynoCurveSummary,
        baseline: com.example.openobd.domain.dyno.DrumDynoCurveSummary?,
        modeLabel: String,
    ): Pair<Uri, String>? {
        if (summary.points.size < 2) {
            _uiMessages.tryEmit("Record or run a dyno curve before exporting CSV.")
            return null
        }
        return runCatching {
            val nowMs = System.currentTimeMillis()
            val isSim = summary.isSimulated || connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
            val meta = buildDrumDynoMetadata(modeLabel, isSim, nowMs)
            val fileName = com.example.openobd.domain.dyno.SimulatedDynoReportExporter.buildSafeFileName(
                vehicleTitle = meta.vehicleTitle,
                extension = "csv",
                exportedAtMs = nowMs,
            )
            val csv = com.example.openobd.domain.dyno.SimulatedDynoReportExporter.formatCsv(summary, meta, baseline)
            val app = getApplication<Application>()
            val dir = File(app.cacheDir, "telemetry_exports").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeText(csv)
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            uri to fileName
        }.onFailure {
            _uiMessages.tryEmit("Dyno CSV export failed: ${it.localizedMessage ?: "unknown error"}")
        }.getOrNull()
    }

    fun exportDrumDynoPdfUri(
        summary: com.example.openobd.domain.dyno.DrumDynoCurveSummary,
        baseline: com.example.openobd.domain.dyno.DrumDynoCurveSummary?,
        modeLabel: String,
    ): Pair<Uri, String>? {
        if (summary.points.size < 2) {
            _uiMessages.tryEmit("Record or run a dyno curve before exporting PDF.")
            return null
        }
        return runCatching {
            val nowMs = System.currentTimeMillis()
            val isSim = summary.isSimulated || connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
            val meta = buildDrumDynoMetadata(modeLabel, isSim, nowMs)
            val fileName = com.example.openobd.domain.dyno.SimulatedDynoReportExporter.buildSafeFileName(
                vehicleTitle = meta.vehicleTitle,
                extension = "pdf",
                exportedAtMs = nowMs,
            )
            val app = getApplication<Application>()
            val dir = File(app.cacheDir, "telemetry_exports").apply { mkdirs() }
            val file = File(dir, fileName)
            com.example.openobd.data.export.DrumDynoPdfGenerator.writePdfReport(
                outputFile = file,
                summary = summary,
                metadata = meta,
                baseline = baseline,
            )
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            uri to fileName
        }.onFailure {
            _uiMessages.tryEmit("Dyno PDF export failed: ${it.localizedMessage ?: "unknown error"}")
        }.getOrNull()
    }

    fun exportTrackBundleJsonUri(): Pair<Uri, String>? {
        val nowMs = System.currentTimeMillis()
        val title = vehicleProfile.value.displayTitle()
        val units = settings.value.unitSystem
        val dyno = _livePowerSamples.value.takeIf { it.isNotEmpty() }?.let {
            com.example.openobd.domain.export.TrackSessionExporter.buildLiveDynoModel(
                samples = it,
                peaks = _livePowerPeak.value,
                config = settings.value.dynoConfig,
                fuelProfile = _livePowerFuelProfile.value,
                mode = _livePowerMode.value,
                vehicleTitle = title,
                unitSystem = units,
                exportedAtMs = nowMs,
            )
        }
        val runs = savedDragRuns.value.takeIf { it.isNotEmpty() }?.let {
            com.example.openobd.domain.export.TrackSessionExporter.buildDragRunsModel(it, title, units, nowMs)
        }
        val curG = _gForceUiState.value
        val gForce = gForceLogBuffer.snapshot().takeIf { it.isNotEmpty() }?.let {
            com.example.openobd.domain.export.TrackSessionExporter.buildGForceModel(
                samples = it,
                peaks = curG.peaks,
                mountMode = curG.mountMode,
                filterMode = curG.filterMode,
                calibration = curG.calibration,
                isSimulated = curG.isSimulating,
                vehicleTitle = title,
                exportedAtMs = nowMs,
            )
        }
        val curE = _egtUiState.value
        val egt = curE.history.takeIf { it.isNotEmpty() }?.let {
            com.example.openobd.domain.export.TrackSessionExporter.buildEgtModel(
                samples = it,
                peaks = curE.peaks,
                fuelType = curE.fuelType,
                config = curE.turbineConfig,
                isSimulated = curE.isSimulating,
                vehicleTitle = title,
                exportedAtMs = nowMs,
            )
        }
        if (dyno == null && runs == null && gForce == null && egt == null) {
            _uiMessages.tryEmit("Record dyno, runs, G-force, or EGT telemetry before exporting.")
            return null
        }
        val content = com.example.openobd.domain.export.TrackSessionExporter.formatCombinedBundleJson(
            vehicleTitle = title,
            unitSystem = units,
            dyno = dyno,
            dragRuns = runs,
            gForce = gForce,
            egt = egt,
            exportedAtMs = nowMs,
        )
        return writeTrackExportFile(
            com.example.openobd.domain.export.TrackExportDataset.TRACK_BUNDLE,
            com.example.openobd.domain.export.SessionExportFormat.JSON,
            content,
        )
    }

    private var lastCar3dHydrateKey: String = ""

    fun exportObdDiagnosticLogUri(): Pair<Uri, String>? = obdSessionLogger.exportToCacheUri()

    fun obdDiagnosticLogBytes(): Long = obdSessionLogger.sizeBytes()

    fun readObdDiagnosticLogTail(maxChars: Int = 16_000): String = obdSessionLogger.readTail(maxChars)

    fun clearObdDiagnosticLog() = obdSessionLogger.clear()

    private fun resolveFileName(uri: Uri): String {
        var name = "gemma_model.task"
        runCatching {
            getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = c.getString(idx) ?: name
                }
            }
        }
        return name
    }

    // --- All-Libs Unified Hub (18 Dedicated Libs, Smart Cleanup & Guided Help) ---
    fun openAllLibsHub() {
        _isToolHubOpen.value = false
        _isAllLibsHubOpen.value = true
        if (_allLibsHubUiState.value.report == null && !_allLibsHubUiState.value.isRunning) {
            runAllLibsUnifiedCheck()
        }
    }

    fun closeAllLibsHub() {
        _isAllLibsHubOpen.value = false
    }

    fun toggleUnifiedLib(libId: com.example.openobd.domain.unified.UnifiedLibId) {
        val cur = _allLibsHubUiState.value.selectedLibs
        val next = if (libId in cur) cur - libId else cur + libId
        _allLibsHubUiState.value = _allLibsHubUiState.value.copy(selectedLibs = next)
    }

    fun applyUnifiedPreset(preset: com.example.openobd.domain.unified.UnifiedRunPreset) {
        val det = _detectedVehicle.value
        val prof = vehicleProfile.value
        val isHonda = det.isHondaPlatform ||
            det.make.contains("honda", ignoreCase = true) ||
            prof.make.contains("honda", ignoreCase = true) ||
            prof.make.contains("acura", ignoreCase = true)
        _allLibsHubUiState.value = _allLibsHubUiState.value.copy(
            selectedLibs = com.example.openobd.domain.unified.AllLibsHubEngine.presetSelection(preset, isHonda),
        )
    }

    fun cancelAllLibsRun() {
        allLibsHubJob?.cancel()
        allLibsHubJob = null
        _allLibsHubUiState.value = _allLibsHubUiState.value.copy(isRunning = false, activeStepTitle = "Stopped by user")
    }

    fun toggleUnifiedCleanupOption(option: com.example.openobd.domain.unified.CleanupOptionId) {
        val cur = _allLibsHubUiState.value.selectedCleanupOptions
        val next = if (option in cur) cur - option else cur + option
        _allLibsHubUiState.value = _allLibsHubUiState.value.copy(selectedCleanupOptions = next)
    }

    fun runAllLibsUnifiedCheck() {
        allLibsHubJob?.cancel()
        val selected = _allLibsHubUiState.value.selectedLibs
        if (selected.isEmpty()) {
            _uiMessages.tryEmit("Select at least one library or check to run.")
            return
        }
        allLibsHubJob = viewModelScope.launch {
            _allLibsHubUiState.value = _allLibsHubUiState.value.copy(
                isRunning = true,
                progressFraction = 0.05f,
                activeStepTitle = "Preparing vehicle context...",
                error = null,
            )
            try {
                val report = withContext(Dispatchers.IO) {
                    val prof = vehicleProfile.value
                    val det = _detectedVehicle.value
                    val ecuVin = _ecuInfo.value?.vinInfo?.vin.orEmpty()
                    val effectiveVin = ecuVin.ifBlank { prof.vin }.trim().uppercase(java.util.Locale.US)
                    val detTitle = det.displayTitle.takeUnless { it == "Undetected Vehicle" }.orEmpty()
                    val effectiveLabel = detTitle.ifBlank {
                        listOf(prof.year, prof.make, prof.model).filter { it.isNotBlank() }.joinToString(" ").trim()
                    }.ifBlank { "Unidentified Vehicle" }
                    val (splitMake, splitModel) = com.example.openobd.domain.bridge.VehicleMakeNormalizer.splitMakeAndModel(effectiveLabel)
                    val (normMake, normModel) = com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine
                        .normalizeQueryMakeAndModel(det.make.ifBlank { prof.make }.ifBlank { splitMake }, det.model.ifBlank { prof.model }.ifBlank { splitModel })
                    val vinDecode = if (effectiveVin.isNotEmpty()) runCatching { caruspexRepository.decodeVin(effectiveVin) }.getOrNull() else null
                    val vinGen = vinDecode?.matchedGeneration
                    val effMake = (vinGen?.brand ?: normMake.ifBlank { vinDecode?.brands?.substringBefore(',')?.trim().orEmpty() }).trim()
                    val effModel = (vinGen?.model ?: normModel).trim()
                    val effYear = vinDecode?.modelYear
                        ?: det.year.toIntOrNull()
                        ?: prof.year.toIntOrNull()
                        ?: com.example.openobd.domain.bridge.VehicleMakeNormalizer.extractYear(effectiveLabel)
                    val lookupLabel = listOfNotNull(effYear?.toString(), effMake, effModel).filter { it.isNotBlank() }.joinToString(" ").ifBlank { effectiveLabel }
                    val isHonda = det.isHondaPlatform || effMake.contains("honda", ignoreCase = true) || effMake.contains("acura", ignoreCase = true)
                    val isConnected = _connectionState.value.state == ConnectionState.CONNECTED
                    val isSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
                    val detectedFuel = det.fuelType.label.takeUnless {
                        it.isBlank() || it.contains("Unknown", ignoreCase = true) || it.contains("Detecting", ignoreCase = true)
                    } ?: _ecuInfo.value?.fuelTypeLabel?.takeUnless {
                        it.isBlank() || it.contains("Unknown", ignoreCase = true) || it.contains("Detecting", ignoreCase = true)
                    }.orEmpty()

                    val results = mutableListOf<com.example.openobd.domain.unified.UnifiedLibCheckResult>()
                    val allLibs = com.example.openobd.domain.unified.UnifiedLibId.entries
                    var done = 0
                    fun reportProgress(title: String) {
                        val frac = (done.toFloat() / allLibs.size.coerceAtLeast(1)).coerceIn(0.05f, 0.99f)
                        _allLibsHubUiState.value = _allLibsHubUiState.value.copy(progressFraction = frac, activeStepTitle = title)
                    }

                    // Shared caches populated when selected (pre-hydrate Caruspex generations so OBDb/opendbc match exact gen)
                    var cpxGens: List<com.example.openobd.domain.caruspex.CaruspexGeneration> = if (
                        com.example.openobd.domain.unified.UnifiedLibId.CARUSPEX_INTEL in selected ||
                        com.example.openobd.domain.unified.UnifiedLibId.OBDB_SIGNALSETS in selected ||
                        com.example.openobd.domain.unified.UnifiedLibId.OPENDBC_CAN in selected
                    ) {
                        val fromVin = vinGen?.let { listOf(it) }.orEmpty()
                        val byLabel = if (lookupLabel.isNotBlank()) runCatching { caruspexRepository.searchGenerations(lookupLabel, brandFilter = if (effMake.length >= 2) effMake else "ALL", limit = 80) }.getOrDefault(emptyList()) else emptyList()
                        val combined = (fromVin + byLabel).distinctBy { it.key }
                        if (effYear != null && effYear > 1900) {
                            val exact = combined.filter { g -> effYear in (if (g.yearFrom > 0) g.yearFrom else 1900)..(if (g.yearTo > 0) g.yearTo else 2100) }
                            (fromVin + exact.ifEmpty { combined }.sortedByDescending { it.socketSpot != null }).distinctBy { it.key }.take(5)
                        } else combined.take(5)
                    } else emptyList()
                    var cpxRecalls: List<Pair<String, com.example.openobd.domain.caruspex.CaruspexRecall>> = emptyList()
                    var cpxEcusCount = 0
                    var cpxResetsCount = 0
                    var dlcSocket = ""
                    var obdbMatched: List<String> = emptyList()
                    var dbcMatched: List<String> = emptyList()
                    var primaryEngine: com.example.openobd.domain.connectors.Gor3aEngineSpec? = null
                    var meterMatch: com.example.openobd.domain.connectors.MeterAppVehicleRecord? = null
                    var cachedGuideCount = 0
                    var vitalCount = 0

                    // Optional live bus refresh if connected & selected
                    var snap = _snapshot.value
                    var liveDtcs = _dtcs.value
                    if (isConnected && com.example.openobd.domain.unified.UnifiedLibId.OBD_LIVE_DTC in selected) {
                        reportProgress("Polling live OBD-II DTCs & telemetry...")
                        val supported = _connectionState.value.initReport?.supportedPids ?: emptySet()
                        runCatching {
                            withExclusiveObdBus {
                                liveDtcs = protocolEngine.readAllDtcs()
                                snap = protocolEngine.pollSnapshot(supported)
                            }
                        }
                        if (!protocolEngine.lastDtcReadLinkLost) _dtcs.value = liveDtcs
                        snap?.let { _snapshot.value = it }
                    }
                    val uniqueDtcList = liveDtcs.distinctBy { it.code.uppercase(java.util.Locale.US) }.take(12)
                    val uniqueCodes = uniqueDtcList.map { it.code.uppercase(java.util.Locale.US) }

                    // Ensure selected offline DBs load cleanly
                    if (com.example.openobd.domain.unified.UnifiedLibId.OBDEX_CC0 in selected) runCatching { obdexRepository.ensureLoaded() }
                    if (com.example.openobd.domain.unified.UnifiedLibId.WAL33D_DTC in selected ||
                        com.example.openobd.domain.unified.UnifiedLibId.GOR3A_SPECS in selected ||
                        com.example.openobd.domain.unified.UnifiedLibId.METERAPP_DB in selected
                    ) runCatching { connectorLibsRepository.ensureLoaded() }
                    if (com.example.openobd.domain.unified.UnifiedLibId.MECH_OBDIUM in selected) runCatching { mechObdiumRepository.ensureLoaded() }

                    for (lib in allLibs) {
                        done++
                        if (lib !in selected) {
                            results += com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                id = lib,
                                status = com.example.openobd.domain.unified.UnifiedCheckStatus.SKIPPED,
                                headline = "Unchecked — skipped by user",
                            )
                            continue
                        }
                        reportProgress("Checking ${lib.title}...")
                        val t0 = System.currentTimeMillis()
                        val res = when (lib) {
                            com.example.openobd.domain.unified.UnifiedLibId.OBD_LIVE_DTC -> {
                                if (!isConnected) com.example.openobd.domain.unified.UnifiedLibCheckResult(lib, com.example.openobd.domain.unified.UnifiedCheckStatus.OFFLINE, "No OBD adapter connected")
                                else {
                                    val st = if (uniqueCodes.isEmpty()) com.example.openobd.domain.unified.UnifiedCheckStatus.PASS else com.example.openobd.domain.unified.UnifiedCheckStatus.FAIL
                                    com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                        lib, st,
                                        "${uniqueCodes.size} active/pending DTC(s) · RPM ${snap?.rpm?.toInt() ?: "—"} · ${snap?.voltageV?.let { String.format(java.util.Locale.US, "%.1fV", it) } ?: "—"}",
                                        details = listOfNotNull(
                                            if (uniqueCodes.isNotEmpty()) "Codes: ${uniqueCodes.joinToString(", ")}" else "Zero emissions/engine DTCs reported",
                                            snap?.coolantTempC?.let { "Coolant: ${it.toInt()} °C" },
                                            snap?.ltftPercent?.let { "LTFT: ${String.format(java.util.Locale.US, "%+.1f%%", it)}" },
                                        ),
                                        hitCount = uniqueCodes.size,
                                        jumpArg = uniqueCodes.firstOrNull().orEmpty(),
                                    )
                                }
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.UDS_MULTI_ECU -> {
                                val fs = _fullScanReport.value
                                when {
                                    !isConnected -> com.example.openobd.domain.unified.UnifiedLibCheckResult(lib, com.example.openobd.domain.unified.UnifiedCheckStatus.OFFLINE, "Connect OBD to sweep ABS/BCM/SRS/TCM")
                                    fs == null -> com.example.openobd.domain.unified.UnifiedLibCheckResult(lib, com.example.openobd.domain.unified.UnifiedCheckStatus.INFO, "Ready — run 1-Click Scan to probe UDS modules")
                                    else -> {
                                        val faulted = fs.modules.count { it.status == com.example.openobd.domain.obd.EcuModuleScanStatus.FAULTS_FOUND }
                                        com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                            lib,
                                            if (faulted > 0) com.example.openobd.domain.unified.UnifiedCheckStatus.WARN else com.example.openobd.domain.unified.UnifiedCheckStatus.PASS,
                                            "${fs.respondingCount} ECU(s) responded · $faulted with faults",
                                            details = fs.modules.take(6).map { "${it.module.id} (${it.module.txHeader}): ${it.status.name}" },
                                            hitCount = fs.respondingCount,
                                        )
                                    }
                                }
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.HONDA_HDS -> {
                                if (!isHonda) com.example.openobd.domain.unified.UnifiedLibCheckResult(lib, com.example.openobd.domain.unified.UnifiedCheckStatus.INFO, "Standby — ready for Honda/Acura vehicles")
                                else {
                                    val sysCnt = runCatching { hondaDatabaseStore.systems(query = "").size }.getOrDefault(0)
                                    val canCnt = runCatching { hondaDatabaseStore.canRules().values.sumOf { it.size } }.getOrDefault(0)
                                    val dtcHits = uniqueCodes.mapNotNull { c -> runCatching { hondaDatabaseStore.lookupDtc(c).firstOrNull() }.getOrNull() }
                                    com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                        lib,
                                        if (dtcHits.isNotEmpty()) com.example.openobd.domain.unified.UnifiedCheckStatus.WARN else com.example.openobd.domain.unified.UnifiedCheckStatus.PASS,
                                        "Honda matched: $sysCnt systems · $canCnt CAN rules · ${dtcHits.size} DTC hit(s)",
                                        details = dtcHits.take(4).map { "${it.system} ${it.code}: ${it.description}" },
                                        hitCount = sysCnt,
                                        jumpArg = uniqueCodes.firstOrNull().orEmpty(),
                                    )
                                }
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.OBDB_SIGNALSETS -> {
                                val cat = runCatching { obdbRepository.loadCatalog().vehicles }.getOrDefault(emptyList())
                                val aliases = runCatching { caruspexRepository.loadObdbAliases() }.getOrDefault(emptyList())
                                val bridge = com.example.openobd.domain.bridge.UnifiedVehicleLibraryBridge.matchVehicle(
                                    vehicleLabel = lookupLabel.ifBlank { effMake },
                                    obdbCatalog = cat,
                                    dbcEntries = emptyList(),
                                    caruspexGenerations = cpxGens,
                                    caruspexPidPacks = emptyList(),
                                    obdbAliases = aliases,
                                    modelYear = effYear,
                                    maxPerLibrary = 5,
                                )
                                obdbMatched = (listOfNotNull(det.matchedObdbRepo?.takeIf { it.isNotBlank() }) + bridge.obdbMatches.map { it.repo }).distinct().take(5)
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (obdbMatched.isNotEmpty()) com.example.openobd.domain.unified.UnifiedCheckStatus.PASS else com.example.openobd.domain.unified.UnifiedCheckStatus.INFO,
                                    if (obdbMatched.isNotEmpty()) "${obdbMatched.size} repo(s): ${obdbMatched.take(3).joinToString(", ")}" else "${cat.size} vehicles indexed (no exact match)",
                                    details = obdbMatched.map { "Repo: $it" },
                                    hitCount = obdbMatched.size,
                                    jumpArg = obdbMatched.firstOrNull().orEmpty(),
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.OPENDBC_CAN -> {
                                val idx = runCatching { opendbcRepository.loadIndex().entries }.getOrDefault(emptyList())
                                val bridge = com.example.openobd.domain.bridge.UnifiedVehicleLibraryBridge.matchVehicle(
                                    vehicleLabel = lookupLabel.ifBlank { effMake },
                                    obdbCatalog = emptyList(),
                                    dbcEntries = idx,
                                    caruspexGenerations = cpxGens,
                                    caruspexPidPacks = emptyList(),
                                    obdbAliases = emptyList(),
                                    modelYear = effYear,
                                    maxPerLibrary = 4,
                                )
                                dbcMatched = (listOfNotNull(det.matchedDbcName?.takeIf { it.isNotBlank() }) + bridge.dbcMatches.map { "${it.name} (${it.msgCount}m/${it.sigCount}s)" }).distinct().take(4)
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (dbcMatched.isNotEmpty()) com.example.openobd.domain.unified.UnifiedCheckStatus.PASS else com.example.openobd.domain.unified.UnifiedCheckStatus.INFO,
                                    if (dbcMatched.isNotEmpty()) "${dbcMatched.size} DBC map(s) matched" else "${idx.size} DBCs ready",
                                    details = dbcMatched,
                                    hitCount = dbcMatched.size,
                                    jumpArg = dbcMatched.firstOrNull()?.substringBefore(" (").orEmpty(),
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.CARUSPEX_INTEL -> {
                                val fromVin = vinGen?.let { listOf(it) }.orEmpty()
                                val byLabel = if (lookupLabel.isNotBlank()) runCatching { caruspexRepository.searchGenerations(lookupLabel, brandFilter = if (effMake.length >= 2) effMake else "ALL", limit = 80) }.getOrDefault(emptyList()) else emptyList()
                                val combined = (fromVin + byLabel).distinctBy { it.key }
                                cpxGens = if (effYear != null && effYear > 1900) {
                                    val exact = combined.filter { g -> effYear in (if (g.yearFrom > 0) g.yearFrom else 1900)..(if (g.yearTo > 0) g.yearTo else 2100) }
                                    (fromVin + exact.ifEmpty { combined }.sortedByDescending { it.socketSpot != null }).distinctBy { it.key }.take(5)
                                } else combined.take(5)
                                dlcSocket = cpxGens.firstOrNull { it.socketSpot != null }?.socketSpot?.label.orEmpty()
                                val rBrand = com.example.openobd.domain.bridge.VehicleMakeNormalizer.canonicalRecallBrand(effMake)
                                cpxRecalls = if (rBrand.length >= 2) {
                                    runCatching {
                                        caruspexRepository.loadRecallsForBrand(rBrand, effModel.substringBefore(' ').trim(), effYear ?: 0, limit = 25)
                                            .distinctBy { (_, r) -> "${r.authorityLabel}|${r.number.trim().ifBlank { r.text.take(48) }}".uppercase(java.util.Locale.US) }
                                            .take(10)
                                    }.getOrDefault(emptyList())
                                } else emptyList()
                                cpxEcusCount = if (effMake.length >= 2) runCatching { caruspexRepository.loadEcusForBrand(effMake).size }.getOrDefault(0) else 0
                                cpxResetsCount = if (effMake.length >= 2) {
                                    runCatching {
                                        val r = caruspexRepository.searchServiceGuides(effModel.ifBlank { effMake }, brandFilter = effMake)
                                        (if (r.isNotEmpty()) r else caruspexRepository.searchServiceGuides("", brandFilter = effMake))
                                            .distinctBy { "${it.brand}|${it.model}|${it.resets}".lowercase(java.util.Locale.US) }.take(6).size
                                    }.getOrDefault(0)
                                } else 0
                                val dnd = cpxRecalls.count { it.second.doNotDrive }
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (dnd > 0) com.example.openobd.domain.unified.UnifiedCheckStatus.FAIL else if (cpxRecalls.isNotEmpty()) com.example.openobd.domain.unified.UnifiedCheckStatus.WARN else com.example.openobd.domain.unified.UnifiedCheckStatus.PASS,
                                    "${cpxGens.firstOrNull()?.displayTitle ?: effMake.ifBlank { "Offline ready" }} · $cpxEcusCount ECUs · ${cpxRecalls.size} recalls · $cpxResetsCount resets",
                                    details = listOfNotNull(
                                        if (dlcSocket.isNotBlank()) "OBD Socket: $dlcSocket" else null,
                                        if (dnd > 0) "$dnd DO NOT DRIVE recall(s)!" else null,
                                    ) + cpxRecalls.take(3).map { (_, r) -> "${r.authorityLabel} ${r.number}: ${r.text.take(70)}" },
                                    hitCount = cpxRecalls.size + cpxEcusCount,
                                    jumpArg = effMake,
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.OBDEX_CC0 -> {
                                val st = obdexRepository.stats()
                                val pidOut = if (isConnected || isSim) {
                                    com.example.openobd.domain.obdex.ObdexMapper.validateLiveSnapshot(snap, obdexRepository.pidSpecsMap()).count { !it.inRange }
                                } else 0
                                val dtcHits = uniqueCodes.count { obdexRepository.lookupIndex(it) != null }
                                val limpHits = uniqueCodes.count { obdexRepository.lookupIndex(it)?.limpModePossible == true }
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (pidOut > 0 || limpHits > 0) com.example.openobd.domain.unified.UnifiedCheckStatus.WARN else com.example.openobd.domain.unified.UnifiedCheckStatus.PASS,
                                    "${st.totalCodes} DTCs · $dtcHits hit(s) · $limpHits limp · $pidOut live PID alert(s)",
                                    details = listOf("${st.diyCodes} DIY-friendly codes · ${st.pidCount} Mode-01/09 PID bounds"),
                                    hitCount = if (dtcHits > 0) dtcHits else st.totalCodes,
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.WAL33D_DTC -> {
                                val st = connectorLibsRepository.stats()
                                val matches = uniqueCodes.mapNotNull { connectorLibsRepository.lookupWal33d(it, effMake) }
                                val divs = matches.count { it.hasManufacturerDivergence }
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (divs > 0) com.example.openobd.domain.unified.UnifiedCheckStatus.WARN else com.example.openobd.domain.unified.UnifiedCheckStatus.PASS,
                                    "${st.wal33dRowCount} rows (${st.wal33dManufacturers} brands) · ${matches.size} hit(s) · $divs OEM div.",
                                    details = matches.take(3).map { "${it.code}: ${it.bestEntry?.description?.take(70).orEmpty()}" },
                                    hitCount = matches.size,
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.GOR3A_SPECS -> {
                                val hits = if (effMake.length >= 2) connectorLibsRepository.findGor3aEngines(effMake, effModel, effYear, fuelHint = detectedFuel, limit = 6) else emptyList()
                                primaryEngine = hits.firstOrNull()
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (primaryEngine != null) com.example.openobd.domain.unified.UnifiedCheckStatus.PASS else com.example.openobd.domain.unified.UnifiedCheckStatus.INFO,
                                    primaryEngine?.let { "${it.make} ${it.model}: ${it.shortSummary}" } ?: "${connectorLibsRepository.stats().gor3aEngineCount} offline engines",
                                    details = listOfNotNull(primaryEngine?.dimensionsLabel?.takeIf { it.isNotBlank() }),
                                    hitCount = hits.size,
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.METERAPP_DB -> {
                                val hits = if (effMake.length >= 2) connectorLibsRepository.matchMeterApp(effMake, effModel, effYear, limit = 4) else emptyList()
                                meterMatch = hits.firstOrNull()
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (meterMatch != null) com.example.openobd.domain.unified.UnifiedCheckStatus.PASS else com.example.openobd.domain.unified.UnifiedCheckStatus.INFO,
                                    meterMatch?.let { "${it.makeName} ${it.modelName} (${it.yearSpanLabel}) · ${it.vehicleTypeName}" } ?: "${connectorLibsRepository.stats().meterAppExpandedRowCount} model-years indexed",
                                    details = meterMatch?.let { listOf("Sources: ${it.sourceIds.take(4).joinToString(", ")}") }.orEmpty(),
                                    hitCount = hits.size,
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.MECH_OBDIUM -> {
                                val st = mechObdiumRepository.stats()
                                val hits = uniqueCodes.count { mechObdiumRepository.lookupDtc(it) != null }
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    com.example.openobd.domain.unified.UnifiedCheckStatus.PASS,
                                    "${st.unionUniqueDtcCount} DTCs · $hits hit(s) · ${st.obdiumModelPidCount} GME PIDs · ${st.obdiumReplayFrameCount} replay",
                                    hitCount = if (hits > 0) hits else st.unionUniqueDtcCount,
                                    jumpArg = uniqueCodes.firstOrNull().orEmpty(),
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.VPIC_OFFLINE -> {
                                val cached = if (effectiveVin.length == 17) nhtsaVpicRepository.lookupCachedVin(effectiveVin) else null
                                val db = nhtsaVpicRepository.offlineDbStatus()
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (cached != null || db.isInstalled) com.example.openobd.domain.unified.UnifiedCheckStatus.PASS else com.example.openobd.domain.unified.UnifiedCheckStatus.INFO,
                                    cached?.displayTitle ?: if (db.isInstalled) "Local SQLite ready (${db.detectedTables.size} tables)" else "No cached VIN yet — open to decode",
                                    hitCount = if (cached != null) 1 else 0,
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.IFIXIT_DIY -> {
                                val cached = repairGuideRepository.listCachedGuides()
                                cachedGuideCount = cached.size
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (cachedGuideCount > 0) com.example.openobd.domain.unified.UnifiedCheckStatus.PASS else com.example.openobd.domain.unified.UnifiedCheckStatus.INFO,
                                    "$cachedGuideCount offline DIY guide(s) cached",
                                    details = cached.take(3).map { it.summary.title },
                                    hitCount = cachedGuideCount,
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.DPF_BATTERY_TPMS -> {
                                val dpf = _dpfSnapshot.value
                                val tpmsVals = _tpmsUiState.value.readings.values
                                val tpmsLow = tpmsVals.count { it.isLeaking || it.isFastLeak || it.pressurePsi < 28.0 }
                                val batt = savedBatteryTests.value.firstOrNull()
                                val warn = tpmsLow > 0 || (dpf?.sootLoadPct ?: 0.0) >= 65.0 || (batt?.sohPct ?: 100.0) < 80.0
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    when {
                                        warn -> com.example.openobd.domain.unified.UnifiedCheckStatus.WARN
                                        dpf != null || tpmsVals.isNotEmpty() || batt != null -> com.example.openobd.domain.unified.UnifiedCheckStatus.PASS
                                        else -> com.example.openobd.domain.unified.UnifiedCheckStatus.OFFLINE
                                    },
                                    "DPF: ${dpf?.sootLoadPct?.let { "${it.toInt()}%" } ?: "—"} · Batt: ${batt?.sohPct?.let { "${it.toInt()}% SOH" } ?: "—"} · TPMS: ${tpmsVals.size} sensor(s)",
                                    details = if (tpmsLow > 0) listOf("$tpmsLow low/leaking tire(s)!") else emptyList(),
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.PERF_EGT_NOISE -> {
                                val whp = _livePowerPeak.value.peakWheelHp.takeIf { it > 0 }
                                val z100 = _dragState.value.splits.zeroTo100KmhSec
                                val egt = _egtUiState.value.latest?.egtC
                                val spl = _acousticUiState.value.latestFrame?.estimatedSplDb
                                val hasAny = whp != null || z100 != null || egt != null || spl != null
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (hasAny) com.example.openobd.domain.unified.UnifiedCheckStatus.PASS else com.example.openobd.domain.unified.UnifiedCheckStatus.INFO,
                                    "Dyno: ${whp?.let { "${it.toInt()} WHP" } ?: "—"} · 0–100: ${z100?.let { String.format(java.util.Locale.US, "%.2fs", it) } ?: "—"} · EGT: ${egt?.let { "${it.toInt()}°C" } ?: "—"} · NVH: ${spl?.let { String.format(java.util.Locale.US, "%.1fdB", it) } ?: "—"}",
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.WIRING_PINOUT -> {
                                val savedDmm = _wiringUiState.value.dmmValues.size
                                val diagrams = _wiringUiState.value.savedDiagrams.size
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (savedDmm > 0 || diagrams > 0) com.example.openobd.domain.unified.UnifiedCheckStatus.PASS else com.example.openobd.domain.unified.UnifiedCheckStatus.INFO,
                                    "$savedDmm DMM reading(s) · $diagrams saved diagram(s)" + if (dlcSocket.isNotBlank()) " · Socket: $dlcSocket" else "",
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.VITAL_CRANK_HISTORY -> {
                                vitalCount = runCatching { repository.countVitalTrips() }.getOrDefault(0)
                                val cranks = electricalCrankEvents.value.size
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (vitalCount >= 2 || cranks > 0) com.example.openobd.domain.unified.UnifiedCheckStatus.PASS else com.example.openobd.domain.unified.UnifiedCheckStatus.INFO,
                                    "$vitalCount vital trip(s) · $cranks crank event(s) logged",
                                    hitCount = vitalCount + cranks,
                                )
                            }
                            com.example.openobd.domain.unified.UnifiedLibId.MANUALS_EXT_AI -> {
                                val chunks = runCatching { repository.getAllManualChunks().size }.getOrDefault(0)
                                val extAi = savedExternalAiResults.value.size
                                com.example.openobd.domain.unified.UnifiedLibCheckResult(
                                    lib,
                                    if (chunks > 0 || extAi > 0) com.example.openobd.domain.unified.UnifiedCheckStatus.PASS else com.example.openobd.domain.unified.UnifiedCheckStatus.INFO,
                                    "$chunks PDF manual chunk(s) · $extAi saved External AI note(s)",
                                    hitCount = chunks + extAi,
                                )
                            }
                        }
                        results += res.copy(durationMs = (System.currentTimeMillis() - t0).coerceAtLeast(0L))
                    }

                    // Build unified per-DTC consensus across all loaded libraries
                    val makeEnum = com.example.openobd.domain.obd.DtcManufacturer.fromMakeHint(effMake)
                    val dtcConsensus = uniqueCodes.map { code ->
                        val ob = runCatching { obdexRepository.lookupDetail(code) }.getOrNull()
                        val cpx = runCatching { caruspexRepository.enrichDtc(code, effMake) }.getOrNull()
                        val wal = if (connectorLibsRepository.isLoaded()) connectorLibsRepository.lookupWal33d(code, effMake) else null
                        val hHit = if (isHonda) runCatching { hondaDatabaseStore.lookupDtc(code).firstOrNull() }.getOrNull() else null
                        val mo = if (mechObdiumRepository.isLoaded()) mechObdiumRepository.lookupDtc(code) else null
                        val core = com.example.openobd.domain.obd.DtcDatabase.lookupBest(code, makeEnum)
                        val srcs = buildList {
                            if (ob != null) add("OBDex")
                            if (cpx != null) add("Caruspex")
                            if (wal?.bestEntry != null) add("Wal33D")
                            if (hHit != null) add("Honda HDS")
                            if (mo?.openMechanic != null) add("Open-Mech")
                            if (mo?.obdiumDescription != null) add("OBDium")
                            if (core != null) add("Core DB")
                        }
                        val flags = buildList {
                            if (ob?.index?.milFlag == true) add("MIL ON")
                            if (ob?.index?.limpModePossible == true) add("LIMP MODE")
                            if (ob?.index?.driveCycleRequired == true) add("DRIVE CYCLE")
                        }.joinToString(" · ")
                        val sev = when {
                            ob?.index?.limpModePossible == true || mo?.severity == "critical" || mo?.severity == "do_not_drive" -> "CRITICAL"
                            cpx != null && cpx.severity >= 3 -> "HIGH"
                            mo?.severity == "warning" -> "WARNING"
                            else -> "CHECK"
                        }
                        val costHrs = listOfNotNull(
                            ob?.index?.costRangeLabel?.takeIf { it.isNotBlank() },
                            ob?.index?.hoursRangeLabel?.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                        com.example.openobd.domain.unified.UnifiedDtcConsensus(
                            code = code,
                            title = ob?.index?.title?.takeIf { it.isNotBlank() }
                                ?: cpx?.description?.takeIf { it.isNotBlank() }
                                ?: wal?.oemExact?.description?.takeIf { it.isNotBlank() }
                                ?: core?.title?.takeIf { it.isNotBlank() }
                                ?: mo?.title?.takeIf { it.isNotBlank() }
                                ?: hHit?.description?.takeIf { it.isNotBlank() }
                                ?: "Fault code $code",
                            severityBadge = sev,
                            diyBadge = ob?.index?.repairBadge.orEmpty(),
                            costHoursLabel = costHrs,
                            flagsSummary = flags,
                            hasOemDivergence = wal?.hasManufacturerDivergence == true,
                            sources = srcs,
                            affectedParts = ob?.affectedCar3dParts ?: com.example.openobd.domain.obdex.ObdexMapper.mapComponentsToCar3dParts(code, emptyList()),
                            topCause = ob?.causes?.firstOrNull()?.label ?: cpx?.detail?.causes?.firstOrNull() ?: core?.commonCauses?.firstOrNull().orEmpty(),
                            topStep = cpx?.detail?.checks?.firstOrNull() ?: core?.diagnosticSteps?.firstOrNull().orEmpty(),
                            conflictNote = if (wal?.hasManufacturerDivergence == true) "OEM definitions diverge across brands — verify make-specific meaning before replacing parts." else "",
                        )
                    }

                    val comparisons = com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine.buildSpecComparisons(
                        primaryEngine = primaryEngine,
                        telemetry = com.example.openobd.domain.connectors.CollatedTelemetryInput(
                            isConnected = isConnected,
                            isSimulator = isSim,
                            detectedFuelLabel = detectedFuel,
                            liveRpm = snap?.rpm,
                            liveFuelLPer100km = _fuelEconomy.value.instantLPer100km,
                            dynoPeakWhp = _livePowerPeak.value.peakWheelHp.takeIf { it > 0.0 },
                            dynoPeakTorqueNm = _livePowerPeak.value.peakWheelTorqueNm.takeIf { it > 0.0 },
                            bestZeroTo100Sec = _dragState.value.splits.zeroTo100KmhSec,
                        ),
                    )
                    val faultedUds = _fullScanReport.value?.modules?.count {
                        it.status == com.example.openobd.domain.obd.EcuModuleScanStatus.FAULTS_FOUND
                    } ?: 0
                    val isMilFlashing = _ecuInfo.value?.milReadiness?.milOn == true && uniqueCodes.any { it.startsWith("P030") }
                    val hasRed = uniqueCodes.any { it in setOf("P0217", "P0524", "P1326") || it.startsWith("B00") }

                    val partial = com.example.openobd.domain.unified.AllLibsUnifiedReport(
                        vehicleLabel = effectiveLabel,
                        normalizedMake = effMake,
                        normalizedModel = effModel,
                        modelYear = effYear,
                        vin = effectiveVin,
                        fuelLabel = detectedFuel,
                        isHondaPlatform = isHonda,
                        isConnected = isConnected,
                        isSimulator = isSim,
                        selectedLibs = selected,
                        results = results,
                        dtcConsensus = dtcConsensus,
                        specComparisons = comparisons,
                        primaryEngine = primaryEngine,
                        meterMatch = meterMatch,
                        dlcSocketHint = dlcSocket,
                        obdbMatchedRepos = obdbMatched,
                        opendbcMatchedDbcs = dbcMatched,
                        recallCount = cpxRecalls.size,
                        doNotDriveRecallCount = cpxRecalls.count { it.second.doNotDrive },
                    )
                    com.example.openobd.domain.unified.AllLibsHubEngine.finalizeReport(
                        partial = partial,
                        dtcClearLocked = _lockState.value.dtcClearLocked,
                        faultedUdsModuleCount = faultedUds,
                        isMilFlashing = isMilFlashing,
                        hasRedWarningLight = hasRed,
                        liveRpm = snap?.rpm,
                        cachedDiyGuideCount = cachedGuideCount,
                        vitalTripCount = vitalCount,
                    )
                }
                _allLibsHubUiState.value = _allLibsHubUiState.value.copy(
                    isRunning = false,
                    progressFraction = 1f,
                    activeStepTitle = "Done",
                    report = report,
                    error = null,
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _allLibsHubUiState.value = _allLibsHubUiState.value.copy(
                    isRunning = false,
                    error = t.message ?: "All-libs run failed",
                )
            }
        }
    }

    fun runSmartUnifiedCleanup() {
        allLibsCleanupJob?.cancel()
        val opts = _allLibsHubUiState.value.selectedCleanupOptions
        val isConnected = _connectionState.value.state == ConnectionState.CONNECTED
        val locked = _lockState.value.dtcClearLocked
        val curReport = _allLibsHubUiState.value.report
        allLibsCleanupJob = viewModelScope.launch {
            _allLibsHubUiState.value = _allLibsHubUiState.value.copy(
                isRunningCleanup = true,
                cleanupSteps = emptyList(),
                cleanupReport = null,
            )
            val steps = mutableListOf<com.example.openobd.domain.unified.CleanupRunStep>()
            fun push(title: String, detail: String, status: com.example.openobd.domain.unified.CleanupRunStepStatus) {
                steps += com.example.openobd.domain.unified.CleanupRunStep(title, detail, status)
                _allLibsHubUiState.value = _allLibsHubUiState.value.copy(cleanupSteps = steps.toList())
            }
            var backupPath = ""
            var remainingDtcs: Int? = null
            var verifiedClean = false
            var anyFail = false
            try {
                // 1. Pre-Clear Backup
                if (com.example.openobd.domain.unified.CleanupOptionId.BACKUP_REPORT in opts) {
                    val md = curReport?.markdownReport ?: "OpenOBD AI Pre-Clear Backup (${vehicleProfile.value.displayTitle()})"
                    repairManualStore.saveManual("${curReport?.vehicleLabel ?: "vehicle"}_backup", md).fold(
                        onSuccess = { saved ->
                            backupPath = saved.absolutePath
                            push("Pre-Clear Backup", "Saved ${saved.fileName} (${saved.sizeBytes / 1024 + 1} KB)", com.example.openobd.domain.unified.CleanupRunStepStatus.OK)
                        },
                        onFailure = { e ->
                            anyFail = true
                            push("Pre-Clear Backup", "Failed: ${e.message}", com.example.openobd.domain.unified.CleanupRunStepStatus.WARN)
                        },
                    )
                }

                // 2. Mode 04 OBD-II Clear
                if (com.example.openobd.domain.unified.CleanupOptionId.OBD_MODE_04 in opts) {
                    if (!isConnected) {
                        push("OBD-II Mode 04 Clear", "Skipped — offline (no adapter connected)", com.example.openobd.domain.unified.CleanupRunStepStatus.SKIPPED)
                    } else if (locked) {
                        push("OBD-II Mode 04 Clear", "Blocked — DTC Clear Safety Lock is ON", com.example.openobd.domain.unified.CleanupRunStepStatus.WARN)
                    } else {
                        val (rep, afterDtcs, deepAfter) = withExclusiveObdBus {
                            withContext(Dispatchers.IO) {
                                protocolEngine.performFullDtcCleanupAndSync(clearLocked = false)
                            }
                        }
                        _cleanupReport.value = rep
                        if (!protocolEngine.lastDtcReadLinkLost) _dtcs.value = afterDtcs
                        deepAfter?.let { _ecuInfo.value = it }
                        remainingDtcs = afterDtcs.size
                        verifiedClean = rep.outcome == com.example.openobd.domain.obd.DtcCleanupOutcome.VERIFIED_CLEAN
                        push(
                            "OBD-II Mode 04 Clear",
                            rep.summary,
                            if (verifiedClean) com.example.openobd.domain.unified.CleanupRunStepStatus.OK else com.example.openobd.domain.unified.CleanupRunStepStatus.WARN,
                        )
                    }
                }

                // 3. UDS 0x14 Multi-ECU Clear
                if (com.example.openobd.domain.unified.CleanupOptionId.UDS_ALL_ECUS in opts) {
                    val targets = _fullScanReport.value?.modules
                        ?.filter { it.status == com.example.openobd.domain.obd.EcuModuleScanStatus.FAULTS_FOUND }
                        ?.map { it.module }.orEmpty()
                    when {
                        !isConnected -> push("UDS 0x14 Multi-ECU", "Skipped — offline", com.example.openobd.domain.unified.CleanupRunStepStatus.SKIPPED)
                        locked -> push("UDS 0x14 Multi-ECU", "Blocked — DTC Clear Safety Lock is ON", com.example.openobd.domain.unified.CleanupRunStepStatus.WARN)
                        targets.isEmpty() -> push("UDS 0x14 Multi-ECU", "No faulted UDS modules queued (run 1-Click Scan first if needed)", com.example.openobd.domain.unified.CleanupRunStepStatus.SKIPPED)
                        else -> {
                            var okCnt = 0
                            withExclusiveObdBus {
                                withContext(Dispatchers.IO) {
                                    for (mod in targets) {
                                        if (protocolEngine.clearUdsModuleDtcs(mod.txHeader, mod.rxHeader, false).first) okCnt++
                                    }
                                }
                            }
                            push(
                                "UDS 0x14 Multi-ECU",
                                "Cleared $okCnt/${targets.size} faulted ECU module(s)",
                                if (okCnt == targets.size) com.example.openobd.domain.unified.CleanupRunStepStatus.OK else com.example.openobd.domain.unified.CleanupRunStepStatus.WARN,
                            )
                        }
                    }
                }

                // 4. Reset Stale In-App Anomalies & Session Peaks
                if (com.example.openobd.domain.unified.CleanupOptionId.RESET_APP_TELEMETRY in opts) {
                    anomalyDetector.reset()
                    _anomalies.value = emptyList()
                    _sessionPeaks.value = emptyMap()
                    _collatedReportUiState.value = _collatedReportUiState.value.copy(report = null, error = null)
                    _masterReportUiState.value = _masterReportUiState.value.copy(report = null, error = null)
                    push("App Telemetry Reset", "Cleared stale anomaly alerts, session peaks & old report caches", com.example.openobd.domain.unified.CleanupRunStepStatus.OK)
                }

                // 5. Prune Offline API Search Caches (keeps saved manuals & PDFs intact)
                if (com.example.openobd.domain.unified.CleanupOptionId.CLEAR_OFFLINE_CACHES in opts) {
                    nhtsaVpicRepository.clearCache()
                    repairGuideRepository.clearCache()
                    push("Prune Offline Caches", "Cleared cached vPIC & iFixit JSON responses (saved manuals kept)", com.example.openobd.domain.unified.CleanupRunStepStatus.OK)
                }

                // 6. Post-Clear Verification Rescan
                if (com.example.openobd.domain.unified.CleanupOptionId.POST_CLEAR_VERIFY in opts) {
                    if (!isConnected) {
                        push("Post-Clear Verify", "Skipped — offline", com.example.openobd.domain.unified.CleanupRunStepStatus.SKIPPED)
                    } else {
                        val supported = _connectionState.value.initReport?.supportedPids ?: emptySet()
                        val (freshDtcs, freshSnap) = withExclusiveObdBus {
                            withContext(Dispatchers.IO) {
                                protocolEngine.readAllDtcs() to protocolEngine.pollSnapshot(supported)
                            }
                        }
                        if (!protocolEngine.lastDtcReadLinkLost) _dtcs.value = freshDtcs
                        _snapshot.value = freshSnap
                        _anomalies.value = anomalyDetector.ingest(freshSnap)
                        remainingDtcs = freshDtcs.size
                        verifiedClean = freshDtcs.isEmpty()
                        push(
                            "Post-Clear Verify",
                            if (verifiedClean) "Verified clean: 0 DTCs remaining" else "${freshDtcs.size} DTC(s) still present (permanent or active fault)",
                            if (verifiedClean) com.example.openobd.domain.unified.CleanupRunStepStatus.OK else com.example.openobd.domain.unified.CleanupRunStepStatus.WARN,
                        )
                    }
                }

                val offlineOnly = !isConnected
                val outcome = when {
                    offlineOnly -> "APP-ONLY COMPLETE"
                    locked && (com.example.openobd.domain.unified.CleanupOptionId.OBD_MODE_04 in opts || com.example.openobd.domain.unified.CleanupOptionId.UDS_ALL_ECUS in opts) -> "PARTIAL (LOCKED)"
                    verifiedClean -> "VERIFIED CLEAN"
                    remainingDtcs != null && remainingDtcs > 0 -> "FAULTS REMAIN ($remainingDtcs)"
                    anyFail -> "DONE WITH WARNINGS"
                    else -> "COMPLETE"
                }
                val summary = if (offlineOnly) {
                    "App-only cleanup finished (${steps.count { it.status == com.example.openobd.domain.unified.CleanupRunStepStatus.OK }} ok). No commands were sent to a vehicle."
                } else {
                    "$outcome — ${steps.count { it.status == com.example.openobd.domain.unified.CleanupRunStepStatus.OK }} ok, ${steps.count { it.status == com.example.openobd.domain.unified.CleanupRunStepStatus.WARN }} warn."
                }
                _allLibsHubUiState.value = _allLibsHubUiState.value.copy(
                    isRunningCleanup = false,
                    cleanupReport = com.example.openobd.domain.unified.CleanupExecutionReport(
                        executedAtMs = System.currentTimeMillis(),
                        outcomeLabel = outcome,
                        summary = summary,
                        steps = steps.toList(),
                        backupPath = backupPath,
                        remainingDtcCount = remainingDtcs,
                        verifiedClean = verifiedClean,
                        wasOfflineOnly = offlineOnly,
                    ),
                )
                _uiMessages.tryEmit(summary)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _allLibsHubUiState.value = _allLibsHubUiState.value.copy(isRunningCleanup = false)
                _uiMessages.tryEmit("Cleanup failed: ${t.message}")
            }
        }
    }

    // --- Operation CHARM (charm.li) Polite On-Demand Manual Reader ---
    private fun resolveCharmVehicleHints(): CharmVehicleHints {
        val prof = vehicleProfile.value
        val det = _detectedVehicle.value
        val detTitle = det.displayTitle.takeUnless { it == "Undetected Vehicle" }.orEmpty()
        val label = detTitle.ifBlank {
            listOf(prof.year, prof.make, prof.model).filter { it.isNotBlank() }.joinToString(" ").trim()
        }
        val (splitMake, splitModel) = com.example.openobd.domain.bridge.VehicleMakeNormalizer.splitMakeAndModel(label)
        val makeHint = det.make.ifBlank { prof.make }.ifBlank { splitMake }
        val modelHint = det.model.ifBlank { prof.model }.ifBlank { splitModel }
        val yearHint = det.year.toIntOrNull()
            ?: prof.year.toIntOrNull()
            ?: com.example.openobd.domain.bridge.VehicleMakeNormalizer.extractYear(label)
        val engineHint = prof.engine
        return CharmVehicleHints(label, makeHint, modelHint, yearHint, engineHint)
    }

    private data class CharmVehicleHints(
        val label: String,
        val makeHint: String,
        val modelHint: String,
        val yearHint: Int?,
        val engineHint: String,
    )

    fun openCharm() {
        _isToolHubOpen.value = false
        _isCharmOpen.value = true
        viewModelScope.launch {
            val cached = operationCharmRepository.listCachedDocs()
            _charmUiState.value = _charmUiState.value.copy(cachedDocs = cached)
        }
    }

    fun closeCharm() {
        _isCharmOpen.value = false
    }

    fun autoFetchCharm(forceRefresh: Boolean = false) {
        charmJob?.cancel()
        charmJob = viewModelScope.launch {
            val hints = resolveCharmVehicleHints()
            _charmUiState.value = _charmUiState.value.copy(
                isLoading = true,
                statusText = "Resolving vehicle on Operation CHARM...",
                error = null,
                lastHttpBlocked = false,
            )
            operationCharmRepository.autoFetchForVehicle(
                vehicleLabel = hints.label,
                makeHint = hints.makeHint,
                modelHint = hints.modelHint,
                yearHint = hints.yearHint,
                engineHint = hints.engineHint,
                source = _charmUiState.value.archiveSource,
                forceRefresh = forceRefresh,
                onStatus = { msg -> _charmUiState.value = _charmUiState.value.copy(statusText = msg) },
            ).fold(
                onSuccess = { res ->
                    val cached = operationCharmRepository.listCachedDocs()
                    _charmUiState.value = _charmUiState.value.copy(
                        isLoading = false,
                        statusText = "",
                        match = res,
                        cachedDocs = cached,
                        error = null,
                    )
                },
                onFailure = { err ->
                    val blocked = err is com.example.openobd.data.charm.OperationCharmRepository.BlockedHttpException
                    _charmUiState.value = _charmUiState.value.copy(
                        isLoading = false,
                        statusText = "",
                        error = err.message ?: "Failed to fetch Operation CHARM.",
                        lastHttpBlocked = blocked,
                    )
                },
            )
        }
    }

    fun selectCharmMake(make: String) {
        val prev = _charmUiState.value.match ?: return
        val hints = resolveCharmVehicleHints()
        charmJob?.cancel()
        charmJob = viewModelScope.launch {
            _charmUiState.value = _charmUiState.value.copy(isLoading = true, statusText = "Loading $make years...", error = null, lastHttpBlocked = false)
            operationCharmRepository.loadMakeYearsAndTrims(
                makeName = make,
                modelHint = hints.modelHint,
                yearHint = hints.yearHint,
                engineHint = hints.engineHint,
                prev = prev,
                onStatus = { msg -> _charmUiState.value = _charmUiState.value.copy(statusText = msg) },
            ).fold(
                onSuccess = { res ->
                    _charmUiState.value = _charmUiState.value.copy(isLoading = false, statusText = "", match = res, error = null)
                },
                onFailure = { err ->
                    val blocked = err is com.example.openobd.data.charm.OperationCharmRepository.BlockedHttpException
                    _charmUiState.value = _charmUiState.value.copy(isLoading = false, statusText = "", error = err.message ?: "Failed loading $make.", lastHttpBlocked = blocked)
                },
            )
        }
    }

    fun selectCharmYear(year: Int) {
        val prev = _charmUiState.value.match ?: return
        val hints = resolveCharmVehicleHints()
        charmJob?.cancel()
        charmJob = viewModelScope.launch {
            _charmUiState.value = _charmUiState.value.copy(isLoading = true, statusText = "Loading ${prev.matchedMake} $year trims...", error = null, lastHttpBlocked = false)
            operationCharmRepository.loadYearTrimsAndSections(
                year = year,
                modelHint = hints.modelHint,
                engineHint = hints.engineHint,
                prev = prev,
                onStatus = { msg -> _charmUiState.value = _charmUiState.value.copy(statusText = msg) },
            ).fold(
                onSuccess = { res ->
                    _charmUiState.value = _charmUiState.value.copy(isLoading = false, statusText = "", match = res, error = null)
                },
                onFailure = { err ->
                    val blocked = err is com.example.openobd.data.charm.OperationCharmRepository.BlockedHttpException
                    _charmUiState.value = _charmUiState.value.copy(isLoading = false, statusText = "", error = err.message ?: "Failed loading $year.", lastHttpBlocked = blocked)
                },
            )
        }
    }

    fun selectCharmTrim(trim: com.example.openobd.domain.charm.CharmLinkEntry) {
        val prev = _charmUiState.value.match ?: return
        val year = prev.matchedYear ?: return
        charmJob?.cancel()
        charmJob = viewModelScope.launch {
            _charmUiState.value = _charmUiState.value.copy(isLoading = true, statusText = "Indexing ${trim.title}...", error = null, lastHttpBlocked = false)
            operationCharmRepository.loadTrimSections(trim, prev.matchedMake, year, prev).fold(
                onSuccess = { res ->
                    _charmUiState.value = _charmUiState.value.copy(isLoading = false, statusText = "", match = res, error = null)
                },
                onFailure = { err ->
                    val blocked = err is com.example.openobd.data.charm.OperationCharmRepository.BlockedHttpException
                    _charmUiState.value = _charmUiState.value.copy(isLoading = false, statusText = "", error = err.message ?: "Failed loading trim.", lastHttpBlocked = blocked)
                },
            )
        }
    }

    fun openCharmDocument(entry: com.example.openobd.domain.charm.CharmLinkEntry, forceRefresh: Boolean = false) {
        charmJob?.cancel()
        charmJob = viewModelScope.launch {
            val m = _charmUiState.value.match
            val vLabel = listOfNotNull(m?.matchedYear?.toString(), m?.matchedMake, m?.matchedTrimTitle)
                .filter { it.isNotBlank() }.joinToString(" ")
            _charmUiState.value = _charmUiState.value.copy(isLoadingDoc = true, error = null, lastHttpBlocked = false)
            operationCharmRepository.fetchDocument(entry, vLabel, forceRefresh, vaultRepo = assetVaultRepository).fold(
                onSuccess = { doc ->
                    val cached = operationCharmRepository.listCachedDocs()
                    _charmUiState.value = _charmUiState.value.copy(isLoadingDoc = false, selectedDoc = doc, cachedDocs = cached, error = null)
                },
                onFailure = { err ->
                    val blocked = err is com.example.openobd.data.charm.OperationCharmRepository.BlockedHttpException
                    _charmUiState.value = _charmUiState.value.copy(isLoadingDoc = false, error = err.message ?: "Failed opening document.", lastHttpBlocked = blocked)
                },
            )
        }
    }

    fun closeCharmDocument() {
        _charmUiState.value = _charmUiState.value.copy(selectedDoc = null)
    }

    fun clearCharmCache() {
        viewModelScope.launch {
            operationCharmRepository.clearCache()
            _charmUiState.value = _charmUiState.value.copy(cachedDocs = emptyList())
            _uiMessages.tryEmit("Cleared Operation CHARM offline cache.")
        }
    }

    fun saveCharmDocOffline(title: String, markdown: String) {
        val slug = "charm_${title.take(40)}"
        saveRepairManualOffline(slug, markdown)
    }

    // --- Federated 4-Layer Vehicle Stack (Twins, Manuals, CAN/OBD, boodmo, PCB ICs, PubChem) ---
    fun openStackHub() {
        _isToolHubOpen.value = false
        _isStackHubOpen.value = true
        refreshFederatedTrace()
        viewModelScope.launch {
            val cached = federatedStackRepository.listCachedMaterials()
            _stackUiState.value = _stackUiState.value.copy(cachedMaterials = cached)
        }
    }

    fun closeStackHub() {
        _isStackHubOpen.value = false
    }

    fun refreshFederatedTrace(partQuery: String? = null, icQuery: String? = null, materialQuery: String? = null) {
        val cur = _stackUiState.value
        val pq = partQuery ?: cur.customPartQuery
        val iq = icQuery ?: cur.customIcQuery
        val mq = materialQuery ?: cur.customMaterialQuery
        stackTraceJob?.cancel()
        stackTraceJob = viewModelScope.launch {
            _stackUiState.value = _stackUiState.value.copy(
                isLoadingTrace = true,
                customPartQuery = pq,
                customIcQuery = iq,
                customMaterialQuery = mq,
                error = null,
            )
            val trace = withContext(Dispatchers.IO) {
                val prof = vehicleProfile.value
                val det = _detectedVehicle.value
                val ecuVin = _ecuInfo.value?.vinInfo?.vin.orEmpty()
                val vin = ecuVin.ifBlank { prof.vin }.trim().uppercase(java.util.Locale.US)
                val detTitle = det.displayTitle.takeUnless { it == "Undetected Vehicle" }.orEmpty()
                val label = detTitle.ifBlank {
                    listOf(prof.year, prof.make, prof.model).filter { it.isNotBlank() }.joinToString(" ").trim()
                }
                val (splitMake, splitModel) = com.example.openobd.domain.bridge.VehicleMakeNormalizer.splitMakeAndModel(label)
                val makeHint = det.make.ifBlank { prof.make }.ifBlank { splitMake }
                val modelHint = det.model.ifBlank { prof.model }.ifBlank { splitModel }
                val engineHint = prof.engine
                val twin = com.example.openobd.domain.stack.FederatedStackEngine.matchTwin(label, makeHint, modelHint, engineHint)
                val opendbcQuery = twin?.opendbcKeywords?.firstOrNull() ?: makeHint.ifBlank { label }
                val dbcMatches = runCatching { opendbcRepository.findMatchingEntries(opendbcQuery, limit = 8) }.getOrDefault(emptyList())
                val obdbKey = (twin?.obdbKeywords?.firstOrNull() ?: makeHint).lowercase(java.util.Locale.US)
                val obdbCount = runCatching {
                    val snap = obdbRepository.loadCatalog()
                    if (obdbKey.isBlank()) snap.vehicles.size else snap.vehicles.count {
                        it.repo.lowercase(java.util.Locale.US).contains(obdbKey) ||
                            it.make.lowercase(java.util.Locale.US).contains(obdbKey)
                    }
                }.getOrDefault(0)
                val cpxBrand = twin?.globalTwinMake ?: makeHint
                val cpxEcus = runCatching { caruspexRepository.loadEcusForBrand(cpxBrand).size }.getOrDefault(0)
                val socketLoc = runCatching {
                    val q = modelHint.ifBlank { makeHint }
                    if (q.isNotBlank()) caruspexRepository.searchGenerations(q, limit = 1).firstOrNull()?.socketSpot?.label.orEmpty() else ""
                }.getOrDefault("")
                val isHonda = det.isHondaPlatform || makeHint.contains("honda", true) || makeHint.contains("acura", true)
                val isConnected = _connectionState.value.state == ConnectionState.CONNECTED
                val isSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
                val activeDtcs = _dtcs.value.map { it.code }.distinct()
                com.example.openobd.domain.stack.FederatedStackEngine.buildFederatedTrace(
                    vehicleLabel = label,
                    vin = vin,
                    makeHint = makeHint,
                    modelHint = modelHint,
                    engineHint = engineHint,
                    partNumber = pq,
                    icQuery = iq,
                    materialName = mq,
                    liveBus = com.example.openobd.domain.stack.StackLiveBusContext(
                        opendbcMatchedCount = dbcMatches.size,
                        opendbcSampleNames = dbcMatches.take(3).map { it.name },
                        obdbRepoCount = obdbCount,
                        caruspexEcuCount = cpxEcus,
                        obdSocketLocation = socketLoc,
                        isHondaPlatform = isHonda,
                        activeDtcs = activeDtcs,
                        isLiveConnected = isConnected,
                        isSimulator = isSim,
                    ),
                )
            }
            val (dbSummary, oemRows, collisions) = withContext(Dispatchers.IO) {
                val prof = vehicleProfile.value
                val det = _detectedVehicle.value
                val activeDtcs = _dtcs.value.map { it.code }.distinct()
                val reqYear = det.year.toIntOrNull() ?: prof.year.toIntOrNull()
                val charmMatch = _charmUiState.value.match
                val vaultList = assetVaultRepository.listAssets()
                val matsList = federatedStackRepository.listCachedMaterials()
                val hasOvcs = vaultList.any { it.sourceSite.contains("OVCS", true) }
                val gor3aHits = runCatching {
                    connectorLibsRepository.ensureLoaded()
                    val mk = trace.matchedTwin?.globalTwinMake ?: det.make.ifBlank { prof.make }
                    val md = trace.matchedTwin?.globalTwinModel ?: det.model.ifBlank { prof.model }
                    if (mk.isNotBlank()) connectorLibsRepository.findGor3aEngines(mk, md, reqYear, limit = 6) else emptyList()
                }.getOrDefault(emptyList())
                val summary = federatedDb.seedAndSync(
                    opendbcNames = trace.liveBus.opendbcSampleNames,
                    hasOvcsDbc = hasOvcs,
                    gor3aMatches = gor3aHits,
                    vaultAssets = vaultList,
                    cachedMaterials = matsList,
                    activeTwinId = trace.matchedTwin?.id,
                    activeDtcs = activeDtcs,
                )
                val rows = federatedDb.queryOemPartRows(trace.matchedTwin?.id, _stackUiState.value.selectedPriority, iq.ifBlank { pq })
                val colList = mutableListOf<com.example.openobd.domain.stack.StackCollisionFinding>()
                // Audit DBC CAN ID collisions when primary opendbc + OVCS DBC are both present
                if (hasOvcs && trace.liveBus.opendbcSampleNames.isNotEmpty()) {
                    val dbcA = runCatching { opendbcRepository.loadDbc(trace.liveBus.opendbcSampleNames.first()) }.getOrNull()
                    val dbcB = runCatching { opendbcRepository.loadDbc("ovcs_ibooster_gen2_rhd") }.getOrNull()
                    if (dbcA != null && dbcB != null) {
                        colList += com.example.openobd.domain.stack.StackCollisionAndOemCatalog.auditDbcCollisions(dbcA, dbcB)
                    }
                }
                colList += com.example.openobd.domain.stack.StackCollisionAndOemCatalog.auditVehicleAndSourceMismatches(
                    vehicleLabel = trace.vehicleLabel,
                    requestedYear = reqYear,
                    manualSourceName = charmMatch?.sourceSite ?: "charm.li",
                    matchedManualYear = charmMatch?.matchedYear,
                    twin = trace.matchedTwin,
                    detectedFuel = det.fuelType.label,
                    opendbcSampleNames = trace.liveBus.opendbcSampleNames,
                    isHondaPlatform = trace.liveBus.isHondaPlatform,
                )
                Triple(summary, rows, colList)
            }
            _stackUiState.value = _stackUiState.value.copy(
                isLoadingTrace = false,
                trace = trace,
                dbSummary = dbSummary,
                oemPartRows = oemRows,
                collisions = collisions,
            )
        }
    }

    fun openCharmForTwin(twin: com.example.openobd.domain.stack.IndianGlobalTwin) {
        _isStackHubOpen.value = false
        _isCharmOpen.value = true
        charmJob?.cancel()
        charmJob = viewModelScope.launch {
            val lbl = listOfNotNull(twin.charmYearHint?.toString(), twin.globalTwinMake, twin.globalTwinModel).joinToString(" ")
            _charmUiState.value = _charmUiState.value.copy(
                isLoading = true,
                statusText = "Resolving global twin $lbl on Operation CHARM...",
                selectedDoc = null,
                error = null,
                lastHttpBlocked = false,
            )
            operationCharmRepository.autoFetchForVehicle(
                vehicleLabel = lbl,
                makeHint = twin.globalTwinMake,
                modelHint = twin.globalTwinModel,
                yearHint = twin.charmYearHint,
                source = _charmUiState.value.archiveSource,
                onStatus = { msg -> _charmUiState.value = _charmUiState.value.copy(statusText = msg) },
            ).fold(
                onSuccess = { res ->
                    val cached = operationCharmRepository.listCachedDocs()
                    _charmUiState.value = _charmUiState.value.copy(isLoading = false, statusText = "", match = res, cachedDocs = cached, error = null)
                },
                onFailure = { err ->
                    val blocked = err is com.example.openobd.data.charm.OperationCharmRepository.BlockedHttpException
                    _charmUiState.value = _charmUiState.value.copy(isLoading = false, statusText = "", error = err.message ?: "Failed loading CHARM twin.", lastHttpBlocked = blocked)
                },
            )
        }
    }

    fun fetchPubChemMaterial(name: String, forceRefresh: Boolean = false) {
        stackApiJob?.cancel()
        stackApiJob = viewModelScope.launch {
            _stackUiState.value = _stackUiState.value.copy(isLoadingMaterial = true, customMaterialQuery = name, error = null)
            federatedStackRepository.fetchPubChemCompound(name, forceRefresh, vaultRepo = assetVaultRepository).fold(
                onSuccess = { res ->
                    val cached = federatedStackRepository.listCachedMaterials()
                    _stackUiState.value = _stackUiState.value.copy(isLoadingMaterial = false, materialResult = res, cachedMaterials = cached, error = null)
                },
                onFailure = { err ->
                    _stackUiState.value = _stackUiState.value.copy(isLoadingMaterial = false, error = err.message ?: "PubChem lookup failed.")
                },
            )
        }
    }

    fun lookupElectronicPartNexar(mpn: String) {
        val token = settingsRepository.settings.value.nexarAccessToken
        stackApiJob?.cancel()
        stackApiJob = viewModelScope.launch {
            _stackUiState.value = _stackUiState.value.copy(isLoadingPartApi = true, partApiStatus = "Querying Nexar / Octopart...")
            federatedStackRepository.lookupPartNexar(mpn, token).fold(
                onSuccess = { quotes ->
                    _stackUiState.value = _stackUiState.value.copy(
                        isLoadingPartApi = false,
                        partQuotes = quotes,
                        partApiStatus = if (quotes.isEmpty()) "No Nexar hits for '$mpn'." else "Nexar returned ${quotes.size} match(es).",
                    )
                },
                onFailure = { err ->
                    _stackUiState.value = _stackUiState.value.copy(isLoadingPartApi = false, partApiStatus = err.message ?: "Nexar lookup failed.")
                },
            )
        }
    }

    fun lookupElectronicPartDigiKey(mpn: String) {
        val s = settingsRepository.settings.value
        stackApiJob?.cancel()
        stackApiJob = viewModelScope.launch {
            _stackUiState.value = _stackUiState.value.copy(isLoadingPartApi = true, partApiStatus = "Querying DigiKey v4...")
            federatedStackRepository.lookupPartDigiKey(mpn, s.digikeyClientId, s.digikeyAccessToken).fold(
                onSuccess = { quotes ->
                    _stackUiState.value = _stackUiState.value.copy(
                        isLoadingPartApi = false,
                        partQuotes = quotes,
                        partApiStatus = if (quotes.isEmpty()) "No DigiKey hits for '$mpn'." else "DigiKey returned ${quotes.size} match(es).",
                    )
                },
                onFailure = { err ->
                    _stackUiState.value = _stackUiState.value.copy(isLoadingPartApi = false, partApiStatus = err.message ?: "DigiKey lookup failed.")
                },
            )
        }
    }

    fun saveStackApiKeys(nexarToken: String, digikeyClientId: String, digikeyToken: String) {
        settingsRepository.updateElectronicsApiKeys(nexarToken, digikeyClientId, digikeyToken)
        _uiMessages.tryEmit("Saved encrypted electronics API keys.")
    }

    fun clearStackCache() {
        viewModelScope.launch {
            federatedStackRepository.clearCache()
            _stackUiState.value = _stackUiState.value.copy(cachedMaterials = emptyList())
            _uiMessages.tryEmit("Cleared PubChem offline cache.")
        }
    }

    // --- Offline Asset Vault (Wiring PNGs, PubChem PNGs, PDF Datasheets, MIT DBCs & Share-Back) ---
    fun openVault() {
        _isToolHubOpen.value = false
        _isVaultOpen.value = true
        refreshVaultAssets()
    }

    fun closeVault() {
        _isVaultOpen.value = false
    }

    fun refreshVaultAssets() {
        viewModelScope.launch {
            val list = assetVaultRepository.listAssets()
            _vaultUiState.value = _vaultUiState.value.copy(
                assets = list,
                totalBytes = list.sumOf { it.sizeBytes },
            )
        }
    }

    fun selectVaultAsset(asset: com.example.openobd.domain.vault.CachedVaultAsset?) {
        _vaultUiState.value = _vaultUiState.value.copy(selectedAsset = asset)
    }

    fun setVaultFilter(kind: com.example.openobd.domain.vault.VaultAssetKind?) {
        _vaultUiState.value = _vaultUiState.value.copy(filterKind = kind)
    }

    fun importAssetIntoVault(uri: android.net.Uri, sourceSite: String = "Imported / Shared", openAfter: Boolean = true) {
        vaultJob?.cancel()
        vaultJob = viewModelScope.launch {
            if (openAfter) _isVaultOpen.value = true
            _vaultUiState.value = _vaultUiState.value.copy(isLoading = true, error = null)
            val prof = vehicleProfile.value
            val vLabel = listOf(prof.year, prof.make, prof.model).filter { it.isNotBlank() }.joinToString(" ")
            assetVaultRepository.importFromUri(getApplication<android.app.Application>().contentResolver, uri, sourceSite, vLabel).fold(
                onSuccess = { asset ->
                    val list = assetVaultRepository.listAssets()
                    _vaultUiState.value = _vaultUiState.value.copy(
                        isLoading = false,
                        assets = list,
                        totalBytes = list.sumOf { it.sizeBytes },
                        selectedAsset = if (openAfter) asset else _vaultUiState.value.selectedAsset,
                        error = null,
                    )
                    if (asset.kind == com.example.openobd.domain.vault.VaultAssetKind.CAN_DBC) {
                        runCatching {
                            val raw = withContext(Dispatchers.IO) { assetVaultRepository.resolveAssetFile(asset).readText(Charsets.UTF_8) }
                            opendbcRepository.importCustomDbc(asset.title, raw)
                        }
                    }
                    _uiMessages.tryEmit("Cached to Vault: ${asset.title} (${asset.kind.label})")
                },
                onFailure = { err ->
                    _vaultUiState.value = _vaultUiState.value.copy(isLoading = false, error = err.message ?: "Import failed.")
                    _uiMessages.tryEmit(err.message ?: "Import failed.")
                },
            )
        }
    }

    fun openLocalImageInVault(filePath: String, title: String) {
        viewModelScope.launch {
            val list = assetVaultRepository.listAssets()
            val match = list.firstOrNull { assetVaultRepository.resolveAssetFile(it).absolutePath == filePath }
                ?: withContext(Dispatchers.IO) {
                    val appRoot = getApplication<android.app.Application>().filesDir.canonicalPath + java.io.File.separator
                    val f = java.io.File(filePath)
                    if (f.exists() && f.canonicalPath.startsWith(appRoot)) {
                        assetVaultRepository.saveBytes(
                            key = f.canonicalPath,
                            bytes = f.readBytes(),
                            title = title,
                            kind = com.example.openobd.domain.vault.VaultAssetKind.DIAGRAM_IMAGE,
                            sourceSite = "Local Cache",
                        ).getOrNull()
                    } else null
                }
            if (match != null) {
                val refreshed = assetVaultRepository.listAssets()
                _vaultUiState.value = _vaultUiState.value.copy(
                    assets = refreshed,
                    totalBytes = refreshed.sumOf { it.sizeBytes },
                    selectedAsset = match,
                    error = null,
                )
                _isVaultOpen.value = true
            }
        }
    }

    fun loadMoreCharmDiagrams() {
        val doc = _charmUiState.value.selectedDoc ?: return
        charmJob?.cancel()
        charmJob = viewModelScope.launch {
            _charmUiState.value = _charmUiState.value.copy(isLoadingDoc = true, error = null)
            val updated = operationCharmRepository.fetchAndCacheDiagrams(doc, assetVaultRepository, maxCount = 30)
            _charmUiState.value = _charmUiState.value.copy(isLoadingDoc = false, selectedDoc = updated)
            refreshVaultAssets()
            _uiMessages.tryEmit("Cached ${updated.localDiagramPaths.size}/${updated.diagramImageUrls.size} diagram(s) offline.")
        }
    }

    fun downloadDatasheetPdfToVault(url: String, title: String) {
        vaultJob?.cancel()
        vaultJob = viewModelScope.launch {
            _isVaultOpen.value = true
            _vaultUiState.value = _vaultUiState.value.copy(isLoading = true, error = null)
            val prof = vehicleProfile.value
            val vLabel = listOf(prof.year, prof.make, prof.model).filter { it.isNotBlank() }.joinToString(" ")
            assetVaultRepository.downloadAndCache(
                url = url,
                title = title,
                sourceSite = "Datasheet PDF",
                vehicleLabel = vLabel,
                expectedKind = com.example.openobd.domain.vault.VaultAssetKind.DATASHEET_PDF,
            ).fold(
                onSuccess = { asset ->
                    val list = assetVaultRepository.listAssets()
                    _vaultUiState.value = _vaultUiState.value.copy(
                        isLoading = false,
                        assets = list,
                        totalBytes = list.sumOf { it.sizeBytes },
                        selectedAsset = asset,
                        error = null,
                    )
                    _uiMessages.tryEmit("Downloaded & cached PDF: ${asset.title}")
                },
                onFailure = { err ->
                    _vaultUiState.value = _vaultUiState.value.copy(isLoading = false, error = err.message ?: "PDF download failed.")
                },
            )
        }
    }

    fun pullOvcsIboosterDbc() {
        stackApiJob?.cancel()
        stackApiJob = viewModelScope.launch {
            val rawUrl = "https://raw.githubusercontent.com/open-vehicle-control-system/dbc/main/ibooster/ibooster_gen_2_tesla_model_3_right_hand_drive.dbc"
            _stackUiState.value = _stackUiState.value.copy(isLoadingTrace = true, error = null)
            federatedStackRepository.fetchRawTextAsset(rawUrl, "raw.githubusercontent.com").fold(
                onSuccess = { dbcText ->
                    val importRes = opendbcRepository.importCustomDbc("ovcs_ibooster_gen2_rhd", dbcText)
                    assetVaultRepository.saveBytes(
                        key = rawUrl,
                        bytes = dbcText.toByteArray(Charsets.UTF_8),
                        title = "OVCS iBooster Gen2 RHD (MIT)",
                        kind = com.example.openobd.domain.vault.VaultAssetKind.CAN_DBC,
                        sourceSite = "OVCS GitHub (MIT)",
                        sourceUrl = rawUrl,
                        mimeType = "application/octet-stream",
                    )
                    refreshVaultAssets()
                    _stackUiState.value = _stackUiState.value.copy(isLoadingTrace = false)
                    _uiMessages.tryEmit(
                        importRes.fold(
                            onSuccess = { "Pulled & imported OVCS iBooster DBC (${it.messageCount} msgs) to opendbc + Vault!" },
                            onFailure = { "Saved OVCS DBC to Vault (${it.message})" },
                        )
                    )
                },
                onFailure = { err ->
                    _stackUiState.value = _stackUiState.value.copy(isLoadingTrace = false, error = err.message ?: "OVCS DBC pull failed.")
                },
            )
        }
    }

    fun deleteVaultAsset(id: String) {
        viewModelScope.launch {
            assetVaultRepository.deleteAsset(id)
            val list = assetVaultRepository.listAssets()
            _vaultUiState.value = _vaultUiState.value.copy(
                assets = list,
                totalBytes = list.sumOf { it.sizeBytes },
                selectedAsset = _vaultUiState.value.selectedAsset?.takeIf { it.id != id },
            )
            _uiMessages.tryEmit("Removed cached asset.")
        }
    }

    fun clearVaultAssets() {
        viewModelScope.launch {
            assetVaultRepository.clearAll()
            _vaultUiState.value = _vaultUiState.value.copy(assets = emptyList(), totalBytes = 0L, selectedAsset = null)
            _uiMessages.tryEmit("Cleared Offline Asset Vault.")
        }
    }

    fun selectCharmArchiveSource(source: com.example.openobd.domain.charm.ManualArchiveSource) {
        _charmUiState.value = _charmUiState.value.copy(archiveSource = source)
        autoFetchCharm(forceRefresh = false)
    }

    fun selectStackPriority(priority: com.example.openobd.domain.stack.SystemPriority) {
        _stackUiState.value = _stackUiState.value.copy(selectedPriority = priority)
        refreshFederatedTrace()
    }

    fun addUserOemIcLink(oemPartNo: String, systemGroup: String, oesSupplier: String, icMpn: String, dtcCode: String, notes: String) {
        viewModelScope.launch {
            val twinId = _stackUiState.value.trace?.matchedTwin?.id
            val summary = federatedDb.upsertUserOemPartLink(oemPartNo, twinId, systemGroup, oesSupplier, icMpn, dtcCode, notes)
            val rows = federatedDb.queryOemPartRows(twinId, _stackUiState.value.selectedPriority)
            _stackUiState.value = _stackUiState.value.copy(dbSummary = summary, oemPartRows = rows)
            _uiMessages.tryEmit("Saved $oemPartNo ↔ $icMpn to federated SQLite DB.")
        }
    }

    fun exportFederatedSqliteDb() {
        viewModelScope.launch {
            val src = federatedDb.getDatabaseFilePath()
            if (!src.exists()) {
                _uiMessages.tryEmit("SQLite DB not initialized yet — tap Sync SQLite DB first.")
                return@launch
            }
            val app = getApplication<android.app.Application>()
            val outDir = java.io.File(app.cacheDir, "vital_exports").apply { mkdirs() }
            val copy = java.io.File(outDir, "federated_vehicle_graph.db")
            withContext(Dispatchers.IO) { src.copyTo(copy, overwrite = true) }
            runCatching {
                val uri = androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", copy)
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "application/octet-stream"
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                app.startActivity(android.content.Intent.createChooser(send, "Export federated_vehicle_graph.db").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { _uiMessages.tryEmit("Export failed: ${it.message}") }
        }
    }

    // --- Obscura (h4ckf0r0day/obscura, Apache-2.0) Automated Web Check & Asset Pull ---
    private val obscuraEngine = com.example.openobd.data.obscura.ObscuraAutomationEngine(assetVaultRepository)
    private val embeddedObscuraServer = com.example.openobd.data.obscura.EmbeddedObscuraMcpServer.getInstance(application)
    val embeddedObscuraStatus: StateFlow<com.example.openobd.domain.obscura.EmbeddedObscuraStatus> =
        embeddedObscuraServer.status

    init {
        val embCfg = settingsRepository.settings.value.embeddedObscuraConfig
        if (embCfg.enabled && !embeddedObscuraServer.status.value.isRunning) {
            viewModelScope.launch {
                val ensured = if (com.example.openobd.domain.obscura.EmbeddedMcpHttpProtocol.isValidToken(embCfg.bearerToken)) {
                    embCfg
                } else {
                    embCfg.copy(bearerToken = com.example.openobd.domain.obscura.EmbeddedMcpHttpProtocol.generateSecureTokenHex())
                        .also { settingsRepository.updateEmbeddedObscuraConfig(it) }
                }
                embeddedObscuraServer.start(ensured)
            }
        }
    }

    fun toggleEmbeddedObscuraServer(enabled: Boolean) {
        val current = settingsRepository.settings.value.embeddedObscuraConfig
        val ensured = if (enabled && !com.example.openobd.domain.obscura.EmbeddedMcpHttpProtocol.isValidToken(current.bearerToken)) {
            current.copy(enabled = true, bearerToken = com.example.openobd.domain.obscura.EmbeddedMcpHttpProtocol.generateSecureTokenHex())
        } else {
            current.copy(enabled = enabled)
        }
        settingsRepository.updateEmbeddedObscuraConfig(ensured)
        viewModelScope.launch {
            val st = if (enabled) embeddedObscuraServer.start(ensured) else embeddedObscuraServer.stop()
            val wasEmbedded = _obscuraUiState.value.activeEngineLabel == "EMBEDDED MCP"
            val nextServerStatus = if (!enabled && wasEmbedded) {
                com.example.openobd.domain.obscura.ObscuraServerStatus(
                    connected = false,
                    serverUrl = settingsRepository.settings.value.obscuraConfig.serverUrl,
                )
            } else {
                _obscuraUiState.value.serverStatus
            }
            _obscuraUiState.value = _obscuraUiState.value.copy(
                serverStatus = nextServerStatus,
                activeEngineLabel = when {
                    st.isRunning && ensured.autoUseWhenRunning -> "EMBEDDED MCP"
                    nextServerStatus.connected -> "OBSCURA MCP"
                    else -> "DIRECT FALLBACK"
                },
                lastSummary = st.lastError ?: st.lastEvent,
            )
            _uiMessages.tryEmit(if (enabled && st.isRunning) "Embedded MCP server ON (${st.endpointUrl})" else st.lastError ?: "Embedded MCP server OFF")
        }
    }

    fun updateEmbeddedObscuraConfig(config: com.example.openobd.domain.obscura.EmbeddedObscuraConfig) {
        val prev = settingsRepository.settings.value.embeddedObscuraConfig
        val ensured = if (!com.example.openobd.domain.obscura.EmbeddedMcpHttpProtocol.isValidToken(config.bearerToken)) {
            config.copy(bearerToken = com.example.openobd.domain.obscura.EmbeddedMcpHttpProtocol.generateSecureTokenHex())
        } else config
        settingsRepository.updateEmbeddedObscuraConfig(ensured)
        embeddedObscuraServer.updateRuntimeFlags(ensured)
        if (ensured.enabled && (prev.port != ensured.port || !embeddedObscuraServer.status.value.isRunning)) {
            viewModelScope.launch {
                embeddedObscuraServer.start(ensured)
            }
        }
        _uiMessages.tryEmit("Embedded Obscura settings saved.")
    }

    fun rotateEmbeddedObscuraToken() {
        val current = settingsRepository.settings.value.embeddedObscuraConfig
        val updated = current.copy(bearerToken = com.example.openobd.domain.obscura.EmbeddedMcpHttpProtocol.generateSecureTokenHex())
        settingsRepository.updateEmbeddedObscuraConfig(updated)
        embeddedObscuraServer.updateRuntimeFlags(updated)
        _uiMessages.tryEmit("Rotated embedded MCP Bearer token (old clients disconnected).")
    }
    private val _isObscuraOpen = MutableStateFlow(false)
    val isObscuraOpen: StateFlow<Boolean> = _isObscuraOpen.asStateFlow()
    private val _obscuraUiState = MutableStateFlow(com.example.openobd.domain.obscura.ObscuraUiState())
    val obscuraUiState: StateFlow<com.example.openobd.domain.obscura.ObscuraUiState> = _obscuraUiState.asStateFlow()
    private var obscuraJob: Job? = null

    fun openObscura() {
        _isObscuraOpen.value = true
        if (_obscuraUiState.value.targets.isEmpty()) {
            refreshObscuraTargets()
        }
        viewModelScope.launch {
            val count = assetVaultRepository.listAssets().size
            _obscuraUiState.value = _obscuraUiState.value.copy(totalVaultedCount = count)
        }
    }

    fun closeObscura() {
        _isObscuraOpen.value = false
    }

    fun saveObscuraConfig(config: com.example.openobd.domain.obscura.ObscuraConfig) {
        settingsRepository.updateObscuraConfig(config)
        val validation = com.example.openobd.domain.obscura.ObscuraUrlPolicy.validateServerUrl(config.serverUrl)
        _obscuraUiState.value = _obscuraUiState.value.copy(
            error = validation.exceptionOrNull()?.message,
        )
        _uiMessages.tryEmit(
            if (validation.isSuccess) "Obscura config saved securely." else validation.exceptionOrNull()?.message.orEmpty()
        )
    }

    private fun resolveActiveObscuraEndpoint(): Pair<com.example.openobd.domain.obscura.ObscuraConfig, Boolean> {
        val ext = settingsRepository.settings.value.obscuraConfig
        val embCfg = settingsRepository.settings.value.embeddedObscuraConfig
        val embSt = embeddedObscuraServer.status.value
        return if (embCfg.autoUseWhenRunning && embSt.isRunning && embSt.endpointUrl.isNotBlank()) {
            ext.copy(
                serverUrl = embSt.endpointUrl,
                bearerToken = embCfg.bearerToken,
                enabled = true,
                autoPreferObscura = true,
            ) to true
        } else {
            ext to false
        }
    }

    fun probeObscuraServer() {
        val (cfg, isEmb) = resolveActiveObscuraEndpoint()
        obscuraJob?.cancel()
        obscuraJob = viewModelScope.launch {
            _obscuraUiState.value = _obscuraUiState.value.copy(isProbing = true, error = null)
            val status = obscuraEngine.mcpClient.probeServer(cfg)
            _obscuraUiState.value = _obscuraUiState.value.copy(
                isProbing = false,
                serverStatus = status,
                activeEngineLabel = when {
                    status.connected && isEmb -> "EMBEDDED MCP"
                    status.connected -> "OBSCURA MCP"
                    else -> "DIRECT FALLBACK"
                },
                lastSummary = if (status.connected) {
                    "Connected to ${status.serverName} (${status.latencyMs} ms, ${status.tools.size} tools)."
                } else {
                    status.error ?: "Obscura server not reachable — using Android Direct fallback."
                },
            )
        }
    }

    fun refreshObscuraTargets(
        partOrIcQuery: String = "",
        materialQuery: String = "",
        customUrl: String = "",
    ) {
        val prof = vehicleProfile.value
        val det = _detectedVehicle.value
        val label = det.displayTitle.takeUnless { it == "Undetected Vehicle" }?.ifBlank { null }
            ?: listOf(prof.year, prof.make, prof.model).filter { it.isNotBlank() }.joinToString(" ")
        val make = det.make.ifBlank { prof.make }
        val model = det.model.ifBlank { prof.model }
        val year = det.year.toIntOrNull() ?: prof.year.toIntOrNull()
        val dtc = _dtcs.value.firstOrNull()?.code.orEmpty()
        val targets = com.example.openobd.domain.obscura.ObscuraTargetPlanner.buildTargets(
            vehicleLabel = label,
            make = make,
            year = year,
            model = model,
            dtcCode = dtc,
            partOrIcQuery = partOrIcQuery,
            materialQuery = materialQuery,
            customUrl = customUrl,
        )
        _obscuraUiState.value = _obscuraUiState.value.copy(targets = targets, error = null)
    }

    fun toggleObscuraTarget(id: String) {
        val updated = _obscuraUiState.value.targets.map {
            if (it.id == id) it.copy(selected = !it.selected) else it
        }
        _obscuraUiState.value = _obscuraUiState.value.copy(targets = updated)
    }

    fun runObscuraCheckAll() {
        val (cfg, isEmb) = resolveActiveObscuraEndpoint()
        val targets = _obscuraUiState.value.targets
        if (targets.none { it.selected }) {
            _uiMessages.tryEmit("Select at least one web source to check.")
            return
        }
        val prof = vehicleProfile.value
        val det = _detectedVehicle.value
        val label = det.displayTitle.takeUnless { it == "Undetected Vehicle" }?.ifBlank { null }
            ?: listOf(prof.year, prof.make, prof.model).filter { it.isNotBlank() }.joinToString(" ")
        val keywords = listOf(det.make, prof.make, det.model, prof.model, _dtcs.value.firstOrNull()?.code.orEmpty())
            .filter { it.isNotBlank() }

        obscuraJob?.cancel()
        obscuraJob = viewModelScope.launch {
            _obscuraUiState.value = _obscuraUiState.value.copy(
                isRunning = true,
                progressFraction = 0f,
                progressLabel = "Starting automated check…",
                results = emptyList(),
                error = null,
            )
            val results = obscuraEngine.checkAllSelected(
                config = cfg,
                targets = targets,
                vehicleLabel = label,
                keywords = keywords,
                isEmbeddedEngine = isEmb,
                onServerStatus = { st ->
                    _obscuraUiState.value = _obscuraUiState.value.copy(
                        serverStatus = st,
                        activeEngineLabel = when {
                            st.connected && isEmb -> "EMBEDDED MCP"
                            st.connected -> "OBSCURA MCP"
                            else -> "DIRECT FALLBACK"
                        },
                    )
                },
                onProgress = { idx, total, msg, partial ->
                    _obscuraUiState.value = _obscuraUiState.value.copy(
                        progressFraction = if (total > 0) idx.toFloat() / total.toFloat() else 0f,
                        progressLabel = msg,
                        results = partial,
                    )
                },
            )
            val vaultCount = assetVaultRepository.listAssets().size
            val openCount = results.count { it.gateStatus == com.example.openobd.domain.obscura.ObscuraGateStatus.OPEN }
            val blockedCount = results.count { it.gateStatus.isBlocked }
            val savedTotal = results.sumOf { it.savedVaultAssetIds.size }
            _obscuraUiState.value = _obscuraUiState.value.copy(
                isRunning = false,
                progressFraction = 1f,
                progressLabel = "",
                results = results,
                totalVaultedCount = vaultCount,
                lastSummary = "Done: $openCount open · $blockedCount gated/failed · $savedTotal item(s) saved to Vault.",
            )
            refreshVaultAssets()
        }
    }

    fun pullObscuraDiscovered(resources: List<com.example.openobd.domain.obscura.ObscuraDiscoveredResource>) {
        if (resources.isEmpty()) return
        val prof = vehicleProfile.value
        val det = _detectedVehicle.value
        val label = det.displayTitle.takeUnless { it == "Undetected Vehicle" }?.ifBlank { null }
            ?: listOf(prof.year, prof.make, prof.model).filter { it.isNotBlank() }.joinToString(" ")
        obscuraJob?.cancel()
        obscuraJob = viewModelScope.launch {
            _obscuraUiState.value = _obscuraUiState.value.copy(isPullingAssets = true, progressLabel = "Pulling resources to Vault…")
            val (ok, errs) = obscuraEngine.pullResources(resources, label) { idx, total, msg ->
                _obscuraUiState.value = _obscuraUiState.value.copy(
                    progressFraction = if (total > 0) idx.toFloat() / total.toFloat() else 0f,
                    progressLabel = msg,
                )
            }
            val count = assetVaultRepository.listAssets().size
            _obscuraUiState.value = _obscuraUiState.value.copy(
                isPullingAssets = false,
                progressLabel = "",
                totalVaultedCount = count,
                lastSummary = "Pulled $ok/${resources.size} asset(s) to Vault" +
                    if (errs.isNotEmpty()) " · ${errs.size} blocked/skipped" else "",
            )
            refreshVaultAssets()
        }
    }

    fun runObscuraSearch(rawQuery: String) {
        val q = rawQuery.trim()
        if (q.isEmpty()) return
        val cfg = settingsRepository.settings.value.obscuraConfig
        obscuraJob?.cancel()
        obscuraJob = viewModelScope.launch {
            _obscuraUiState.value = _obscuraUiState.value.copy(isSearching = true, error = null)
            val status = if (cfg.enabled && cfg.autoPreferObscura) {
                obscuraEngine.mcpClient.probeServer(cfg)
            } else {
                com.example.openobd.domain.obscura.ObscuraServerStatus(connected = false)
            }
            val hits = if (status.connected && status.hasWebSearchTool) {
                obscuraEngine.mcpClient.webSearch(cfg, q, limit = 10).getOrDefault(emptyList())
            } else {
                val enc = java.net.URLEncoder.encode(q, "UTF-8")
                listOf(
                    com.example.openobd.domain.obscura.ObscuraSearchHit("LEMON Manuals (1960–2025)", "https://lemon-manuals.la/", "Open static workshop manual archive"),
                    com.example.openobd.domain.obscura.ObscuraSearchHit("Operation CHARM (charm.li)", "https://charm.li/", "Open factory wiring & repair archive (1982–2014)"),
                    com.example.openobd.domain.obscura.ObscuraSearchHit("iFixit Guides: $q", "https://www.ifixit.com/Search?query=$enc", "DIY repair walkthroughs"),
                    com.example.openobd.domain.obscura.ObscuraSearchHit("boodmo OEM Search: $q", "https://boodmo.com/search/$enc/", "Indian OEM part catalog & exploded views"),
                    com.example.openobd.domain.obscura.ObscuraSearchHit("CardiagN Search: $q", "https://cardiagn.com/?s=$enc", "Workshop manuals (Share-Back if HTTP 403)"),
                    com.example.openobd.domain.obscura.ObscuraSearchHit("PubChem Compound Search: $q", "https://pubchem.ncbi.nlm.nih.gov/#query=$enc", "Open NIH chemical & MSDS specs"),
                    com.example.openobd.domain.obscura.ObscuraSearchHit("Web Search (DuckDuckGo): $q", "https://duckduckgo.com/?q=$enc", "External browser search"),
                )
            }
            _obscuraUiState.value = _obscuraUiState.value.copy(
                isSearching = false,
                serverStatus = status,
                searchHits = hits,
                activeEngineLabel = if (status.connected && status.hasWebSearchTool) "OBSCURA SEARCH" else "SMART LINKS",
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        dragSimJob?.cancel()
        oneClickDiagJob?.cancel()
        batteryFeedJob?.cancel()
        batteryTestJob?.cancel()
        batteryClient.release()
        tpmsSimJob?.cancel()
        tpmsLiveTestJob?.cancel()
        tpmsMonitorTickerJob?.cancel()
        tpmsClient.release()
        usbBtClient.release()
        gForceSimJob?.cancel()
        gForceTracker.stop()
        egtSimJob?.cancel()
        acousticSimJob?.cancel()
        acousticManager.release()
        customPidPollingJob?.cancel()
        tollTickerJob?.cancel()
        gpsTracker.stopTracking()
        collatedReportJob?.cancel()
        masterReportJob?.cancel()
        allLibsHubJob?.cancel()
        allLibsCleanupJob?.cancel()
        charmJob?.cancel()
        stackTraceJob?.cancel()
        stackApiJob?.cancel()
        vaultJob?.cancel()
        obscuraJob?.cancel()
        androidAutoController.release()
        scanner.release()
        val leftoverTransport = activeTransport
        activeTransport = null
        protocolEngine.detachTransport()
        if (leftoverTransport != null) {
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                runCatching { leftoverTransport.disconnect() }
            }
        }
        protocolEngine.release()
        hondaDatabaseStore.close()
        runCatching { federatedDb.close() }
        aiRouter.release()
    }
}
