package com.example.openobd.domain.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.openobd.data.settings.SettingsRepository

/**
 * Dual-mode AI router:
 * - If a valid user-supplied Cloud API key is stored, Offline Mode is OFF, and network is available
 *   -> route to CloudAiEngine (Gemini with Vision + Google Search grounding, or OpenAI-Compatible).
 * - Otherwise -> route to LocalMediaPipeEngine (on-device Gemma .bin/.task).
 */
class AiDiagnosticRouter(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    val cloudEngine: CloudAiEngine,
    val localEngine: LocalMediaPipeEngine,
) {
    fun resolveActiveBackend(): ActiveAiBackend {
        val settings = settingsRepository.settings.value
        val hasCloudKey = settings.cloudApiKey.isNotBlank()
        if (!settings.forceOfflineMode && hasCloudKey && isNetworkAvailable()) {
            return when (settings.cloudProvider) {
                CloudAiProvider.GEMINI -> ActiveAiBackend.CLOUD_GEMINI
                CloudAiProvider.OPENAI_COMPATIBLE -> ActiveAiBackend.CLOUD_OPENAI
            }
        }
        return if (settings.localModelPath.isNotBlank()) {
            ActiveAiBackend.LOCAL_MEDIAPIPE
        } else {
            ActiveAiBackend.UNAVAILABLE
        }
    }

    fun canUseCloudVision(): Boolean {
        val settings = settingsRepository.settings.value
        return !settings.forceOfflineMode && settings.cloudApiKey.isNotBlank() && isNetworkAvailable()
    }

    suspend fun identifyPartIfAvailable(
        image: PartImageAttachment,
        vehicleLabel: String,
        dtcCodes: List<String>,
        userNote: String,
    ): PartIdentificationResult? {
        if (!canUseCloudVision()) return null
        return cloudEngine.identifyPart(image, vehicleLabel, dtcCodes, userNote)
    }

    suspend fun analyzePartStandalone(
        image: PartImageAttachment,
        vehicleLabel: String,
        dtcCodes: List<String>,
        userNote: String,
        onStatus: (String) -> Unit = {},
    ): PartScanUiState {
        val settings = settingsRepository.settings.value
        val hasCloudKey = settings.cloudApiKey.isNotBlank()
        if (settings.forceOfflineMode) {
            return PartScanUiState.SetupRequired(
                title = "Offline Mode Enabled",
                message = "Multimodal broken-part photo identification requires Google Gemini cloud vision. Turn off Force Offline Mode in Settings to scan photos.",
            )
        }
        if (!hasCloudKey) {
            return PartScanUiState.SetupRequired(
                title = "Gemini API Key Needed",
                message = "Add your Google Gemini API key in Settings to analyze engine component photos, identify damage, and get suggested replacement part numbers.",
            )
        }
        if (!isNetworkAvailable()) {
            return PartScanUiState.SetupRequired(
                title = "No Internet Connection",
                message = "Reconnect to the internet to run Gemini multimodal vision analysis on your captured photo.",
            )
        }
        return cloudEngine.analyzePartStandalone(image, vehicleLabel, dtcCodes, userNote, onStatus)
    }

    suspend fun diagnose(
        request: AiDiagnosticRequest,
        onStatus: (String) -> Unit = {},
    ): AiDiagnosticResult {
        val settings = settingsRepository.settings.value
        val hasCloudKey = settings.cloudApiKey.isNotBlank()
        val useCloud = !settings.forceOfflineMode && hasCloudKey && isNetworkAvailable()

        return if (useCloud) {
            cloudEngine.diagnose(request, onStatus)
        } else {
            val result = localEngine.diagnose(request, onStatus)
            if (result is AiDiagnosticResult.SetupRequired && hasCloudKey && !settings.forceOfflineMode && !isNetworkAvailable()) {
                AiDiagnosticResult.SetupRequired(
                    title = "Offline — No Local Model Ready",
                    message = "Network is unavailable right now and no local Gemma .bin/.task model is imported. Import one in Settings to diagnose offline, or reconnect to use your Cloud API key.",
                    backend = ActiveAiBackend.LOCAL_MEDIAPIPE,
                )
            } else {
                result
            }
        }
    }

    suspend fun explainDtcForLookup(
        dtcContext: DtcAiLookupContext,
        vehicleProfile: com.example.openobd.domain.manual.VehicleProfile,
        unitSystem: com.example.openobd.domain.anomaly.UnitSystem,
        onStatus: (String) -> Unit = {},
    ): DtcAiAdvisorState {
        val settings = settingsRepository.settings.value
        val hasCloudKey = settings.cloudApiKey.isNotBlank()
        val useCloud = !settings.forceOfflineMode && hasCloudKey && isNetworkAvailable()

        if (useCloud) {
            return cloudEngine.explainDtcForLookup(dtcContext, onStatus)
        }

        if (settings.localModelPath.isBlank()) {
            val msg = if (hasCloudKey && !settings.forceOfflineMode && !isNetworkAvailable()) {
                "You're offline right now and no local Gemma model is imported. Reconnect to use Cloud Gemini or import a local model in Settings."
            } else {
                "Add your Google Gemini API key (or import a local Gemma model) in Settings for plain-English repair suggestions and cost estimates."
            }
            return DtcAiAdvisorState.SetupRequired(
                title = "Gemini AI Setup Required",
                message = msg,
            )
        }

        val req = AiDiagnosticRequest(
            userMessage = DtcAiAdvisorParser.buildPrompt(dtcContext),
            vehicleProfile = vehicleProfile,
            unitSystem = unitSystem,
            latestSnapshot = null,
            trendSummary = null,
            dtcs = emptyList(),
            anomalies = emptyList(),
            manualCitations = emptyList(),
            checkOfficialSources = false,
        )
        return when (val local = localEngine.diagnose(req, onStatus)) {
            is AiDiagnosticResult.Success -> {
                val parsed = DtcAiAdvisorParser.parseAdviceResponse(local.text, dtcContext.code, ActiveAiBackend.LOCAL_MEDIAPIPE)
                if (parsed != null) DtcAiAdvisorState.Success(parsed)
                else DtcAiAdvisorState.Error("Local model returned an empty response.")
            }
            is AiDiagnosticResult.SetupRequired -> DtcAiAdvisorState.SetupRequired(local.title, local.message)
            is AiDiagnosticResult.Error -> DtcAiAdvisorState.Error(local.message)
        }
    }

    suspend fun verifyWithGoogleSearch(
        query: String,
        mode: GroundingVerificationMode,
        vehicleLabel: String,
        extraContext: String = "",
        onStatus: (String) -> Unit = {},
    ): OfficialVerificationState {
        val settings = settingsRepository.settings.value
        if (settings.forceOfflineMode) {
            return OfficialVerificationState.SetupRequired(
                title = "Offline Mode Enabled",
                message = "Live Google Search grounding requires internet access. Turn off Force Offline Mode in Settings to verify against official manufacturer portals.",
            )
        }
        if (settings.cloudProvider != CloudAiProvider.GEMINI) {
            return OfficialVerificationState.SetupRequired(
                title = "Google Gemini Required",
                message = "Switch your cloud provider to Google Gemini in Settings to run live Google Search grounding against official OEM portals.",
            )
        }
        if (settings.cloudApiKey.isBlank()) {
            return OfficialVerificationState.SetupRequired(
                title = "Gemini API Key Needed",
                message = "Add your Google Gemini API key in Settings to verify DTCs and technical specs against official OEM portals with clickable citations.",
            )
        }
        if (!isNetworkAvailable()) {
            return OfficialVerificationState.SetupRequired(
                title = "No Internet Connection",
                message = "Reconnect to the internet to run live Google Search verification against official manufacturer portals.",
            )
        }
        return cloudEngine.verifyWithGoogleSearch(
            query = query,
            mode = mode,
            vehicleLabel = vehicleLabel,
            extraContext = extraContext,
            onStatus = onStatus,
        )
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun release() {
        localEngine.close()
    }
}
