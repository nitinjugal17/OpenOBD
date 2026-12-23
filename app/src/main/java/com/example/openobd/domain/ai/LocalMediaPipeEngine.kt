package com.example.openobd.domain.ai

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Offline on-device LLM engine powered by MediaPipe LLM Inference (`com.google.mediapipe:tasks-genai`).
 * Supports quantized `.bin` / `.task` models (e.g., Gemma 2B / 3-1B) stored in app-private storage.
 */
class LocalMediaPipeEngine(
    private val context: Context,
    private val modelPathProvider: () -> String,
) : AiDiagnosticEngine {

    override val backend: ActiveAiBackend = ActiveAiBackend.LOCAL_MEDIAPIPE

    private val mutex = Mutex()
    private var loadedPath: String? = null
    private var llmInference: LlmInference? = null

    override suspend fun diagnose(
        request: AiDiagnosticRequest,
        onStatus: (String) -> Unit,
    ): AiDiagnosticResult = withContext(Dispatchers.IO) {
        val modelPath = modelPathProvider().trim()
        if (modelPath.isEmpty()) {
            return@withContext AiDiagnosticResult.SetupRequired(
                title = "No Offline Gemma Model Loaded",
                message = "Import a quantized Gemma .bin or .task model in Settings for 100% offline diagnostics, or add a Cloud API key (Gemini / OpenAI-Compatible) for multimodal photo ID & live official-website verification.",
                backend = ActiveAiBackend.LOCAL_MEDIAPIPE,
            )
        }

        val modelFile = File(modelPath)
        if (!modelFile.exists() || !modelFile.canRead()) {
            return@withContext AiDiagnosticResult.SetupRequired(
                title = "Offline Model File Missing",
                message = "Could not read $modelPath. Re-import your .bin/.task model in Settings (or check the ADB sideload guide).",
                backend = ActiveAiBackend.LOCAL_MEDIAPIPE,
            )
        }

        mutex.withLock {
            try {
                if (llmInference == null || loadedPath != modelPath) {
                    onStatus("Loading on-device Gemma model into memory…")
                    closeUnsafe()
                    val options = LlmInference.LlmInferenceOptions.builder()
                        .setModelPath(modelPath)
                        .setMaxTokens(1024)
                        .build()
                    llmInference = LlmInference.createFromOptions(context, options)
                    loadedPath = modelPath
                }

                onStatus("Running offline diagnosis with uploaded manual excerpts…")
                val combinedPrompt = buildString {
                    appendLine(DiagnosticPromptBuilder.SYSTEM_INSTRUCTION)
                    appendLine()
                    appendLine(DiagnosticPromptBuilder.buildUserPrompt(request))
                }.take(6_500) // Guard on-device context length

                val response = llmInference?.generateResponse(combinedPrompt).orEmpty().trim()
                if (response.isEmpty()) {
                    return@withContext AiDiagnosticResult.Error(
                        message = "On-device model returned an empty response. Try a shorter prompt or verify the .task/.bin model compatibility.",
                        backend = backend,
                    )
                }

                val notice = buildList {
                    if (request.attachedImage != null) {
                        add("Offline text-only MediaPipe model cannot inspect attached photos — switch to Cloud mode for visual part ID.")
                    }
                    if (request.checkOfficialSources) {
                        add("Offline mode skipped live official-website lookups; manual citations above were still searched locally.")
                    }
                }.takeIf { it.isNotEmpty() }?.joinToString(" ")

                AiDiagnosticResult.Success(
                    text = response,
                    backend = backend,
                    manualCitations = request.manualCitations,
                    webCitations = emptyList(),
                    checklistSteps = RepairGuideParser.extractChecklistSteps(response),
                    warningBanner = notice,
                )
            } catch (t: Throwable) {
                AiDiagnosticResult.Error(
                    message = "Local MediaPipe inference error: ${t.localizedMessage ?: t.javaClass.simpleName}",
                    backend = backend,
                )
            }
        }
    }

    fun close() {
        closeUnsafe()
    }

    private fun closeUnsafe() {
        runCatching { llmInference?.close() }
        llmInference = null
        loadedPath = null
    }
}
