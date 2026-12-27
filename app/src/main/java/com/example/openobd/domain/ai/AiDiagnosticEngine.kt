package com.example.openobd.domain.ai

import com.example.openobd.domain.anomaly.AnomalyAlert
import com.example.openobd.domain.anomaly.TelemetryTrendSummary
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.manual.ManualCitation
import com.example.openobd.domain.manual.OfficialWebCitation
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DtcRecord
import kotlinx.serialization.Serializable

@Serializable
enum class CloudAiProvider(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
) {
    GEMINI(
        displayName = "Google Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.5-flash",
    ),
    OPENAI_COMPATIBLE(
        displayName = "OpenAI-Compatible",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
    ),
}

enum class ActiveAiBackend(val badgeLabel: String) {
    CLOUD_GEMINI("Cloud Gemini"),
    CLOUD_OPENAI("Cloud OpenAI"),
    LOCAL_MEDIAPIPE("Local MediaPipe"),
    UNAVAILABLE("AI Setup Required"),
}

data class PartImageAttachment(
    val localPath: String,
    val base64Jpeg: String,
    val mimeType: String = "image/jpeg",
    val displayName: String = "Part Photo",
)

@Serializable
data class RepairChecklistStep(
    val id: String,
    val text: String,
    val isChecked: Boolean = false,
)

data class AiDiagnosticRequest(
    val userMessage: String,
    val vehicleProfile: VehicleProfile,
    val unitSystem: UnitSystem,
    val latestSnapshot: VehicleHealthSnapshot?,
    val trendSummary: TelemetryTrendSummary?,
    val dtcs: List<DtcRecord>,
    val anomalies: List<AnomalyAlert>,
    val manualCitations: List<ManualCitation>,
    val attachedImage: PartImageAttachment? = null,
    val identifiedPart: PartIdentificationResult? = null,
    val checkOfficialSources: Boolean = true,
    val crossLibraryContext: String? = null,
)

sealed class AiDiagnosticResult {
    data class Success(
        val text: String,
        val backend: ActiveAiBackend,
        val manualCitations: List<ManualCitation>,
        val webCitations: List<OfficialWebCitation>,
        val checklistSteps: List<RepairChecklistStep>,
        val identifiedPart: PartIdentificationResult? = null,
        val warningBanner: String? = null,
    ) : AiDiagnosticResult()

    data class SetupRequired(
        val title: String,
        val message: String,
        val backend: ActiveAiBackend = ActiveAiBackend.UNAVAILABLE,
    ) : AiDiagnosticResult()

    data class Error(
        val message: String,
        val backend: ActiveAiBackend,
    ) : AiDiagnosticResult()
}

interface AiDiagnosticEngine {
    val backend: ActiveAiBackend
    suspend fun diagnose(
        request: AiDiagnosticRequest,
        onStatus: (String) -> Unit = {},
    ): AiDiagnosticResult
}
