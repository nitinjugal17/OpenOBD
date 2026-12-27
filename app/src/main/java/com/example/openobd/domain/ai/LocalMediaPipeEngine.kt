package com.example.openobd.domain.ai

import android.content.Context
import android.os.SystemClock
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hardware-aware offline on-device LLM engine powered by MediaPipe LLM Inference
 * (`com.google.mediapipe:tasks-genai`).
 *
 * Robustness techniques applied:
 * - Pre-flight 64-bit ABI, free RAM, file readability, and thermal checks before loading.
 * - Automatic GPU → CPU delegate fallback when OpenCL/Vulkan delegates fail on an SoC.
 * - Adaptive `maxTokens` and `maxTopK` scaled to device RAM tier.
 * - Exact token-budget trimming via SentencePiece `sizeInTokens` to prevent context overflows.
 * - Per-request `LlmInferenceSession` (closed in `finally`) to cleanly reset KV cache and apply
 *   deterministic sampling parameters (`temperature`, `topK`, `topP`).
 * - `Mutex`-serialized native execution, explicit `unload()`, and `onTrimMemory()` hook.
 */
class LocalMediaPipeEngine(
    private val context: Context,
    private val modelPathProvider: () -> String,
    private val backendPreferenceProvider: () -> LocalLlmBackend = { LocalLlmBackend.AUTO },
    private val maxTokensProvider: () -> Int = { 1024 },
    private val temperatureProvider: () -> Float = { 0.35f },
) : AiDiagnosticEngine {

    override val backend: ActiveAiBackend = ActiveAiBackend.LOCAL_MEDIAPIPE

    private val mutex = Mutex()
    private val pendingUnload = AtomicBoolean(false)
    private var loadedPath: String? = null
    private var loadedMaxTokens: Int = 0
    private var loadedBackendPref: LocalLlmBackend? = null
    private var activeBackend: LocalLlmBackend = LocalLlmBackend.CPU
    private var activeBackendLabel: String = "Not loaded"
    private var usedFallbackFromGpu: Boolean = false
    private var llmInference: LlmInference? = null

    private val _runtimeStatus = MutableStateFlow(LocalModelRuntimeStatus())
    val runtimeStatus: StateFlow<LocalModelRuntimeStatus> = _runtimeStatus.asStateFlow()

    fun refreshFileMetadata() {
        val path = modelPathProvider().trim()
        val file = path.takeIf { it.isNotEmpty() }?.let { File(it) }
        val exists = file != null && file.exists() && file.canRead()
        val size = if (exists) file.length() else 0L
        _runtimeStatus.value = _runtimeStatus.value.copy(
            fileSizeBytes = size,
            fileReadable = exists,
        )
    }

    suspend fun warmUp(onStatus: (String) -> Unit = {}): LocalModelRuntimeStatus =
        withContext(Dispatchers.IO) {
            val modelPath = modelPathProvider().trim()
            if (modelPath.isEmpty()) {
                val status = LocalModelRuntimeStatus(
                    phase = LocalEnginePhase.FAILED,
                    lastError = "No offline model imported yet. Select a .task or .bin file first.",
                )
                _runtimeStatus.value = status
                return@withContext status
            }

            mutex.withLock {
                pendingUnload.set(false)
                try {
                    when (val loadResult = ensureLoadedUnsafe(modelPath, onStatus)) {
                        is LoadOutcome.Ready -> _runtimeStatus.value
                        is LoadOutcome.Failure -> {
                            val failed = _runtimeStatus.value.copy(
                                phase = LocalEnginePhase.FAILED,
                                lastError = loadResult.message,
                            )
                            _runtimeStatus.value = failed
                            failed
                        }
                    }
                } finally {
                    if (pendingUnload.compareAndSet(true, false)) {
                        performUnloadUnsafe()
                    }
                }
            }
        }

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
            _runtimeStatus.value = _runtimeStatus.value.copy(
                phase = LocalEnginePhase.FAILED,
                fileReadable = false,
                fileSizeBytes = 0L,
                lastError = "Model file missing or unreadable: $modelPath",
            )
            return@withContext AiDiagnosticResult.SetupRequired(
                title = "Offline Model File Missing",
                message = "Could not read ${modelFile.name}. Re-import your .bin/.task model in Settings.",
                backend = ActiveAiBackend.LOCAL_MEDIAPIPE,
            )
        }

        mutex.withLock {
            val loadOutcome = ensureLoadedUnsafe(modelPath, onStatus)
            if (loadOutcome is LoadOutcome.Failure) {
                return@withContext AiDiagnosticResult.Error(
                    message = loadOutcome.message,
                    backend = backend,
                )
            }

            val engine = llmInference ?: return@withContext AiDiagnosticResult.Error(
                message = "On-device model handle was unexpectedly released before inference.",
                backend = backend,
            )

            val effectiveMaxTokens = loadedMaxTokens.coerceIn(512, 4096)
            val caps = DeviceAiHardwareProbe.probe(context, modelFile.length())
            val temperature = temperatureProvider().coerceIn(0f, 1.2f)
            val topK = DeviceAiHardwareProbe.resolveMaxTopK(caps.recommendedTier)

            _runtimeStatus.value = _runtimeStatus.value.copy(
                phase = LocalEnginePhase.GENERATING,
                lastError = null,
            )

            var session: LlmInferenceSession? = null
            try {
                onStatus("Preparing prompt for $activeBackendLabel…")
                val rawPrompt = buildString {
                    appendLine(DiagnosticPromptBuilder.SYSTEM_INSTRUCTION)
                    appendLine()
                    appendLine(DiagnosticPromptBuilder.buildUserPrompt(request))
                }
                val fittedPrompt = fitPromptToTokenBudget(engine, rawPrompt, effectiveMaxTokens)

                onStatus("Generating offline diagnosis on $activeBackendLabel…")
                val genStart = SystemClock.elapsedRealtime()

                val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                    .setTemperature(temperature)
                    .setTopK(topK)
                    .setTopP(0.9f)
                    .build()
                session = LlmInferenceSession.createFromOptions(engine, sessionOptions)
                session.addQueryChunk(fittedPrompt)
                val response = session.generateResponse().orEmpty().trim()
                val elapsedMs = (SystemClock.elapsedRealtime() - genStart).coerceAtLeast(1L)

                if (response.isEmpty()) {
                    _runtimeStatus.value = _runtimeStatus.value.copy(
                        phase = LocalEnginePhase.READY,
                        lastError = "Model returned an empty response.",
                    )
                    return@withContext AiDiagnosticResult.Error(
                        message = "On-device model returned an empty response. Try a shorter prompt or verify the .task/.bin model compatibility.",
                        backend = backend,
                    )
                }

                val outTokens = runCatching { engine.sizeInTokens(response) }
                    .getOrDefault((response.length / 4).coerceAtLeast(1))
                val tokPerSec = outTokens.toDouble() / (elapsedMs.toDouble() / 1000.0)

                val notice = buildList {
                    if (usedFallbackFromGpu) {
                        add("GPU delegate unavailable on this device — ran safely on CPU.")
                    }
                    if (caps.isThermallyThrottled) {
                        add("Thermal state: ${caps.thermalStatusLabel} — response speed may be reduced.")
                    }
                    if (request.attachedImage != null) {
                        add("Offline text-only MediaPipe model cannot inspect attached photos — switch to Cloud mode for visual part ID.")
                    }
                    if (request.checkOfficialSources) {
                        add("Offline mode skipped live official-website lookups; manual citations above were still searched locally.")
                    }
                }.takeIf { it.isNotEmpty() }?.joinToString(" ")

                _runtimeStatus.value = _runtimeStatus.value.copy(
                    phase = LocalEnginePhase.READY,
                    lastInferenceTimeMs = elapsedMs,
                    lastTokensPerSec = tokPerSec,
                    lastNotice = buildString {
                        append(activeBackendLabel)
                        append(" • ")
                        append(String.format(Locale.US, "%.1f tok/s", tokPerSec))
                        if (notice != null) {
                            append(" — ")
                            append(notice)
                        }
                    },
                    lastError = null,
                )

                AiDiagnosticResult.Success(
                    text = response,
                    backend = backend,
                    manualCitations = request.manualCitations,
                    webCitations = emptyList(),
                    checklistSteps = RepairGuideParser.extractChecklistSteps(response),
                    warningBanner = notice,
                )
            } catch (oom: OutOfMemoryError) {
                closeUnsafe()
                _runtimeStatus.value = _runtimeStatus.value.copy(
                    phase = LocalEnginePhase.FAILED,
                    activeBackendLabel = "Unloaded (OOM guard)",
                    lastError = "Ran out of memory during inference and unloaded model safely. Try 512 tokens or a smaller INT4 model.",
                )
                AiDiagnosticResult.Error(
                    message = "Device ran out of memory during offline inference. The model was unloaded to keep the app stable — close background apps, lower context to 512 tokens, or use a smaller INT4 model.",
                    backend = backend,
                )
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _runtimeStatus.value = _runtimeStatus.value.copy(
                    phase = if (llmInference != null) LocalEnginePhase.READY else LocalEnginePhase.FAILED,
                    lastError = t.localizedMessage ?: t.javaClass.simpleName,
                )
                AiDiagnosticResult.Error(
                    message = "Local MediaPipe inference error ($activeBackendLabel): ${t.localizedMessage ?: t.javaClass.simpleName}",
                    backend = backend,
                )
            } finally {
                runCatching { session?.close() }
                if (pendingUnload.compareAndSet(true, false)) {
                    performUnloadUnsafe()
                }
            }
        }
    }

    private fun ensureLoadedUnsafe(
        modelPath: String,
        onStatus: (String) -> Unit,
    ): LoadOutcome {
        val file = File(modelPath)
        if (!file.exists() || !file.canRead()) {
            val msg = "Model file cannot be read: ${file.name}"
            _runtimeStatus.value = _runtimeStatus.value.copy(
                phase = LocalEnginePhase.FAILED,
                fileReadable = false,
                fileSizeBytes = 0L,
                lastError = msg,
            )
            return LoadOutcome.Failure(msg)
        }

        val fileSize = file.length()
        val backendPref = backendPreferenceProvider()
        val requestedMaxTokens = maxTokensProvider().coerceIn(512, 4096)

        val alreadyLoaded = llmInference != null &&
            loadedPath == modelPath &&
            loadedMaxTokens == requestedMaxTokens &&
            loadedBackendPref == backendPref

        if (alreadyLoaded) {
            return LoadOutcome.Ready
        }

        val caps = DeviceAiHardwareProbe.probe(context, fileSize)
        val safety = DeviceAiHardwareProbe.checkPreloadSafety(caps, fileSize)
        if (!safety.canLoad) {
            closeUnsafe()
            val msg = safety.blockingReason ?: "Insufficient device hardware resources to load this model."
            _runtimeStatus.value = _runtimeStatus.value.copy(
                phase = LocalEnginePhase.FAILED,
                fileReadable = true,
                fileSizeBytes = fileSize,
                lastError = msg,
            )
            return LoadOutcome.Failure(msg)
        }

        closeUnsafe()
        _runtimeStatus.value = _runtimeStatus.value.copy(
            phase = LocalEnginePhase.LOADING,
            fileReadable = true,
            fileSizeBytes = fileSize,
            lastNotice = safety.warningMessage,
            lastError = null,
        )

        val attemptOrder = DeviceAiHardwareProbe.buildBackendAttemptOrder(
            preferred = backendPref,
            recommended = caps.recommendedBackend,
            isLowRamDevice = caps.isLowRamDevice,
        )
        val maxTopK = DeviceAiHardwareProbe.resolveMaxTopK(caps.recommendedTier)
        val failures = mutableListOf<String>()

        for ((index, attempt) in attemptOrder.withIndex()) {
            val isFallback = index > 0 && attempt == LocalLlmBackend.CPU && attemptOrder.first() == LocalLlmBackend.GPU
            val backendEnum = when (attempt) {
                LocalLlmBackend.GPU -> LlmInference.Backend.GPU
                LocalLlmBackend.CPU -> LlmInference.Backend.CPU
                LocalLlmBackend.AUTO -> LlmInference.Backend.DEFAULT
            }

            onStatus(
                if (isFallback) {
                    "GPU delegate unavailable — falling back to CPU (${file.name})…"
                } else {
                    "Loading ${file.name} on ${attempt.displayName}…"
                }
            )

            val startMs = SystemClock.elapsedRealtime()
            try {
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelPath)
                    .setMaxTokens(requestedMaxTokens)
                    .setMaxTopK(maxTopK)
                    .setPreferredBackend(backendEnum)
                    .build()

                val created = LlmInference.createFromOptions(context, options)
                val loadMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)

                llmInference = created
                loadedPath = modelPath
                loadedMaxTokens = requestedMaxTokens
                loadedBackendPref = backendPref
                activeBackend = attempt
                usedFallbackFromGpu = isFallback
                activeBackendLabel = when {
                    isFallback -> "CPU (fallback from GPU)"
                    attempt == LocalLlmBackend.GPU -> "GPU Delegate"
                    else -> "CPU Only"
                }

                val notice = buildList {
                    if (isFallback) {
                        add("GPU init failed (${failures.firstOrNull().orEmpty()}); running on CPU.")
                    }
                    safety.warningMessage?.let { add(it) }
                }.takeIf { it.isNotEmpty() }?.joinToString(" ")

                _runtimeStatus.value = LocalModelRuntimeStatus(
                    phase = LocalEnginePhase.READY,
                    loadedModelPath = modelPath,
                    loadedMaxTokens = requestedMaxTokens,
                    activeBackendLabel = activeBackendLabel,
                    usedFallbackFromGpu = isFallback,
                    lastLoadTimeMs = loadMs,
                    fileSizeBytes = fileSize,
                    fileReadable = true,
                    lastNotice = notice,
                    lastError = null,
                )
                return LoadOutcome.Ready
            } catch (oom: OutOfMemoryError) {
                closeUnsafe()
                val msg = "Out of memory initializing ${attempt.shortLabel} backend (${DeviceAiHardwareProbe.formatBytes(fileSize)})."
                failures.add(msg)
                // Don't retry immediately with GPU failure if already on CPU; if GPU failed, allow CPU retry once after GC.
                if (attempt == LocalLlmBackend.GPU && index < attemptOrder.lastIndex) {
                    System.gc()
                } else {
                    break
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                closeUnsafe()
                val detail = t.localizedMessage ?: t.javaClass.simpleName
                failures.add("${attempt.shortLabel}: $detail")
            }
        }

        val combinedError = "Failed to initialize offline model (${failures.joinToString(" | ")})."
        _runtimeStatus.value = _runtimeStatus.value.copy(
            phase = LocalEnginePhase.FAILED,
            activeBackendLabel = "Load failed",
            fileReadable = true,
            fileSizeBytes = fileSize,
            lastError = combinedError,
        )
        return LoadOutcome.Failure(combinedError)
    }

    private fun fitPromptToTokenBudget(
        engine: LlmInference,
        rawPrompt: String,
        maxTokens: Int,
    ): String {
        val charBudget = DeviceAiHardwareProbe.resolvePromptCharBudget(maxTokens)
        var prompt = if (rawPrompt.length > charBudget) rawPrompt.take(charBudget) else rawPrompt
        val maxPromptTokens = (maxTokens * 0.62).toInt().coerceAtLeast(256)

        // Refine using the model's real SentencePiece tokenizer when available.
        var attempts = 0
        while (attempts < 4) {
            val tokenCount = runCatching { engine.sizeInTokens(prompt) }.getOrNull() ?: break
            if (tokenCount <= maxPromptTokens) break
            val ratio = (maxPromptTokens.toDouble() / tokenCount.toDouble()).coerceIn(0.4, 0.92)
            val nextLen = (prompt.length * ratio).toInt().coerceAtLeast(600)
            prompt = prompt.take(nextLen)
            attempts++
        }
        return prompt
    }

    fun unload() {
        if (mutex.tryLock()) {
            try {
                pendingUnload.set(false)
                performUnloadUnsafe()
            } finally {
                mutex.unlock()
            }
        } else {
            // Defer unloading until the active inference finishes so native pointers are never freed mid-call.
            pendingUnload.set(true)
        }
    }

    private fun performUnloadUnsafe() {
        closeUnsafe()
        val path = modelPathProvider().trim()
        val file = path.takeIf { it.isNotEmpty() }?.let { File(it) }
        val exists = file != null && file.exists() && file.canRead()
        _runtimeStatus.value = LocalModelRuntimeStatus(
            phase = LocalEnginePhase.UNLOADED,
            activeBackendLabel = "Unloaded from RAM",
            fileSizeBytes = if (exists) file.length() else 0L,
            fileReadable = exists,
            lastNotice = "Model unloaded from RAM to free device memory.",
        )
    }

    fun onTrimMemory(level: Int) {
        if (llmInference != null && DeviceAiHardwareProbe.shouldUnloadForTrimLevel(level)) {
            unload()
        }
    }

    fun close() {
        if (mutex.tryLock()) {
            try {
                pendingUnload.set(false)
                closeUnsafe()
            } finally {
                mutex.unlock()
            }
        } else {
            pendingUnload.set(true)
        }
    }

    private fun closeUnsafe() {
        runCatching { llmInference?.close() }
        llmInference = null
        loadedPath = null
        loadedMaxTokens = 0
        loadedBackendPref = null
        activeBackend = LocalLlmBackend.CPU
        activeBackendLabel = "Not loaded"
        usedFallbackFromGpu = false
    }

    private sealed class LoadOutcome {
        data object Ready : LoadOutcome()
        data class Failure(val message: String) : LoadOutcome()
    }
}
