package com.example.openobd.ui.fogvision

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.SurfaceTexture
import android.hardware.display.DisplayManager
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Build
import android.provider.Settings
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.openobd.data.fogvision.FogVisionCameraCatalog
import com.example.openobd.data.fogvision.FogVisionGlRenderer
import com.example.openobd.data.fogvision.UsbUvcCameraSession
import com.example.openobd.data.fogvision.WifiMjpegStreamClient
import com.example.openobd.data.fogvision.WifiRtspPlayerSession
import com.example.openobd.domain.fogvision.FogVisionCameraChoice
import com.example.openobd.domain.fogvision.FogVisionConfig
import com.example.openobd.domain.fogvision.FogVisionGpuInfo
import com.example.openobd.domain.fogvision.FogVisionMath
import com.example.openobd.domain.fogvision.FogVisionMountTransform
import com.example.openobd.domain.fogvision.FogVisionParams
import com.example.openobd.domain.fogvision.FogVisionPreset
import com.example.openobd.domain.fogvision.FogVisionScaleMode
import com.example.openobd.domain.fogvision.FogVisionSourceMode
import com.example.openobd.domain.fogvision.UsbCameraDeviceInfo
import com.example.openobd.domain.fogvision.UsbStreamModeOption
import com.example.openobd.domain.fogvision.WifiCameraProfile
import com.example.openobd.domain.fogvision.WifiCameraStreamType
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val FogAmber = Color(0xFFFFB300)
private val FogAmberDim = Color(0xFFA86F00)
private val FogPanel = Color(0xE6121216)

/**
 * Full-screen native internal-GPU Fog Vision overlay powered by OpenGL ES 2.0/3.0 GLSL shaders.
 * Ported offline from https://github.com/nsisodiya/fog-vision (MIT License, © 2026 Narendra Sisodiya).
 *
 * Supports:
 * - Built-in & OS-exposed Camera2 lenses (Back / Front / Aux / External USB HAL) with live display rotation tracking
 * - Direct USB OTG UVC cameras (`droiduvc` libuvc, 16 KB aligned, zero-copy `GL_TEXTURE_EXTERNAL_OES`)
 * - Wi-Fi / Dashcam / IP cameras (`rtsp://` via Media3, `http://` private-LAN MJPEG & Snapshot, `https://`)
 * - Dashboard mounting controls (`Auto`, `+90°/180°/270°`, `Mirror H`, `Flip V`, `Fit/Fill`)
 */
@Composable
fun FogVisionScreen(
    config: FogVisionConfig,
    liveSpeedKmh: Double?,
    safePaceLimitKmh: Int?,
    liveRpm: Double?,
    isObdConnected: Boolean,
    isFullScreen: Boolean,
    onSelectPreset: (FogVisionPreset) -> Unit,
    onUpdateParam: (String, Float) -> Unit,
    onUpdateSplit: (Float) -> Unit,
    onToggleObdHud: () -> Unit,
    onResetParams: () -> Unit,
    onUpdateMount: (FogVisionMountTransform) -> Unit = {},
    onSelectCameraId: (String?) -> Unit = {},
    onSaveWifiCamera: (WifiCameraProfile) -> Unit = {},
    onDeleteWifiCamera: (String) -> Unit = {},
    onSelectWifiCamera: (String?) -> Unit = {},
    onToggleFullScreen: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val splitTapGuardPx = with(LocalDensity.current) { 24.dp.toPx() }

    var sourceMode by remember { mutableStateOf(FogVisionSourceMode.SAMPLE_ROAD) }
    var compareEnabled by remember { mutableStateOf(false) }
    var splitPos by remember(config.split) { mutableFloatStateOf(config.split) }
    var uiVisible by remember { mutableStateOf(true) }
    var showMountBar by remember { mutableStateOf(false) }
    var showInputDialog by remember { mutableStateOf(false) }
    var showTunePanel by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showSafetyBanner by remember { mutableStateOf(true) }
    var gpuInfo by remember { mutableStateOf(FogVisionGpuInfo()) }
    var activeSurfaceTexture by remember { mutableStateOf<SurfaceTexture?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var streamStatus by remember { mutableStateOf<String?>(null) }
    var customPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }
    var isCapturingSnapshot by remember { mutableStateOf(false) }
    var retryNonce by remember { mutableIntStateOf(0) }

    // Built-in Camera2 lens enumeration & live display rotation tracking
    val builtInCameras = remember(context) { FogVisionCameraCatalog.listCameras(context) }
    var displayRotation by remember { mutableIntStateOf(readCurrentDisplayRotation(context)) }
    var activePreviewRef by remember { mutableStateOf<Preview?>(null) }

    // USB UVC state
    var usbCameras by remember { mutableStateOf<List<UsbCameraDeviceInfo>>(emptyList()) }
    var selectedUsbDeviceName by remember { mutableStateOf<String?>(null) }
    var activeUsbModes by remember { mutableStateOf<List<UsbStreamModeOption>>(emptyList()) }
    var selectedUsbMode by remember { mutableStateOf<UsbStreamModeOption?>(null) }
    var pendingUsbConnectName by remember { mutableStateOf<String?>(null) }

    // Wi-Fi active profile
    val activeWifiProfile = remember(config.savedWifiCameras, config.lastWifiCameraId) {
        config.savedWifiCameras.firstOrNull { it.id == config.lastWifiCameraId }
            ?: config.savedWifiCameras.firstOrNull()
    }
    val wifiUsesBitmap = sourceMode == FogVisionSourceMode.WIFI_CAMERA &&
        activeWifiProfile != null &&
        activeWifiProfile.resolvedStreamType != WifiCameraStreamType.RTSP

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var cameraPermissionDenied by remember { mutableStateOf(false) }

    val renderer = remember {
        FogVisionGlRenderer(
            onGpuInfo = { info -> gpuInfo = info },
            onSurfaceTextureReady = { st -> activeSurfaceTexture = st },
        )
    }

    val uvcSession = remember(context) {
        UsbUvcCameraSession(
            context = context,
            onDevicesChanged = { list ->
                usbCameras = list
                if (selectedUsbDeviceName != null && list.none { it.deviceName == selectedUsbDeviceName }) {
                    selectedUsbDeviceName = list.firstOrNull()?.deviceName
                    activeUsbModes = emptyList()
                    selectedUsbMode = null
                }
            },
            onPermissionResult = { info, granted ->
                if (granted && info != null) {
                    selectedUsbDeviceName = info.deviceName
                    pendingUsbConnectName = null
                    sourceMode = FogVisionSourceMode.USB_UVC
                    cameraError = null
                    retryNonce++
                } else if (!granted && pendingUsbConnectName != null) {
                    pendingUsbConnectName = null
                    cameraError = "USB camera permission was denied. Tap USB Cam → Allow to retry."
                }
            },
        )
    }

    // Track Display rotation even across 90° ↔ 270° (reverse-landscape 180° flips!)
    DisposableEffect(context) {
        val dm = context.getSystemService(DisplayManager::class.java)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                val rot = readCurrentDisplayRotation(context)
                if (rot != displayRotation) {
                    displayRotation = rot
                    activePreviewRef?.targetRotation = rot
                }
            }
        }
        dm?.registerDisplayListener(listener, null)
        uvcSession.register()
        onDispose {
            dm?.unregisterDisplayListener(listener)
            uvcSession.unregister()
        }
    }

    // Keep screen awake while Fog Vision is open (dashboard mount)
    DisposableEffect(context) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            runCatching {
                val view = glViewRef
                if (view != null) {
                    view.queueEvent { renderer.releaseGlResources() }
                }
            }
        }
    }

    // Sync shader params, mount transform & compare state to GPU lock-free
    LaunchedEffect(config.params) {
        renderer.updateParams(config.params)
    }
    LaunchedEffect(config.mountTransform) {
        renderer.updateMountTransform(config.mountTransform)
    }
    LaunchedEffect(compareEnabled, splitPos) {
        renderer.updateCompare(compareEnabled, splitPos)
    }
    LaunchedEffect(sourceMode, wifiUsesBitmap) {
        renderer.setSourceMode(sourceMode, usesBitmapFrames = !sourceMode.isLiveOesStream || wifiUsesBitmap)
        cameraError = null
        streamStatus = null
    }

    // Load offline bundled sample photos or user-selected photo onto GPU
    LaunchedEffect(sourceMode, customPhotoUri) {
        if (sourceMode.isLiveOesStream) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            try {
                when (sourceMode) {
                    FogVisionSourceMode.SAMPLE_ROAD ->
                        decodeCappedResource(context, R.drawable.fog_vision_sample_road)
                    FogVisionSourceMode.SAMPLE_WINDSCREEN ->
                        decodeCappedResource(context, R.drawable.fog_vision_sample_windscreen)
                    FogVisionSourceMode.CUSTOM_PHOTO ->
                        customPhotoUri?.let { decodeCappedUri(context, it) }
                    else -> null
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
        }
        if (loaded != null) {
            renderer.setPhotoBitmap(loaded)
        } else if (sourceMode == FogVisionSourceMode.CUSTOM_PHOTO) {
            Toast.makeText(context, "Could not decode photo — showing sample road.", Toast.LENGTH_SHORT).show()
            sourceMode = FogVisionSourceMode.SAMPLE_ROAD
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        cameraPermissionDenied = !granted
        if (granted) {
            sourceMode = FogVisionSourceMode.CAMERA
            cameraError = null
        } else {
            Toast.makeText(context, "Camera permission denied — using offline fog sample.", Toast.LENGTH_SHORT).show()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri != null) {
            customPhotoUri = uri
            sourceMode = FogVisionSourceMode.CUSTOM_PHOTO
        }
    }

    // ── Source 1: Built-in & OS-External Camera2 via CameraX ─────────────────
    DisposableEffect(
        sourceMode,
        hasCameraPermission,
        activeSurfaceTexture,
        config.preferredCameraId,
        lifecycleOwner,
        retryNonce,
    ) {
        val st = activeSurfaceTexture
        if (sourceMode != FogVisionSourceMode.CAMERA || !hasCameraPermission || st == null) {
            return@DisposableEffect onDispose {}
        }
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var boundProvider: ProcessCameraProvider? = null
        var boundCamera: androidx.camera.core.Camera? = null
        var providedSurface: Surface? = null
        var disposed = false

        providerFuture.addListener(
            {
                if (disposed) return@addListener
                runCatching {
                    val provider = providerFuture.get()
                    boundProvider = provider
                    val rot = readCurrentDisplayRotation(context)
                    displayRotation = rot
                    val preview = Preview.Builder()
                        .setTargetRotation(rot)
                        .build()
                    activePreviewRef = preview

                    val selector = selectCameraSelector(provider, builtInCameras, config.preferredCameraId)
                    val chosenInfo = builtInCameras.firstOrNull { it.id == config.preferredCameraId }
                        ?: builtInCameras.firstOrNull()

                    preview.setSurfaceProvider(mainExecutor) { request ->
                        val res = request.resolution
                        st.setDefaultBufferSize(res.width, res.height)
                        // Seed initial rotation using public boundCamera.cameraInfo (no RestrictedApi)
                        val initialRot = runCatching {
                            boundCamera?.cameraInfo?.getSensorRotationDegrees(readCurrentDisplayRotation(context))
                        }.getOrNull() ?: chosenInfo?.sensorOrientationDeg ?: 0
                        renderer.updateCameraFrameMetadata(
                            width = res.width,
                            height = res.height,
                            rotationDegrees = initialRot,
                            hasCameraTransform = false,
                            isMirroring = chosenInfo?.isFront == true,
                        )
                        request.setTransformationInfoListener(mainExecutor) { info ->
                            val cr = info.cropRect
                            renderer.updateCameraFrameMetadata(
                                width = res.width,
                                height = res.height,
                                rotationDegrees = info.rotationDegrees,
                                hasCameraTransform = info.hasCameraTransform(),
                                isMirroring = info.isMirroring,
                                cropLeftPx = cr.left,
                                cropTopPx = cr.top,
                                cropRightPx = cr.right,
                                cropBottomPx = cr.bottom,
                            )
                        }
                        val surf = Surface(st)
                        providedSurface?.release()
                        providedSurface = surf
                        request.provideSurface(surf, mainExecutor) { _ ->
                            runCatching { request.clearTransformationInfoListener() }
                            runCatching { surf.release() }
                            if (providedSurface === surf) providedSurface = null
                        }
                    }

                    provider.unbindAll()
                    boundCamera = provider.bindToLifecycle(lifecycleOwner, selector, preview)
                    streamStatus = chosenInfo?.let { "LIVE · ${it.label}" } ?: "LIVE · Camera"
                    cameraError = null
                }.onFailure { err ->
                    cameraError = err.message ?: "Could not start camera."
                    streamStatus = null
                }
            },
            mainExecutor,
        )

        onDispose {
            disposed = true
            activePreviewRef = null
            runCatching { boundProvider?.unbindAll() }
            runCatching { providedSurface?.release() }
            providedSurface = null
        }
    }

    // ── Source 2: Direct USB OTG UVC Camera (`droiduvc`) ─────────────────────
    LaunchedEffect(sourceMode, selectedUsbDeviceName, selectedUsbMode, activeSurfaceTexture, retryNonce) {
        if (sourceMode != FogVisionSourceMode.USB_UVC) return@LaunchedEffect
        val st = activeSurfaceTexture ?: return@LaunchedEffect
        val devList = uvcSession.listUvcDevices()
        usbCameras = devList
        val targetName = selectedUsbDeviceName?.takeIf { n -> devList.any { it.deviceName == n } }
            ?: devList.firstOrNull()?.deviceName
        if (targetName == null) {
            cameraError = "No USB camera detected. Plug in a UVC webcam, dashcam, or endoscope via OTG and tap Scan USB."
            streamStatus = null
            return@LaunchedEffect
        }
        selectedUsbDeviceName = targetName
        val info = devList.firstOrNull { it.deviceName == targetName }
        if (info != null && !info.hasPermission) {
            pendingUsbConnectName = targetName
            streamStatus = "Requesting USB permission…"
            uvcSession.requestPermission(targetName)
            return@LaunchedEffect
        }
        cameraError = null
        streamStatus = "Opening ${info?.displayName ?: "USB Camera"}…"
        renderer.clearLiveFrame()
        val surf = Surface(st)
        try {
            val result = uvcSession.startStream(targetName, surf, selectedUsbMode)
            result.onSuccess { started ->
                activeUsbModes = started.availableModes
                selectedUsbMode = started.negotiatedMode
                renderer.updateCameraFrameMetadata(
                    width = started.negotiatedMode.width,
                    height = started.negotiatedMode.height,
                    rotationDegrees = 0,
                    hasCameraTransform = false,
                    isMirroring = false,
                )
                streamStatus = "USB · ${started.deviceInfo.displayName} (${started.negotiatedMode.width}×${started.negotiatedMode.height})"
                cameraError = null
                // Keep coroutine alive until source changes or disposed so finally cleans up cleanly
                try {
                    kotlinx.coroutines.awaitCancellation()
                } finally {
                    uvcSession.stopImmediate()
                    runCatching { surf.release() }
                }
            }.onFailure { err ->
                runCatching { surf.release() }
                cameraError = err.message ?: "Failed to open USB UVC camera."
                streamStatus = null
            }
        } catch (ce: CancellationException) {
            uvcSession.stopImmediate()
            runCatching { surf.release() }
            throw ce
        }
    }

    // ── Source 3: Wi-Fi Camera (RTSP via Media3 OR HTTP/HTTPS MJPEG / Snapshot)
    LaunchedEffect(sourceMode, activeWifiProfile, activeSurfaceTexture, retryNonce) {
        if (sourceMode != FogVisionSourceMode.WIFI_CAMERA) return@LaunchedEffect
        val profile = activeWifiProfile
        if (profile == null) {
            cameraError = "No Wi-Fi camera configured yet. Enter an rtsp:// or http:// dashcam/IP webcam URL."
            streamStatus = null
            return@LaunchedEffect
        }
        val streamType = profile.resolvedStreamType
        cameraError = null
        renderer.clearLiveFrame()

        if (streamType == WifiCameraStreamType.RTSP) {
            val st = activeSurfaceTexture ?: return@LaunchedEffect
            val surf = Surface(st)
            val rtsp = WifiRtspPlayerSession(
                context = context,
                onVideoSize = { w, h, unappliedRot ->
                    renderer.updateCameraFrameMetadata(
                        width = w,
                        height = h,
                        rotationDegrees = unappliedRot,
                        hasCameraTransform = false,
                        isMirroring = false,
                    )
                },
                onStatus = { msg -> streamStatus = msg },
                onError = { err ->
                    cameraError = err
                    streamStatus = null
                },
            )
            rtsp.start(profile, surf)
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                rtsp.stop()
                runCatching { surf.release() }
            }
        } else {
            // MJPEG or Snapshot over HTTPS (OkHttp) or private-LAN HTTP/1.1 raw socket
            while (true) {
                try {
                    WifiMjpegStreamClient.streamCamera(
                        profile = profile,
                        onFrame = { bmp ->
                            renderer.pushLiveStreamBitmap(bmp)
                            cameraError = null
                        },
                        onStatus = { msg -> streamStatus = msg },
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    cameraError = "${profile.name}: ${t.message ?: t.javaClass.simpleName}"
                    streamStatus = null
                    delay(2_500L)
                }
            }
        }
    }

    val activeCameraChoice = builtInCameras.firstOrNull { it.id == config.preferredCameraId }
        ?: builtInCameras.firstOrNull()

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("fog_vision_screen"),
        color = Color.Black,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val boxWidthPx = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
            val boxHeightPx = with(density) { maxHeight.roundToPx() }.coerceAtLeast(1)

            // Live OpenGL ES Internal GPU Surface
            AndroidView(
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(2)
                        setEGLConfigChooser(8, 8, 8, 8, 0, 0)
                        preserveEGLContextOnPause = true
                        setRenderer(renderer)
                        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                        glViewRef = this
                    }
                },
                onRelease = { view ->
                    runCatching { view.onPause() }
                    if (glViewRef === view) glViewRef = null
                },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(compareEnabled, gpuInfo.procWidth, gpuInfo.procHeight, boxWidthPx, boxHeightPx, config.mountTransform.scaleMode) {
                        detectTapGestures { offset ->
                            if (compareEnabled && gpuInfo.procWidth > 0) {
                                val dividerX = if (config.mountTransform.scaleMode == FogVisionScaleMode.FILL) {
                                    splitPos * boxWidthPx
                                } else {
                                    val rect = FogVisionMath.computeContainedRect(
                                        boxWidthPx, boxHeightPx, gpuInfo.procWidth, gpuInfo.procHeight,
                                    )
                                    rect.x + splitPos * rect.width
                                }
                                if (abs(offset.x - dividerX) < splitTapGuardPx) {
                                    return@detectTapGestures
                                }
                            }
                            uiVisible = !uiVisible
                        }
                    }
                    .pointerInput(compareEnabled, gpuInfo.procWidth, gpuInfo.procHeight, boxWidthPx, boxHeightPx, config.mountTransform.scaleMode) {
                        if (!compareEnabled) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragEnd = { onUpdateSplit(splitPos) },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                splitPos = FogVisionMath.splitFromTouch(
                                    touchX = change.position.x,
                                    viewWidth = boxWidthPx,
                                    viewHeight = boxHeightPx,
                                    contentWidth = gpuInfo.procWidth.coerceAtLeast(1),
                                    contentHeight = gpuInfo.procHeight.coerceAtLeast(1),
                                    scaleMode = config.mountTransform.scaleMode,
                                )
                            },
                        )
                    },
            )

            // Pause/resume GLSurfaceView cleanly with Activity/Compose lifecycle
            DisposableEffect(lifecycleOwner, glViewRef) {
                val view = glViewRef ?: return@DisposableEffect onDispose {}
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> runCatching { view.onResume() }
                        Lifecycle.Event.ON_PAUSE -> runCatching { view.onPause() }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // Compare Mode Labels & Draggable Handle Overlay
            if (compareEnabled && gpuInfo.procWidth > 0 && gpuInfo.procHeight > 0) {
                val dividerXpx = if (config.mountTransform.scaleMode == FogVisionScaleMode.FILL) {
                    (splitPos * boxWidthPx).roundToInt()
                } else {
                    val rect = FogVisionMath.computeContainedRect(
                        boxWidthPx, boxHeightPx, gpuInfo.procWidth, gpuInfo.procHeight,
                    )
                    (rect.x + splitPos * rect.width).roundToInt()
                }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (dividerXpx - 18.dp.roundToPx()).coerceIn(0, (boxWidthPx - 36.dp.roundToPx()).coerceAtLeast(0)),
                                (boxHeightPx / 2 - 18.dp.roundToPx()).coerceAtLeast(0),
                            )
                        }
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC000000))
                        .border(1.5.dp, PureWhite, CircleShape)
                        .testTag("fog_vision_split_handle"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Compare, contentDescription = "Drag compare split", tint = FogAmber, modifier = Modifier.size(18.dp))
                }
                if (uiVisible) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 58.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(color = Color(0xAA000000), shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, Color(0x55FFFFFF))) {
                            Text("◄ RAW INPUT", color = PureWhite, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                        Surface(color = Color(0xCC000000), shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, FogAmber)) {
                            Text("${config.preset.label.uppercase(Locale.US)} ►", color = FogAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }
                }
            }

            // Stream Error / Permission Helper Banner (Camera / USB UVC / Wi-Fi)
            val showPermissionCard = sourceMode == FogVisionSourceMode.CAMERA && !hasCameraPermission
            if (showPermissionCard || (sourceMode.isLiveOesStream && cameraError != null)) {
                Surface(
                    color = FogPanel,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, FogAmberDim),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(20.dp)
                        .widthIn(max = 460.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = when (sourceMode) {
                                FogVisionSourceMode.USB_UVC -> Icons.Filled.Usb
                                FogVisionSourceMode.WIFI_CAMERA -> Icons.Filled.Wifi
                                else -> Icons.Filled.CameraAlt
                            },
                            contentDescription = null,
                            tint = FogAmber,
                            modifier = Modifier.size(34.dp),
                        )
                        Text(
                            when {
                                showPermissionCard -> "Camera Permission Needed"
                                sourceMode == FogVisionSourceMode.USB_UVC -> "USB Camera Input"
                                sourceMode == FogVisionSourceMode.WIFI_CAMERA -> "Wi-Fi Camera Input"
                                else -> "Camera Unavailable"
                            },
                            color = FogAmber,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                        )
                        Text(
                            cameraError ?: "Allow camera access to enhance foggy roads live on your GPU. Video never leaves this device.",
                            color = Color(0xFFDDDDDD),
                            fontSize = 12.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (showPermissionCard) {
                                Button(
                                    onClick = {
                                        if (cameraPermissionDenied) openAppSettings(context)
                                        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = FogAmber, contentColor = Color.Black),
                                ) {
                                    Text(if (cameraPermissionDenied) "Open Settings" else "Allow Camera", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        cameraError = null
                                        retryNonce++
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = FogAmber, contentColor = Color.Black),
                                ) {
                                    Text("Retry", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { showInputDialog = true },
                                    border = BorderStroke(1.dp, OfficialCyan),
                                ) {
                                    Text("Configure", color = OfficialCyan)
                                }
                            }
                            OutlinedButton(
                                onClick = { sourceMode = FogVisionSourceMode.SAMPLE_ROAD },
                                border = BorderStroke(1.dp, FogAmberDim),
                            ) {
                                Text("Sample", color = FogAmber)
                            }
                        }
                    }
                }
            }

            // Shader Error Alert (if any EGL/driver refuses compilation)
            gpuInfo.shaderError?.let { err ->
                Surface(
                    color = Color(0xEE2B0E0E),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CrimsonRedline),
                    modifier = Modifier.align(Alignment.Center).padding(20.dp).widthIn(max = 460.dp),
                ) {
                    Text(
                        "GPU Shader Error: $err",
                        color = PureWhite,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            // Top Control Bar + Optional Quick-Mount Row
            AnimatedVisibility(
                visible = uiVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xDC000000), Color(0x00000000)))),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            color = Color(0xBB1E1E22),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF3A3A3F)),
                            modifier = Modifier.size(42.dp),
                        ) {
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.fillMaxSize().testTag("fog_vision_back_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite, modifier = Modifier.size(20.dp))
                            }
                        }

                        // Source switch chips
                        FogChip(
                            label = if (sourceMode == FogVisionSourceMode.CAMERA && activeCameraChoice != null) {
                                activeCameraChoice.facingLabel
                            } else {
                                "Camera"
                            },
                            icon = Icons.Filled.CameraAlt,
                            selected = sourceMode == FogVisionSourceMode.CAMERA,
                            accent = TelemetryEmerald,
                            testTag = "fog_vision_src_camera",
                            onClick = {
                                if (hasCameraPermission || cameraPermissionDenied) {
                                    sourceMode = FogVisionSourceMode.CAMERA
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                        )
                        FogChip(
                            label = if (usbCameras.isNotEmpty()) "USB (${usbCameras.size})" else "USB Cam",
                            icon = Icons.Filled.Usb,
                            selected = sourceMode == FogVisionSourceMode.USB_UVC,
                            accent = OfficialCyan,
                            testTag = "fog_vision_src_usb",
                            onClick = {
                                val found = uvcSession.listUvcDevices()
                                usbCameras = found
                                if (found.isEmpty()) {
                                    showInputDialog = true
                                } else {
                                    selectedUsbDeviceName = found.first().deviceName
                                    sourceMode = FogVisionSourceMode.USB_UVC
                                    retryNonce++
                                }
                            },
                        )
                        FogChip(
                            label = "Wi-Fi",
                            icon = Icons.Filled.Wifi,
                            selected = sourceMode == FogVisionSourceMode.WIFI_CAMERA,
                            accent = FogAmber,
                            testTag = "fog_vision_src_wifi",
                            onClick = {
                                if (activeWifiProfile == null || sourceMode == FogVisionSourceMode.WIFI_CAMERA) {
                                    showInputDialog = true
                                } else {
                                    sourceMode = FogVisionSourceMode.WIFI_CAMERA
                                    retryNonce++
                                }
                            },
                        )
                        FogChip(
                            label = "Mount",
                            icon = Icons.Filled.ScreenRotation,
                            selected = showMountBar,
                            accent = OfficialCyan,
                            testTag = "fog_vision_mount_btn",
                            onClick = { showMountBar = !showMountBar },
                        )
                        FogChip(
                            label = "Road",
                            selected = sourceMode == FogVisionSourceMode.SAMPLE_ROAD,
                            testTag = "fog_vision_src_road",
                            onClick = { sourceMode = FogVisionSourceMode.SAMPLE_ROAD },
                        )
                        FogChip(
                            label = "Dash",
                            selected = sourceMode == FogVisionSourceMode.SAMPLE_WINDSCREEN,
                            testTag = "fog_vision_src_dash",
                            onClick = { sourceMode = FogVisionSourceMode.SAMPLE_WINDSCREEN },
                        )
                        FogChip(
                            label = "Photo",
                            icon = Icons.Filled.Image,
                            selected = sourceMode == FogVisionSourceMode.CUSTOM_PHOTO,
                            testTag = "fog_vision_src_photo",
                            onClick = { photoPickerLauncher.launch("image/*") },
                        )

                        FogDivider()

                        // All 6 Fog Vision Presets
                        FogVisionPreset.SELECTABLE_PRESETS.forEach { preset ->
                            FogChip(
                                label = preset.label,
                                selected = config.preset == preset,
                                testTag = "fog_vision_preset_${preset.id}",
                                onClick = { onSelectPreset(preset) },
                            )
                        }

                        FogDivider()

                        // Compare, Tune, Snapshot, Fullscreen, Info
                        FogChip(
                            label = "Compare",
                            icon = Icons.Filled.Compare,
                            selected = compareEnabled,
                            testTag = "fog_vision_compare_btn",
                            onClick = { compareEnabled = !compareEnabled },
                        )
                        FogChip(
                            label = "Tune",
                            icon = Icons.Filled.Tune,
                            selected = showTunePanel,
                            testTag = "fog_vision_tune_btn",
                            onClick = { showTunePanel = !showTunePanel },
                        )
                        FogChip(
                            label = if (isCapturingSnapshot) "Saving…" else "Snap",
                            icon = Icons.Filled.PhotoCamera,
                            selected = false,
                            testTag = "fog_vision_snap_btn",
                            onClick = {
                                if (isCapturingSnapshot) return@FogChip
                                isCapturingSnapshot = true
                                renderer.requestSnapshot { bmp ->
                                    scope.launch {
                                        try {
                                            if (bmp != null) {
                                                val shared = withContext(Dispatchers.IO) { saveAndBuildShareIntent(context, bmp) }
                                                if (shared != null) {
                                                    context.startActivity(Intent.createChooser(shared, "Share Fog Vision Frame"))
                                                } else {
                                                    Toast.makeText(context, "Could not save snapshot.", Toast.LENGTH_SHORT).show()
                                                }
                                            } else {
                                                Toast.makeText(context, "No rendered frame ready yet.", Toast.LENGTH_SHORT).show()
                                            }
                                        } finally {
                                            isCapturingSnapshot = false
                                        }
                                    }
                                }
                            },
                        )
                        FogChip(
                            label = if (isFullScreen) "Exit Full" else "Full",
                            icon = if (isFullScreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            selected = isFullScreen,
                            testTag = "fog_vision_full_btn",
                            onClick = onToggleFullScreen,
                        )
                        FogChip(
                            label = "Info",
                            icon = Icons.Filled.Info,
                            selected = showInfoDialog,
                            testTag = "fog_vision_info_btn",
                            onClick = { showInfoDialog = true },
                        )
                    }

                    // Inline 1-tap Camera Mount & Orientation Bar
                    AnimatedVisibility(visible = showMountBar) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (builtInCameras.size > 1) {
                                FogChip(
                                    label = "Switch Lens",
                                    icon = Icons.Filled.Cameraswitch,
                                    selected = false,
                                    accent = TelemetryEmerald,
                                    testTag = "fog_vision_switch_lens_btn",
                                    onClick = {
                                        val curIdx = builtInCameras.indexOfFirst { it.id == config.preferredCameraId }
                                            .let { if (it < 0) 0 else it }
                                        val next = builtInCameras[(curIdx + 1) % builtInCameras.size]
                                        onSelectCameraId(next.id)
                                        sourceMode = FogVisionSourceMode.CAMERA
                                    },
                                )
                            }
                            FogChip(
                                label = if (config.mountTransform.rotationOffsetDeg == 0) "Rotate 90°" else "Rot +${config.mountTransform.rotationOffsetDeg}°",
                                icon = Icons.Filled.RotateRight,
                                selected = config.mountTransform.rotationOffsetDeg != 0,
                                accent = FogAmber,
                                testTag = "fog_vision_rotate_90_btn",
                                onClick = { onUpdateMount(config.mountTransform.rotateNext90()) },
                            )
                            FogChip(
                                label = if (config.mountTransform.autoRotate) "Auto Rot: ON" else "Auto Rot: OFF",
                                selected = config.mountTransform.autoRotate,
                                accent = OfficialCyan,
                                testTag = "fog_vision_autorot_btn",
                                onClick = { onUpdateMount(config.mountTransform.copy(autoRotate = !config.mountTransform.autoRotate)) },
                            )
                            FogChip(
                                label = "Mirror H",
                                icon = Icons.Filled.Flip,
                                selected = config.mountTransform.mirrorH,
                                accent = OfficialCyan,
                                testTag = "fog_vision_mirror_btn",
                                onClick = { onUpdateMount(config.mountTransform.copy(mirrorH = !config.mountTransform.mirrorH)) },
                            )
                            FogChip(
                                label = "Flip V",
                                selected = config.mountTransform.flipV,
                                accent = OfficialCyan,
                                testTag = "fog_vision_flipv_btn",
                                onClick = { onUpdateMount(config.mountTransform.copy(flipV = !config.mountTransform.flipV)) },
                            )
                            FogChip(
                                label = config.mountTransform.scaleMode.label,
                                selected = config.mountTransform.scaleMode == FogVisionScaleMode.FILL,
                                accent = TelemetryEmerald,
                                testTag = "fog_vision_scale_btn",
                                onClick = {
                                    val next = if (config.mountTransform.scaleMode == FogVisionScaleMode.FIT) {
                                        FogVisionScaleMode.FILL
                                    } else {
                                        FogVisionScaleMode.FIT
                                    }
                                    onUpdateMount(config.mountTransform.copy(scaleMode = next))
                                },
                            )
                            FogChip(
                                label = "Inputs & Wi-Fi…",
                                icon = Icons.Filled.SettingsInputComponent,
                                selected = false,
                                accent = FogAmber,
                                testTag = "fog_vision_inputs_btn",
                                onClick = { showInputDialog = true },
                            )
                        }
                    }
                }
            }

            // Right-Side Tune Drawer (13 shader parameters from fog-vision)
            AnimatedVisibility(
                visible = uiVisible && showTunePanel,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = if (showMountBar) 96.dp else 56.dp, end = 8.dp, bottom = 54.dp),
            ) {
                Surface(
                    color = FogPanel,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF3A3A3F)),
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .widthIn(max = 300.dp)
                        .fillMaxHeight()
                        .testTag("fog_vision_tune_panel"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text("GPU Shader Tune", color = FogAmber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(
                                    "Preset: ${config.preset.label} · saved offline",
                                    color = Color(0xFFAAAAAA),
                                    fontSize = 10.sp,
                                )
                            }
                            Row {
                                IconButton(onClick = onResetParams, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Reset defaults", tint = FogAmber, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { showTunePanel = false }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Filled.Close, contentDescription = "Close tune", tint = PureWhite, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        HorizontalDivider(color = Color(0xFF2F2F34))
                        FogVisionParams.SPECS.forEach { spec ->
                            val value = config.params.valueFor(spec.key)
                            if (spec.key == "toon") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(spec.label, color = Color(0xFFEEEEEE), fontSize = 11.5.sp, modifier = Modifier.weight(1f))
                                    Switch(
                                        checked = value > 0.5f,
                                        onCheckedChange = { checked -> onUpdateParam("toon", if (checked) 1f else 0f) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = FogAmber),
                                    )
                                }
                            } else {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(spec.label, color = Color(0xFFEEEEEE), fontSize = 11.5.sp)
                                        Text(
                                            if (spec.step >= 1f) value.roundToInt().toString()
                                            else String.format(Locale.US, "%.2f", value),
                                            color = FogAmber,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                    }
                                    Slider(
                                        value = value.coerceIn(spec.min, spec.max),
                                        onValueChange = { onUpdateParam(spec.key, it) },
                                        valueRange = spec.min..spec.max,
                                        steps = if (spec.step >= 1f) (spec.max - spec.min).roundToInt() - 1 else 0,
                                        colors = SliderDefaults.colors(
                                            thumbColor = FogAmber,
                                            activeTrackColor = FogAmber,
                                            inactiveTrackColor = Color(0xFF3A3A3F),
                                        ),
                                        modifier = Modifier.height(26.dp),
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = Color(0xFF2F2F34))
                        Text(
                            "Algorithm: Fog Vision (MIT) · Narendra Sisodiya\ngithub.com/nsisodiya/fog-vision",
                            color = Color(0xFF9E9E9E),
                            fontSize = 10.sp,
                        )
                    }
                }
            }

            // Bottom HUD Row: Internal GPU Telemetry Badge + Active Source/Mount Pill + Safety Strip + OBD Pill
            AnimatedVisibility(
                visible = uiVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0x00000000), Color(0xC8000000))))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = Color(0xCC111317),
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(
                            1.dp,
                            if (gpuInfo.isHardwareAccelerated) FogAmber.copy(alpha = 0.65f) else CrimsonRedline.copy(alpha = 0.7f),
                        ),
                        modifier = Modifier
                            .clickable { showInfoDialog = true }
                            .testTag("fog_vision_gpu_badge"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Filled.Visibility, contentDescription = null, tint = FogAmber, modifier = Modifier.size(14.dp))
                            Text(
                                text = buildString {
                                    append(gpuInfo.shortGpuLabel)
                                    append(" · ")
                                    append(if (gpuInfo.fps > 0) "${gpuInfo.fps} fps" else "-- fps")
                                    if (gpuInfo.procWidth > 0) {
                                        append(" · ${gpuInfo.procWidth}×${gpuInfo.procHeight}")
                                    }
                                    if (gpuInfo.airlightA >= 0f) {
                                        append(" · A=${String.format(Locale.US, "%.2f", gpuInfo.airlightA)}")
                                    }
                                },
                                color = FogAmber,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    val statusText = streamStatus
                    if (!statusText.isNullOrBlank()) {
                        Surface(
                            color = Color(0xCC0D1814),
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.55f)),
                            modifier = Modifier.clickable { showInputDialog = true },
                        ) {
                            Text(
                                text = "$statusText · ${config.mountTransform.summaryLabel}",
                                color = TelemetryEmerald,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }

                    if (showSafetyBanner) {
                        Surface(
                            color = Color(0xCC1A1406),
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(1.dp, FogAmberDim),
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clickable { showSafetyBanner = false },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = FogAmber, modifier = Modifier.size(13.dp))
                                Text(
                                    "Dashboard/passenger mount only · Does not replace fog lights",
                                    color = Color(0xFFFFD27A),
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }

                    if (config.showObdHudOverlay && (isObdConnected || liveSpeedKmh != null || safePaceLimitKmh != null)) {
                        val isOver = liveSpeedKmh != null && safePaceLimitKmh != null && liveSpeedKmh > safePaceLimitKmh + 2
                        Surface(
                            color = Color(0xCC0D1117),
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(1.dp, if (isOver) CrimsonRedline else OfficialCyan.copy(alpha = 0.65f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = liveSpeedKmh?.let { "${it.roundToInt()} km/h" } ?: "-- km/h",
                                    color = if (isOver) CrimsonRedline else PureWhite,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = FontFamily.Monospace,
                                )
                                if (safePaceLimitKmh != null) {
                                    Text(
                                        text = "LIM $safePaceLimitKmh",
                                        color = if (isOver) CrimsonRedline else FogAmber,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                if (liveRpm != null && liveRpm > 0) {
                                    Text(
                                        text = "${liveRpm.roundToInt()} RPM",
                                        color = OfficialCyan,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!uiVisible) {
                Surface(
                    color = Color(0x77000000),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clickable { uiVisible = true },
                ) {
                    Text("Tap to show controls", color = Color(0xCCFFFFFF), fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }
    }

    if (showInputDialog) {
        FogVisionInputDialog(
            sourceMode = sourceMode,
            mountTransform = config.mountTransform,
            builtInCameras = builtInCameras,
            selectedCameraId = config.preferredCameraId,
            usbCameras = usbCameras,
            selectedUsbDeviceName = selectedUsbDeviceName,
            activeUsbModes = activeUsbModes,
            selectedUsbMode = selectedUsbMode,
            savedWifiCameras = config.savedWifiCameras,
            selectedWifiCameraId = activeWifiProfile?.id,
            onUpdateMount = onUpdateMount,
            onSelectBuiltInCamera = { camId ->
                onSelectCameraId(camId)
                sourceMode = FogVisionSourceMode.CAMERA
                showInputDialog = false
                if (!hasCameraPermission && !cameraPermissionDenied) {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onRefreshUsb = {
                usbCameras = uvcSession.listUvcDevices()
            },
            onConnectUsbCamera = { dev ->
                selectedUsbDeviceName = dev.deviceName
                if (dev.hasPermission) {
                    sourceMode = FogVisionSourceMode.USB_UVC
                    showInputDialog = false
                    retryNonce++
                } else {
                    pendingUsbConnectName = dev.deviceName
                    uvcSession.requestPermission(dev.deviceName)
                }
            },
            onSelectUsbMode = { mode ->
                selectedUsbMode = mode
                if (sourceMode == FogVisionSourceMode.USB_UVC) {
                    retryNonce++
                }
            },
            onSaveAndConnectWifi = { profile ->
                onSaveWifiCamera(profile)
                sourceMode = FogVisionSourceMode.WIFI_CAMERA
                showInputDialog = false
                retryNonce++
            },
            onSelectWifiCamera = { profile ->
                onSelectWifiCamera(profile.id)
                sourceMode = FogVisionSourceMode.WIFI_CAMERA
                showInputDialog = false
                retryNonce++
            },
            onDeleteWifiCamera = onDeleteWifiCamera,
            onDismiss = { showInputDialog = false },
        )
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            containerColor = Color(0xFF17171A),
            titleContentColor = FogAmber,
            textContentColor = Color(0xFFDDDDDD),
            title = {
                Text("Fog Vision · Internal GPU", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Real-time atmospheric dehazing, adaptive local contrast, Sobel amber lane highlights, and structure-tensor Cartoon mode running 100% offline on your device's internal GPU via OpenGL ES 2.0/3.0 GLSL shaders.",
                        fontSize = 12.sp,
                    )
                    Surface(
                        color = Color(0xFF0E1014),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFF2E323A)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("LIVE GPU & ORIENTATION TELEMETRY", color = FogAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("Renderer: ${gpuInfo.renderer}", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            if (gpuInfo.vendor.isNotBlank()) {
                                Text("Vendor: ${gpuInfo.vendor}", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                            if (gpuInfo.glVersion.isNotBlank()) {
                                Text("GL: ${gpuInfo.glVersion}", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                            Text(
                                "Mode: ${if (gpuInfo.isHardwareAccelerated) "Hardware Internal GPU" else "Software Fallback"} · ${gpuInfo.fps} fps · ${gpuInfo.procWidth}×${gpuInfo.procHeight}",
                                fontSize = 11.sp,
                                color = if (gpuInfo.isHardwareAccelerated) TelemetryEmerald else FogAmber,
                            )
                            Text("Mount: ${config.mountTransform.summaryLabel}", fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, color = OfficialCyan)
                            if (gpuInfo.activeTransformDebug.isNotBlank()) {
                                Text(gpuInfo.activeTransformDebug, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF9EA5B2))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Show Live OBD / Limit HUD", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = config.showObdHudOverlay,
                            onCheckedChange = { onToggleObdHud() },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = FogAmber),
                        )
                    }
                    HorizontalDivider(color = Color(0xFF2C2C32))
                    Text(
                        "Safety: For passenger or dashboard-mounted use only. Enhances only what the camera already sees — never replaces fog lights, low speed, or safe following distance.",
                        fontSize = 11.sp,
                        color = Color(0xFFFFD27A),
                    )
                    Text(
                        "Attribution: Fog Vision (MIT, © 2026 Narendra Sisodiya), droiduvc (Apache 2.0, libuvc USB UVC), AndroidX Media3 RTSP (Apache 2.0).",
                        fontSize = 11.sp,
                        color = Color(0xFFAAAAAA),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text("Close", color = FogAmber, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/nsisodiya/fog-vision"))
                            context.startActivity(intent)
                        }
                    },
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("GitHub", color = OfficialCyan)
                }
            },
        )
    }
}

private fun selectCameraSelector(
    provider: ProcessCameraProvider,
    builtInCameras: List<FogVisionCameraChoice>,
    preferredCameraId: String?,
): CameraSelector {
    val targetId = preferredCameraId?.takeIf { id -> builtInCameras.any { it.id == id } }
        ?: builtInCameras.firstOrNull { it.isExternal }?.id
    if (targetId != null) {
        val custom = FogVisionCameraCatalog.buildSelectorForId(targetId)
        if (custom != null && runCatching { provider.hasCamera(custom) }.getOrDefault(false)) {
            return custom
        }
    }
    return when {
        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
        else -> throw IllegalStateException("No camera hardware available on this device.")
    }
}

private fun readCurrentDisplayRotation(context: Context): Int {
    val activity = context.findActivity()
    val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching { activity?.display }.getOrNull()
    } else {
        @Suppress("DEPRECATION")
        runCatching { activity?.windowManager?.defaultDisplay }.getOrNull()
    }
    return display?.rotation ?: Surface.ROTATION_0
}

@Composable
private fun FogChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    accent: Color = FogAmber,
) {
    Surface(
        color = if (selected) accent else Color(0xCC222226),
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, if (selected) accent else Color(0xFF3A3A40)),
        modifier = Modifier
            .height(36.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) Color.Black else accent,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = label,
                color = if (selected) Color.Black else PureWhite,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FogDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(22.dp)
            .background(Color(0xFF55555A)),
    )
}

private fun decodeCappedResource(context: Context, resId: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeResource(context.resources, resId, bounds)
    val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, FogVisionMath.MAX_LONG_SIDE)
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeResource(context.resources, resId, opts)
}

private fun decodeCappedUri(context: Context, uri: Uri): Bitmap? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val src = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            val maxDim = maxOf(info.size.width, info.size.height)
            if (maxDim > FogVisionMath.MAX_LONG_SIDE) {
                val scale = FogVisionMath.MAX_LONG_SIDE.toFloat() / maxDim.toFloat()
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(8),
                    (info.size.height * scale).roundToInt().coerceAtLeast(8),
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            BitmapFactory.decodeStream(stream, null, opts)
        }
    }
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

private fun saveAndBuildShareIntent(context: Context, bitmap: Bitmap): Intent? {
    return runCatching {
        val dir = File(context.cacheDir, "fog_vision_snapshots").apply { mkdirs() }
        val file = File(dir, "fog_vision_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Processed offline on-device with OpenOBD AI · Fog Vision (MIT, nsisodiya/fog-vision)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }.getOrNull()
}

private fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            },
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
