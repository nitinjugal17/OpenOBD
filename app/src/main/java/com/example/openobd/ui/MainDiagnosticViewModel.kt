package com.example.openobd.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.openobd.data.local.ChatSessionEntity
import com.example.openobd.data.local.OpenObdDatabase
import com.example.openobd.data.local.OpenObdRepository
import com.example.openobd.data.local.ScanHistoryEntity
import com.example.openobd.data.local.UiChatMessage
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
import com.example.openobd.domain.ai.LocalMediaPipeEngine
import com.example.openobd.domain.ai.PartImageAttachment
import com.example.openobd.domain.ai.RepairChecklistStep
import com.example.openobd.domain.ai.ReportExporter
import com.example.openobd.domain.anomaly.AnomalyAlert
import com.example.openobd.domain.anomaly.LiveAnomalyDetector
import com.example.openobd.domain.anomaly.TelemetryTrendSummary
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.manual.ManualCitation
import com.example.openobd.domain.manual.ManualDocumentInfo
import com.example.openobd.domain.manual.ManualImporter
import com.example.openobd.domain.manual.ManualRetriever
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.obd.ElmInitReport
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
    private val manualImporter = ManualImporter(application)
    val imageProcessor = PartImageProcessor(application)

    private val cloudEngine = CloudAiEngine(configProvider = { settingsRepository.settings.value.toCloudAiConfig() })
    private val localEngine = LocalMediaPipeEngine(
        context = application,
        modelPathProvider = { settingsRepository.settings.value.localModelPath },
    )
    private val aiRouter = AiDiagnosticRouter(application, settingsRepository, cloudEngine, localEngine)

    private var activeTransport: ObdTransport? = null
    private var pollingJob: Job? = null
    private var transportStateJob: Job? = null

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

    private val _connectionState = MutableStateFlow(ConnectionUiState())
    val connectionState: StateFlow<ConnectionUiState> = _connectionState.asStateFlow()

    private val _snapshot = MutableStateFlow<VehicleHealthSnapshot?>(null)
    val snapshot: StateFlow<VehicleHealthSnapshot?> = _snapshot.asStateFlow()

    private val _trendSummary = MutableStateFlow<TelemetryTrendSummary?>(null)
    val trendSummary: StateFlow<TelemetryTrendSummary?> = _trendSummary.asStateFlow()

    private val _anomalies = MutableStateFlow<List<AnomalyAlert>>(emptyList())
    val anomalies: StateFlow<List<AnomalyAlert>> = _anomalies.asStateFlow()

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
        anomalyDetector.setSimulatedRuntimeOverride(
            if (scenario == SimulatorScenario.THERMOSTAT_STUCK) 9L * 60L * 1000L else null
        )
        if (_connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR &&
            _connectionState.value.state == ConnectionState.CONNECTED
        ) {
            viewModelScope.launch {
                refreshDtcs(saveToHistory = false)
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
                refreshDtcs(saveToHistory = false)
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
        _connectionState.value = _connectionState.value.copy(
            activeDevice = null,
            state = ConnectionState.DISCONNECTED,
            initReport = null,
        )
        _uiMessages.tryEmit("Disconnected from adapter")
    }

    private fun disconnectInternal() {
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
                val snap = protocolEngine.pollSnapshot(supportedPids)
                val alerts = anomalyDetector.ingest(snap)
                _snapshot.value = snap
                _anomalies.value = alerts
                _trendSummary.value = anomalyDetector.buildTrendSummary()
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

    fun clearDtcsConfirmed() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            _isBusyDtc.value = true
            try {
                val ok = withContext(Dispatchers.IO) { protocolEngine.clearDtcs() }
                if (ok) {
                    delay(200)
                    val remaining = withContext(Dispatchers.IO) { protocolEngine.readAllDtcs() }
                    _dtcs.value = remaining
                    _uiMessages.tryEmit(
                        if (remaining.isEmpty()) "Mode 04 sent — Stored & Pending DTCs cleared."
                        else "Mode 04 sent — ${remaining.size} Permanent/active DTC(s) remain."
                    )
                } else {
                    _uiMessages.tryEmit("Adapter did not confirm DTC clear (Mode 04).")
                }
            } finally {
                _isBusyDtc.value = false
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

    fun importLocalModelUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val displayName = resolveFileName(uri)
                _modelImportStatus.value = "Copying $displayName into app-private storage…"
                val path = imageProcessor.copyModelToPrivateStorage(uri, displayName) { msg ->
                    _modelImportStatus.value = msg
                }
                settingsRepository.setLocalModel(path, displayName)
                _modelImportStatus.value = null
                _uiMessages.tryEmit("Offline model ready: $displayName")
            } catch (t: Throwable) {
                _modelImportStatus.value = null
                _uiMessages.tryEmit(t.localizedMessage ?: "Model import failed")
            }
        }
    }

    fun clearLocalModel() {
        settingsRepository.clearLocalModel()
        _uiMessages.tryEmit("Cleared local model selection")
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
        scanner.stopScan()
        disconnectInternal()
        protocolEngine.release()
        aiRouter.release()
    }
}
