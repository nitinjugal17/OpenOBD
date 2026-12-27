package com.example.openobd.domain.ai

import com.example.openobd.domain.manual.OfficialWebCitation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class CloudAiConfig(
    val provider: CloudAiProvider,
    val apiKey: String,
    val baseUrl: String,
    val modelName: String,
)

/**
 * Cloud AI diagnostic engine using OkHttp3 + kotlinx.serialization.
 * - Gemini REST: Supports multimodal `inline_data` broken-part photos AND native `google_search`
 *   grounding for verified official-website citations.
 * - OpenAI-Compatible REST: Supports multimodal `image_url` data URIs and custom endpoints
 *   (OpenAI, OpenRouter, Ollama, LM Studio, etc.).
 */
class CloudAiEngine(
    private val configProvider: () -> CloudAiConfig,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) : AiDiagnosticEngine {

    private val json = Json { ignoreUnknownKeys = true }
    private val mediaTypeJson = "application/json; charset=utf-8".toMediaType()

    override val backend: ActiveAiBackend
        get() = when (configProvider().provider) {
            CloudAiProvider.GEMINI -> ActiveAiBackend.CLOUD_GEMINI
            CloudAiProvider.OPENAI_COMPATIBLE -> ActiveAiBackend.CLOUD_OPENAI
        }

    override suspend fun diagnose(
        request: AiDiagnosticRequest,
        onStatus: (String) -> Unit,
    ): AiDiagnosticResult = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        val key = cfg.apiKey.trim()
        if (key.isEmpty()) {
            return@withContext AiDiagnosticResult.SetupRequired(
                title = "Cloud API Key Not Set",
                message = "Add your ${cfg.provider.displayName} API key in Settings to enable multimodal part identification and live official-website verification.",
                backend = backend,
            )
        }

        val statusLabel = buildString {
            append(if (request.manualCitations.isNotEmpty()) "Cross-checking ${request.manualCitations.size} manual excerpt(s)" else "Analyzing telemetry")
            if (request.attachedImage != null) append(" + part photo")
            if (cfg.provider == CloudAiProvider.GEMINI && request.checkOfficialSources) append(" + official web sources")
            append("…")
        }
        onStatus(statusLabel)

        try {
            when (cfg.provider) {
                CloudAiProvider.GEMINI -> callGemini(cfg, key, request)
                CloudAiProvider.OPENAI_COMPATIBLE -> callOpenAiCompatible(cfg, key, request)
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            AiDiagnosticResult.Error(
                message = "Cloud request failed: ${t.localizedMessage ?: t.javaClass.simpleName}",
                backend = backend,
            )
        }
    }

    /**
     * Pass 1 of Two-Pass Multimodal Part Matching:
     * Quickly identifies the exact component, stamped part number, damage mode, and manual
     * search keywords from the photo so ManualRetriever can locate the exact repair manual page.
     */
    suspend fun identifyPart(
        image: PartImageAttachment,
        vehicleLabel: String,
        dtcCodes: List<String>,
        userNote: String,
    ): PartIdentificationResult? = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        val key = cfg.apiKey.trim()
        if (key.isEmpty()) return@withContext null

        val prompt = buildString {
            appendLine("Vehicle: $vehicleLabel")
            if (dtcCodes.isNotEmpty()) appendLine("Active DTCs: ${dtcCodes.joinToString(", ")}")
            if (userNote.isNotBlank()) appendLine("User note: $userNote")
            appendLine("Identify the broken or suspect automotive part shown in this photo.")
        }

        try {
            val raw = when (cfg.provider) {
                CloudAiProvider.GEMINI -> callGeminiPartId(cfg, key, prompt, image)
                CloudAiProvider.OPENAI_COMPATIBLE -> callOpenAiPartId(cfg, key, prompt, image)
            }
            raw?.let(PartAnalysisParser::parsePass1Json)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Standalone multimodal part identification used directly inside PartCameraScreen.
     * Returns structured damage analysis plus suggested OEM/aftermarket replacement part numbers.
     */
    suspend fun analyzePartStandalone(
        image: PartImageAttachment,
        vehicleLabel: String,
        dtcCodes: List<String>,
        userNote: String,
        onStatus: (String) -> Unit = {},
    ): PartScanUiState = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        val key = cfg.apiKey.trim()
        if (key.isEmpty()) {
            return@withContext PartScanUiState.SetupRequired(
                title = "Gemini API Key Required",
                message = "Add your ${cfg.provider.displayName} API key in Settings to identify damaged engine components and suggest replacement part numbers from photos.",
            )
        }

        val prompt = buildString {
            appendLine("Vehicle: $vehicleLabel")
            if (dtcCodes.isNotEmpty()) appendLine("Active DTCs: ${dtcCodes.joinToString(", ")}")
            if (userNote.isNotBlank()) appendLine("User note / symptom: $userNote")
            appendLine("Identify the damaged automotive component in this photo, list observed damage, estimate part replacement cost, and suggest compatible OEM and aftermarket replacement part numbers.")
        }

        onStatus("Scanning component & damage with ${cfg.provider.displayName}…")
        try {
            val raw = when (cfg.provider) {
                CloudAiProvider.GEMINI -> callGeminiPartId(cfg, key, prompt, image, throwOnError = true)
                CloudAiProvider.OPENAI_COMPATIBLE -> callOpenAiPartId(cfg, key, prompt, image, throwOnError = true)
            }
            val parsed = raw?.let(PartAnalysisParser::parsePass1Json)
            if (parsed != null) {
                PartScanUiState.Success(
                    result = parsed,
                    backend = backend,
                    photoUriString = image.localPath,
                    userNote = userNote,
                )
            } else {
                PartScanUiState.Error("Gemini could not identify a clear component in this photo. Try closer lighting or add a short note.")
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            PartScanUiState.Error("Photo analysis failed: ${t.localizedMessage ?: t.javaClass.simpleName}")
        }
    }

    /**
     * Fast structured lookup helper for the offline DTC Database tool:
     * asks Gemini (JSON mode) or an OpenAI-Compatible endpoint for plain-English
     * repair suggestions and estimated USD DIY vs shop repair cost ranges.
     */
    suspend fun explainDtcForLookup(
        context: DtcAiLookupContext,
        onStatus: (String) -> Unit = {},
    ): DtcAiAdvisorState = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        val key = cfg.apiKey.trim()
        if (key.isEmpty()) {
            return@withContext DtcAiAdvisorState.SetupRequired(
                title = "Gemini API Key Needed",
                message = "Add your ${cfg.provider.displayName} API key in Settings to unlock plain-English repair guides and cost estimates inside the DTC lookup tool.",
            )
        }

        onStatus("Asking ${cfg.provider.displayName} for ${context.code} fixes & costs…")
        try {
            val prompt = DtcAiAdvisorParser.buildPrompt(context)
            val raw = when (cfg.provider) {
                CloudAiProvider.GEMINI -> callGeminiDtcJson(cfg, key, prompt)
                CloudAiProvider.OPENAI_COMPATIBLE -> callOpenAiDtcJson(cfg, key, prompt)
            }
            val parsed = raw?.let { DtcAiAdvisorParser.parseAdviceResponse(it, context.code, backend) }
            if (parsed != null) {
                DtcAiAdvisorState.Success(parsed)
            } else {
                DtcAiAdvisorState.Error("Could not parse AI repair advice for ${context.code}. Try again.")
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            DtcAiAdvisorState.Error("AI lookup failed: ${t.localizedMessage ?: t.javaClass.simpleName}")
        }
    }

    /**
     * Runs live Gemini Google Search grounding against official manufacturer portals,
     * NHTSA/EPA databases, and SAE/ISO standards to verify a DTC code or technical spec.
     * Note: Gemini REST forbids `responseMimeType = application/json` alongside `google_search`.
     */
    suspend fun verifyWithGoogleSearch(
        query: String,
        mode: GroundingVerificationMode,
        vehicleLabel: String,
        extraContext: String = "",
        onStatus: (String) -> Unit = {},
    ): OfficialVerificationState = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        val key = cfg.apiKey.trim()
        if (cfg.provider != CloudAiProvider.GEMINI) {
            return@withContext OfficialVerificationState.SetupRequired(
                title = "Google Gemini Provider Required",
                message = "Live Google Search grounding against official manufacturer portals is only available with Google Gemini. Switch your cloud provider to Google Gemini in Settings.",
            )
        }
        if (key.isEmpty()) {
            return@withContext OfficialVerificationState.SetupRequired(
                title = "Gemini API Key Needed",
                message = "Add your Google Gemini API key in Settings to verify DTCs and technical specs against official OEM portals with clickable citations.",
            )
        }

        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return@withContext OfficialVerificationState.Error("Enter a DTC code or technical specification to verify.")
        }

        onStatus("Searching official portals via Gemini Grounding…")
        try {
            val base = cfg.baseUrl.trimEnd('/').ifEmpty { CloudAiProvider.GEMINI.defaultBaseUrl }
            val model = cfg.modelName.trim().ifEmpty { CloudAiProvider.GEMINI.defaultModel }
            val url = "$base/models/$model:generateContent"

            val payload = buildJsonObject {
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", GeminiGroundingParser.buildVerificationSystemInstruction(mode)) })
                    })
                })
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("parts", buildJsonArray {
                            add(buildJsonObject {
                                put("text", GeminiGroundingParser.buildVerificationPrompt(cleanQuery, mode, vehicleLabel, extraContext))
                            })
                        })
                    })
                })
                put("tools", buildJsonArray {
                    add(buildJsonObject {
                        put("google_search", buildJsonObject {})
                    })
                })
                put("generationConfig", buildJsonObject {
                    put("temperature", 0.15)
                    put("maxOutputTokens", 1200)
                })
            }

            val httpReq = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", key)
                .post(payload.toString().toRequestBody(mediaTypeJson))
                .build()

            httpClient.newCall(httpReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext OfficialVerificationState.Error(
                        "Gemini Grounding error (${resp.code}): ${extractErrorMessage(body)}"
                    )
                }
                val root = json.parseToJsonElement(body).jsonObject
                val firstCandidate = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                val responseText = firstCandidate
                    ?.get("content")?.jsonObject
                    ?.get("parts")?.jsonArray
                    ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                    ?.joinToString("\n")
                    ?.trim()
                    .orEmpty()

                if (responseText.isEmpty()) {
                    return@withContext OfficialVerificationState.Error("Gemini returned an empty verification response.")
                }

                val citations = GeminiGroundingParser.parseCitations(firstCandidate)
                val queries = GeminiGroundingParser.parseWebSearchQueries(firstCandidate)
                val report = GeminiGroundingParser.parseReport(
                    responseText = responseText,
                    query = cleanQuery,
                    mode = mode,
                    citations = citations,
                    searchQueriesUsed = queries,
                )
                OfficialVerificationState.Success(report)
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            OfficialVerificationState.Error("Verification failed: ${t.localizedMessage ?: t.javaClass.simpleName}")
        }
    }

    private fun callGeminiDtcJson(cfg: CloudAiConfig, apiKey: String, prompt: String): String? {
        val base = cfg.baseUrl.trimEnd('/').ifEmpty { CloudAiProvider.GEMINI.defaultBaseUrl }
        val model = cfg.modelName.trim().ifEmpty { CloudAiProvider.GEMINI.defaultModel }
        val url = "$base/models/$model:generateContent"

        val payload = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", DtcAiAdvisorParser.SYSTEM_INSTRUCTION) })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", prompt) })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", 0.2)
                put("maxOutputTokens", 1024)
                put("responseMimeType", "application/json")
            })
        }

        val httpReq = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody(mediaTypeJson))
            .build()

        httpClient.newCall(httpReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Gemini API error (${resp.code}): ${extractErrorMessage(body)}")
            }
            val root = json.parseToJsonElement(body).jsonObject
            return root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("\n")
                ?.trim()
        }
    }

    private fun callOpenAiDtcJson(cfg: CloudAiConfig, apiKey: String, prompt: String): String? {
        val base = cfg.baseUrl.trimEnd('/').ifEmpty { CloudAiProvider.OPENAI_COMPATIBLE.defaultBaseUrl }
        val model = cfg.modelName.trim().ifEmpty { CloudAiProvider.OPENAI_COMPATIBLE.defaultModel }
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val payload = buildJsonObject {
            put("model", model)
            put("temperature", 0.2)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", DtcAiAdvisorParser.SYSTEM_INSTRUCTION)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", prompt)
                })
            })
        }

        val httpReq = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody(mediaTypeJson))
            .build()

        httpClient.newCall(httpReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Cloud API error (${resp.code}): ${extractErrorMessage(body)}")
            }
            val root = json.parseToJsonElement(body).jsonObject
            val contentEl = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")
            return when (contentEl) {
                is JsonPrimitive -> contentEl.contentOrNull?.trim()
                is JsonArray -> contentEl.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("\n").trim()
                else -> null
            }
        }
    }

    suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        val key = cfg.apiKey.trim()
        if (key.isEmpty()) return@withContext Result.failure(IllegalArgumentException("API key is empty."))
        val minimal = AiDiagnosticRequest(
            userMessage = "Reply with OK if you can read this.",
            vehicleProfile = com.example.openobd.domain.manual.VehicleProfile(),
            unitSystem = com.example.openobd.domain.anomaly.UnitSystem.METRIC,
            latestSnapshot = null,
            trendSummary = null,
            dtcs = emptyList(),
            anomalies = emptyList(),
            manualCitations = emptyList(),
            checkOfficialSources = false,
        )
        return@withContext when (val res = diagnose(minimal)) {
            is AiDiagnosticResult.Success -> Result.success("Connected to ${res.backend.badgeLabel} (${cfg.modelName}).")
            is AiDiagnosticResult.Error -> Result.failure(IllegalStateException(res.message))
            is AiDiagnosticResult.SetupRequired -> Result.failure(IllegalStateException(res.message))
        }
    }

    private fun callGemini(
        cfg: CloudAiConfig,
        apiKey: String,
        req: AiDiagnosticRequest,
    ): AiDiagnosticResult {
        val base = cfg.baseUrl.trimEnd('/').ifEmpty { CloudAiProvider.GEMINI.defaultBaseUrl }
        val model = cfg.modelName.trim().ifEmpty { CloudAiProvider.GEMINI.defaultModel }
        val url = "$base/models/$model:generateContent"

        val parts = buildJsonArray {
            add(buildJsonObject {
                put("text", DiagnosticPromptBuilder.buildUserPrompt(req))
            })
            req.attachedImage?.let { img ->
                add(buildJsonObject {
                    put("inline_data", buildJsonObject {
                        put("mime_type", img.mimeType)
                        put("data", img.base64Jpeg)
                    })
                })
            }
        }

        val payload = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", DiagnosticPromptBuilder.SYSTEM_INSTRUCTION) })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", parts)
                })
            })
            // Note: Gemini REST forbids response_mime_type=application/json alongside google_search grounding
            if (req.checkOfficialSources) {
                put("tools", buildJsonArray {
                    add(buildJsonObject {
                        put("google_search", buildJsonObject {})
                    })
                })
            }
            put("generationConfig", buildJsonObject {
                put("temperature", 0.25)
                put("maxOutputTokens", 2048)
            })
        }

        val httpReq = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody(mediaTypeJson))
            .build()

        httpClient.newCall(httpReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return AiDiagnosticResult.Error(
                    message = "Gemini API error (${resp.code}): ${extractErrorMessage(body)}",
                    backend = ActiveAiBackend.CLOUD_GEMINI,
                )
            }
            val root = json.parseToJsonElement(body).jsonObject
            val firstCandidate = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            val responseText = firstCandidate
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("\n")
                ?.trim()
                .orEmpty()

            if (responseText.isEmpty()) {
                return AiDiagnosticResult.Error(
                    message = "Gemini returned an empty response.",
                    backend = ActiveAiBackend.CLOUD_GEMINI,
                )
            }

            val webCitations = parseGeminiGroundingCitations(firstCandidate)
            val steps = RepairGuideParser.extractChecklistSteps(responseText)

            return AiDiagnosticResult.Success(
                text = responseText,
                backend = ActiveAiBackend.CLOUD_GEMINI,
                manualCitations = req.manualCitations,
                webCitations = webCitations,
                checklistSteps = steps,
                identifiedPart = req.identifiedPart,
            )
        }
    }

    private fun callGeminiPartId(
        cfg: CloudAiConfig,
        apiKey: String,
        prompt: String,
        image: PartImageAttachment,
        throwOnError: Boolean = false,
    ): String? {
        val base = cfg.baseUrl.trimEnd('/').ifEmpty { CloudAiProvider.GEMINI.defaultBaseUrl }
        val model = cfg.modelName.trim().ifEmpty { CloudAiProvider.GEMINI.defaultModel }
        val payload = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", PartAnalysisParser.PASS1_PART_ID_INSTRUCTION) })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", prompt) })
                        add(buildJsonObject {
                            put("inline_data", buildJsonObject {
                                put("mime_type", image.mimeType)
                                put("data", image.base64Jpeg)
                            })
                        })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", 0.15)
                put("responseMimeType", "application/json")
                put("maxOutputTokens", 1024)
            })
        }
        val httpReq = Request.Builder()
            .url("$base/models/$model:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody(mediaTypeJson))
            .build()
        httpClient.newCall(httpReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                if (throwOnError) throw IllegalStateException("Gemini Vision error (${resp.code}): ${extractErrorMessage(body)}")
                return null
            }
            val root = json.parseToJsonElement(body).jsonObject
            return root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("\n")
        }
    }

    private fun callOpenAiPartId(
        cfg: CloudAiConfig,
        apiKey: String,
        prompt: String,
        image: PartImageAttachment,
        throwOnError: Boolean = false,
    ): String? {
        val base = cfg.baseUrl.trimEnd('/').ifEmpty { CloudAiProvider.OPENAI_COMPATIBLE.defaultBaseUrl }
        val model = cfg.modelName.trim().ifEmpty { CloudAiProvider.OPENAI_COMPATIBLE.defaultModel }
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val payload = buildJsonObject {
            put("model", model)
            put("temperature", 0.15)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", PartAnalysisParser.PASS1_PART_ID_INSTRUCTION)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray {
                        add(buildJsonObject {
                            put("type", "text")
                            put("text", prompt)
                        })
                        add(buildJsonObject {
                            put("type", "image_url")
                            put("image_url", buildJsonObject {
                                put("url", "data:${image.mimeType};base64,${image.base64Jpeg}")
                            })
                        })
                    })
                })
            })
        }
        val httpReq = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody(mediaTypeJson))
            .build()
        httpClient.newCall(httpReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                if (throwOnError) throw IllegalStateException("Vision API error (${resp.code}): ${extractErrorMessage(body)}")
                return null
            }
            val root = json.parseToJsonElement(body).jsonObject
            return root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
        }
    }

    private fun parseGeminiGroundingCitations(candidate: JsonObject?): List<OfficialWebCitation> {
        return GeminiGroundingParser.parseCitations(candidate, maxCitations = 10)
    }

    private fun callOpenAiCompatible(
        cfg: CloudAiConfig,
        apiKey: String,
        req: AiDiagnosticRequest,
    ): AiDiagnosticResult {
        val base = cfg.baseUrl.trimEnd('/').ifEmpty { CloudAiProvider.OPENAI_COMPATIBLE.defaultBaseUrl }
        val model = cfg.modelName.trim().ifEmpty { CloudAiProvider.OPENAI_COMPATIBLE.defaultModel }
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val userContent = if (req.attachedImage != null) {
            buildJsonArray {
                add(buildJsonObject {
                    put("type", "text")
                    put("text", DiagnosticPromptBuilder.buildUserPrompt(req))
                })
                add(buildJsonObject {
                    put("type", "image_url")
                    put("image_url", buildJsonObject {
                        put("url", "data:${req.attachedImage.mimeType};base64,${req.attachedImage.base64Jpeg}")
                    })
                })
            }
        } else {
            JsonPrimitive(DiagnosticPromptBuilder.buildUserPrompt(req))
        }

        val payload = buildJsonObject {
            put("model", model)
            put("temperature", 0.25)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", DiagnosticPromptBuilder.SYSTEM_INSTRUCTION)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userContent)
                })
            })
        }

        val httpReq = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody(mediaTypeJson))
            .build()

        httpClient.newCall(httpReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return AiDiagnosticResult.Error(
                    message = "OpenAI-Compatible API error (${resp.code}): ${extractErrorMessage(body)}",
                    backend = ActiveAiBackend.CLOUD_OPENAI,
                )
            }
            val root = json.parseToJsonElement(body).jsonObject
            val contentElement = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")
            val responseText = when (contentElement) {
                is JsonPrimitive -> contentElement.contentOrNull.orEmpty()
                is JsonArray -> contentElement.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("\n")
                else -> ""
            }.trim()

            if (responseText.isEmpty()) {
                return AiDiagnosticResult.Error(
                    message = "Cloud endpoint returned an empty response.",
                    backend = ActiveAiBackend.CLOUD_OPENAI,
                )
            }

            val notice = if (req.checkOfficialSources) {
                "Live Google Search grounding is built into the Gemini provider. OpenAI-Compatible responses rely on uploaded manuals + model knowledge; double-check OEM links below."
            } else null

            return AiDiagnosticResult.Success(
                text = responseText,
                backend = ActiveAiBackend.CLOUD_OPENAI,
                manualCitations = req.manualCitations,
                webCitations = emptyList(),
                checklistSteps = RepairGuideParser.extractChecklistSteps(responseText),
                identifiedPart = req.identifiedPart,
                warningBanner = notice,
            )
        }
    }

    private fun extractErrorMessage(body: String): String {
        return runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            obj["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                ?: body.take(220)
        }.getOrDefault(body.take(220).ifBlank { "Unknown error" })
    }
}
