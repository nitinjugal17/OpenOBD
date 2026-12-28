package com.example.openobd

import com.example.openobd.domain.fogvision.FogVisionConfig
import com.example.openobd.domain.fogvision.FogVisionConfigCodec
import com.example.openobd.domain.fogvision.FogVisionMath
import com.example.openobd.domain.fogvision.FogVisionMountTransform
import com.example.openobd.domain.fogvision.FogVisionParams
import com.example.openobd.domain.fogvision.FogVisionPreset
import com.example.openobd.domain.fogvision.FogVisionScaleMode
import com.example.openobd.domain.fogvision.FogVisionShaders
import com.example.openobd.domain.fogvision.UsbCameraCatalog
import com.example.openobd.domain.fogvision.UsbStreamModeOption
import com.example.openobd.domain.fogvision.WifiCameraProfile
import com.example.openobd.domain.fogvision.WifiCameraStreamType
import com.example.openobd.domain.fogvision.WifiCameraUrlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FogVisionTest {

    @Test
    fun allSixPresets_matchUpstreamParametersAndNormalizeCleanly() {
        assertEquals(6, FogVisionPreset.SELECTABLE_PRESETS.size)
        val dense = FogVisionPreset.DENSE_FOG.defaultParams
        assertNotNull(dense)
        assertEquals(0.88f, dense?.omega ?: -1f, 0.001f)
        assertEquals(5.0f, dense?.cgain ?: -1f, 0.001f)
        assertEquals(0.55f, dense?.flat ?: -1f, 0.001f)
        assertEquals(1.25f, dense?.expo ?: -1f, 0.001f)
        assertEquals(0.85f, dense?.gam ?: -1f, 0.001f)
        assertEquals(0f, dense?.toon ?: -1f, 0.001f)

        val lane = FogVisionPreset.LANE_ASSIST.defaultParams
        assertEquals(1.0f, lane?.mono ?: -1f, 0.001f)
        assertEquals(0.85f, lane?.edge ?: -1f, 0.001f)

        val toon = FogVisionPreset.CARTOON.defaultParams
        assertEquals(1.0f, toon?.toon ?: -1f, 0.001f)
        assertEquals(5.0f, toon?.levels ?: -1f, 0.001f)
        assertEquals(0.90f, toon?.ink ?: -1f, 0.001f)
        assertEquals(0.55f, toon?.abst ?: -1f, 0.001f)
        assertEquals(0.75f, toon?.edge ?: -1f, 0.001f)

        val off = FogVisionPreset.OFF.defaultParams
        assertEquals(0f, off?.omega ?: -1f, 0.001f)
        assertEquals(1.0f, off?.cgain ?: -1f, 0.001f)
        assertEquals(1.0f, off?.expo ?: -1f, 0.001f)
        assertEquals(1.0f, off?.gam ?: -1f, 0.001f)
    }

    @Test
    fun params_normalizationAndCodecRoundTrip_handleInvalidInputsSafely() {
        val raw = FogVisionParams(
            omega = 2.5f,
            cgain = -3f,
            flat = Float.NaN,
            expo = 9f,
            gam = 0.05f,
            nr = 0.99f,
            dn = -0.2f,
            edge = 0.8f,
            mono = 0.5f,
            toon = 0.9f,
            levels = 7.6f,
            ink = 1.2f,
            abst = 0.4f,
        ).normalized()
        assertEquals(1.0f, raw.omega, 0.001f)
        assertEquals(1.0f, raw.cgain, 0.001f)
        assertEquals(0.55f, raw.flat, 0.001f)
        assertEquals(3.0f, raw.expo, 0.001f)
        assertEquals(0.4f, raw.gam, 0.001f)
        assertEquals(0.95f, raw.nr, 0.001f)
        assertEquals(0f, raw.dn, 0.001f)
        assertEquals(1.0f, raw.toon, 0.001f)
        assertEquals(8.0f, raw.levels, 0.001f)

        val cfg = FogVisionConfig(
            preset = FogVisionPreset.CUSTOM,
            params = raw,
            split = 0.37f,
            showObdHudOverlay = false,
        )
        val decoded = FogVisionConfigCodec.decode(FogVisionConfigCodec.encode(cfg))
        assertEquals(FogVisionPreset.CUSTOM, decoded.preset)
        assertEquals(0.37f, decoded.split, 0.001f)
        assertFalse(decoded.showObdHudOverlay)
        assertEquals(8.0f, decoded.params.levels, 0.001f)
        assertEquals(0.4f, decoded.params.abst, 0.001f)

        // Malformed JSON falls back cleanly
        val fallback = FogVisionConfigCodec.decode("{not-json")
        assertEquals(FogVisionPreset.DENSE_FOG, fallback.preset)
        assertEquals(0.5f, fallback.split, 0.001f)
    }

    @Test
    fun math_cappedSize_airlightPercentile_andContainedViewport() {
        val sz4k = FogVisionMath.computeCappedSize(3840, 2160)
        assertEquals(1280, sz4k.width)
        assertEquals(720, sz4k.height)
        assertEquals(160, sz4k.smallWidth)
        assertEquals(90, sz4k.smallHeight)
        assertEquals(640, sz4k.halfWidth)
        assertEquals(360, sz4k.halfHeight)

        val szSmall = FogVisionMath.computeCappedSize(640, 480)
        assertEquals(640, szSmall.width)
        assertEquals(480, szSmall.height)

        // 99.5th percentile histogram test: 990 pixels at lum 100, 10 pixels at lum 220 -> bin 220 (~0.863)
        val hist = IntArray(256)
        hist[100] = 990
        hist[220] = 10
        val a0 = FogVisionMath.estimateAirlightFromHistogram(hist, 1000, -1f)
        assertEquals(220f / 255f, a0, 0.002f)

        // EMA smoothing with dark image clamped to MIN_AIRLIGHT (0.25)
        val darkHist = IntArray(256)
        darkHist[10] = 1000
        val a1 = FogVisionMath.estimateAirlightFromHistogram(darkHist, 1000, a0)
        assertEquals(0.8f * a0 + 0.2f * 0.25f, a1, 0.002f)

        // Contained rect inside 2000x1200 tablet for 1280x960 (4:3) photo -> pillarboxed
        val rect = FogVisionMath.computeContainedRect(2000, 1200, 1280, 960)
        assertEquals(1600, rect.width)
        assertEquals(1200, rect.height)
        assertEquals(200, rect.x)
        assertEquals(0, rect.y)
        assertEquals(0.0f, FogVisionMath.splitFromTouch(100f, 2000, 1200, 1280, 960), 0.001f)
        assertEquals(0.5f, FogVisionMath.splitFromTouch(1000f, 2000, 1200, 1280, 960), 0.001f)
        assertEquals(1.0f, FogVisionMath.splitFromTouch(1900f, 2000, 1200, 1280, 960), 0.001f)

        assertTrue(FogVisionMath.isSoftwareRenderer("Android Emulator OpenGL ES Translator SwiftShader"))
        assertFalse(FogVisionMath.isSoftwareRenderer("Mali-G57 MC2"))
        assertFalse(FogVisionMath.isSoftwareRenderer("Adreno (TM) 740"))
    }

    @Test
    fun shaders_haveBalancedBraces_requiredEntrypoints_andProperExtensionOrder() {
        assertTrue(FogVisionShaders.VS_QUAD.contains("gl_Position"))
        assertTrue(FogVisionShaders.FS_OES_TO_2D.trimStart().startsWith("#extension GL_OES_EGL_image_external : require"))
        FogVisionShaders.ALL_FRAGMENT_SHADERS.forEach { (name, src) ->
            assertTrue("Shader $name missing main()", src.contains("void main()"))
            assertTrue("Shader $name missing gl_FragColor", src.contains("gl_FragColor"))
            val open = src.count { it == '{' }
            val close = src.count { it == '}' }
            assertEquals("Shader $name has unbalanced braces", open, close)
        }
        assertTrue(FogVisionShaders.FS_FINAL.contains("uCompare"))
        assertTrue(FogVisionShaders.FS_FINAL.contains("p_omega"))
        assertTrue(FogVisionShaders.FS_FINAL.contains("uOutUv"))
        assertTrue(FogVisionShaders.FS_OES_TO_2D.contains("uMirrorH"))
        assertTrue(FogVisionShaders.FS_OES_TO_2D.contains("uFlipV"))
        assertTrue(FogVisionShaders.FS_OES_TO_2D.contains("uCropRect"))
        assertTrue(FogVisionShaders.FS_BITMAP_FLIP_Y.contains("uRotateRad"))
        assertTrue(FogVisionShaders.FS_BITMAP_FLIP_Y.contains("uMirrorH"))
        assertTrue(FogVisionShaders.FS_TOON.contains("p_levels"))
        assertTrue(FogVisionShaders.FS_TOON.contains("uEdge"))
        assertTrue(FogVisionShaders.FS_TOON.contains("uOutUv"))
    }

    @Test
    fun orientationMath_coverUv_andOesMatrixRotationGuard() {
        // Pure Y-flip SurfaceTexture matrix -> extractOesMatrixRotationDeg == 0
        val yFlipMatrix = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, -1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 1f, 0f, 1f,
        )
        assertEquals(0, FogVisionMath.extractOesMatrixRotationDeg(yFlipMatrix))
        assertEquals(
            90,
            FogVisionMath.resolveEffectiveOesRotationDeg(
                sourceRotationDeg = 90,
                hasCameraTransform = true,
                texMatrix = yFlipMatrix,
                mount = FogVisionMountTransform(autoRotate = true, rotationOffsetDeg = 0),
            ),
        )
        // HAL-baked 90° CW matrix -> m[0]=0, m[1]=-1 -> must NOT double-rotate to 180°
        val rot90Matrix = floatArrayOf(
            0f, -1f, 0f, 0f,
            -1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f,
            1f, 1f, 0f, 1f,
        )
        assertEquals(90, FogVisionMath.extractOesMatrixRotationDeg(rot90Matrix))
        assertEquals(
            0,
            FogVisionMath.resolveEffectiveOesRotationDeg(
                sourceRotationDeg = 90,
                hasCameraTransform = true,
                texMatrix = rot90Matrix,
                mount = FogVisionMountTransform(autoRotate = true, rotationOffsetDeg = 0),
            ),
        )
        // MediaTek HA1Z4ZWP real-device case: srcRot=0 + matRot=90 -> effRot=270 cancels matrix swap => MUST NOT swap 1600x1200 to 960x1280!
        assertEquals(
            270,
            FogVisionMath.resolveEffectiveOesRotationDeg(
                sourceRotationDeg = 0,
                hasCameraTransform = true,
                texMatrix = rot90Matrix,
                mount = FogVisionMountTransform(autoRotate = true, rotationOffsetDeg = 0),
            ),
        )
        assertFalse(FogVisionMath.shouldSwapOesDimensions(270, rot90Matrix))
        assertTrue(FogVisionMath.shouldSwapOesDimensions(0, rot90Matrix))
        assertTrue(FogVisionMath.shouldSwapOesDimensions(90, yFlipMatrix))
        assertFalse(FogVisionMath.shouldSwapOesDimensions(0, yFlipMatrix))
        // Manual mount override ignores auto rotation and applies exact quarter turn
        assertEquals(
            180,
            FogVisionMath.resolveEffectiveOesRotationDeg(
                sourceRotationDeg = 90,
                hasCameraTransform = true,
                texMatrix = yFlipMatrix,
                mount = FogVisionMountTransform(autoRotate = false, rotationOffsetDeg = 180),
            ),
        )
        assertEquals(90, FogVisionMountTransform().rotateNext90().rotationOffsetDeg)
        assertEquals(0, FogVisionMountTransform(rotationOffsetDeg = 270).rotateNext90().rotationOffsetDeg)

        // Cover UV for 1280x960 (4:3) on 2000x1200 (5:3) tablet -> crops top/bottom evenly
        val uv = FogVisionMath.computeCoverUvTransform(2000, 1200, 1280, 960)
        assertEquals(1.0f, uv[0], 0.001f)
        assertEquals(0.8f, uv[1], 0.001f)
        assertEquals(0.0f, uv[2], 0.001f)
        assertEquals(0.1f, uv[3], 0.001f)
        assertEquals(0.5f, FogVisionMath.splitFromTouch(1000f, 2000, 1200, 1280, 960, FogVisionScaleMode.FILL), 0.001f)
    }

    @Test
    fun codec_roundTripsMountAndWifiCameras_andReadsLegacyV1Json() {
        val v2 = FogVisionConfig(
            preset = FogVisionPreset.LANE_ASSIST,
            params = FogVisionPreset.LANE_ASSIST.defaultParams ?: FogVisionParams.DEFAULT,
            split = 0.42f,
            mountTransform = FogVisionMountTransform(
                autoRotate = false,
                rotationOffsetDeg = 270,
                mirrorH = true,
                flipV = true,
                scaleMode = FogVisionScaleMode.FILL,
            ),
            preferredCameraId = "1",
            savedWifiCameras = listOf(
                WifiCameraProfile(
                    id = "cam1",
                    name = "Rear Dash",
                    url = "rtsp://192.168.1.254:554/live",
                    streamType = WifiCameraStreamType.RTSP,
                    username = "admin",
                    password = "pw",
                    rtspUseTcp = false,
                ),
            ),
            lastWifiCameraId = "cam1",
        )
        val decoded = FogVisionConfigCodec.decode(FogVisionConfigCodec.encode(v2))
        assertEquals(false, decoded.mountTransform.autoRotate)
        assertEquals(270, decoded.mountTransform.rotationOffsetDeg)
        assertTrue(decoded.mountTransform.mirrorH)
        assertTrue(decoded.mountTransform.flipV)
        assertEquals(FogVisionScaleMode.FILL, decoded.mountTransform.scaleMode)
        assertEquals("1", decoded.preferredCameraId)
        assertEquals(1, decoded.savedWifiCameras.size)
        assertEquals("cam1", decoded.lastWifiCameraId)
        assertFalse(decoded.savedWifiCameras.first().rtspUseTcp)

        val legacy = FogVisionConfigCodec.decode("""{"preset":"light","split":0.3,"hud":false}""")
        assertEquals(FogVisionPreset.LIGHT_FOG, legacy.preset)
        assertEquals(FogVisionMountTransform.DEFAULT, legacy.mountTransform)
        assertTrue(legacy.savedWifiCameras.isEmpty())
    }

    @Test
    fun usbCameraCatalog_identifiesUvcAndPicksBestMode() {
        assertTrue(UsbCameraCatalog.isUvcDevice(14, emptyList()))
        assertTrue(UsbCameraCatalog.isUvcDevice(239, listOf(14, 1, 2))) // composite IAD webcam
        assertFalse(UsbCameraCatalog.isUvcDevice(0, listOf(2, 10))) // CDC-ACM serial adapter
        assertFalse(UsbCameraCatalog.isUvcDevice(224, listOf(224, 224))) // USB Bluetooth dongle

        val best = UsbCameraCatalog.pickBestMode(
            listOf(
                UsbStreamModeOption(640, 480, 30, "YUYV"),
                UsbStreamModeOption(1280, 720, 30, "MJPEG"),
                UsbStreamModeOption(1920, 1080, 15, "MJPEG"),
                UsbStreamModeOption(320, 240, 30, "MJPEG"),
            ),
        )
        assertEquals(1280, best?.width)
        assertEquals("MJPEG", best?.formatLabel)
        assertEquals("USB Camera (046D:0825)", UsbCameraCatalog.formatDisplayName(null, null, 0x046D, 0x0825))
    }

    @Test
    fun wifiCameraUrlParser_validatesLanPolicy_infersType_andRedactsPasswords() {
        val esp = WifiCameraUrlParser.parse("http://192.168.4.1:81/stream").getOrThrow()
        assertEquals(WifiCameraStreamType.MJPEG, esp.inferredType)
        assertTrue(esp.isLocalPrivateHost)
        assertEquals(81, esp.port)

        val shot = WifiCameraUrlParser.parse("http://192.168.1.50:8080/shot.jpg").getOrThrow()
        assertEquals(WifiCameraStreamType.SNAPSHOT, shot.inferredType)

        val rtsp = WifiCameraUrlParser.parse("rtsp://192.168.1.254/live").getOrThrow()
        assertEquals(WifiCameraStreamType.RTSP, rtsp.inferredType)
        assertEquals(554, rtsp.port)

        val withCreds = WifiCameraUrlParser.buildRtspUrlWithCredentials("rtsp://192.168.1.254:554/live", "admin", "p@ss:1")
        assertTrue(withCreds.contains("admin:p%40ss%3A1@192.168.1.254:554/live"))
        assertEquals("rtsp://admin:***@192.168.1.254:554/live", WifiCameraUrlParser.redactCredentials(withCreds))

        // Public plain http:// blocked to preserve strict cleartext security policy
        assertTrue(WifiCameraUrlParser.parse("http://example.com/stream").isFailure)
        assertTrue(WifiCameraUrlParser.parse("https://example.com/stream.jpg").isSuccess)
    }
}
