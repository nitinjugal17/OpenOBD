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
    private val batteryClient = com.example.openobd.data.transport.AndroidBatteryHardwareClient(application)
    private var batteryFeedJob: Job? = null
    private var batteryTestJob: Job? = null
    private var batteryStartMs: Long = System.currentTimeMillis()
    private val tpmsClient = com.example.openobd.data.transport.AndroidTpmsClient(application)
    private var tpmsSimJob: Job? = null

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
            loadConfig = com.example.openobd.domain.tpms.TireLoadConfig(
                curbWeightKg = settingsRepository.settings.value.dynoConfig.curbWeightKg,
                ambientTempC = settingsRepository.settings.value.dynoConfig.ambientTempC,
            )
        )
    )
    val tpmsUiState: StateFlow<com.example.openobd.domain.tpms.TpmsUiState> = _tpmsUiState.asStateFlow()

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
        // Start battery hardware collectors only after all StateFlows (including _batteryUiState) are initialized.
        batteryClient.setConfigProvider { _batteryUiState.value.config }
        viewModelScope.launch {
            batteryClient.connectionStatus.collect { status ->
                if (_batteryUiState.value.connectionStatus != com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING &&
                    _batteryUiState.value.connectionStatus != com.example.openobd.domain.battery.BatteryConnectionStatus.OBD_FEED
                ) {
                    _batteryUiState.value = _batteryUiState.value.copy(connectionStatus = status)
                }
            }
        }
        viewModelScope.launch {
            batteryClient.isScanning.collect { scanning ->
                _batteryUiState.value = _batteryUiState.value.copy(isScanning = scanning)
            }
        }
        viewModelScope.launch {
            batteryClient.statusMessage.collect { msg ->
                if (msg != null) _batteryUiState.value = _batteryUiState.value.copy(statusMessage = msg)
            }
        }
        viewModelScope.launch {
            batteryClient.discoveredDevices.collect { list ->
                _batteryUiState.value = _batteryUiState.value.copy(discoveredDevices = list)
            }
        }
        viewModelScope.launch {
            batteryClient.rawLogs.collect { line ->
                _batteryUiState.value = _batteryUiState.value.copy(
                    rawLogLines = (_batteryUiState.value.rawLogLines + line).takeLast(60)
                )
            }
        }
        viewModelScope.launch {
            batteryClient.readings.collect { reading ->
                appendBatteryReading(reading)
            }
        }
        viewModelScope.launch {
            tpmsClient.connectionStatus.collect { status ->
                if (_tpmsUiState.value.connectionStatus != com.example.openobd.domain.tpms.TpmsConnectionStatus.SIMULATING &&
                    _tpmsUiState.value.connectionStatus != com.example.openobd.domain.tpms.TpmsConnectionStatus.CONNECTED_OBD
                ) {
                    _tpmsUiState.value = _tpmsUiState.value.copy(connectionStatus = status)
                }
            }
        }
        viewModelScope.launch {
            tpmsClient.statusMessage.collect { msg ->
                if (msg != null) _tpmsUiState.value = _tpmsUiState.value.copy(statusMessage = msg)
            }
        }
        viewModelScope.launch {
            tpmsClient.isScanning.collect { scanning ->
                _tpmsUiState.value = _tpmsUiState.value.copy(isScanning = scanning)
            }
        }
        viewModelScope.launch {
            tpmsClient.discoveredDevices.collect { devices ->
                _tpmsUiState.value = _tpmsUiState.value.copy(discoveredDevices = devices)
            }
        }
        viewModelScope.launch {
            tpmsClient.readings.collect { reading ->
                val cur = _tpmsUiState.value
                _tpmsUiState.value = cur.copy(readings = cur.readings + (reading.position to reading))
            }
        }
        viewModelScope.launch {
            tpmsClient.rawLogs.collect { line ->
                _tpmsUiState.value = _tpmsUiState.value.copy(rawLogLines = (_tpmsUiState.value.rawLogLines + line).takeLast(80))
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
                if (reading == null || !_isGForceOpen.value || _gForceUiState.value.isSimulating) return@collect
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
        val liveReal = _connectionState.value.linkHealth.isRealVehicleConnected &&
            _connectionState.value.state == ConnectionState.CONNECTED
        if (!liveReal) {
            _currentTab.value = AppTab.SCANNER
        }
        _uiMessages.tryEmit(
            if (match != null) "USB adapter plugged in: ${match.name} — tap to connect."
            else "USB device attached — check Scanner → USB Cable (OTG)."
        )
    }

    fun handleUsbDeviceDetached(deviceName: String) {
        val active = _connectionState.value.activeDevice
        if (active?.id == "usb:$deviceName" && _connectionState.value.state != ConnectionState.DISCONNECTED) {
            val droppedName = active.name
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

    private fun updateConnectionState(next: ConnectionUiState) {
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
        _connectionState.value = next.copy(linkHealth = health)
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
            if (_isGForceOpen.value) gForceTracker.start()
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
                liveWaveform = emptyList(),
                healthResult = null,
                crankingResult = null,
                chargingResult = null,
                statusMessage = "Real vehicle connected — battery simulation turned off. Use OBD Feed or real BLE clamp.",
            )
        }
    }

    private fun clearVehicleSessionTelemetry() {
        _snapshot.value = null
        _dtcs.value = emptyList()
        _anomalies.value = emptyList()
        _ecuInfo.value = null
        _fullScanReport.value = null
        _oneClickReport.value = null
        _oneClickExtAiContext.value = ""
        _vehicle360Dossier.value = null
        _canFrames.value = emptyList()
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
    }

    fun connectToDevice(device: ObdDevice) {
        scanner.stopScan()
        disconnectInternal()

        val isRealVehicle = device.transportType != TransportType.SIMULATOR
        if (isRealVehicle) {
            stopAllSubsystemSimulations()
        }

        val transport: ObdTransport = when (device.transportType) {
            TransportType.BLE -> BleObdTransport(scanner.bluetoothAdapter, device, getApplication())
            TransportType.SPP -> SppObdTransport(scanner.bluetoothAdapter, device)
            TransportType.WIFI -> {
                val parts = device.address.split(":")
                val host = parts.getOrNull(0) ?: settings.value.wifiHost
                val port = parts.getOrNull(1)?.toIntOrNull() ?: settings.value.wifiPort
                WifiObdTransport(device, host, port)
            }
            TransportType.USB -> {
                val usbDev = scanner.findUsbDevice(device)
                if (usbDev == null) {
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
                )
            }
            TransportType.SIMULATOR -> SimulatedElm327Transport(
                device = device,
                scenarioProvider = { _connectionState.value.simulatorScenario },
            )
        }

        activeTransport = transport
        clearVehicleSessionTelemetry()
        if (device.transportType == TransportType.SIMULATOR &&
            _connectionState.value.simulatorScenario == SimulatorScenario.THERMOSTAT_STUCK
        ) {
            anomalyDetector.setSimulatedRuntimeOverride(9L * 60L * 1000L)
        }

        updateConnectionState(
            _connectionState.value.copy(
                activeDevice = device,
                state = ConnectionState.CONNECTING,
                errorMessage = null,
                initReport = null,
                initLog = emptyList(),
                consecutiveEmptyPolls = 0,
                lastLiveDataAtMs = null,
                discoveryFailed = false,
                discoveryFailureDetail = null,
                linkWasLost = false,
            )
        )

        transportStateJob = viewModelScope.launch {
            transport.connectionState.collect { st ->
                if (activeTransport === transport &&
                    st == ConnectionState.DISCONNECTED &&
                    _connectionState.value.state == ConnectionState.CONNECTED
                ) {
                    val droppedName = device.name
                    updateConnectionState(
                        _connectionState.value.copy(
                            state = ConnectionState.DISCONNECTED,
                            linkWasLost = true,
                            errorMessage = "Link dropped unexpectedly from $droppedName. Verify adapter power, range & ignition ON, then reconnect.",
                            consecutiveEmptyPolls = 0,
                            lastLiveDataAtMs = null,
                        )
                    )
                    // Do not cancel the currently executing transportStateJob before cleanup finishes.
                    disconnectInternal(cancelTransportStateJob = false)
                    clearVehicleSessionTelemetry()
                    _uiMessages.tryEmit("Vehicle link lost ($droppedName)")
                }
            }
        }

        viewModelScope.launch {
            try {
                transport.connect()
                updateConnectionState(_connectionState.value.copy(state = ConnectionState.INITIALIZING))
                protocolEngine.attachTransport(transport)
                val report = protocolEngine.initialize()
                updateConnectionState(
                    _connectionState.value.copy(
                        state = ConnectionState.CONNECTED,
                        initReport = report,
                        errorMessage = null,
                        linkWasLost = false,
                        consecutiveEmptyPolls = 0,
                    )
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
                _uiMessages.tryEmit(
                    when {
                        transport is com.example.openobd.data.transport.UsbObdTransport ->
                            "Connected via USB ${device.usbChipset ?: "Serial"} @ ${transport.negotiatedBaudRate ?: "auto"} baud — simulations turned off."
                        isRealVehicle -> "Connected to real vehicle via ${device.name} — simulations turned off."
                        else -> "Connected to ${device.name}"
                    }
                )
            } catch (t: Throwable) {
                disconnectInternal()
                if (t is kotlinx.coroutines.CancellationException) throw t
                val rawMsg = t.localizedMessage ?: "Connection failed"
                val friendly = com.example.openobd.domain.transport.VehicleLinkStatusResolver.describeConnectionError(rawMsg, device.name)
                updateConnectionState(
                    _connectionState.value.copy(
                        state = ConnectionState.ERROR,
                        errorMessage = friendly,
                        linkWasLost = false,
                        consecutiveEmptyPolls = 0,
                        lastLiveDataAtMs = null,
                    )
                )
                _uiMessages.tryEmit("Connection failed: $friendly")
            }
        }
    }

    fun disconnect() {
        disconnectInternal()
        clearVehicleSessionTelemetry()
        _cleanupReport.value = null
        _cleanupProgress.value = emptyList()
        _lockState.value = VehicleLockState()
        updateConnectionState(
            _connectionState.value.copy(
                activeDevice = null,
                state = ConnectionState.DISCONNECTED,
                initReport = null,
                errorMessage = null,
                linkWasLost = false,
                consecutiveEmptyPolls = 0,
                lastLiveDataAtMs = null,
            )
        )
        _uiMessages.tryEmit("Disconnected from adapter")
    }

    private fun disconnectInternal(
        cancelPollingJob: Boolean = true,
        cancelTransportStateJob: Boolean = true,
    ) {
        canSnifferJob?.cancel()
        canSnifferJob = null
        _isSniffingCan.value = false
        telemetryAlertEvaluator.reset()
        _activeCustomAlerts.value = emptyList()
        if (cancelPollingJob) pollingJob?.cancel()
        pollingJob = null
        if (cancelTransportStateJob) transportStateJob?.cancel()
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
                val snap = try {
                    protocolEngine.pollSnapshot(supportedPids)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (_connectionState.value.state != ConnectionState.CONNECTED) break
                    val droppedName = _connectionState.value.activeDevice?.name.orEmpty()
                    val reason = com.example.openobd.domain.transport.VehicleLinkStatusResolver.describeConnectionError(
                        e.localizedMessage ?: "Polling error",
                        droppedName,
                    )
                    updateConnectionState(
                        _connectionState.value.copy(
                            state = ConnectionState.DISCONNECTED,
                            linkWasLost = true,
                            errorMessage = reason,
                            consecutiveEmptyPolls = 0,
                            lastLiveDataAtMs = null,
                        )
                    )
                    // Do not cancel the currently executing pollingJob before cleanup finishes.
                    disconnectInternal(cancelPollingJob = false)
                    clearVehicleSessionTelemetry()
                    _uiMessages.tryEmit("Vehicle disconnected: $reason")
                    break
                }
                if (!isSim) {
                    val emptySnap = com.example.openobd.domain.transport.VehicleLinkStatusResolver.isEmptyVehicleSnapshot(snap)
                    if (emptySnap) {
                        val nextEmpty = _connectionState.value.consecutiveEmptyPolls + 1
                        val prevHealth = _connectionState.value.linkHealth.status
                        updateConnectionState(_connectionState.value.copy(consecutiveEmptyPolls = nextEmpty))
                        if (prevHealth != com.example.openobd.domain.transport.VehicleLinkStatus.VEHICLE_UNAVAILABLE &&
                            nextEmpty >= com.example.openobd.domain.transport.VehicleLinkStatusResolver.DEFAULT_UNRESPONSIVE_POLL_THRESHOLD
                        ) {
                            _uiMessages.tryEmit("Vehicle unavailable — ECU stopped responding. Check ignition ON.")
                        }
                        delay(700L)
                        continue
                    } else if (_connectionState.value.consecutiveEmptyPolls > 0 || _connectionState.value.lastLiveDataAtMs == null) {
                        updateConnectionState(
                            _connectionState.value.copy(
                                consecutiveEmptyPolls = 0,
                                lastLiveDataAtMs = System.currentTimeMillis(),
                            )
                        )
                    }
                }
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
                if ((_isEgtScreenOpen.value || _isPerfHubOpen.value) && !_egtUiState.value.isSimulating) {
                    val nowMs = System.currentTimeMillis()
                    val bundle = if (nowMs - egtLastBundlePollMs >= 1_200L) {
                        egtLastBundlePollMs = nowMs
                        runCatching { protocolEngine.readEgtSensorBundle(supportedPids) }
                            .getOrDefault(_egtUiState.value.sensorBundle)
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
        if (initialCode.isNotBlank()) {
            _motorsportDtcReport.value = null
        }
        _isMotorsportDtcOpen.value = true
    }

    fun closeMotorsportDtcAnalyzer() {
        _isMotorsportDtcOpen.value = false
    }

    // --- One-Screen Performance Hub, Full-Screen & Touch-Lock Controls ---
    fun openPerfHub() {
        _isToolHubOpen.value = false
        _isPerfHubOpen.value = true
    }

    fun closePerfHub() {
        _isPerfHubOpen.value = false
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
            val prevPaused = _isPollingPausedForTerminal.value
            if (isConnected) {
                _isPollingPausedForTerminal.value = true
            }
            try {
                if (isConnected) delay(160L)
                val manualChunks = runCatching { repository.getAllManualChunks() }.getOrDefault(emptyList())
                val protocolStr = _ecuInfo.value?.protocolName
                    ?: _connectionState.value.initReport?.protocolDescription
                    ?: "AUTO"
                val supported = _connectionState.value.initReport?.supportedPids ?: emptySet()
                val input = com.example.openobd.domain.intelligence.OneClickDiagnosisInput(
                    vehicleProfile = vehicleProfile.value,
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
                    latestBatteryTest = savedBatteryTests.value.firstOrNull(),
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
                )
                val finalReport = withContext(Dispatchers.IO) {
                    com.example.openobd.domain.intelligence.OneClickDiagnosisEngine.runFullDiagnosis(
                        input = input,
                        protocolEngine = if (isConnected) protocolEngine else null,
                        caruspexRepository = caruspexRepository,
                        hondaDatabaseStore = hondaDatabaseStore,
                        obdbRepository = obdbRepository,
                        opendbcRepository = opendbcRepository,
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
                _uiMessages.tryEmit("14-Stage Master Diagnosis done: ${finalReport.masterScore}/100 (${finalReport.pitWallFlag.label})")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _oneClickReport.value = _oneClickReport.value?.copy(isRunning = false)
                _uiMessages.tryEmit("One-Click Diagnosis error: ${e.localizedMessage ?: "unknown error"}")
            } finally {
                if (isConnected) {
                    _isPollingPausedForTerminal.value = prevPaused
                }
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
                val ecuVin = _ecuInfo.value?.vinInfo?.vin.orEmpty()
                val effectiveVin = prof.vin.ifBlank { ecuVin }
                val effectiveLabel = listOf(prof.year, prof.make, prof.model)
                    .filter { it.isNotBlank() }.joinToString(" ").trim()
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
                    batterySohPct = savedBatteryTests.value.firstOrNull()?.sohPct,
                    batteryVerdict = savedBatteryTests.value.firstOrNull()?.overallVerdict?.label.orEmpty(),
                    tpmsAvgPsi = tpmsAvg,
                    tpmsLowCount = tpmsLow,
                    dpfSootPct = _dpfSnapshot.value?.sootLoadPct,
                    dpfAshGrams = _dpfSnapshot.value?.ashMassGrams,
                    fullScanModulesCount = _fullScanReport.value?.modules?.size ?: 0,
                    fullScanHealthScore = _fullScanReport.value?.let { rep -> rep.healthScore.takeIf { rep.modules.isNotEmpty() } },
                )
                val dossier = com.example.openobd.domain.intelligence.Vehicle360Synthesizer.buildDossier(
                    input = com.example.openobd.domain.intelligence.Vehicle360BundleInput(
                        vehicleLabel = effectiveLabel,
                        vin = effectiveVin,
                        activeDtcs = _dtcs.value,
                        manualChunks = manualChunks,
                        liveToolSnapshot = toolSnap,
                        savedExternalAi = savedExternalAiResults.value,
                    ),
                    caruspexRepository = caruspexRepository,
                    hondaDatabaseStore = hondaDatabaseStore,
                    obdbRepository = obdbRepository,
                    opendbcRepository = opendbcRepository,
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
        val hint = obdbRepo.replace('-', ' ')
        val tokens = hint.lowercase(java.util.Locale.US).split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
        if (tokens.isEmpty()) return null
        return entries.mapNotNull { e ->
            val hay = "${e.make} ${e.title} ${e.name}".lowercase(java.util.Locale.US)
            val hits = tokens.count { hay.contains(it) }
            if (hits == 0) null else e to hits
        }.maxWithOrNull(compareBy<Pair<com.example.openobd.domain.opendbc.DbcIndexEntry, Int>> { it.second }.thenBy { it.first.sigCount })
            ?.first?.name
    }

    fun runObdbLiveRead(command: com.example.openobd.domain.obdb.ObdbCommandDef) {
        if (_isReadingObdbLive.value) return
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an ELM327 adapter to read ${command.requestHex} live.")
            return
        }
        viewModelScope.launch {
            _isReadingObdbLive.value = true
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            try {
                val res = protocolEngine.executeObdbCommandReadOnly(command)
                _obdbLiveReadResult.value = res
                _uiMessages.tryEmit(res.error ?: "Decoded ${res.readings.size} signal(s) from ${command.requestHex}")
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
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
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            try {
                val report = protocolEngine.probeHondaVcanReadOnly()
                _hondaLiveProbeReport.value = report
                _uiMessages.tryEmit(report.summary)
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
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
            _uiMessages.tryEmit("Imported ${summary.frames.size} frame(s) ($srcNote)$dbcNote")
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
                val hint = "${vehicleProfile.value.make} ${vehicleProfile.value.model}".ifBlank { "Honda Civic" }
                val entry = opendbcRepository.findMatchingEntries(hint, limit = 1).firstOrNull()
                    ?: opendbcRepository.loadIndex().entries.firstOrNull { it.name.contains("honda_civic", ignoreCase = true) }
                    ?: opendbcRepository.loadIndex().entries.firstOrNull()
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
                if (t is kotlinx.coroutines.CancellationException) throw t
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
                if (t is kotlinx.coroutines.CancellationException) throw t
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
                if (t is kotlinx.coroutines.CancellationException) throw t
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
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            _isBusyDtc.value = true
            try {
                delay(180L) // allow active poll frame to drain cleanly
                val vehicleLabel = "${vehicleProfile.value.displayTitle()} (${activeProfile.shortLabel})"
                val protocol = _ecuInfo.value?.protocolName
                    ?: _connectionState.value.initReport?.protocolDescription
                    ?: "AUTO"
                val report = withContext(Dispatchers.IO) {
                    protocolEngine.runFullVehicleDtcScan(
                        vehicleLabel = vehicleLabel,
                        protocolName = protocol,
                        modules = activeProfile.modules,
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
                _uiMessages.tryEmit("Full scan (${activeProfile.shortLabel}) complete: ${report.allFindings.size} fault(s) across ${report.respondingCount}/${activeProfile.modules.size} ECUs")
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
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
                if (t is kotlinx.coroutines.CancellationException) throw t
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
                if (e is kotlinx.coroutines.CancellationException) throw e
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
                val atrvRaw = if (tick % 3 == 0) {
                    runCatching { protocolEngine.executeTerminalCommand("ATRV").second }.getOrNull()
                } else null
                val pin16V = atrvRaw?.let(com.example.openobd.domain.battery.ObdBatteryParser::parseAtrvVoltage)
                    ?: snap?.voltageV
                val ecuV = snap?.voltageV
                val rpm = snap?.rpm?.toInt()
                val ambC = snap?.intakeAirTempC
                val dropV = com.example.openobd.domain.battery.ObdBatteryParser.computeHarnessDropV(pin16V, ecuV)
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
            _isPollingPausedForTerminal.value = true
            try {
                val atrvRaw = protocolEngine.executeTerminalCommand("ATRV").second
                val p42Raw = protocolEngine.executeTerminalCommand("0142").second
                val rpmRaw = protocolEngine.executeTerminalCommand("010C").second
                val ambRaw = protocolEngine.executeTerminalCommand("0146").second
                val pin16V = com.example.openobd.domain.battery.ObdBatteryParser.parseAtrvVoltage(atrvRaw)
                val ecuV = com.example.openobd.domain.battery.ObdBatteryParser.parsePid42Voltage(p42Raw)
                val rpm = com.example.openobd.domain.battery.ObdBatteryParser.parsePid0CRpm(rpmRaw)
                val ambC = com.example.openobd.domain.battery.ObdBatteryParser.parsePid46AmbientTempC(ambRaw)
                val dropV = com.example.openobd.domain.battery.ObdBatteryParser.computeHarnessDropV(pin16V, ecuV)

                // Safe read-only UDS BMS probes (SOC% / Temp)
                var bmsSoc: Double? = null
                var bmsTemp: Double? = null
                var bmsFound = false
                for (hdr in listOf("7E0", "726", "730")) {
                    protocolEngine.executeTerminalCommand("ATSH $hdr")
                    val socRaw = protocolEngine.executeTerminalCommand("224029").second
                    val socBytes = com.example.openobd.domain.battery.ObdBatteryParser.parseUdsDidPayload(socRaw, "40", "29")
                    if (socBytes != null && socBytes.isNotEmpty()) {
                        bmsSoc = (socBytes[0] * 100.0 / 255.0).coerceIn(0.0, 100.0)
                        bmsFound = true
                    }
                    val tempRaw = protocolEngine.executeTerminalCommand("22402B").second
                    val tempBytes = com.example.openobd.domain.battery.ObdBatteryParser.parseUdsDidPayload(tempRaw, "40", "2B")
                    if (tempBytes != null && tempBytes.isNotEmpty()) {
                        bmsTemp = (tempBytes[0] - 40.0).coerceIn(-40.0, 85.0)
                        bmsFound = true
                    }
                    if (bmsFound) break
                }
                protocolEngine.executeTerminalCommand("ATSH 7DF")

                val summary = buildString {
                    append(if (pin16V != null) "ATRV ${"%.2f".format(java.util.Locale.US, pin16V)}V" else "ATRV N/A")
                    append(" · ")
                    append(if (ecuV != null) "0142 ${"%.2f".format(java.util.Locale.US, ecuV)}V" else "0142 N/A")
                    if (dropV != null) append(" · ΔV ${"%.2f".format(java.util.Locale.US, dropV)}V")
                    if (ambC != null) append(" · Amb ${ambC.toInt()}°C")
                    append(if (bmsFound) " · BMS DID responded!" else " · No OEM BMS UDS DID (using ATRV+0142)")
                }
                val obdSnap = com.example.openobd.domain.battery.ObdBatterySnapshot(
                    adapterPin16VoltageV = pin16V,
                    ecuModuleVoltageV = ecuV,
                    harnessDropV = dropV,
                    engineRpm = rpm,
                    ambientTempC = ambC,
                    bmsSocPct = bmsSoc,
                    bmsTempC = bmsTemp,
                    bmsModuleFound = bmsFound,
                    enginePhaseLabel = com.example.openobd.domain.battery.ObdBatteryParser.classifyEnginePhase(rpm, pin16V ?: ecuV),
                    bmsProbeSummary = summary,
                )
                val primaryV = pin16V ?: ecuV
                if (primaryV != null) {
                    appendBatteryReading(
                        com.example.openobd.domain.battery.LiveBatteryReading(
                            voltageV = primaryV,
                            temperatureC = bmsTemp ?: ambC ?: _batteryUiState.value.config.ambientTempC,
                            reportedSocPct = bmsSoc,
                            protocolKind = com.example.openobd.domain.battery.BatteryProtocolKind.OBD_ADAPTER_FEED,
                            rawFrame = com.example.openobd.domain.battery.ObdBatteryParser.formatSnapshotRaw(obdSnap),
                        )
                    )
                }
                _batteryUiState.value = _batteryUiState.value.copy(
                    obdBatterySnapshot = obdSnap,
                    isRunningTest = false,
                    activeTestProgress = null,
                    statusMessage = summary,
                )
                _uiMessages.tryEmit(summary)
            } finally {
                _isPollingPausedForTerminal.value = false
            }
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
            _isPollingPausedForTerminal.value = true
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
                _isPollingPausedForTerminal.value = false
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
            _isPollingPausedForTerminal.value = true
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
                _isPollingPausedForTerminal.value = false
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
        _batteryUiState.value = _batteryUiState.value.copy(
            isRunningTest = false,
            activeTestProgress = null,
            crankingResult = result,
        )
        _uiMessages.tryEmit("Cranking test: ${result.verdictLabel} (${"%.2f".format(java.util.Locale.US, result.minVoltageV)} V min)")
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
            _isPollingPausedForTerminal.value = true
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
                _isPollingPausedForTerminal.value = false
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
    fun openTpmsScreen() {
        val dyno = settingsRepository.settings.value.dynoConfig
        val mappedDrivetrain = when (dyno.drivetrain) {
            com.example.openobd.domain.dyno.DynoDrivetrain.FWD -> com.example.openobd.domain.tpms.DrivetrainLayout.FWD
            com.example.openobd.domain.dyno.DynoDrivetrain.RWD -> com.example.openobd.domain.tpms.DrivetrainLayout.RWD
            com.example.openobd.domain.dyno.DynoDrivetrain.AWD -> com.example.openobd.domain.tpms.DrivetrainLayout.AWD
            com.example.openobd.domain.dyno.DynoDrivetrain.EV -> com.example.openobd.domain.tpms.DrivetrainLayout.EV
            com.example.openobd.domain.dyno.DynoDrivetrain.CUSTOM -> com.example.openobd.domain.tpms.DrivetrainLayout.AWD
        }
        val cur = _tpmsUiState.value
        _tpmsUiState.value = cur.copy(
            loadConfig = cur.loadConfig.copy(
                curbWeightKg = dyno.curbWeightKg,
                drivetrain = mappedDrivetrain,
                ambientTempC = _snapshot.value?.intakeAirTempC ?: dyno.ambientTempC,
            )
        )
        _isTpmsOpen.value = true
    }

    fun closeTpmsScreen() {
        _isTpmsOpen.value = false
    }

    fun startTpmsBleScan() {
        tpmsSimJob?.cancel()
        tpmsSimJob = null
        _tpmsUiState.value = _tpmsUiState.value.copy(
            connectionStatus = com.example.openobd.domain.tpms.TpmsConnectionStatus.SCANNING,
        )
        tpmsClient.startScan()
    }

    fun stopTpmsBleScan() {
        tpmsClient.stopScan()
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
            _isPollingPausedForTerminal.value = true
            try {
                val headers = listOf("7E0" to "Engine", "726" to "BCM", "750" to "TPMS/Body", "7C0" to "Cluster", "730" to "TPMS")
                val dids = listOf("22C00B", "222813", "220111", "220210")
                val logs = mutableListOf<String>()
                var foundWheels: Map<com.example.openobd.domain.tpms.TirePosition, Double> = emptyMap()
                var foundModule = ""
                for ((hdr, label) in headers) {
                    protocolEngine.executeTerminalCommand("ATSH $hdr")
                    for (did in dids) {
                        val rx = protocolEngine.executeTerminalCommand(did).second.trim()
                        if (rx.isNotEmpty() && !rx.contains("NO DATA", true) && !rx.contains("ERROR", true)) {
                            logs.add("$hdr ($label) $did → ${rx.replace("\n", " ").take(60)}")
                            val decoded = com.example.openobd.domain.tpms.TpmsProtocolParser.parseObdTpmsDidResponse(rx)
                            if (decoded.isNotEmpty()) {
                                foundWheels = decoded
                                foundModule = "$hdr ($label)"
                                break
                            }
                        }
                    }
                    if (foundWheels.isNotEmpty()) break
                }
                protocolEngine.executeTerminalCommand("ATSH 7DF")
                val probe = if (foundWheels.isNotEmpty()) {
                    com.example.openobd.domain.tpms.TpmsObdProbeResult(
                        ecuResponded = true,
                        summary = "Factory TPMS module responded on $foundModule with 4 live wheel pressures.",
                        moduleName = foundModule,
                        decodedWheelPressuresPsi = foundWheels,
                        rawDetails = logs,
                    )
                } else {
                    com.example.openobd.domain.tpms.TpmsObdProbeResult(
                        ecuResponded = false,
                        summary = "No direct OBD-II TPMS pressure DIDs responded. Vehicle may use indirect ABS TPMS or require BLE valve sensors.",
                        rawDetails = logs,
                    )
                }
                val nextReadings = if (foundWheels.isNotEmpty()) {
                    _tpmsUiState.value.readings + foundWheels.map { (pos, psi) ->
                        pos to com.example.openobd.domain.tpms.TpmsSensorReading(
                            position = pos,
                            sensorId = "OBD-${pos.shortLabel}",
                            pressurePsi = psi,
                            temperatureC = _snapshot.value?.intakeAirTempC ?: 24.0,
                            sourceLabel = "OBD-UDS",
                            rawFrame = foundModule,
                        )
                    }
                } else {
                    _tpmsUiState.value.readings
                }
                _tpmsUiState.value = _tpmsUiState.value.copy(
                    isProbingObd = false,
                    obdProbeResult = probe,
                    readings = nextReadings,
                    connectionStatus = if (foundWheels.isNotEmpty()) {
                        com.example.openobd.domain.tpms.TpmsConnectionStatus.CONNECTED_OBD
                    } else {
                        _tpmsUiState.value.connectionStatus
                    },
                    statusMessage = probe.summary,
                    rawLogLines = (_tpmsUiState.value.rawLogLines + logs).takeLast(80),
                )
                _uiMessages.tryEmit(probe.summary)
            } finally {
                _isPollingPausedForTerminal.value = false
            }
        }
    }

    fun startTpmsSimulation() {
        if (rejectSimIfRealVehicleConnected("TPMS")) return
        tpmsClient.disconnect()
        tpmsSimJob?.cancel()
        _tpmsUiState.value = _tpmsUiState.value.copy(
            connectionStatus = com.example.openobd.domain.tpms.TpmsConnectionStatus.SIMULATING,
            statusMessage = "Safety Simulation Mode active — streaming 4-wheel TPMS telemetry.",
        )
        tpmsSimJob = viewModelScope.launch {
            var tick = 0
            while (isActive) {
                val baseF = _tpmsUiState.value.loadConfig.placardFrontPsi
                val baseR = _tpmsUiState.value.loadConfig.placardRearPsi
                val wave = kotlin.math.sin(tick * 0.25) * 0.2
                val readings = mapOf(
                    com.example.openobd.domain.tpms.TirePosition.FL to com.example.openobd.domain.tpms.TpmsSensorReading(
                        position = com.example.openobd.domain.tpms.TirePosition.FL,
                        sensorId = "A10F21",
                        pressurePsi = baseF + 0.1 + wave,
                        temperatureC = 28.0 + (tick % 4),
                        batteryPct = 92,
                        sourceLabel = "SIM",
                    ),
                    com.example.openobd.domain.tpms.TirePosition.FR to com.example.openobd.domain.tpms.TpmsSensorReading(
                        position = com.example.openobd.domain.tpms.TirePosition.FR,
                        sensorId = "A10F22",
                        pressurePsi = baseF - 0.3 + wave,
                        temperatureC = 29.0 + (tick % 3),
                        batteryPct = 88,
                        sourceLabel = "SIM",
                    ),
                    com.example.openobd.domain.tpms.TirePosition.RL to com.example.openobd.domain.tpms.TpmsSensorReading(
                        position = com.example.openobd.domain.tpms.TirePosition.RL,
                        sensorId = "B20C11",
                        pressurePsi = baseR - 3.6 + wave,
                        temperatureC = 26.0,
                        batteryPct = 76,
                        sourceLabel = "SIM",
                    ),
                    com.example.openobd.domain.tpms.TirePosition.RR to com.example.openobd.domain.tpms.TpmsSensorReading(
                        position = com.example.openobd.domain.tpms.TirePosition.RR,
                        sensorId = "B20C12",
                        pressurePsi = baseR + 0.4 + wave,
                        temperatureC = 27.0,
                        batteryPct = 18,
                        sourceLabel = "SIM",
                    ),
                )
                _tpmsUiState.value = _tpmsUiState.value.copy(readings = readings)
                tick++
                delay(1200L)
            }
        }
    }

    fun disconnectTpms() {
        tpmsSimJob?.cancel()
        tpmsSimJob = null
        tpmsClient.disconnect()
        _tpmsUiState.value = _tpmsUiState.value.copy(
            connectionStatus = com.example.openobd.domain.tpms.TpmsConnectionStatus.DISCONNECTED,
            statusMessage = "TPMS disconnected.",
        )
    }

    fun updateTireLoadConfig(config: com.example.openobd.domain.tpms.TireLoadConfig) {
        _tpmsUiState.value = _tpmsUiState.value.copy(loadConfig = config)
    }

    fun swapTpmsWheels(a: com.example.openobd.domain.tpms.TirePosition, b: com.example.openobd.domain.tpms.TirePosition) {
        val cur = _tpmsUiState.value.readings.toMutableMap()
        val rA = cur[a]
        val rB = cur[b]
        if (rA != null) cur[b] = rA.copy(position = b) else cur.remove(b)
        if (rB != null) cur[a] = rB.copy(position = a) else cur.remove(a)
        _tpmsUiState.value = _tpmsUiState.value.copy(readings = cur)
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
            _specVerificationState.value = com.example.openobd.domain.ai.OfficialVerificationState.Error(
                "Enter a DTC code or technical spec (e.g., lug nut torque, oil capacity, P0171)."
            )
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
        val ecu = _ecuInfo.value ?: return
        val vin = ecu.vinInfo ?: return
        val fuelLabel = ecu.fuelTypeLabel
        val current = vehicleProfile.value
        viewModelScope.launch {
            val cpx = runCatching { caruspexRepository.decodeVin(vin.vin) }.getOrNull()
            val updated = current.copy(
                vin = vin.vin,
                make = current.make.ifBlank { cpx?.matchedGeneration?.brand ?: vin.manufacturer },
                model = current.model.ifBlank { cpx?.matchedGeneration?.model.orEmpty() },
                year = if (current.year.isBlank()) {
                    cpx?.modelYear?.toString() ?: vin.modelYear.orEmpty()
                } else current.year,
                engine = if (current.engine.isBlank() && fuelLabel != null) fuelLabel else current.engine,
            )
            repository.saveVehicleProfile(updated)
            if (_isVehicle360Open.value) refreshVehicle360Dossier()
            if (!silent) {
                val label = listOf(updated.year, updated.make, updated.model).filter { it.isNotBlank() }.joinToString(" ")
                _uiMessages.tryEmit("Synced $label & VIN across all tools")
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
                if (t is kotlinx.coroutines.CancellationException) throw t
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
        gForceTracker.stop()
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
            if (_isGForceOpen.value) gForceTracker.start()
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

    fun closeAcousticScreen() {
        _isAcousticOpen.value = false
        acousticSimJob?.cancel()
        acousticSimJob = null
        acousticManager.stopCapture()
        _acousticUiState.value = _acousticUiState.value.copy(
            isCapturing = false,
            isSimulating = false,
            parallelActiveCount = 0,
        )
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
        oneClickDiagJob?.cancel()
        batteryFeedJob?.cancel()
        batteryTestJob?.cancel()
        batteryClient.disconnect()
        tpmsSimJob?.cancel()
        tpmsClient.disconnect()
        gForceSimJob?.cancel()
        gForceTracker.stop()
        egtSimJob?.cancel()
        acousticSimJob?.cancel()
        acousticManager.release()
        gpsTracker.stopTracking()
        scanner.release()
        disconnectInternal()
        protocolEngine.release()
        hondaDatabaseStore.close()
        aiRouter.release()
    }
}
