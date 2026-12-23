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
