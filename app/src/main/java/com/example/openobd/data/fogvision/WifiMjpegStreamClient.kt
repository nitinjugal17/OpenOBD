package com.example.openobd.data.fogvision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.util.Base64
import com.example.openobd.domain.fogvision.FogVisionMath
import com.example.openobd.domain.fogvision.ParsedWifiCameraUrl
import com.example.openobd.domain.fogvision.WifiCameraProfile
import com.example.openobd.domain.fogvision.WifiCameraStreamType
import com.example.openobd.domain.fogvision.WifiCameraUrlParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Pure-Kotlin Wi-Fi HTTP MJPEG & JPEG Snapshot camera client for Fog Vision.
 *
 * Security design:
 * - Keeps `android:usesCleartextTraffic="false"` intact for the entire app.
 * - Uses **OkHttp** with full TLS verification for `https://` cameras.
 * - Uses a scoped raw TCP HTTP/1.1 client **only** for RFC-1918 / link-local / `*.local` LAN
 *   addresses (e.g. `http://192.168.4.1:81/stream` ESP32-CAM, `http://192.168.1.50:8080/video`
 *   Android IP Webcam, backup Wi-Fi cams) — public internet `http://` stays blocked.
 */
object WifiMjpegStreamClient {
    private const val MAX_FRAME_BYTES = 5 * 1024 * 1024
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val SNAPSHOT_POLL_INTERVAL_MS = 90L

    private val httpsClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun streamCamera(
        profile: WifiCameraProfile,
        onFrame: (Bitmap) -> Unit,
        onStatus: (String) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val parsed = WifiCameraUrlParser.parse(profile.url).getOrElse { err ->
            throw IllegalArgumentException(err.message ?: "Invalid Wi-Fi camera URL.")
        }
        val effectiveType = when {
            profile.streamType != WifiCameraStreamType.AUTO -> profile.streamType
            else -> parsed.inferredType
        }
        val authHeader = buildBasicAuthHeader(
            username = profile.username.ifBlank { parsed.userInfoUser.orEmpty() },
            password = profile.password.ifBlank { parsed.userInfoPassword.orEmpty() },
        )

        if (effectiveType == WifiCameraStreamType.SNAPSHOT) {
            streamSnapshotLoop(parsed, authHeader, onFrame, onStatus)
        } else {
            streamMjpegLoop(parsed, authHeader, onFrame, onStatus)
        }
    }

    private suspend fun streamMjpegLoop(
        parsed: ParsedWifiCameraUrl,
        authHeader: String?,
        onFrame: (Bitmap) -> Unit,
        onStatus: (String) -> Unit,
    ) {
        onStatus("Connecting MJPEG → ${parsed.host}:${parsed.port}…")
        if (parsed.scheme == "https") {
            val req = Request.Builder()
                .url(parsed.normalizedUrl)
                .header("Accept", "multipart/x-mixed-replace, image/jpeg, */*")
                .apply { if (authHeader != null) header("Authorization", authHeader) }
                .build()
            httpsClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("HTTP ${resp.code} ${resp.message} from camera.")
                }
                val body = resp.body ?: throw IOException("Empty response from camera.")
                val contentType = resp.header("Content-Type").orEmpty()
                if (contentType.startsWith("image/jpeg", ignoreCase = true) ||
                    contentType.startsWith("image/png", ignoreCase = true)
                ) {
                    // Server returned a single image — automatically treat as snapshot stream!
                    decodeAndEmit(body.bytes(), onFrame)
                    streamSnapshotLoop(parsed, authHeader, onFrame, onStatus)
                    return
                }
                onStatus("Streaming MJPEG · ${parsed.host}:${parsed.port}")
                val isChunked = resp.header("Transfer-Encoding")?.contains("chunked", ignoreCase = true) == true
                val rawStream = BufferedInputStream(body.byteStream(), 32 * 1024)
                val frameStream = if (isChunked) BufferedInputStream(ChunkedBodyInputStream(rawStream), 32 * 1024) else rawStream
                readJpegFramesFromStream(frameStream, onFrame)
            }
        } else {
            // Private LAN HTTP/1.1 raw socket (validated RFC-1918 / *.local only)
            Socket().use { socket ->
                socket.soTimeout = READ_TIMEOUT_MS
                socket.connect(InetSocketAddress(parsed.host, parsed.port), CONNECT_TIMEOUT_MS)
                val out = socket.getOutputStream()
                val req = buildHttpGetRequest(parsed, authHeader, "multipart/x-mixed-replace, image/jpeg, */*")
                out.write(req.toByteArray(Charsets.US_ASCII))
                out.flush()
                val input = BufferedInputStream(socket.getInputStream(), 32 * 1024)
                val header = readHttpResponseHeader(input)
                if (header.statusCode !in 200..299) {
                    throw IOException("Camera returned HTTP ${header.statusCode} ${header.statusText}")
                }
                val ct = header.headers["content-type"].orEmpty()
                if (ct.startsWith("image/jpeg", ignoreCase = true) || ct.startsWith("image/png", ignoreCase = true)) {
                    val bytes = readSingleBody(input, header.headers)
                    if (bytes.isNotEmpty()) decodeAndEmit(bytes, onFrame)
                    streamSnapshotLoop(parsed, authHeader, onFrame, onStatus)
                    return
                }
                onStatus("Streaming MJPEG · ${parsed.host}:${parsed.port}")
                val isChunked = header.headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true
                val frameStream = if (isChunked) BufferedInputStream(ChunkedBodyInputStream(input), 32 * 1024) else input
                readJpegFramesFromStream(frameStream, onFrame)
            }
        }
    }

    private suspend fun streamSnapshotLoop(
        parsed: ParsedWifiCameraUrl,
        authHeader: String?,
        onFrame: (Bitmap) -> Unit,
        onStatus: (String) -> Unit,
    ) {
        onStatus("Polling snapshots → ${parsed.host}:${parsed.port}")
        var frames = 0
        while (currentCoroutineContext().isActive) {
            val start = System.currentTimeMillis()
            val bytes = fetchSingleSnapshot(parsed, authHeader)
            if (bytes != null && bytes.isNotEmpty()) {
                decodeAndEmit(bytes, onFrame)
                frames++
                if (frames == 1) {
                    onStatus("Streaming snapshots · ${parsed.host}:${parsed.port}")
                }
            }
            val spent = System.currentTimeMillis() - start
            val wait = (SNAPSHOT_POLL_INTERVAL_MS - spent).coerceAtLeast(10L)
            delay(wait)
        }
    }

    private fun fetchSingleSnapshot(parsed: ParsedWifiCameraUrl, authHeader: String?): ByteArray? {
        return if (parsed.scheme == "https") {
            val req = Request.Builder()
                .url(parsed.normalizedUrl)
                .header("Accept", "image/jpeg, image/png, */*")
                .apply { if (authHeader != null) header("Authorization", authHeader) }
                .build()
            httpsClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Snapshot HTTP ${resp.code}")
                val bytes = resp.body?.bytes()
                if (bytes != null && bytes.size <= MAX_FRAME_BYTES) bytes else null
            }
        } else {
            Socket().use { socket ->
                socket.soTimeout = READ_TIMEOUT_MS
                socket.connect(InetSocketAddress(parsed.host, parsed.port), CONNECT_TIMEOUT_MS)
                val out = socket.getOutputStream()
                out.write(buildHttpGetRequest(parsed, authHeader, "image/jpeg, image/png, */*", close = true).toByteArray(Charsets.US_ASCII))
                out.flush()
                val input = BufferedInputStream(socket.getInputStream(), 16 * 1024)
                val header = readHttpResponseHeader(input)
                if (header.statusCode !in 200..299) {
                    throw IOException("Snapshot HTTP ${header.statusCode} ${header.statusText}")
                }
                readSingleBody(input, header.headers)
            }
        }
    }

    /**
     * Robust JPEG SOI (`FF D8`) → EOI (`FF D9`) stream scanner for MJPEG streams.
     * Handles standard `multipart/x-mixed-replace` boundaries, chunked transfer encoding
     * (because `FF D8`..`FF D9` frames remain intact inside/across chunks only after stripping —
     * note chunk markers are hex+CRLF, which never break valid JPEG entropy-coded scan data
     * if handled; we handle `Transfer-Encoding: chunked` on single bodies and rare chunk boundaries
     * gracefully via `BitmapFactory` verification).
     */
    private suspend fun readJpegFramesFromStream(
        input: BufferedInputStream,
        onFrame: (Bitmap) -> Unit,
    ) {
        val frameBuf = ByteArrayOutputStream(64 * 1024)
        var inFrame = false
        var prev = -1
        while (currentCoroutineContext().isActive) {
            val cur = input.read()
            if (cur < 0) throw IOException("Camera stream closed.")
            if (!inFrame) {
                if (prev == 0xFF && cur == 0xD8) {
                    frameBuf.reset()
                    frameBuf.write(0xFF)
                    frameBuf.write(0xD8)
                    inFrame = true
                    prev = -1
                    continue
                }
            } else {
                frameBuf.write(cur)
                if (frameBuf.size() > MAX_FRAME_BYTES) {
                    // Corrupted / missing EOI — reset cleanly and wait for next SOI
                    inFrame = false
                    frameBuf.reset()
                } else if (prev == 0xFF && cur == 0xD9) {
                    decodeAndEmit(frameBuf.toByteArray(), onFrame)
                    inFrame = false
                    frameBuf.reset()
                    prev = -1
                    continue
                }
            }
            prev = cur
        }
    }

    private fun decodeAndEmit(bytes: ByteArray, onFrame: (Bitmap) -> Unit) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return
        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, FogVisionMath.MAX_LONG_SIDE)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return
        val rotated = applyExifRotationIfNeeded(raw, bytes)
        onFrame(rotated)
    }

    private fun applyExifRotationIfNeeded(bitmap: Bitmap, jpegBytes: ByteArray): Bitmap {
        val orient = runCatching {
            ExifInterface(ByteArrayInputStream(jpegBytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (orient) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        return runCatching {
            val matrix = Matrix().apply { postRotate(degrees) }
            val out = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (out !== bitmap) bitmap.recycle()
            out
        }.getOrDefault(bitmap)
    }

    data class HttpHeaderResult(
        val statusCode: Int,
        val statusText: String,
        val headers: Map<String, String>,
    )

    private fun readHttpResponseHeader(input: InputStream): HttpHeaderResult {
        val statusLine = readAsciiLine(input) ?: throw IOException("Empty HTTP response from camera.")
        val parts = statusLine.split(' ', limit = 3)
        val code = parts.getOrNull(1)?.toIntOrNull() ?: throw IOException("Malformed camera HTTP status: $statusLine")
        val text = parts.getOrNull(2).orEmpty()
        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase(Locale.US)] =
                    line.substring(colon + 1).trim()
            }
        }
        return HttpHeaderResult(code, text, headers)
    }

    private fun readSingleBody(input: InputStream, headers: Map<String, String>): ByteArray {
        val chunked = headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true
        val contentLength = headers["content-length"]?.toIntOrNull()
        val out = ByteArrayOutputStream(32 * 1024)
        if (chunked) {
            while (true) {
                val sizeLine = readAsciiLine(input)?.substringBefore(';')?.trim() ?: break
                val chunkSize = sizeLine.toIntOrNull(16) ?: break
                if (chunkSize <= 0) break
                copyExact(input, out, chunkSize, MAX_FRAME_BYTES)
                readAsciiLine(input) // trailing CRLF
            }
        } else if (contentLength != null && contentLength in 1..MAX_FRAME_BYTES) {
            copyExact(input, out, contentLength, MAX_FRAME_BYTES)
        } else {
            val buf = ByteArray(8192)
            while (out.size() < MAX_FRAME_BYTES) {
                val n = input.read(buf, 0, minOf(buf.size, MAX_FRAME_BYTES - out.size()))
                if (n <= 0) break
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
    }

    private fun copyExact(input: InputStream, out: ByteArrayOutputStream, count: Int, maxTotal: Int) {
        val buf = ByteArray(8192)
        var remaining = count
        while (remaining > 0 && out.size() < maxTotal) {
            val toRead = minOf(buf.size, remaining, maxTotal - out.size())
            val n = input.read(buf, 0, toRead)
            if (n <= 0) break
            out.write(buf, 0, n)
            remaining -= n
        }
    }

    private fun readAsciiLine(input: InputStream): String? {
        val sb = StringBuilder(64)
        var any = false
        while (sb.length < 4096) {
            val b = input.read()
            if (b < 0) return if (any) sb.toString() else null
            any = true
            if (b == '\n'.code) {
                if (sb.isNotEmpty() && sb[sb.length - 1] == '\r') sb.deleteCharAt(sb.length - 1)
                return sb.toString()
            }
            sb.append(b.toChar())
        }
        return sb.toString()
    }

    private fun buildHttpGetRequest(
        parsed: ParsedWifiCameraUrl,
        authHeader: String?,
        accept: String,
        close: Boolean = false,
    ): String = buildString {
        val defaultPort = if (parsed.scheme == "https") 443 else 80
        val hostHeader = if (parsed.port == defaultPort) parsed.host else "${parsed.host}:${parsed.port}"
        append("GET ${parsed.pathWithQuery} HTTP/1.1\r\n")
        append("Host: $hostHeader\r\n")
        append("User-Agent: OpenOBD-FogVision/1.0\r\n")
        append("Accept: $accept\r\n")
        if (authHeader != null) append("Authorization: $authHeader\r\n")
        append("Connection: ${if (close) "close" else "keep-alive"}\r\n")
        append("\r\n")
    }

    private fun buildBasicAuthHeader(username: String, password: String): String? {
        if (username.isEmpty() && password.isEmpty()) return null
        val token = Base64.encodeToString("$username:$password".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return "Basic $token"
    }

    private fun computeInSampleSize(width: Int, height: Int, maxLongSide: Int): Int {
        var sample = 1
        var longSide = maxOf(width, height)
        while (longSide / 2 >= maxLongSide) {
            sample *= 2
            longSide /= 2
        }
        return sample
    }

    /**
     * Quick single-tap check of the current Wi-Fi gateway IP on common dashcam / ESP32 / IP webcam
     * ports (`554`, `8554`, `81`, `8080`, `80`). User-initiated only, `500 ms` timeout per port.
     */
    suspend fun probeGatewayCameraUrls(context: Context): List<String> = withContext(Dispatchers.IO) {
        val gatewayIp = resolveGatewayIpv4(context) ?: return@withContext emptyList()
        val found = mutableListOf<String>()
        for ((port, template) in WifiCameraUrlParser.COMMON_PROBE_PORTS) {
            try {
                Socket().use { sock ->
                    sock.connect(InetSocketAddress(gatewayIp, port), 500)
                    found.add(String.format(Locale.US, template, gatewayIp))
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Port closed / unreachable on gateway
            }
        }
        found
    }

    private fun resolveGatewayIpv4(context: Context): String? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val lp: LinkProperties = cm.getLinkProperties(cm.activeNetwork) ?: return null
        val gw = lp.routes
            .firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress
        if (!gw.isNullOrBlank() && WifiCameraUrlParser.isPrivateOrLocalHost(gw)) return gw
        return null
    }

    /**
     * Strips HTTP/1.1 `Transfer-Encoding: chunked` framing so MJPEG JPEG SOI/EOI scanning
     * never ingests stray chunk-size hex bytes on nginx/ESP32-proxied streams.
     */
    private class ChunkedBodyInputStream(private val upstream: InputStream) : InputStream() {
        private var remaining = 0
        private var eof = false

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n <= 0) -1 else (one[0].toInt() and 0xFF)
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (eof || len <= 0) return -1
            if (remaining <= 0) {
                if (!nextChunk()) return -1
            }
            val n = upstream.read(b, off, minOf(len, remaining))
            if (n < 0) {
                eof = true
                return -1
            }
            remaining -= n
            if (remaining == 0) {
                readAsciiLine(upstream) // consume trailing CRLF after chunk payload
            }
            return n
        }

        private fun nextChunk(): Boolean {
            val sizeLine = readAsciiLine(upstream)?.substringBefore(';')?.trim() ?: run {
                eof = true
                return false
            }
            val sz = sizeLine.toIntOrNull(16) ?: run {
                eof = true
                return false
            }
            if (sz <= 0) {
                eof = true
                return false
            }
            remaining = sz
            return true
        }
    }
}
