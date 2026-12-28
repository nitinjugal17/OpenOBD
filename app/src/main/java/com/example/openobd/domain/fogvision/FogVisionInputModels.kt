package com.example.openobd.domain.fogvision

import java.net.URI
import java.util.Locale

/**
 * Pure-Kotlin input models & helpers for Fog Vision multi-camera support:
 * - Built-in & OS-exposed Camera2 external lenses
 * - Direct USB OTG UVC cameras (webcams, dashcams, borescopes, HDMI capture cards)
 * - Wi-Fi / IP / Dashcam cameras (RTSP, HTTP/HTTPS MJPEG, HTTP/HTTPS JPEG Snapshot)
 * - Dashboard mounting transforms (rotation, mirror H, flip V, fit/fill)
 */
enum class FogVisionScaleMode(val id: String, val label: String) {
    FIT("fit", "Fit"),
    FILL("fill", "Fill");

    companion object {
        fun fromId(id: String?): FogVisionScaleMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: FIT
    }
}

data class FogVisionMountTransform(
    val autoRotate: Boolean = true,
    val rotationOffsetDeg: Int = 0,
    val mirrorH: Boolean = false,
    val flipV: Boolean = false,
    val scaleMode: FogVisionScaleMode = FogVisionScaleMode.FIT,
) {
    fun normalized(): FogVisionMountTransform = copy(
        rotationOffsetDeg = FogVisionMath.normalizeQuarterTurn(rotationOffsetDeg),
    )

    fun rotateNext90(): FogVisionMountTransform = copy(
        rotationOffsetDeg = FogVisionMath.normalizeQuarterTurn(rotationOffsetDeg + 90),
    )

    val summaryLabel: String
        get() = buildString {
            append(if (autoRotate) "Auto" else "Manual")
            if (rotationOffsetDeg != 0) append(" +$rotationOffsetDeg°")
            if (mirrorH) append(" · Mirror")
            if (flipV) append(" · Flip")
            if (scaleMode == FogVisionScaleMode.FILL) append(" · Fill")
        }

    companion object {
        val DEFAULT: FogVisionMountTransform = FogVisionMountTransform()
    }
}

data class FogVisionCameraChoice(
    val id: String,
    val label: String,
    val facingLabel: String,
    val sensorOrientationDeg: Int,
    val isExternal: Boolean = false,
    val isFront: Boolean = false,
)

data class UsbCameraDeviceInfo(
    val deviceName: String,
    val displayName: String,
    val vendorId: Int,
    val productId: Int,
    val isUvc: Boolean,
    val hasPermission: Boolean,
    val interfaceSummary: String,
) {
    val vidPidHex: String
        get() = String.format(Locale.US, "%04X:%04X", vendorId and 0xFFFF, productId and 0xFFFF)
}

data class UsbStreamModeOption(
    val width: Int,
    val height: Int,
    val fps: Int,
    val formatLabel: String,
) {
    val label: String get() = "${width}×${height} @ ${fps}fps ($formatLabel)"
}

/**
 * Pure-Kotlin classifier for USB Video Class (UVC) cameras & capture cards.
 */
object UsbCameraCatalog {
    const val USB_CLASS_VIDEO: Int = 14 // 0x0E (CC_VIDEO)
    const val USB_SUBCLASS_VIDEO_CONTROL: Int = 1
    const val USB_SUBCLASS_VIDEO_STREAMING: Int = 2
    const val USB_CLASS_MISC: Int = 239 // 0xEF (IAD composite devices)
    const val USB_SUBCLASS_IAD: Int = 2
    const val USB_PROTOCOL_IAD: Int = 1

    fun isUvcDevice(deviceClass: Int, interfaceClasses: List<Int>): Boolean {
        if (deviceClass == USB_CLASS_VIDEO) return true
        return interfaceClasses.any { it == USB_CLASS_VIDEO }
    }

    fun formatDisplayName(
        productName: String?,
        manufacturerName: String?,
        vendorId: Int,
        productId: Int,
    ): String {
        val cleanProd = productName?.trim().orEmpty()
        val cleanMfg = manufacturerName?.trim().orEmpty()
        return when {
            cleanProd.isNotBlank() && cleanMfg.isNotBlank() &&
                !cleanProd.contains(cleanMfg, ignoreCase = true) -> "$cleanMfg $cleanProd"
            cleanProd.isNotBlank() -> cleanProd
            cleanMfg.isNotBlank() -> "$cleanMfg USB Camera"
            else -> String.format(Locale.US, "USB Camera (%04X:%04X)", vendorId and 0xFFFF, productId and 0xFFFF)
        }
    }

    /**
     * Picks the best UVC streaming mode for real-time Fog Vision GPU processing:
     * prefers MJPEG over YUYV (much lower USB bandwidth so 720p@30fps fits USB 2.0 OTG!),
     * preferring 1280×720 or closest <= 1280 long side at >= 20 fps.
     */
    fun pickBestMode(modes: List<UsbStreamModeOption>): UsbStreamModeOption? {
        if (modes.isEmpty()) return null
        return modes.maxByOrNull { m ->
            val fmtScore = when {
                m.formatLabel.equals("MJPEG", ignoreCase = true) -> 10_000
                m.formatLabel.equals("YUYV", ignoreCase = true) -> 5_000
                else -> 0
            }
            val longSide = maxOf(m.width, m.height)
            val resScore = when {
                longSide == 1280 -> 4_000
                longSide in 960..1279 -> 3_400
                longSide in 640..959 -> 2_800
                longSide > 1280 -> 1_800 - (longSide - 1280) / 4
                else -> longSide
            }
            val fpsScore = m.fps.coerceIn(0, 60) * 15
            fmtScore + resScore + fpsScore
        }
    }
}

enum class WifiCameraStreamType(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    RTSP("rtsp", "RTSP"),
    MJPEG("mjpeg", "MJPEG"),
    SNAPSHOT("snapshot", "Snapshot");

    companion object {
        fun fromId(id: String?): WifiCameraStreamType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
    }
}

data class WifiCameraProfile(
    val id: String,
    val name: String,
    val url: String,
    val streamType: WifiCameraStreamType = WifiCameraStreamType.AUTO,
    val username: String = "",
    val password: String = "",
    val rtspUseTcp: Boolean = true,
) {
    val resolvedStreamType: WifiCameraStreamType
        get() = if (streamType == WifiCameraStreamType.AUTO) {
            WifiCameraUrlParser.inferStreamType(url)
        } else {
            streamType
        }

    val redactedUrl: String
        get() = WifiCameraUrlParser.redactCredentials(url)
}

data class WifiCameraPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val sampleUrl: String,
    val streamType: WifiCameraStreamType,
)

data class ParsedWifiCameraUrl(
    val normalizedUrl: String,
    val scheme: String,
    val host: String,
    val port: Int,
    val pathWithQuery: String,
    val userInfoUser: String?,
    val userInfoPassword: String?,
    val inferredType: WifiCameraStreamType,
    val isLocalPrivateHost: Boolean,
)

/**
 * Pure-Kotlin URL parser, validator, security classifier (private LAN vs public host),
 * and mounting preset catalog for Wi-Fi dashcams, IP webcams, ESP32-CAMs & backup cameras.
 */
object WifiCameraUrlParser {
    val MOUNT_PRESETS: List<WifiCameraPreset> = listOf(
        WifiCameraPreset(
            id = "esp32_cam",
            label = "ESP32-CAM",
            subtitle = "MJPEG · :81/stream",
            sampleUrl = "http://192.168.4.1:81/stream",
            streamType = WifiCameraStreamType.MJPEG,
        ),
        WifiCameraPreset(
            id = "ip_webcam",
            label = "IP Webcam App",
            subtitle = "Android phone · :8080/video",
            sampleUrl = "http://192.168.1.50:8080/video",
            streamType = WifiCameraStreamType.MJPEG,
        ),
        WifiCameraPreset(
            id = "dashcam_rtsp",
            label = "Dashcam RTSP",
            subtitle = "Novatek / Wi-Fi AP · :554/live",
            sampleUrl = "rtsp://192.168.1.254:554/live",
            streamType = WifiCameraStreamType.RTSP,
        ),
        WifiCameraPreset(
            id = "generic_rtsp",
            label = "IP Cam RTSP",
            subtitle = "Tapo / Reolink / Pi · :554/stream1",
            sampleUrl = "rtsp://192.168.1.100:554/stream1",
            streamType = WifiCameraStreamType.RTSP,
        ),
        WifiCameraPreset(
            id = "http_shot",
            label = "Snapshot Poll",
            subtitle = "JPEG · :8080/shot.jpg",
            sampleUrl = "http://192.168.1.50:8080/shot.jpg",
            streamType = WifiCameraStreamType.SNAPSHOT,
        ),
    )

    val COMMON_PROBE_PORTS: List<Pair<Int, String>> = listOf(
        554 to "rtsp://%s:554/live",
        8554 to "rtsp://%s:8554/stream",
        81 to "http://%s:81/stream",
        8080 to "http://%s:8080/video",
        80 to "http://%s/stream",
    )

    fun inferStreamType(rawUrl: String): WifiCameraStreamType {
        val lower = rawUrl.trim().lowercase(Locale.US)
        val path = lower.substringBefore('?').substringBefore('#')
        return when {
            lower.startsWith("rtsp://") || lower.startsWith("rtsps://") -> WifiCameraStreamType.RTSP
            path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".png") ||
                path.contains("/shot") || path.contains("/snapshot") || path.contains("/capture") ->
                WifiCameraStreamType.SNAPSHOT
            else -> WifiCameraStreamType.MJPEG
        }
    }

    fun parse(rawUrl: String): Result<ParsedWifiCameraUrl> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a camera URL (rtsp:// or http://)."))
        }
        val normalized = if (!trimmed.contains("://")) "http://$trimmed" else trimmed
        val uri = runCatching { URI(normalized) }.getOrElse {
            return Result.failure(IllegalArgumentException("Invalid camera URL format."))
        }
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme !in setOf("rtsp", "rtsps", "http", "https")) {
            return Result.failure(IllegalArgumentException("Only rtsp://, rtsps://, http://, and https:// URLs are supported."))
        }
        val host = uri.host?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalArgumentException("Camera URL is missing a host or IP address."))
        val port = if (uri.port > 0) {
            uri.port
        } else {
            when (scheme) {
                "rtsp" -> 554
                "rtsps" -> 322
                "https" -> 443
                else -> 80
            }
        }
        val rawPath = uri.rawPath.orEmpty().ifBlank { "/" }
        val rawQuery = uri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty()
        val userInfo = uri.userInfo
        val user = userInfo?.substringBefore(':')
        val pass = userInfo?.takeIf { it.contains(':') }?.substringAfter(':')
        val isLocal = isPrivateOrLocalHost(host)
        if (scheme == "http" && !isLocal) {
            return Result.failure(
                IllegalArgumentException(
                    "Plain http:// is allowed only on local Wi-Fi/LAN camera IPs (192.168.x.x, 10.x.x.x, 172.16–31.x.x, *.local). Use https:// or rtsp:// for remote hosts.",
                ),
            )
        }
        return Result.success(
            ParsedWifiCameraUrl(
                normalizedUrl = normalized,
                scheme = scheme,
                host = host,
                port = port,
                pathWithQuery = rawPath + rawQuery,
                userInfoUser = user,
                userInfoPassword = pass,
                inferredType = inferStreamType(normalized),
                isLocalPrivateHost = isLocal,
            ),
        )
    }

    fun isPrivateOrLocalHost(host: String): Boolean {
        val h = host.trim().lowercase(Locale.US).removePrefix("[").removeSuffix("]")
        if (h == "localhost" || h == "127.0.0.1" || h == "::1" || h.endsWith(".local") || h.endsWith(".lan")) {
            return true
        }
        val octets = h.split('.')
        if (octets.size == 4) {
            val a = octets[0].toIntOrNull() ?: return false
            val b = octets[1].toIntOrNull() ?: return false
            val c = octets[2].toIntOrNull() ?: return false
            val d = octets[3].toIntOrNull() ?: return false
            if (a !in 0..255 || b !in 0..255 || c !in 0..255 || d !in 0..255) return false
            return when {
                a == 10 -> true
                a == 192 && b == 168 -> true
                a == 172 && b in 16..31 -> true
                a == 169 && b == 254 -> true
                a == 127 -> true
                else -> false
            }
        }
        return false
    }

    fun buildRtspUrlWithCredentials(url: String, username: String, password: String): String {
        val u = username.trim()
        if (u.isEmpty()) return url.trim()
        val parsed = runCatching { URI(url.trim()) }.getOrNull() ?: return url.trim()
        if (!parsed.userInfo.isNullOrBlank()) return url.trim()
        val encodedUser = encodeUserInfoComponent(u)
        val encodedPass = encodeUserInfoComponent(password)
        val scheme = parsed.scheme ?: "rtsp"
        val host = parsed.host ?: return url.trim()
        val portPart = if (parsed.port > 0) ":${parsed.port}" else ""
        val path = parsed.rawPath.orEmpty()
        val query = parsed.rawQuery?.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty()
        return "$scheme://$encodedUser:$encodedPass@$host$portPart$path$query"
    }

    fun redactCredentials(url: String): String {
        val trimmed = url.trim()
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd < 0) return trimmed
        val afterScheme = trimmed.substring(schemeEnd + 3)
        val atIdx = afterScheme.indexOf('@')
        val slashIdx = afterScheme.indexOf('/')
        if (atIdx < 0 || (slashIdx >= 0 && atIdx > slashIdx)) return trimmed
        val prefix = trimmed.substring(0, schemeEnd + 3)
        val hostAndRest = afterScheme.substring(atIdx + 1)
        val userPart = afterScheme.substring(0, atIdx).substringBefore(':')
        return "$prefix$userPart:***@$hostAndRest"
    }

    private fun encodeUserInfoComponent(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (b in raw.toByteArray(Charsets.UTF_8)) {
            val ch = b.toInt() and 0xFF
            val safe = ch in 'a'.code..'z'.code ||
                ch in 'A'.code..'Z'.code ||
                ch in '0'.code..'9'.code ||
                ch == '-' .code || ch == '_'.code || ch == '.'.code || ch == '~'.code
            if (safe) {
                sb.append(ch.toChar())
            } else {
                sb.append(String.format(Locale.US, "%%%02X", ch))
            }
        }
        return sb.toString()
    }
}
