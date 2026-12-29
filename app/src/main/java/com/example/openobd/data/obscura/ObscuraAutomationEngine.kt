package com.example.openobd.data.obscura

import com.example.openobd.data.vault.OfflineAssetVaultRepository
import com.example.openobd.domain.obscura.ObscuraCheckResult
import com.example.openobd.domain.obscura.ObscuraConfig
import com.example.openobd.domain.obscura.ObscuraDiscoveredResource
import com.example.openobd.domain.obscura.ObscuraExecutionEngine
import com.example.openobd.domain.obscura.ObscuraGateDetector
import com.example.openobd.domain.obscura.ObscuraGateStatus
import com.example.openobd.domain.obscura.ObscuraResourceExtractor
import com.example.openobd.domain.obscura.ObscuraServerStatus
import com.example.openobd.domain.obscura.ObscuraTargetPlan
import com.example.openobd.domain.obscura.ObscuraUrlPolicy
import com.example.openobd.domain.vault.OfflineAssetVaultHelper
import com.example.openobd.domain.vault.VaultAssetKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * Automated dual-engine web resource checker & Offline Asset Vault puller:
 *  - Uses connected **Obscura MCP** (`h4ckf0r0day/obscura`) for JS-rendered pages, Markdown extraction,
 *    PDF/PNG captures, link discovery, and optional `web_search`.
 *  - Cleanly falls back to polite **Android Direct HTTPS** fetches when no Obscura companion server
 *    is running — still stopping immediately on HTTP 403/401/429/CAPTCHA/login gates with zero bypass.
 */
class ObscuraAutomationEngine(
    private val vault: OfflineAssetVaultRepository,
    val mcpClient: ObscuraMcpClient = ObscuraMcpClient(),
    private val directHttp: OkHttpClient = defaultDirectClient(),
) {
    suspend fun checkAllSelected(
        config: ObscuraConfig,
        targets: List<ObscuraTargetPlan>,
        vehicleLabel: String,
        keywords: List<String>,
        isEmbeddedEngine: Boolean = false,
        onServerStatus: (ObscuraServerStatus) -> Unit = {},
        onProgress: (index: Int, total: Int, label: String, partial: List<ObscuraCheckResult>) -> Unit = { _, _, _, _ -> },
    ): List<ObscuraCheckResult> = withContext(Dispatchers.IO) {
        val activeTargets = targets.filter { it.selected }
        if (activeTargets.isEmpty()) return@withContext emptyList()

        val serverStatus = if (config.enabled && config.autoPreferObscura && config.serverUrl.isNotBlank()) {
            mcpClient.probeServer(config).also(onServerStatus)
        } else {
            ObscuraServerStatus(connected = false, serverUrl = config.serverUrl)
        }

        val mcpEngineLabel = if (isEmbeddedEngine && serverStatus.connected) {
            ObscuraExecutionEngine.EMBEDDED_MCP
        } else {
            ObscuraExecutionEngine.OBSCURA_MCP
        }

        val results = mutableListOf<ObscuraCheckResult>()
        activeTargets.forEachIndexed { idx, target ->
            onProgress(idx, activeTargets.size, "Checking ${target.siteName}…", results.toList())
            val res = if (serverStatus.connected) {
                runViaObscuraMcp(config, serverStatus, target, vehicleLabel, keywords, mcpEngineLabel)
            } else {
                runViaAndroidDirect(config, target, vehicleLabel, keywords)
            }
            results += res
            onProgress(idx + 1, activeTargets.size, "Finished ${target.siteName} (${res.gateStatus.label})", results.toList())
            if (idx < activeTargets.lastIndex) delay(250L)
        }
        results
    }

    suspend fun pullResources(
        resources: List<ObscuraDiscoveredResource>,
        vehicleLabel: String,
        onProgress: (index: Int, total: Int, label: String) -> Unit = { _, _, _ -> },
    ): Pair<Int, List<String>> = withContext(Dispatchers.IO) {
        val selected = resources.filter { it.selected }
        var ok = 0
        val errors = mutableListOf<String>()
        selected.forEachIndexed { idx, res ->
            onProgress(idx, selected.size, "Pulling ${res.title}…")
            ObscuraUrlPolicy.validateTargetUrl(res.url).onFailure {
                errors += "${res.title}: ${it.message}"
                return@forEachIndexed
            }
            val fetched = vault.downloadAndCache(
                url = res.url,
                title = res.title,
                sourceSite = res.sourceSite,
                vehicleLabel = vehicleLabel,
                expectedKind = res.kind,
            )
            fetched.onSuccess { ok++ }
                .onFailure { errors += "${res.title}: ${it.message}" }
            if (idx < selected.lastIndex) delay(200L)
        }
        ok to errors
    }

    private suspend fun runViaObscuraMcp(
        config: ObscuraConfig,
        status: ObscuraServerStatus,
        target: ObscuraTargetPlan,
        vehicleLabel: String,
        keywords: List<String>,
        engineType: ObscuraExecutionEngine = ObscuraExecutionEngine.OBSCURA_MCP,
    ): ObscuraCheckResult {
        val t0 = System.currentTimeMillis()
        ObscuraUrlPolicy.validateTargetUrl(target.url).onFailure { err ->
            return ObscuraCheckResult(
                target = target,
                engineUsed = engineType,
                gateStatus = ObscuraGateStatus.SKIPPED_SSRF,
                durationMs = System.currentTimeMillis() - t0,
                note = err.message ?: "Target URL blocked by safety policy.",
            )
        }

        mcpClient.navigate(config, target.url, waitUntil = "load").onFailure { err ->
            val msg = err.message.orEmpty()
            val gate = ObscuraGateDetector.detect(null, "", msg)
            return ObscuraCheckResult(
                target = target,
                engineUsed = engineType,
                gateStatus = if (gate.isBlocked) gate else ObscuraGateStatus.ERROR,
                durationMs = System.currentTimeMillis() - t0,
                note = msg.ifBlank { "Obscura navigation failed." },
            )
        }

        val snap = mcpClient.snapshot(config, maxChars = 4000).getOrDefault("")
        val parsedTitle = snap.lineSequence().firstOrNull { it.startsWith("Title:") }
            ?.removePrefix("Title:")?.trim().orEmpty()
        val parsedFinalUrl = snap.lineSequence().firstOrNull { it.startsWith("URL:") }
            ?.removePrefix("URL:")?.trim().orEmpty().ifBlank { target.url }

        val gate = ObscuraGateDetector.detect(null, parsedTitle, snap)
        if (gate.isBlocked) {
            return ObscuraCheckResult(
                target = target,
                engineUsed = engineType,
                gateStatus = gate,
                pageTitle = parsedTitle,
                finalUrl = parsedFinalUrl,
                durationMs = System.currentTimeMillis() - t0,
                note = "Stopped automatically — ${gate.label}. Open in browser and Share back to Vault.",
            )
        }

        val markdown = if (status.hasMarkdownTool) {
            mcpClient.markdown(config, maxChars = 16_000).getOrDefault(snap)
        } else {
            snap
        }
        val rawLinks = if (status.hasLinksTool) {
            mcpClient.links(config, limit = 150).getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val discovered = ObscuraResourceExtractor.fromLinks(rawLinks, target.siteName, keywords)
        val savedIds = mutableListOf<String>()

        // Save readable Markdown snapshot into Vault
        if (markdown.isNotBlank()) {
            vault.saveBytes(
                key = "obscura_md_${target.id}_${target.url}",
                bytes = markdown.take(256_000).toByteArray(Charsets.UTF_8),
                title = "${target.siteName} — ${parsedTitle.ifBlank { vehicleLabel.ifBlank { "Web Extract" } }}",
                kind = VaultAssetKind.DOCUMENT_TEXT,
                sourceSite = "${target.siteName} (Obscura)",
                sourceUrl = parsedFinalUrl,
                vehicleLabel = vehicleLabel,
                mimeType = "text/markdown",
            ).onSuccess { savedIds += it.id }
        }

        // Optional rendered PDF via Obscura browser_pdf
        if (config.capturePdf && status.hasPdfTool) {
            mcpClient.pdfBytes(config).onSuccess { bytes ->
                if (OfflineAssetVaultHelper.isValidPdfHeader(bytes)) {
                    vault.saveBytes(
                        key = "obscura_pdf_${target.id}_${target.url}",
                        bytes = bytes,
                        title = "${target.siteName} (PDF)",
                        kind = VaultAssetKind.DATASHEET_PDF,
                        sourceSite = "${target.siteName} (Obscura PDF)",
                        sourceUrl = parsedFinalUrl,
                        vehicleLabel = vehicleLabel,
                        mimeType = "application/pdf",
                    ).onSuccess { savedIds += it.id }
                }
            }
        }

        // Optional viewport screenshot PNG via Obscura browser_screenshot
        if (config.captureScreenshot && status.hasScreenshotTool) {
            mcpClient.screenshotPng(config).onSuccess { bytes ->
                if (OfflineAssetVaultHelper.isValidImageHeader(bytes)) {
                    vault.saveBytes(
                        key = "obscura_png_${target.id}_${target.url}",
                        bytes = bytes,
                        title = "${target.siteName} (Capture)",
                        kind = VaultAssetKind.DIAGRAM_IMAGE,
                        sourceSite = "${target.siteName} (Obscura PNG)",
                        sourceUrl = parsedFinalUrl,
                        vehicleLabel = vehicleLabel,
                        mimeType = "image/png",
                    ).onSuccess { savedIds += it.id }
                }
            }
        }

        // Auto-pull up to N discovered open PDF/PNG/DBC resources straight to Vault
        if (config.pullDiscoveredAssets && config.maxAutoAssetsPerSite > 0 && discovered.isNotEmpty()) {
            discovered.take(config.maxAutoAssetsPerSite).forEach { asset ->
                vault.downloadAndCache(
                    url = asset.url,
                    title = asset.title,
                    sourceSite = target.siteName,
                    vehicleLabel = vehicleLabel,
                    expectedKind = asset.kind,
                ).onSuccess { savedIds += it.id }
                delay(150L)
            }
        }

        return ObscuraCheckResult(
            target = target,
            engineUsed = engineType,
            gateStatus = ObscuraGateStatus.OPEN,
            pageTitle = parsedTitle.ifBlank { target.siteName },
            finalUrl = parsedFinalUrl,
            markdownPreview = markdown.take(2400),
            discoveredResources = discovered,
            savedVaultAssetIds = savedIds,
            savedVaultSummary = if (savedIds.isEmpty()) "0 saved" else "${savedIds.size} saved to Vault",
            durationMs = System.currentTimeMillis() - t0,
            note = "Automated via ${engineType.label} · ${discovered.size} resource link(s) found.",
        )
    }

    private suspend fun runViaAndroidDirect(
        config: ObscuraConfig,
        target: ObscuraTargetPlan,
        vehicleLabel: String,
        keywords: List<String>,
    ): ObscuraCheckResult {
        val t0 = System.currentTimeMillis()
        ObscuraUrlPolicy.validateTargetUrl(target.url).onFailure { err ->
            return ObscuraCheckResult(
                target = target,
                engineUsed = ObscuraExecutionEngine.ANDROID_DIRECT,
                gateStatus = ObscuraGateStatus.SKIPPED_SSRF,
                durationMs = System.currentTimeMillis() - t0,
                note = err.message ?: "Target URL blocked by safety policy.",
            )
        }
        return try {
            val req = Request.Builder()
                .url(target.url)
                .header("User-Agent", ObscuraMcpClient.USER_AGENT)
                .header("Accept", "text/html,application/json,application/pdf,image/*,*/*;q=0.8")
                .build()
            directHttp.newCall(req).execute().use { resp ->
                val code = resp.code
                val contentType = resp.header("Content-Type").orEmpty()
                val finalUrl = resp.request.url.toString()
                val bytes = readCapped(resp.body?.byteStream())
                if (code == 403 || code == 401 || code == 429) {
                    val gate = ObscuraGateDetector.detect(code, "", bytes.take(4096).toByteArray().toString(Charsets.UTF_8))
                    return ObscuraCheckResult(
                        target = target,
                        engineUsed = ObscuraExecutionEngine.ANDROID_DIRECT,
                        gateStatus = gate,
                        httpStatus = code,
                        finalUrl = finalUrl,
                        durationMs = System.currentTimeMillis() - t0,
                        note = "Site returned HTTP $code — stopped cleanly. Open in browser and Share back to Vault.",
                    )
                }
                if (code !in 200..299) {
                    return ObscuraCheckResult(
                        target = target,
                        engineUsed = ObscuraExecutionEngine.ANDROID_DIRECT,
                        gateStatus = ObscuraGateStatus.ERROR,
                        httpStatus = code,
                        finalUrl = finalUrl,
                        durationMs = System.currentTimeMillis() - t0,
                        note = "HTTP $code from ${target.siteName}.",
                    )
                }

                // Direct binary asset (PDF, image, DBC, JSON)
                val kind = OfflineAssetVaultHelper.detectKind(contentType, target.url)
                val savedIds = mutableListOf<String>()
                if (kind == VaultAssetKind.DATASHEET_PDF && OfflineAssetVaultHelper.isValidPdfHeader(bytes)) {
                    vault.saveBytes(
                        key = "obscura_direct_${target.id}_${target.url}",
                        bytes = bytes,
                        title = target.siteName,
                        kind = VaultAssetKind.DATASHEET_PDF,
                        sourceSite = target.siteName,
                        sourceUrl = finalUrl,
                        vehicleLabel = vehicleLabel,
                        mimeType = "application/pdf",
                    ).onSuccess { savedIds += it.id }
                    return ObscuraCheckResult(
                        target = target,
                        engineUsed = ObscuraExecutionEngine.ANDROID_DIRECT,
                        gateStatus = ObscuraGateStatus.OPEN,
                        httpStatus = code,
                        pageTitle = target.siteName,
                        finalUrl = finalUrl,
                        savedVaultAssetIds = savedIds,
                        savedVaultSummary = "PDF saved (${OfflineAssetVaultHelper.formatBytes(bytes.size.toLong())})",
                        durationMs = System.currentTimeMillis() - t0,
                        note = "Direct PDF pulled to Offline Asset Vault.",
                    )
                }
                if (kind == VaultAssetKind.DIAGRAM_IMAGE && OfflineAssetVaultHelper.isValidImageHeader(bytes)) {
                    vault.saveBytes(
                        key = "obscura_direct_${target.id}_${target.url}",
                        bytes = bytes,
                        title = target.siteName,
                        kind = VaultAssetKind.DIAGRAM_IMAGE,
                        sourceSite = target.siteName,
                        sourceUrl = finalUrl,
                        vehicleLabel = vehicleLabel,
                        mimeType = contentType.substringBefore(';').trim(),
                    ).onSuccess { savedIds += it.id }
                    return ObscuraCheckResult(
                        target = target,
                        engineUsed = ObscuraExecutionEngine.ANDROID_DIRECT,
                        gateStatus = ObscuraGateStatus.OPEN,
                        httpStatus = code,
                        pageTitle = target.siteName,
                        finalUrl = finalUrl,
                        savedVaultAssetIds = savedIds,
                        savedVaultSummary = "Image saved (${OfflineAssetVaultHelper.formatBytes(bytes.size.toLong())})",
                        durationMs = System.currentTimeMillis() - t0,
                        note = "Direct image pulled to Offline Asset Vault.",
                    )
                }
                if (kind == VaultAssetKind.CAN_DBC && bytes.isNotEmpty() && !OfflineAssetVaultHelper.looksLikeHtmlPage(bytes, contentType)) {
                    vault.saveBytes(
                        key = "obscura_direct_${target.id}_${target.url}",
                        bytes = bytes,
                        title = target.siteName,
                        kind = VaultAssetKind.CAN_DBC,
                        sourceSite = target.siteName,
                        sourceUrl = finalUrl,
                        vehicleLabel = vehicleLabel,
                        mimeType = "application/octet-stream",
                    ).onSuccess { savedIds += it.id }
                    return ObscuraCheckResult(
                        target = target,
                        engineUsed = ObscuraExecutionEngine.ANDROID_DIRECT,
                        gateStatus = ObscuraGateStatus.OPEN,
                        httpStatus = code,
                        pageTitle = target.siteName,
                        finalUrl = finalUrl,
                        savedVaultAssetIds = savedIds,
                        savedVaultSummary = "DBC saved (${OfflineAssetVaultHelper.formatBytes(bytes.size.toLong())})",
                        durationMs = System.currentTimeMillis() - t0,
                        note = "Public MIT `.dbc` pulled directly into Vault.",
                    )
                }

                val text = bytes.toString(Charsets.UTF_8)
                val title = if (contentType.contains("json", ignoreCase = true)) target.siteName else ObscuraResourceExtractor.extractTitle(text)
                val gate = ObscuraGateDetector.detect(code, title, text)
                if (gate.isBlocked) {
                    return ObscuraCheckResult(
                        target = target,
                        engineUsed = ObscuraExecutionEngine.ANDROID_DIRECT,
                        gateStatus = gate,
                        httpStatus = code,
                        pageTitle = title,
                        finalUrl = finalUrl,
                        durationMs = System.currentTimeMillis() - t0,
                        note = "Detected ${gate.label} — stopped cleanly. Open in browser & Share back.",
                    )
                }

                val preview = if (contentType.contains("json", ignoreCase = true)) {
                    text.take(2400)
                } else {
                    ObscuraResourceExtractor.htmlToPlainPreview(text, 2400)
                }
                val discovered = if (contentType.contains("html", ignoreCase = true)) {
                    ObscuraResourceExtractor.fromHtml(finalUrl, text, target.siteName, keywords)
                } else {
                    emptyList()
                }
                if (text.isNotBlank() && (contentType.contains("json", ignoreCase = true) || text.length > 200)) {
                    vault.saveBytes(
                        key = "obscura_direct_${target.id}_${target.url}",
                        bytes = (if (contentType.contains("json", ignoreCase = true)) text else preview).take(256_000).toByteArray(Charsets.UTF_8),
                        title = "${target.siteName} — ${title.ifBlank { vehicleLabel.ifBlank { "Snapshot" } }}",
                        kind = VaultAssetKind.DOCUMENT_TEXT,
                        sourceSite = "${target.siteName} (Direct)",
                        sourceUrl = finalUrl,
                        vehicleLabel = vehicleLabel,
                        mimeType = if (contentType.contains("json", ignoreCase = true)) "application/json" else "text/plain",
                    ).onSuccess { savedIds += it.id }
                }

                if (config.pullDiscoveredAssets && config.maxAutoAssetsPerSite > 0 && discovered.isNotEmpty()) {
                    discovered.take(config.maxAutoAssetsPerSite).forEach { asset ->
                        vault.downloadAndCache(
                            url = asset.url,
                            title = asset.title,
                            sourceSite = target.siteName,
                            vehicleLabel = vehicleLabel,
                            expectedKind = asset.kind,
                        ).onSuccess { savedIds += it.id }
                        delay(150L)
                    }
                }

                ObscuraCheckResult(
                    target = target,
                    engineUsed = ObscuraExecutionEngine.ANDROID_DIRECT,
                    gateStatus = ObscuraGateStatus.OPEN,
                    httpStatus = code,
                    pageTitle = title.ifBlank { target.siteName },
                    finalUrl = finalUrl,
                    markdownPreview = preview,
                    discoveredResources = discovered,
                    savedVaultAssetIds = savedIds,
                    savedVaultSummary = if (savedIds.isEmpty()) "0 saved" else "${savedIds.size} saved to Vault",
                    durationMs = System.currentTimeMillis() - t0,
                    note = if (target.prefersRenderedBrowser) {
                        "Checked directly (no Obscura server connected). Connect Obscura MCP for JS rendering & PDF capture."
                    } else {
                        "Direct pull complete · ${discovered.size} resource link(s) found."
                    },
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ObscuraCheckResult(
                target = target,
                engineUsed = ObscuraExecutionEngine.ANDROID_DIRECT,
                gateStatus = ObscuraGateStatus.ERROR,
                durationMs = System.currentTimeMillis() - t0,
                note = t.message ?: "Direct HTTPS fetch failed.",
            )
        }
    }

    private fun readCapped(stream: java.io.InputStream?): ByteArray {
        if (stream == null) return ByteArray(0)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n == -1) break
            total += n
            if (total > MAX_DIRECT_BYTES) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    companion object {
        private const val MAX_DIRECT_BYTES = 4 * 1024 * 1024

        fun defaultDirectClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .build()
    }
}
