package com.example.openobd.data.obscura

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.net.http.SslError
import android.util.Base64
import android.view.View
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.graphics.createBitmap
import com.example.openobd.domain.obscura.EmbeddedBrowserBridge
import com.example.openobd.domain.obscura.ObscuraUrlPolicy
import com.example.openobd.domain.vault.OfflineAssetVaultHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * Hardened offscreen Android System WebView (Chromium/Blink + V8) engine backing OpenOBD AI's
 * **Embedded Obscura-Compatible MCP Server**.
 *
 * Security invariants:
 *  - ZERO `@JavascriptInterface` bridges (untrusted pages cannot call Kotlin/Android APIs).
 *  - `allowFileAccess = false`, `allowContentAccess = false`, `mixedContentMode = NEVER_ALLOW`.
 *  - `shouldOverrideUrlLoading` & `shouldInterceptRequest` enforce strict HTTPS-only & block
 *    loopback/RFC1918/metadata SSRF hosts.
 *  - `onReceivedSslError` ALWAYS cancels (never bypasses TLS validation).
 *  - Uses the standard system WebView User-Agent (zero stealth / fingerprint spoofing).
 */
class EmbeddedWebViewEngine(context: Context) : EmbeddedBrowserBridge {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    @Volatile
    private var webView: WebView? = null

    @Volatile
    private var activeDeferred: CompletableDeferred<Unit>? = null

    @Volatile
    private var lastHttpStatus: Int = 200

    @Volatile
    private var lastErrorMessage: String? = null

    @Volatile
    var webViewAvailable: Boolean = true
        private set

    override suspend fun navigate(url: String, waitUntil: String, timeoutSec: Int): Result<String> = mutex.withLock {
        val validUrl = ObscuraUrlPolicy.validateTargetUrl(url).getOrElse { return@withLock Result.failure(it) }
        try {
            val done = CompletableDeferred<Unit>()
            withContext(Dispatchers.Main) {
                val wv = getOrCreateWebViewLocked() ?: error("Android System WebView is unavailable on this device.")
                lastHttpStatus = 200
                lastErrorMessage = null
                activeDeferred = done
                wv.stopLoading()
                wv.loadUrl(validUrl)
            }
            val finished = withTimeoutOrNull(timeoutSec.coerceIn(5, 45) * 1000L) {
                done.await()
                true
            } ?: false
            activeDeferred = null

            // Allow short JS settle time (longer for networkidle0) without blocking unnecessarily
            val settleMs = if (waitUntil.equals("networkidle0", ignoreCase = true)) 850L else 350L
            delay(settleMs)

            val httpStatus = lastHttpStatus
            val errMsg = lastErrorMessage
            if (httpStatus == 403 || httpStatus == 401 || httpStatus == 429) {
                return@withLock Result.failure(IllegalStateException("HTTP $httpStatus access gate detected at $validUrl"))
            }
            if (!finished && errMsg != null) {
                return@withLock Result.failure(IllegalStateException("Navigation failed: $errMsg"))
            }
            val titleAndUrl = withContext(Dispatchers.Main) {
                val wv = webView
                val curUrl = wv?.url.orEmpty().ifBlank { validUrl }
                val curTitle = wv?.title.orEmpty()
                curUrl to curTitle
            }
            val suffix = if (finished) "loaded" else "timed out after ${timeoutSec}s (partial DOM)"
            Result.success("Navigated to ${titleAndUrl.first} ($suffix, HTTP $httpStatus) — ${titleAndUrl.second}")
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            activeDeferred = null
            Result.failure(IllegalStateException(t.message ?: "WebView navigation error", t))
        }
    }

    override suspend fun snapshot(maxChars: Int): Result<String> = mutex.withLock {
        val script = """
            (function(){
              var u = String(location.href || '');
              var t = String(document.title || '');
              var body = document.body ? String(document.body.innerText || '') : '';
              var ctrls = [];
              var els = document.querySelectorAll('a[href],button,input,select');
              for (var i = 0; i < els.length && ctrls.length < 30; i++) {
                var e = els[i];
                var lbl = (e.innerText || e.value || e.placeholder || e.getAttribute('aria-label') || '').trim().replace(/\s+/g,' ').slice(0,60);
                if (lbl) ctrls.push('[' + e.tagName.toLowerCase() + '] ' + lbl);
              }
              return 'URL: ' + u.slice(0,256) + '\nTitle: ' + t.slice(0,256) + '\n' +
                (ctrls.length ? ('Controls:\n' + ctrls.join('\n') + '\n\n') : '') +
                body.slice(0, ${maxChars.coerceIn(0, 12_000)});
            })();
        """.trimIndent()
        evalJsStringLocked(script, maxChars.coerceIn(256, 12_500))
    }

    override suspend fun markdown(maxChars: Int): Result<String> = mutex.withLock {
        val script = """
            (function(){
              var parts = [];
              if (document.title) parts.push('# ' + document.title.trim());
              var nodes = document.querySelectorAll('h1,h2,h3,h4,p,li,pre,tr');
              for (var i = 0; i < nodes.length && i < 600; i++) {
                var n = nodes[i];
                var txt = (n.innerText || '').trim().replace(/\s+/g,' ');
                if (!txt) continue;
                var tag = n.tagName.toLowerCase();
                if (tag === 'h1') parts.push('# ' + txt);
                else if (tag === 'h2') parts.push('## ' + txt);
                else if (tag === 'h3' || tag === 'h4') parts.push('### ' + txt);
                else if (tag === 'li') parts.push('- ' + txt);
                else parts.push(txt);
              }
              var out = parts.join('\n\n');
              if (!out && document.body) out = String(document.body.innerText || '');
              return out.slice(0, ${maxChars.coerceIn(256, 60_000)});
            })();
        """.trimIndent()
        evalJsStringLocked(script, maxChars.coerceIn(256, 60_000))
    }

    override suspend fun links(limit: Int): Result<String> = mutex.withLock {
        val lim = limit.coerceIn(1, 300)
        val script = """
            (function(){
              var seen = {};
              var out = [];
              var as = document.querySelectorAll('a[href]');
              for (var i = 0; i < as.length && out.length < $lim; i++) {
                var a = as[i];
                var href = String(a.href || '').trim();
                if (href.indexOf('https://') !== 0) continue;
                if (seen[href]) continue;
                seen[href] = 1;
                var txt = (a.innerText || a.title || '').trim().replace(/\s+/g,' ').slice(0,120);
                out.push(JSON.stringify({url: href, text: txt}));
              }
              return out.join('\n');
            })();
        """.trimIndent()
        evalJsStringLocked(script, 120_000)
    }

    override suspend fun extract(maxChars: Int): Result<String> = mutex.withLock {
        val lim = maxChars.coerceIn(256, 60_000)
        val script = "(function(){ return (document.body ? String(document.body.innerText || '') : '').slice(0, $lim); })();"
        evalJsStringLocked(script, lim)
    }

    override suspend fun screenshotPngBase64(): Result<String> = mutex.withLock {
        try {
            val bytes = withContext(Dispatchers.Main) {
                val wv = webView ?: error("No active page. Call browser_navigate first.")
                val w = 1280
                val h = 800
                wv.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
                )
                wv.layout(0, 0, w, h)
                val bmp = createBitmap(w, h, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(bmp)
                    wv.draw(canvas)
                    val out = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                    out.toByteArray()
                } finally {
                    bmp.recycle()
                }
            }
            Result.success(Base64.encodeToString(bytes, Base64.NO_WRAP))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(t.message ?: "WebView screenshot failed", t))
        }
    }

    override suspend fun pdfBase64(): Result<String> = mutex.withLock {
        try {
            val bytes = withContext(Dispatchers.Main) {
                val wv = webView ?: error("No active page. Call browser_navigate first.")
                val viewW = 1280
                val viewH = 800
                wv.measure(
                    View.MeasureSpec.makeMeasureSpec(viewW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(viewH, View.MeasureSpec.EXACTLY),
                )
                wv.layout(0, 0, viewW, viewH)

                val pageW = 595 // A4 width pt
                val pageH = 842 // A4 height pt
                val scale = pageW.toFloat() / viewW.toFloat()
                val contentPxH = (wv.contentHeight * wv.resources.displayMetrics.density).roundToInt().coerceAtLeast(viewH)
                val maxPages = 3
                val slicePxH = (pageH / scale).roundToInt().coerceAtLeast(600)
                val totalPages = ((contentPxH + slicePxH - 1) / slicePxH).coerceIn(1, maxPages)

                val doc = PdfDocument()
                try {
                    for (idx in 0 until totalPages) {
                        val info = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                        val page = doc.startPage(info)
                        val c = page.canvas
                        c.save()
                        c.scale(scale, scale)
                        c.translate(0f, -(idx * slicePxH).toFloat())
                        wv.draw(c)
                        c.restore()
                        doc.finishPage(page)
                    }
                    val out = ByteArrayOutputStream()
                    doc.writeTo(out)
                    out.toByteArray()
                } finally {
                    doc.close()
                }
            }
            Result.success(Base64.encodeToString(bytes, Base64.NO_WRAP))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(t.message ?: "WebView PDF render failed", t))
        }
    }

    override suspend fun evaluateJs(script: String): Result<String> = mutex.withLock {
        evalJsStringLocked(script, 16_000)
    }

    override suspend fun closePage(): Result<String> = mutex.withLock {
        withContext(Dispatchers.Main) {
            activeDeferred?.complete(Unit)
            activeDeferred = null
            webView?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    wv.clearHistory()
                    wv.removeAllViews()
                    wv.destroy()
                }
            }
            webView = null
        }
        Result.success("Embedded WebView page closed and memory released.")
    }

    private suspend fun evalJsStringLocked(script: String, maxChars: Int): Result<String> {
        val resultDeferred = CompletableDeferred<String>()
        val started = withContext(Dispatchers.Main) {
            val wv = webView ?: return@withContext false
            wv.evaluateJavascript(script) { raw ->
                resultDeferred.complete(decodeJsString(raw.orEmpty()).take(maxChars))
            }
            true
        }
        if (!started) return Result.failure(IllegalStateException("No active page. Call browser_navigate first."))
        val value = withTimeoutOrNull(5000L) { resultDeferred.await() }
            ?: return Result.failure(IllegalStateException("JavaScript evaluation timed out (5s limit)."))
        return Result.success(value)
    }

    private fun decodeJsString(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "null" || trimmed == "undefined") return ""
        return if (trimmed.startsWith("\"")) {
            runCatching { JSONTokener(trimmed).nextValue()?.toString().orEmpty() }.getOrDefault(trimmed)
        } else {
            trimmed
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun getOrCreateWebViewLocked(): WebView? {
        webView?.let { return it }
        return try {
            val wv = WebView(appContext)
            wv.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                loadsImagesAutomatically = true
                blockNetworkImage = false
            }
            wv.measure(
                View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
            )
            wv.layout(0, 0, 1280, 800)
            wv.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val target = request?.url?.toString().orEmpty()
                    if (target == "about:blank") return false
                    return ObscuraUrlPolicy.validateTargetUrl(target).isFailure
                }

                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val uri = request?.url ?: return null
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    val host = uri.host.orEmpty()
                    if (scheme != "https" || OfflineAssetVaultHelper.isBlockedDownloadHost(host)) {
                        return WebResourceResponse(
                            "text/plain",
                            "UTF-8",
                            403,
                            "Blocked",
                            emptyMap(),
                            ByteArrayInputStream(ByteArray(0)),
                        )
                    }
                    return null
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?,
                ) {
                    if (request?.isForMainFrame == true) {
                        lastHttpStatus = errorResponse?.statusCode ?: 500
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        lastErrorMessage = error?.description?.toString()
                        activeDeferred?.complete(Unit)
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                ) {
                    handler?.cancel()
                    lastErrorMessage = "TLS/SSL certificate validation failed."
                    activeDeferred?.complete(Unit)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    activeDeferred?.complete(Unit)
                }
            }
            webViewAvailable = true
            webView = wv
            wv
        } catch (_: Throwable) {
            webViewAvailable = false
            null
        }
    }
}
