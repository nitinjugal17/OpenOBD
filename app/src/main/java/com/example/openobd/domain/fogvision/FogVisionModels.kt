package com.example.openobd.domain.fogvision

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin domain models, presets, codec, and GPU math helpers ported from
 * Fog Vision (https://github.com/nsisodiya/fog-vision — MIT License, © 2026 Narendra Sisodiya).
 * Runs 100% offline on the device's internal GPU via OpenGL ES 2.0/3.0 GLSL shaders.
 */
enum class FogVisionPreset(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val defaultParams: FogVisionParams?,
) {
    LIGHT_FOG(
        id = "light",
        label = "Light fog",
        shortLabel = "Light",
        description = "Gentle haze lift and mild contrast recovery for thin mist.",
        defaultParams = FogVisionParams(
            omega = 0.60f, cgain = 2.5f, flat = 0.30f, expo = 1.10f, gam = 0.95f,
            nr = 0.30f, dn = 0.30f, edge = 0f, mono = 0f,
            toon = 0f, levels = 5f, ink = 0.90f, abst = 0.55f,
        ),
    ),
    DENSE_FOG(
        id = "dense",
        label = "Dense fog",
        shortLabel = "Dense",
        description = "Strong atmospheric dehazing with adaptive local contrast boost.",
        defaultParams = FogVisionParams(
            omega = 0.88f, cgain = 5.0f, flat = 0.55f, expo = 1.25f, gam = 0.85f,
            nr = 0.40f, dn = 0.55f, edge = 0f, mono = 0f,
            toon = 0f, levels = 5f, ink = 0.90f, abst = 0.55f,
        ),
    ),
    LANE_ASSIST(
        id = "lane",
        label = "Lane assist",
        shortLabel = "Lane",
        description = "High-contrast monochrome road with Sobel amber lane & edge highlights.",
        defaultParams = FogVisionParams(
            omega = 0.88f, cgain = 6.0f, flat = 0.60f, expo = 1.20f, gam = 0.85f,
            nr = 0.45f, dn = 0.65f, edge = 0.85f, mono = 1.0f,
            toon = 0f, levels = 5f, ink = 0.90f, abst = 0.55f,
        ),
    ),
    NIGHT_BOOST(
        id = "night",
        label = "Night boost",
        shortLabel = "Night",
        description = "Aggressive low-light flattening, exposure lift, and noise reduction.",
        defaultParams = FogVisionParams(
            omega = 0.30f, cgain = 3.0f, flat = 0.70f, expo = 1.80f, gam = 0.70f,
            nr = 0.50f, dn = 0.70f, edge = 0f, mono = 0f,
            toon = 0f, levels = 5f, ink = 0.90f, abst = 0.55f,
        ),
    ),
    CARTOON(
        id = "toon",
        label = "Cartoon",
        shortLabel = "Cartoon",
        description = "Structure-tensor cel shading with DoG ink outlines & lane ridges.",
        defaultParams = FogVisionParams(
            omega = 0.88f, cgain = 4.0f, flat = 0.60f, expo = 1.20f, gam = 0.85f,
            nr = 0.60f, dn = 0.60f, edge = 0.75f, mono = 0f,
            toon = 1.0f, levels = 5f, ink = 0.90f, abst = 0.55f,
        ),
    ),
    OFF(
        id = "off",
        label = "Off",
        shortLabel = "Off",
        description = "Raw camera / photo pass-through for baseline comparison.",
        defaultParams = FogVisionParams(
            omega = 0f, cgain = 1.0f, flat = 0f, expo = 1.0f, gam = 1.0f,
            nr = 0f, dn = 0f, edge = 0f, mono = 0f,
            toon = 0f, levels = 5f, ink = 0.90f, abst = 0.55f,
        ),
    ),
    CUSTOM(
        id = "custom",
        label = "Custom",
        shortLabel = "Custom",
        description = "User-tuned shader parameters saved offline.",
        defaultParams = null,
    );

    companion object {
        val SELECTABLE_PRESETS: List<FogVisionPreset> =
            listOf(LIGHT_FOG, DENSE_FOG, LANE_ASSIST, NIGHT_BOOST, CARTOON, OFF)

        fun fromId(id: String?): FogVisionPreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DENSE_FOG
    }
}

data class FogVisionParams(
    val omega: Float = 0.88f,
    val cgain: Float = 5.0f,
    val flat: Float = 0.55f,
    val expo: Float = 1.25f,
    val gam: Float = 0.85f,
    val nr: Float = 0.40f,
    val dn: Float = 0.55f,
    val edge: Float = 0.0f,
    val mono: Float = 0.0f,
    val toon: Float = 0.0f,
    val levels: Float = 5.0f,
    val ink: Float = 0.90f,
    val abst: Float = 0.55f,
) {
    val isToonEnabled: Boolean get() = toon > 0.5f

    fun normalized(): FogVisionParams = FogVisionParams(
        omega = omega.clampFinite(0f, 1f, 0.88f),
        cgain = cgain.clampFinite(1f, 10f, 5.0f),
        flat = flat.clampFinite(0f, 1f, 0.55f),
        expo = expo.clampFinite(0.5f, 3f, 1.25f),
        gam = gam.clampFinite(0.4f, 1.6f, 0.85f),
        nr = nr.clampFinite(0f, 0.95f, 0.40f),
        dn = dn.clampFinite(0f, 1f, 0.55f),
        edge = edge.clampFinite(0f, 1f, 0f),
        mono = mono.clampFinite(0f, 1f, 0f),
        toon = if (toon > 0.5f) 1f else 0f,
        levels = levels.clampFinite(2f, 10f, 5f).roundToInt().toFloat(),
        ink = ink.clampFinite(0f, 1f, 0.90f),
        abst = abst.clampFinite(0f, 1f, 0.55f),
    )

    fun valueFor(key: String): Float = when (key) {
        "omega" -> omega
        "cgain" -> cgain
        "flat" -> flat
        "expo" -> expo
        "gam" -> gam
        "nr" -> nr
        "dn" -> dn
        "edge" -> edge
        "mono" -> mono
        "toon" -> toon
        "levels" -> levels
        "ink" -> ink
        "abst" -> abst
        else -> 0f
    }

    fun withParam(key: String, value: Float): FogVisionParams = when (key) {
        "omega" -> copy(omega = value)
        "cgain" -> copy(cgain = value)
        "flat" -> copy(flat = value)
        "expo" -> copy(expo = value)
        "gam" -> copy(gam = value)
        "nr" -> copy(nr = value)
        "dn" -> copy(dn = value)
        "edge" -> copy(edge = value)
        "mono" -> copy(mono = value)
        "toon" -> copy(toon = if (value > 0.5f) 1f else 0f)
        "levels" -> copy(levels = value.roundToInt().toFloat())
        "ink" -> copy(ink = value)
        "abst" -> copy(abst = value)
        else -> this
    }.normalized()

    fun toMap(): Map<String, Float> = mapOf(
        "omega" to omega,
        "cgain" to cgain,
        "flat" to flat,
        "expo" to expo,
        "gam" to gam,
        "nr" to nr,
        "dn" to dn,
        "edge" to edge,
        "mono" to mono,
        "toon" to toon,
        "levels" to levels,
        "ink" to ink,
        "abst" to abst,
    )

    companion object {
        val DEFAULT: FogVisionParams = FogVisionParams()

        val SPECS: List<FogVisionParamSpec> = listOf(
            FogVisionParamSpec("omega", "Haze removal (omega)", 0f, 1f, 0.01f),
            FogVisionParamSpec("cgain", "Max contrast gain", 1f, 10f, 0.1f),
            FogVisionParamSpec("flat", "Flatten brightness", 0f, 1f, 0.01f),
            FogVisionParamSpec("expo", "Exposure", 0.5f, 3f, 0.01f),
            FogVisionParamSpec("gam", "Gamma", 0.4f, 1.6f, 0.01f),
            FogVisionParamSpec("nr", "Temporal denoise", 0f, 0.95f, 0.01f),
            FogVisionParamSpec("dn", "Spatial denoise", 0f, 1f, 0.01f),
            FogVisionParamSpec("edge", "Lane / edge highlight", 0f, 1f, 0.01f),
            FogVisionParamSpec("mono", "Monochrome", 0f, 1f, 0.01f),
            FogVisionParamSpec("toon", "Cartoon mode (0 = off, 1 = on)", 0f, 1f, 1f),
            FogVisionParamSpec("levels", "Cartoon tone levels", 2f, 10f, 1f),
            FogVisionParamSpec("ink", "Cartoon outline strength", 0f, 1f, 0.01f),
            FogVisionParamSpec("abst", "Cartoon smoothing", 0f, 1f, 0.01f),
        )
    }
}

data class FogVisionParamSpec(
    val key: String,
    val label: String,
    val min: Float,
    val max: Float,
    val step: Float,
)

enum class FogVisionSourceMode(val id: String, val label: String) {
    CAMERA("camera", "Camera"),
    USB_UVC("usb_uvc", "USB Cam"),
    WIFI_CAMERA("wifi_camera", "Wi-Fi Cam"),
    SAMPLE_ROAD("sample_road", "Sample: Road"),
    SAMPLE_WINDSCREEN("sample_dash", "Sample: Dash"),
    CUSTOM_PHOTO("custom_photo", "My Photo");

    val isLiveOesStream: Boolean
        get() = this == CAMERA || this == USB_UVC || this == WIFI_CAMERA

    companion object {
        fun fromId(id: String?): FogVisionSourceMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SAMPLE_ROAD
    }
}

data class FogVisionConfig(
    val preset: FogVisionPreset = FogVisionPreset.DENSE_FOG,
    val params: FogVisionParams = FogVisionParams.DEFAULT,
    val split: Float = 0.5f,
    val showObdHudOverlay: Boolean = true,
    val mountTransform: FogVisionMountTransform = FogVisionMountTransform.DEFAULT,
    val preferredCameraId: String? = null,
    val savedWifiCameras: List<WifiCameraProfile> = emptyList(),
    val lastWifiCameraId: String? = null,
) {
    fun normalized(): FogVisionConfig = copy(
        params = params.normalized(),
        split = FogVisionMath.clampSplit(split),
        mountTransform = mountTransform.normalized(),
        savedWifiCameras = savedWifiCameras
            .filter { it.url.isNotBlank() }
            .distinctBy { it.id }
            .take(12),
    )

    companion object {
        val DEFAULT: FogVisionConfig = FogVisionConfig()
    }
}

data class FogVisionGpuInfo(
    val renderer: String = "Initializing GPU…",
    val vendor: String = "",
    val glVersion: String = "",
    val fps: Int = 0,
    val procWidth: Int = 0,
    val procHeight: Int = 0,
    val airlightA: Float = -1f,
    val isHardwareAccelerated: Boolean = true,
    val shaderError: String? = null,
    val activeTransformDebug: String = "",
) {
    val shortGpuLabel: String
        get() = renderer
            .replace("Qualcomm", "")
            .replace("(TM)", "")
            .replace("ARM ", "")
            .trim()
            .ifBlank { "GPU" }
            .take(22)
}

data class FogVisionProcSize(
    val width: Int,
    val height: Int,
    val smallWidth: Int,
    val smallHeight: Int,
    val halfWidth: Int,
    val halfHeight: Int,
)

data class FogVisionViewportRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

/**
 * Pure-Kotlin JSON codec compatible with SettingsRepository persistence.
 */
object FogVisionConfigCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(config: FogVisionConfig): String {
        val norm = config.normalized()
        val root = buildJsonObject {
            put("preset", norm.preset.id)
            put("split", norm.split)
            put("hud", norm.showObdHudOverlay)
            norm.preferredCameraId?.let { put("camId", it) }
            norm.lastWifiCameraId?.let { put("wifiId", it) }
            put(
                "mount",
                buildJsonObject {
                    put("auto", norm.mountTransform.autoRotate)
                    put("rot", norm.mountTransform.rotationOffsetDeg)
                    put("mirrorH", norm.mountTransform.mirrorH)
                    put("flipV", norm.mountTransform.flipV)
                    put("scale", norm.mountTransform.scaleMode.id)
                },
            )
            put(
                "wifiCams",
                buildJsonArray {
                    norm.savedWifiCameras.forEach { cam ->
                        add(
                            buildJsonObject {
                                put("id", cam.id)
                                put("name", cam.name)
                                put("url", cam.url)
                                put("type", cam.streamType.id)
                                put("user", cam.username)
                                put("pass", cam.password)
                                put("tcp", cam.rtspUseTcp)
                            },
                        )
                    }
                },
            )
            put(
                "p",
                buildJsonObject {
                    norm.params.toMap().forEach { (k, v) -> put(k, v) }
                },
            )
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    fun decode(raw: String?): FogVisionConfig {
        if (raw.isNullOrBlank()) return FogVisionConfig.DEFAULT
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            val presetId = obj["preset"]?.jsonPrimitive?.contentOrNull
            val preset = FogVisionPreset.fromId(presetId)
            val split = obj["split"]?.jsonPrimitive?.floatOrNull ?: 0.5f
            val hud = obj["hud"]?.jsonPrimitive?.booleanOrNull ?: true
            val camId = obj["camId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val wifiId = obj["wifiId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val mObj = obj["mount"]?.jsonObject
            val mount = if (mObj != null) {
                FogVisionMountTransform(
                    autoRotate = mObj["auto"]?.jsonPrimitive?.booleanOrNull ?: true,
                    rotationOffsetDeg = mObj["rot"]?.jsonPrimitive?.intOrNull ?: 0,
                    mirrorH = mObj["mirrorH"]?.jsonPrimitive?.booleanOrNull ?: false,
                    flipV = mObj["flipV"]?.jsonPrimitive?.booleanOrNull ?: false,
                    scaleMode = FogVisionScaleMode.fromId(mObj["scale"]?.jsonPrimitive?.contentOrNull),
                )
            } else {
                FogVisionMountTransform.DEFAULT
            }
            val wifiArr = obj["wifiCams"] as? JsonArray
            val wifiCams = wifiArr?.mapNotNull { el ->
                val c = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val url = c["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (url.isEmpty()) return@mapNotNull null
                WifiCameraProfile(
                    id = c["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "wifi_${url.hashCode()}",
                    name = c["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "Wi-Fi Camera",
                    url = url,
                    streamType = WifiCameraStreamType.fromId(c["type"]?.jsonPrimitive?.contentOrNull),
                    username = c["user"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    password = c["pass"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    rtspUseTcp = c["tcp"]?.jsonPrimitive?.booleanOrNull ?: true,
                )
            }.orEmpty()
            val pObj = obj["p"]?.jsonObject
            var params = preset.defaultParams ?: FogVisionParams.DEFAULT
            if (pObj != null) {
                FogVisionParams.SPECS.forEach { spec ->
                    val v = (pObj[spec.key] as? JsonPrimitive)?.floatOrNull
                    if (v != null) {
                        params = params.withParam(spec.key, v)
                    }
                }
            }
            FogVisionConfig(
                preset = preset,
                params = params,
                split = split,
                showObdHudOverlay = hud,
                mountTransform = mount,
                preferredCameraId = camId,
                savedWifiCameras = wifiCams,
                lastWifiCameraId = wifiId,
            ).normalized()
        }.getOrDefault(FogVisionConfig.DEFAULT)
    }
}

/**
 * Pure-Kotlin math utilities mirrored identically from `fog-vision/index.html` for unit testing.
 */
object FogVisionMath {
    const val MAX_LONG_SIDE: Int = 1280
    const val MIN_AIRLIGHT: Float = 0.25f

    fun computeCappedSize(srcWidth: Int, srcHeight: Int, maxLongSide: Int = MAX_LONG_SIDE): FogVisionProcSize {
        val safeW = max(1, srcWidth)
        val safeH = max(1, srcHeight)
        val cap = max(8, maxLongSide)
        val scale = min(1.0, cap.toDouble() / max(safeW, safeH).toDouble())
        val w = max(8, (safeW * scale).roundToInt())
        val h = max(8, (safeH * scale).roundToInt())
        return FogVisionProcSize(
            width = w,
            height = h,
            smallWidth = max(1, ceil(w / 8.0).toInt()),
            smallHeight = max(1, ceil(h / 8.0).toInt()),
            halfWidth = max(1, ceil(w / 2.0).toInt()),
            halfHeight = max(1, ceil(h / 2.0).toInt()),
        )
    }

    /**
     * Exact port of `estimateAirlight()` 99.5th-percentile luminance histogram + EMA smoothing.
     */
    fun estimateAirlightFromHistogram(
        histogram256: IntArray,
        totalPixels: Int,
        previousAirlight: Float,
    ): Float {
        if (totalPixels <= 0 || histogram256.size < 256) {
            return if (previousAirlight < 0f) MIN_AIRLIGHT else previousAirlight.coerceIn(MIN_AIRLIGHT, 1f)
        }
        val want = totalPixels * 0.995
        var acc = 0
        var chosen = 255
        for (k in 0 until 256) {
            acc += max(0, histogram256[k])
            if (acc >= want) {
                chosen = k
                break
            }
        }
        val est = max(MIN_AIRLIGHT, chosen / 255f).coerceAtMost(1f)
        return if (previousAirlight < 0f) est else 0.8f * previousAirlight + 0.2f * est
    }

    fun clampSplit(value: Float): Float =
        if (value.isFinite()) value.coerceIn(0f, 1f) else 0.5f

    /**
     * Object-fit `contain` rectangle inside a GLSurfaceView of size `(surfaceW, surfaceH)`.
     */
    fun computeContainedRect(
        surfaceWidth: Int,
        surfaceHeight: Int,
        contentWidth: Int,
        contentHeight: Int,
    ): FogVisionViewportRect {
        if (surfaceWidth <= 0 || surfaceHeight <= 0 || contentWidth <= 0 || contentHeight <= 0) {
            return FogVisionViewportRect(0, 0, max(1, surfaceWidth), max(1, surfaceHeight))
        }
        val scale = min(
            surfaceWidth.toFloat() / contentWidth.toFloat(),
            surfaceHeight.toFloat() / contentHeight.toFloat(),
        )
        val drawW = max(1, (contentWidth * scale).roundToInt())
        val drawH = max(1, (contentHeight * scale).roundToInt())
        val x = (surfaceWidth - drawW) / 2
        val y = (surfaceHeight - drawH) / 2
        return FogVisionViewportRect(x, y, drawW, drawH)
    }

    fun splitFromTouchX(
        touchX: Float,
        viewWidth: Float,
        contentWidth: Int,
        contentHeight: Int,
    ): Float {
        if (viewWidth <= 0f || contentWidth <= 0 || contentHeight <= 0) return 0.5f
        val rect = computeContainedRect(viewWidth.roundToInt(), 10_000, contentWidth, contentHeight)
        // Prefer full aspect scale via caller viewport rect when height is known; helper kept for simple width mapping.
        return clampSplit((touchX - rect.x) / max(1, rect.width).toFloat())
    }

    fun splitFromTouch(
        touchX: Float,
        viewWidth: Int,
        viewHeight: Int,
        contentWidth: Int,
        contentHeight: Int,
        scaleMode: FogVisionScaleMode = FogVisionScaleMode.FIT,
    ): Float {
        if (scaleMode == FogVisionScaleMode.FILL) {
            return clampSplit(touchX / max(1, viewWidth).toFloat())
        }
        val rect = computeContainedRect(viewWidth, viewHeight, contentWidth, contentHeight)
        return clampSplit((touchX - rect.x) / max(1, rect.width).toFloat())
    }

    /**
     * Computes `(scaleX, scaleY, offsetX, offsetY)` UV transform to emulate CSS `object-fit: cover`
     * safely inside a full-surface GL viewport without relying on negative `glViewport` coordinates.
     */
    fun computeCoverUvTransform(
        surfaceWidth: Int,
        surfaceHeight: Int,
        contentWidth: Int,
        contentHeight: Int,
    ): FloatArray {
        if (surfaceWidth <= 0 || surfaceHeight <= 0 || contentWidth <= 0 || contentHeight <= 0) {
            return floatArrayOf(1f, 1f, 0f, 0f)
        }
        val surfaceAspect = surfaceWidth.toFloat() / surfaceHeight.toFloat()
        val contentAspect = contentWidth.toFloat() / contentHeight.toFloat()
        return if (surfaceAspect > contentAspect) {
            val scaleY = (contentAspect / surfaceAspect).coerceIn(0.05f, 1f)
            floatArrayOf(1f, scaleY, 0f, (1f - scaleY) * 0.5f)
        } else {
            val scaleX = (surfaceAspect / contentAspect).coerceIn(0.05f, 1f)
            floatArrayOf(scaleX, 1f, (1f - scaleX) * 0.5f, 0f)
        }
    }

    fun normalizeQuarterTurn(deg: Int): Int {
        val m = ((deg % 360) + 360) % 360
        return when {
            m in 45..134 -> 90
            m in 135..224 -> 180
            m in 225..314 -> 270
            else -> 0
        }
    }

    fun resolveTotalRotationDeg(
        autoRotationDeg: Int,
        mount: FogVisionMountTransform,
    ): Int {
        val base = if (mount.autoRotate) autoRotationDeg else 0
        return normalizeQuarterTurn(base + mount.rotationOffsetDeg)
    }

    /**
     * Detects whether a `SurfaceTexture.getTransformMatrix(m)` already carries a 90°/270°
     * rotation swap (true on some Android Camera2 HALs when `hasCameraTransform` is set).
     */
    fun extractOesMatrixRotationDeg(texMatrix: FloatArray): Int {
        if (texMatrix.size < 16) return 0
        val m0 = texMatrix[0]
        val m1 = texMatrix[1]
        if (kotlin.math.abs(m0) < 0.01f && kotlin.math.abs(m1) < 0.01f) return 0
        val deg = Math.toDegrees(kotlin.math.atan2((-m1).toDouble(), m0.toDouble())).toInt()
        return normalizeQuarterTurn(deg)
    }

    fun resolveEffectiveOesRotationDeg(
        sourceRotationDeg: Int,
        hasCameraTransform: Boolean,
        texMatrix: FloatArray,
        mount: FogVisionMountTransform,
    ): Int {
        val baseAuto = if (mount.autoRotate) {
            if (hasCameraTransform) {
                val matrixRot = extractOesMatrixRotationDeg(texMatrix)
                if (matrixRot == 90 || matrixRot == 270) {
                    normalizeQuarterTurn(sourceRotationDeg - matrixRot)
                } else {
                    normalizeQuarterTurn(sourceRotationDeg)
                }
            } else {
                normalizeQuarterTurn(sourceRotationDeg)
            }
        } else {
            0
        }
        return normalizeQuarterTurn(baseAuto + mount.rotationOffsetDeg)
    }

    fun shouldSwapOesDimensions(effectiveRotDeg: Int, texMatrix: FloatArray): Boolean {
        val matRot = extractOesMatrixRotationDeg(texMatrix)
        val matrixSwaps = matRot == 90 || matRot == 270
        val rotateSwaps = effectiveRotDeg == 90 || effectiveRotDeg == 270
        return rotateSwaps xor matrixSwaps
    }

    fun computeDividerLineWidth(
        surfaceWidth: Int,
        surfaceHeight: Int,
        contentWidth: Int,
        contentHeight: Int,
        scaleMode: FogVisionScaleMode = FogVisionScaleMode.FIT,
    ): Float {
        if (scaleMode == FogVisionScaleMode.FILL) {
            val uv = computeCoverUvTransform(surfaceWidth, surfaceHeight, contentWidth, contentHeight)
            return max(1f, 2.0f) / (max(1, surfaceWidth).toFloat() / max(0.05f, uv[0]))
        }
        val safeW = max(1, contentWidth).toFloat()
        val safeH = max(1, contentHeight).toFloat()
        val dispScale = min(
            max(1, surfaceWidth).toFloat() / safeW,
            max(1, surfaceHeight).toFloat() / safeH,
        ).coerceAtLeast(0.01f)
        return max(1f, 2.0f / dispScale) / safeW
    }

    fun isSoftwareRenderer(renderer: String): Boolean {
        val r = renderer.lowercase(java.util.Locale.US)
        return r.contains("swiftshader") || r.contains("llvmpipe") || r.contains("software") || r.contains("android emulator")
    }
}

private fun Float.clampFinite(minVal: Float, maxVal: Float, fallback: Float): Float =
    if (this.isFinite()) this.coerceIn(minVal, maxVal) else fallback
