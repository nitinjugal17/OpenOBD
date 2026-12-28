package com.example.openobd.data.fogvision

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.example.openobd.domain.fogvision.FogVisionGpuInfo
import com.example.openobd.domain.fogvision.FogVisionMath
import com.example.openobd.domain.fogvision.FogVisionMountTransform
import com.example.openobd.domain.fogvision.FogVisionParams
import com.example.openobd.domain.fogvision.FogVisionProcSize
import com.example.openobd.domain.fogvision.FogVisionScaleMode
import com.example.openobd.domain.fogvision.FogVisionShaders
import com.example.openobd.domain.fogvision.FogVisionSourceMode
import com.example.openobd.domain.fogvision.FogVisionViewportRect
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Native OpenGL ES 2.0 multi-pass GPU renderer implementing Fog Vision
 * (https://github.com/nsisodiya/fog-vision — MIT License, © 2026 Narendra Sisodiya).
 *
 * Executes every fog dehaze, adaptive contrast, Sobel lane highlight, and Cartoon structure-tensor
 * bilateral/DoG/flow pass directly on the device's internal GPU (Adreno / Mali / PowerVR / etc.).
 * Supports zero-copy CameraX `GL_TEXTURE_EXTERNAL_OES` frames AND static photo/sample Bitmaps.
 */
class FogVisionGlRenderer(
    private val onGpuInfo: (FogVisionGpuInfo) -> Unit,
    private val onSurfaceTextureReady: (SurfaceTexture) -> Unit,
) : GLSurfaceView.Renderer {

    private class GlProgram(
        val id: Int,
        val uniforms: Map<String, Int>,
    )

    private class GlTarget(
        val texId: Int,
        val fboId: Int,
        val width: Int,
        val height: Int,
    )

    private data class SnapshotRequest(
        val callback: (Bitmap?) -> Unit,
    )

    private val mainHandler = Handler(Looper.getMainLooper())

    // Mutable render configuration written from UI thread, read lock-free on GL thread
    @Volatile private var params: FogVisionParams = FogVisionParams.DEFAULT
    @Volatile private var mountTransform: FogVisionMountTransform = FogVisionMountTransform.DEFAULT
    @Volatile private var compareEnabled: Boolean = false
    @Volatile private var splitPosition: Float = 0.5f
    @Volatile private var sourceMode: FogVisionSourceMode = FogVisionSourceMode.SAMPLE_ROAD
    @Volatile private var streamUsesBitmap: Boolean = false
    @Volatile private var cameraBufferWidth: Int = 1280
    @Volatile private var cameraBufferHeight: Int = 720
    @Volatile private var cameraRotationDeg: Int = 0
    @Volatile private var cameraHasTransform: Boolean = false
    @Volatile private var cameraIsMirroring: Boolean = false
    @Volatile private var cameraCropLeft: Float = 0f
    @Volatile private var cameraCropBottom: Float = 0f
    @Volatile private var cameraCropWidth: Float = 1f
    @Volatile private var cameraCropHeight: Float = 1f
    @Volatile private var forceResetAcc: Boolean = true
    @Volatile private var lastLoggedTransformSig: String = ""
    @Volatile private var activeTransformDebug: String = ""

    private val pendingBitmap = AtomicReference<Bitmap?>(null)
    private val cameraFramePending = AtomicBoolean(false)
    private val pendingSnapshot = AtomicReference<SnapshotRequest?>(null)

    // GL handles (GL thread only)
    private var quadBuffer: FloatBuffer? = null
    private var quadVboId: Int = 0
    private var oesTexId: Int = 0
    private var surfaceTexture: SurfaceTexture? = null
    private val texMatrix = FloatArray(16)

    private var rawPhotoTexId: Int = 0
    private var photoWidth: Int = 0
    private var photoHeight: Int = 0
    private var hasPhotoUploaded: Boolean = false

    private var frameTarget: GlTarget? = null
    private var accA: GlTarget? = null
    private var accB: GlTarget? = null
    private var mean: GlTarget? = null
    private var meanT: GlTarget? = null
    private var dev: GlTarget? = null
    private var devT: GlTarget? = null
    private var enh: GlTarget? = null
    private var hA: GlTarget? = null
    private var hB: GlTarget? = null
    private var st: GlTarget? = null
    private var stT: GlTarget? = null
    private var e1: GlTarget? = null
    private var e2: GlTarget? = null

    private var pOes: GlProgram? = null
    private var pBitmapFlip: GlProgram? = null
    private var pAcc: GlProgram? = null
    private var pDown1: GlProgram? = null
    private var pDown2: GlProgram? = null
    private var pBlur: GlProgram? = null
    private var pFinal: GlProgram? = null
    private var pCopy: GlProgram? = null
    private var pSt: GlProgram? = null
    private var pBilat: GlProgram? = null
    private var pDog: GlProgram? = null
    private var pFlow: GlProgram? = null
    private var pToon: GlProgram? = null

    private var glReady: Boolean = false
    private var surfaceW: Int = 1
    private var surfaceH: Int = 1
    private var procSize: FogVisionProcSize? = null
    private var hasValidCameraFrame: Boolean = false

    private var airlightA: Float = -1f
    private var frameNo: Int = 0
    private var airByteBuffer: ByteBuffer? = null
    private var airBytes: ByteArray = ByteArray(0)
    private val airHist = IntArray(256)

    private var gpuRendererName: String = "Unknown GPU"
    private var gpuVendorName: String = ""
    private var gpuGlVersion: String = ""
    private var shaderError: String? = null
    private var fpsCount: Int = 0
    private var fpsWindowStartMs: Long = 0L
    private var lastReportedFps: Int = 0
    private var lastInfoPostMs: Long = 0L

    fun updateParams(newParams: FogVisionParams) {
        params = newParams.normalized()
    }

    fun updateMountTransform(transform: FogVisionMountTransform) {
        val next = transform.normalized()
        if (mountTransform != next) {
            mountTransform = next
            forceResetAcc = true
            airlightA = -1f
            frameNo = 0
        }
    }

    fun updateCompare(enabled: Boolean, split: Float) {
        compareEnabled = enabled
        splitPosition = FogVisionMath.clampSplit(split)
    }

    fun setSourceMode(mode: FogVisionSourceMode, usesBitmapFrames: Boolean = !mode.isLiveOesStream) {
        if (sourceMode != mode || streamUsesBitmap != usesBitmapFrames) {
            sourceMode = mode
            streamUsesBitmap = usesBitmapFrames
            hasValidCameraFrame = false
            hasPhotoUploaded = false
            pendingBitmap.set(null)
            cameraFramePending.set(false)
            forceResetAcc = true
            airlightA = -1f
            frameNo = 0
            if (mode != FogVisionSourceMode.CAMERA) {
                cameraHasTransform = false
                cameraIsMirroring = false
                cameraCropLeft = 0f
                cameraCropBottom = 0f
                cameraCropWidth = 1f
                cameraCropHeight = 1f
                cameraRotationDeg = 0
            }
            activeTransformDebug = ""
            lastLoggedTransformSig = ""
        }
    }

    fun setPhotoBitmap(bitmap: Bitmap) {
        pendingBitmap.set(bitmap)
        forceResetAcc = true
        airlightA = -1f
        frameNo = 0
    }

    /**
     * Pushes a live JPEG frame from an HTTP MJPEG / Snapshot Wi-Fi camera without resetting
     * temporal denoising (`accA`/`accB`), keeping frame-to-frame denoising smooth.
     */
    fun pushLiveStreamBitmap(bitmap: Bitmap) {
        streamUsesBitmap = true
        pendingBitmap.set(bitmap)
    }

    fun updateCameraFrameMetadata(
        width: Int,
        height: Int,
        rotationDegrees: Int,
        hasCameraTransform: Boolean = false,
        isMirroring: Boolean = false,
        cropLeftPx: Int = 0,
        cropTopPx: Int = 0,
        cropRightPx: Int = width,
        cropBottomPx: Int = height,
    ) {
        val safeW = width.coerceAtLeast(8)
        val safeH = height.coerceAtLeast(8)
        cameraBufferWidth = safeW
        cameraBufferHeight = safeH
        cameraRotationDeg = ((rotationDegrees % 360) + 360) % 360
        cameraHasTransform = hasCameraTransform
        cameraIsMirroring = isMirroring
        val cLeft = cropLeftPx.coerceIn(0, safeW - 1)
        val cTop = cropTopPx.coerceIn(0, safeH - 1)
        val cRight = cropRightPx.coerceIn(cLeft + 1, safeW)
        val cBottom = cropBottomPx.coerceIn(cTop + 1, safeH)
        cameraCropLeft = cLeft.toFloat() / safeW.toFloat()
        cameraCropBottom = (safeH - cBottom).toFloat() / safeH.toFloat()
        cameraCropWidth = (cRight - cLeft).toFloat() / safeW.toFloat()
        cameraCropHeight = (cBottom - cTop).toFloat() / safeH.toFloat()
    }

    fun clearLiveFrame() {
        hasValidCameraFrame = false
        hasPhotoUploaded = false
        pendingBitmap.set(null)
        cameraFramePending.set(false)
        forceResetAcc = true
        airlightA = -1f
        frameNo = 0
    }

    fun resetTemporalAccumulation() {
        forceResetAcc = true
        airlightA = -1f
        frameNo = 0
    }

    fun requestSnapshot(callback: (Bitmap?) -> Unit) {
        pendingSnapshot.set(SnapshotRequest(callback))
    }

    /**
     * Releases all GL resources. Call via `glSurfaceView.queueEvent { renderer.releaseGlResources() }`
     * when tearing down the screen, or let `onSurfaceCreated` rebuild after context loss.
     */
    fun releaseGlResources() {
        freeTargets()
        deleteTexture(oesTexId); oesTexId = 0
        deleteTexture(rawPhotoTexId); rawPhotoTexId = 0
        runCatching { surfaceTexture?.release() }
        surfaceTexture = null
        listOfNotNull(
            pOes, pBitmapFlip, pAcc, pDown1, pDown2, pBlur, pFinal,
            pCopy, pSt, pBilat, pDog, pFlow, pToon,
        ).forEach { GLES20.glDeleteProgram(it.id) }
        pOes = null; pBitmapFlip = null; pAcc = null; pDown1 = null; pDown2 = null
        pBlur = null; pFinal = null; pCopy = null; pSt = null; pBilat = null
        pDog = null; pFlow = null; pToon = null
        if (quadVboId != 0) {
            GLES20.glDeleteBuffers(1, intArrayOf(quadVboId), 0)
            quadVboId = 0
        }
        glReady = false
        hasPhotoUploaded = false
        hasValidCameraFrame = false
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // Fresh EGL context — clear stale handles without deleting invalid old-context IDs
        clearHandlesAfterContextReset()

        gpuRendererName = GLES20.glGetString(GLES20.GL_RENDERER).orEmpty().ifBlank { "Internal GPU" }
        gpuVendorName = GLES20.glGetString(GLES20.GL_VENDOR).orEmpty()
        gpuGlVersion = GLES20.glGetString(GLES20.GL_VERSION).orEmpty()
        shaderError = null
        fpsCount = 0
        fpsWindowStartMs = SystemClock.elapsedRealtime()
        lastInfoPostMs = 0L

        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 1)

        try {
            setupQuad()
            pOes = createProgram(FogVisionShaders.FS_OES_TO_2D)
            pBitmapFlip = createProgram(FogVisionShaders.FS_BITMAP_FLIP_Y)
            pAcc = createProgram(FogVisionShaders.FS_ACC)
            pDown1 = createProgram(FogVisionShaders.FS_DOWN1)
            pDown2 = createProgram(FogVisionShaders.FS_DOWN2)
            pBlur = createProgram(FogVisionShaders.FS_BLUR)
            pFinal = createProgram(FogVisionShaders.FS_FINAL)
            pCopy = createProgram(FogVisionShaders.FS_COPY)
            pSt = createProgram(FogVisionShaders.FS_ST)
            pBilat = createProgram(FogVisionShaders.FS_BILAT)
            pDog = createProgram(FogVisionShaders.FS_DOG)
            pFlow = createProgram(FogVisionShaders.FS_FLOW)
            pToon = createProgram(FogVisionShaders.FS_TOON)

            oesTexId = createExternalOesTexture()
            val stObj = SurfaceTexture(oesTexId).apply {
                setOnFrameAvailableListener {
                    cameraFramePending.set(true)
                }
            }
            surfaceTexture = stObj
            rawPhotoTexId = createTex2d(0, 0)
            glReady = true
            mainHandler.post { onSurfaceTextureReady(stObj) }
        } catch (t: Throwable) {
            glReady = false
            shaderError = t.message ?: t.javaClass.simpleName
        }
        postGpuInfo(force = true)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceW = width.coerceAtLeast(1)
        surfaceH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, surfaceW, surfaceH)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, surfaceW, surfaceH)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        if (!glReady) {
            pendingSnapshot.getAndSet(null)?.let { req -> mainHandler.post { req.callback(null) } }
            return
        }

        val frameUpdated = ingestSourceFrame()
        val activeSize = procSize ?: return
        val frameT = frameTarget ?: return
        val expectingOes = sourceMode.isLiveOesStream && !streamUsesBitmap
        if (expectingOes && !hasValidCameraFrame) {
            return
        }
        if (!expectingOes && !hasPhotoUploaded) {
            return
        }

        val p = params
        val w = activeSize.width
        val h = activeSize.height
        val sw = activeSize.smallWidth
        val sh = activeSize.smallHeight
        val hw = activeSize.halfWidth
        val hh = activeSize.halfHeight

        val accAObj = accA ?: return
        val accBObj = accB ?: return
        val meanObj = mean ?: return
        val meanTObj = meanT ?: return
        val devObj = dev ?: return
        val devTObj = devT ?: return
        val enhObj = enh ?: return

        // Rebind quad VBO explicitly each frame for driver safety
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVboId)
        GLES20.glEnableVertexAttribArray(0)
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0)

        // 1. Temporal denoise ping-pong
        val prAcc = pAcc ?: return
        GLES20.glUseProgram(prAcc.id)
        bindTarget(accBObj)
        bindTex2d(0, frameT.texId, prAcc.u("uFrame"))
        bindTex2d(1, accAObj.texId, prAcc.u("uPrev"))
        val isLiveSource = sourceMode.isLiveOesStream
        val k = if (forceResetAcc || (!isLiveSource && !frameUpdated)) 1f else (1f - p.nr)
        GLES20.glUniform1f(prAcc.u("uK"), k.coerceIn(0.05f, 1f))
        drawQuad()
        val temp = accA
        accA = accB
        accB = temp
        val currentAcc = accA ?: return
        forceResetAcc = false

        // 2. Local dark channel + mean luminance at 1/8 res, blurred
        val prDown1 = pDown1 ?: return
        GLES20.glUseProgram(prDown1.id)
        bindTarget(meanObj)
        bindTex2d(0, currentAcc.texId, prDown1.u("uSrc"))
        GLES20.glUniform2f(prDown1.u("uTs"), 1f / w, 1f / h)
        drawQuad()
        blur2(meanObj, meanTObj, passes = 2)

        // 3. Local mean absolute deviation at 1/8 res, blurred
        val prDown2 = pDown2 ?: return
        GLES20.glUseProgram(prDown2.id)
        bindTarget(devObj)
        bindTex2d(0, currentAcc.texId, prDown2.u("uSrc"))
        bindTex2d(1, meanObj.texId, prDown2.u("uMean"))
        GLES20.glUniform2f(prDown2.u("uTs"), 1f / w, 1f / h)
        drawQuad()
        blur2(devObj, devTObj, passes = 2)

        // 4. Airlight 99.5th percentile estimation (every 6 frames on tiny 1/8 buffer)
        if (airlightA < 0f || frameNo % 6 == 0) {
            estimateAirlight(meanObj, sw, sh)
        }
        frameNo++

        // 5. Final dehaze shader
        val useToon = p.isToonEnabled
        val prFinal = pFinal ?: return
        val scaleMode = mountTransform.scaleMode
        val viewport = if (scaleMode == FogVisionScaleMode.FILL) {
            FogVisionViewportRect(0, 0, surfaceW, surfaceH)
        } else {
            FogVisionMath.computeContainedRect(surfaceW, surfaceH, w, h)
        }
        val outUv = if (scaleMode == FogVisionScaleMode.FILL) {
            FogVisionMath.computeCoverUvTransform(surfaceW, surfaceH, w, h)
        } else {
            floatArrayOf(1f, 1f, 0f, 0f)
        }
        val divLineW = FogVisionMath.computeDividerLineWidth(surfaceW, surfaceH, w, h, scaleMode)

        GLES20.glUseProgram(prFinal.id)
        if (useToon) {
            bindTarget(enhObj)
            GLES20.glUniform4f(prFinal.u("uOutUv"), 1f, 1f, 0f, 0f)
        } else {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(viewport.x, viewport.y, viewport.width, viewport.height)
            GLES20.glUniform4f(prFinal.u("uOutUv"), outUv[0], outUv[1], outUv[2], outUv[3])
        }
        bindTex2d(0, currentAcc.texId, prFinal.u("uAcc"))
        bindTex2d(1, frameT.texId, prFinal.u("uRaw"))
        bindTex2d(2, meanObj.texId, prFinal.u("uMean"))
        bindTex2d(3, devObj.texId, prFinal.u("uDev"))
        GLES20.glUniform2f(prFinal.u("uTs"), 1f / w, 1f / h)
        GLES20.glUniform1f(prFinal.u("uA"), airlightA.coerceAtLeast(FogVisionMath.MIN_AIRLIGHT))
        GLES20.glUniform1f(prFinal.u("p_omega"), p.omega)
        GLES20.glUniform1f(prFinal.u("p_cgain"), p.cgain)
        GLES20.glUniform1f(prFinal.u("p_flat"), p.flat)
        GLES20.glUniform1f(prFinal.u("p_expo"), p.expo)
        GLES20.glUniform1f(prFinal.u("p_gam"), p.gam)
        GLES20.glUniform1f(prFinal.u("p_dn"), p.dn)
        GLES20.glUniform1f(prFinal.u("p_edge"), if (useToon) 0f else p.edge)
        GLES20.glUniform1f(prFinal.u("p_mono"), p.mono)
        GLES20.glUniform1f(prFinal.u("uCompare"), if (compareEnabled && !useToon) 1f else 0f)
        GLES20.glUniform1f(prFinal.u("uSplit"), splitPosition)
        GLES20.glUniform1f(prFinal.u("uLineW"), divLineW)
        drawQuad()

        // 6. Optional Cartoon abstraction pipeline (1/2 resolution)
        if (useToon) {
            renderToon(p, enhObj, frameT, hw, hh, viewport, outUv, divLineW)
        }

        // Optional one-tap snapshot capture of processed GPU viewport
        val snapReq = pendingSnapshot.getAndSet(null)
        if (snapReq != null) {
            val bmp = readViewportBitmap(viewport.x, viewport.y, viewport.width, viewport.height)
            mainHandler.post { snapReq.callback(bmp) }
        }

        // Update FPS & throttled GPU telemetry readout (~1 Hz)
        fpsCount++
        val now = SystemClock.elapsedRealtime()
        val elapsed = now - fpsWindowStartMs
        if (elapsed >= 1000L) {
            lastReportedFps = ((fpsCount * 1000.0) / elapsed.coerceAtLeast(1L)).toInt()
            fpsCount = 0
            fpsWindowStartMs = now
            postGpuInfo(force = true)
        } else if (now - lastInfoPostMs >= 1000L) {
            postGpuInfo(force = false)
        }
    }

    private fun ingestSourceFrame(): Boolean {
        val mount = mountTransform
        if (sourceMode.isLiveOesStream && !streamUsesBitmap) {
            val stObj = surfaceTexture ?: return false
            val updated = cameraFramePending.getAndSet(false)
            if (updated) {
                runCatching {
                    stObj.updateTexImage()
                    stObj.getTransformMatrix(texMatrix)
                    hasValidCameraFrame = true
                }
            }
            if (!hasValidCameraFrame) return false

            val effectiveRotDeg = FogVisionMath.resolveEffectiveOesRotationDeg(
                sourceRotationDeg = cameraRotationDeg,
                hasCameraTransform = cameraHasTransform,
                texMatrix = texMatrix,
                mount = mount,
            )
            // Effective mirrorH: CameraX front-camera base mirror XOR user mount toggle.
            val effectiveMirrorH = cameraIsMirroring xor mount.mirrorH
            // Net axis swap must XOR our shader rotation with any 90°/270° rotation already in uTexMatrix,
            // otherwise e.g. MediaTek's [0,-1;-1,0] cancelled by effRot=270° wrongly allocates 3:4 instead of 4:3!
            val swap = FogVisionMath.shouldSwapOesDimensions(effectiveRotDeg, texMatrix)
            val cropPxW = (cameraBufferWidth * cameraCropWidth).toInt().coerceAtLeast(8)
            val cropPxH = (cameraBufferHeight * cameraCropHeight).toInt().coerceAtLeast(8)
            val uprightW = if (swap) cropPxH else cropPxW
            val uprightH = if (swap) cropPxW else cropPxH
            ensureBuffersFor(uprightW, uprightH)

            val matRot = FogVisionMath.extractOesMatrixRotationDeg(texMatrix)
            val sig = String.format(
                Locale.US,
                "%s buf=%dx%d crop=%.2f,%.2f,%.2f,%.2f srcRot=%d matRot=%d hasTx=%s mir=%s->%s flip=%s effRot=%d m=[%.2f,%.2f,%.2f,%.2f]",
                sourceMode.id,
                cameraBufferWidth,
                cameraBufferHeight,
                cameraCropLeft,
                cameraCropBottom,
                cameraCropWidth,
                cameraCropHeight,
                cameraRotationDeg,
                matRot,
                cameraHasTransform,
                cameraIsMirroring,
                effectiveMirrorH,
                mount.flipV,
                effectiveRotDeg,
                texMatrix[0],
                texMatrix[1],
                texMatrix[4],
                texMatrix[5],
            )
            if (sig != lastLoggedTransformSig) {
                lastLoggedTransformSig = sig
                activeTransformDebug = sig
                Log.i("FogVision", "OES transform: $sig")
                postGpuInfo(force = true)
            }

            val prOes = pOes ?: return false
            val target = frameTarget ?: return false
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVboId)
            GLES20.glEnableVertexAttribArray(0)
            GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0)
            GLES20.glUseProgram(prOes.id)
            bindTarget(target)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
            GLES20.glUniform1i(prOes.u("uOes"), 0)
            GLES20.glUniformMatrix4fv(prOes.u("uTexMatrix"), 1, false, texMatrix, 0)
            val rad = Math.toRadians(effectiveRotDeg.toDouble()).toFloat()
            GLES20.glUniform1f(prOes.u("uRotateRad"), rad)
            GLES20.glUniform1f(prOes.u("uMirrorH"), if (effectiveMirrorH) 1f else 0f)
            GLES20.glUniform1f(prOes.u("uFlipV"), if (mount.flipV) 1f else 0f)
            GLES20.glUniform4f(
                prOes.u("uCropRect"),
                cameraCropLeft,
                cameraCropBottom,
                cameraCropWidth,
                cameraCropHeight,
            )
            drawQuad()
            return updated
        } else {
            val newBmp = pendingBitmap.getAndSet(null)
            if (newBmp != null && !newBmp.isRecycled) {
                photoWidth = newBmp.width.coerceAtLeast(8)
                photoHeight = newBmp.height.coerceAtLeast(8)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, rawPhotoTexId)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, newBmp, 0)
                hasPhotoUploaded = true
            }
            if (!hasPhotoUploaded) return false

            val effectiveRotDeg = FogVisionMath.normalizeQuarterTurn(mount.rotationOffsetDeg)
            val swap = effectiveRotDeg == 90 || effectiveRotDeg == 270
            val uprightW = if (swap) photoHeight else photoWidth
            val uprightH = if (swap) photoWidth else photoHeight
            ensureBuffersFor(uprightW, uprightH)

            val prFlip = pBitmapFlip ?: return false
            val target = frameTarget ?: return false
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVboId)
            GLES20.glEnableVertexAttribArray(0)
            GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0)
            GLES20.glUseProgram(prFlip.id)
            bindTarget(target)
            bindTex2d(0, rawPhotoTexId, prFlip.u("uSrc"))
            GLES20.glUniform1f(prFlip.u("uRotateRad"), Math.toRadians(effectiveRotDeg.toDouble()).toFloat())
            GLES20.glUniform1f(prFlip.u("uMirrorH"), if (mount.mirrorH) 1f else 0f)
            GLES20.glUniform1f(prFlip.u("uFlipV"), if (mount.flipV) 1f else 0f)
            drawQuad()
            return newBmp != null
        }
    }

    private fun renderToon(
        p: FogVisionParams,
        enhObj: GlTarget,
        rawFrameObj: GlTarget,
        hw: Int,
        hh: Int,
        viewport: FogVisionViewportRect,
        outUv: FloatArray,
        divLineW: Float,
    ) {
        val hAObj = hA ?: return
        val hBObj = hB ?: return
        val stObj = st ?: return
        val stTObj = stT ?: return
        val e1Obj = e1 ?: return
        val e2Obj = e2 ?: return
        val prCopy = pCopy ?: return
        val prSt = pSt ?: return
        val prBilat = pBilat ?: return
        val prDog = pDog ?: return
        val prFlow = pFlow ?: return
        val prToon = pToon ?: return

        // Half-res copy of dehazed image
        GLES20.glUseProgram(prCopy.id)
        bindTarget(hAObj)
        bindTex2d(0, enhObj.texId, prCopy.u("uSrc"))
        drawQuad()

        // Structure tensor + 1× Gaussian blur
        GLES20.glUseProgram(prSt.id)
        bindTarget(stObj)
        bindTex2d(0, hAObj.texId, prSt.u("uSrc"))
        GLES20.glUniform2f(prSt.u("uTs"), 1f / hw, 1f / hh)
        drawQuad()
        blur2(stObj, stTObj, passes = 1)

        // 3× orientation-aligned separable bilateral filter
        GLES20.glUseProgram(prBilat.id)
        GLES20.glUniform2f(prBilat.u("uTs"), 1f / hw, 1f / hh)
        GLES20.glUniform1f(prBilat.u("uSr"), 0.03f + 0.22f * p.abst)
        repeat(3) {
            bindTarget(hBObj)
            bindTex2d(0, hAObj.texId, prBilat.u("uSrc"))
            bindTex2d(1, stObj.texId, prBilat.u("uST"))
            GLES20.glUniform1f(prBilat.u("uAlong"), 0f)
            drawQuad()

            bindTarget(hAObj)
            bindTex2d(0, hBObj.texId, prBilat.u("uSrc"))
            bindTex2d(1, stObj.texId, prBilat.u("uST"))
            GLES20.glUniform1f(prBilat.u("uAlong"), 1f)
            drawQuad()
        }

        // DoG outlines + bright-ridge lane detector -> flow line integral
        GLES20.glUseProgram(prDog.id)
        bindTarget(e1Obj)
        bindTex2d(0, hAObj.texId, prDog.u("uSrc"))
        bindTex2d(1, stObj.texId, prDog.u("uST"))
        GLES20.glUniform2f(prDog.u("uTs"), 1f / hw, 1f / hh)
        drawQuad()

        GLES20.glUseProgram(prFlow.id)
        bindTarget(e2Obj)
        bindTex2d(0, e1Obj.texId, prFlow.u("uSrc"))
        bindTex2d(1, stObj.texId, prFlow.u("uST"))
        GLES20.glUniform2f(prFlow.u("uTs"), 1f / hw, 1f / hh)
        drawQuad()

        // Cel-shaded final composite to screen
        GLES20.glUseProgram(prToon.id)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(viewport.x, viewport.y, viewport.width, viewport.height)
        bindTex2d(0, hAObj.texId, prToon.u("uBase"))
        bindTex2d(1, e2Obj.texId, prToon.u("uEdge"))
        bindTex2d(2, rawFrameObj.texId, prToon.u("uRaw"))
        GLES20.glUniform1f(prToon.u("p_levels"), p.levels.coerceAtLeast(2f))
        GLES20.glUniform1f(prToon.u("p_ink"), p.ink)
        GLES20.glUniform1f(prToon.u("p_edge"), p.edge)
        GLES20.glUniform1f(prToon.u("p_mono"), p.mono)
        GLES20.glUniform1f(prToon.u("uCompare"), if (compareEnabled) 1f else 0f)
        GLES20.glUniform1f(prToon.u("uSplit"), splitPosition)
        GLES20.glUniform1f(prToon.u("uLineW"), divLineW)
        GLES20.glUniform4f(prToon.u("uOutUv"), outUv[0], outUv[1], outUv[2], outUv[3])
        drawQuad()
    }

    private fun blur2(target: GlTarget, tmp: GlTarget, passes: Int) {
        val prBlur = pBlur ?: return
        GLES20.glUseProgram(prBlur.id)
        repeat(passes) {
            bindTarget(tmp)
            bindTex2d(0, target.texId, prBlur.u("uSrc"))
            GLES20.glUniform2f(prBlur.u("uDir"), 1f / target.width, 0f)
            drawQuad()

            bindTarget(target)
            bindTex2d(0, tmp.texId, prBlur.u("uSrc"))
            GLES20.glUniform2f(prBlur.u("uDir"), 0f, 1f / target.height)
            drawQuad()
        }
    }

    private fun estimateAirlight(meanTarget: GlTarget, sw: Int, sh: Int) {
        val total = sw * sh
        val byteCount = total * 4
        var buf = airByteBuffer
        if (buf == null || buf.capacity() < byteCount) {
            buf = ByteBuffer.allocateDirect(byteCount).order(ByteOrder.nativeOrder())
            airByteBuffer = buf
            airBytes = ByteArray(byteCount)
        }
        buf.position(0)
        bindTarget(meanTarget)
        GLES20.glReadPixels(0, 0, sw, sh, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        buf.position(0)
        buf.get(airBytes, 0, byteCount)
        airHist.fill(0)
        var i = 0
        while (i < total) {
            val g = airBytes[i * 4 + 1].toInt() and 0xFF
            airHist[g]++
            i++
        }
        airlightA = FogVisionMath.estimateAirlightFromHistogram(airHist, total, airlightA)
    }

    private fun readViewportBitmap(x: Int, y: Int, w: Int, h: Int): Bitmap? {
        if (w <= 0 || h <= 0) return null
        return runCatching {
            val byteSize = w * h * 4
            val buf = ByteBuffer.allocateDirect(byteSize).order(ByteOrder.nativeOrder())
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glReadPixels(x, y, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
            buf.rewind()
            val pixels = IntArray(w * h)
            val flipped = IntArray(w * h)
            buf.asIntBuffer().get(pixels)
            // GL RGBA bytes (little-endian int ABGR) -> Bitmap ARGB_8888 + vertical flip
            for (row in 0 until h) {
                val srcRow = (h - 1 - row) * w
                val dstRow = row * w
                for (col in 0 until w) {
                    val abgr = pixels[srcRow + col]
                    val r = abgr and 0xFF
                    val g = (abgr ushr 8) and 0xFF
                    val b = (abgr ushr 16) and 0xFF
                    val a = (abgr ushr 24) and 0xFF
                    flipped[dstRow + col] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            Bitmap.createBitmap(flipped, w, h, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }

    private fun ensureBuffersFor(srcW: Int, srcH: Int) {
        val next = FogVisionMath.computeCappedSize(srcW, srcH, FogVisionMath.MAX_LONG_SIDE)
        if (procSize == next && frameTarget != null) return
        freeTargets()
        procSize = next
        frameTarget = createTarget(next.width, next.height)
        accA = createTarget(next.width, next.height)
        accB = createTarget(next.width, next.height)
        mean = createTarget(next.smallWidth, next.smallHeight)
        meanT = createTarget(next.smallWidth, next.smallHeight)
        dev = createTarget(next.smallWidth, next.smallHeight)
        devT = createTarget(next.smallWidth, next.smallHeight)
        enh = createTarget(next.width, next.height)
        hA = createTarget(next.halfWidth, next.halfHeight)
        hB = createTarget(next.halfWidth, next.halfHeight)
        st = createTarget(next.halfWidth, next.halfHeight)
        stT = createTarget(next.halfWidth, next.halfHeight)
        e1 = createTarget(next.halfWidth, next.halfHeight)
        e2 = createTarget(next.halfWidth, next.halfHeight)
        forceResetAcc = true
        airlightA = -1f
        frameNo = 0
        postGpuInfo(force = true)
    }

    private fun setupQuad() {
        val coords = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val fb = ByteBuffer.allocateDirect(coords.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(coords)
        fb.position(0)
        quadBuffer = fb
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        quadVboId = ids[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVboId)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, coords.size * 4, fb, GLES20.GL_STATIC_DRAW)
        GLES20.glEnableVertexAttribArray(0)
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0)
    }

    private fun createProgram(fragmentSrc: String): GlProgram {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, FogVisionShaders.VS_QUAD)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glBindAttribLocation(prog, 0, "p")
        GLES20.glLinkProgram(prog)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        val status = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(prog)
            GLES20.glDeleteProgram(prog)
            throw IllegalStateException("Program link error: $log")
        }
        val countArr = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_ACTIVE_UNIFORMS, countArr, 0)
        val uniforms = mutableMapOf<String, Int>()
        val lenArr = IntArray(1)
        val sizeArr = IntArray(1)
        val typeArr = IntArray(1)
        val nameBuf = ByteArray(64)
        for (i in 0 until countArr[0]) {
            GLES20.glGetActiveUniform(prog, i, nameBuf.size, lenArr, 0, sizeArr, 0, typeArr, 0, nameBuf, 0)
            val name = String(nameBuf, 0, lenArr[0])
            uniforms[name] = GLES20.glGetUniformLocation(prog, name)
        }
        return GlProgram(prog, uniforms)
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("Shader compile error: $log")
        }
        return shader
    }

    private fun createTex2d(width: Int, height: Int): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        if (width > 0 && height > 0) {
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        }
        return id
    }

    private fun createExternalOesTexture(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, id)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return id
    }

    private fun createTarget(width: Int, height: Int): GlTarget {
        val texId = createTex2d(width, height)
        val fbos = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        val fboId = fbos[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, texId, 0)
        return GlTarget(texId, fboId, width, height)
    }

    private fun bindTarget(target: GlTarget) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target.fboId)
        GLES20.glViewport(0, 0, target.width, target.height)
    }

    private fun bindTex2d(unit: Int, texId: Int, loc: Int) {
        if (loc < 0) return
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glUniform1i(loc, unit)
    }

    private fun drawQuad() {
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun GlProgram.u(name: String): Int = uniforms[name] ?: -1

    private fun freeTargets() {
        listOfNotNull(frameTarget, accA, accB, mean, meanT, dev, devT, enh, hA, hB, st, stT, e1, e2).forEach { t ->
            deleteTexture(t.texId)
            GLES20.glDeleteFramebuffers(1, intArrayOf(t.fboId), 0)
        }
        frameTarget = null; accA = null; accB = null; mean = null; meanT = null
        dev = null; devT = null; enh = null; hA = null; hB = null
        st = null; stT = null; e1 = null; e2 = null
        procSize = null
    }

    private fun clearHandlesAfterContextReset() {
        frameTarget = null; accA = null; accB = null; mean = null; meanT = null
        dev = null; devT = null; enh = null; hA = null; hB = null
        st = null; stT = null; e1 = null; e2 = null
        procSize = null
        oesTexId = 0
        rawPhotoTexId = 0
        quadVboId = 0
        surfaceTexture = null
        hasPhotoUploaded = false
        hasValidCameraFrame = false
        glReady = false
    }

    private fun deleteTexture(id: Int) {
        if (id != 0) GLES20.glDeleteTextures(1, intArrayOf(id), 0)
    }

    private fun postGpuInfo(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastInfoPostMs < 1000L) return
        lastInfoPostMs = now
        val sz = procSize
        val info = FogVisionGpuInfo(
            renderer = gpuRendererName,
            vendor = gpuVendorName,
            glVersion = gpuGlVersion,
            fps = lastReportedFps,
            procWidth = sz?.width ?: 0,
            procHeight = sz?.height ?: 0,
            airlightA = airlightA,
            isHardwareAccelerated = !FogVisionMath.isSoftwareRenderer(gpuRendererName),
            shaderError = shaderError,
            activeTransformDebug = activeTransformDebug,
        )
        mainHandler.post { onGpuInfo(info) }
    }
}
