package com.example.openobd.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.ai.PartIdentificationResult
import com.example.openobd.domain.ai.PartScanUiState
import com.example.openobd.domain.ai.ReplacementPartSuggestion
import com.example.openobd.ui.components.EmptyStateCard
import com.example.openobd.ui.components.PartScanResultCard
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import java.io.File

/**
 * Full-screen in-app CameraX broken-part capture scanner with inspection reticle,
 * torch/flash toggle for dark engine bays, zoom controls, zero-permission Photo Picker fallback,
 * and inline Gemini multimodal analysis showing damaged component details & replacement part numbers.
 */
@Composable
fun PartCameraScreen(
    manualCount: Int,
    vehicleTitle: String,
    activeAiBackend: ActiveAiBackend = ActiveAiBackend.UNAVAILABLE,
    partScanState: PartScanUiState = PartScanUiState.Idle,
    createTempCameraUri: () -> Uri,
    onScanPartWithGemini: (Uri, String) -> Unit = { _, _ -> },
    onResetPartScan: () -> Unit = {},
    onContinueToManualGuide: (Uri, String, PartIdentificationResult?) -> Unit,
    onSearchReplacementPart: (ReplacementPartSuggestion, PartIdentificationResult) -> Unit = { _, _ -> },
    onSharePartReport: (PartIdentificationResult) -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    onCopiedFeedback: (String) -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboard = LocalClipboardManager.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var capturedUri by remember { mutableStateOf<Uri?>(null) }
    var partNote by remember { mutableStateOf("") }
    var isCapturing by remember { mutableStateOf(false) }

    var activeCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    BackHandler {
        if (capturedUri != null) {
            capturedUri = null
            onResetPartScan()
        } else {
            onClose()
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onResetPartScan()
            capturedUri = uri
        }
    }

    var systemCameraTempUri by remember { mutableStateOf<Uri?>(null) }
    val systemCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = systemCameraTempUri
        if (ok && uri != null) {
            onResetPartScan()
            capturedUri = uri
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(torchEnabled, activeCamera) {
        runCatching { activeCamera?.cameraControl?.enableTorch(torchEnabled) }
    }

    LaunchedEffect(zoomRatio, activeCamera) {
        runCatching { activeCamera?.cameraControl?.setZoomRatio(zoomRatio) }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraProviderRef?.unbindAll() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
    ) {
        if (capturedUri == null) {
            // Live CameraX Viewfinder
            if (hasCameraPermission && cameraError == null) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        }
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            runCatching {
                                val provider = future.get()
                                cameraProviderRef = provider
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val capture = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                    .build()
                                imageCapture = capture
                                provider.unbindAll()
                                val cam = provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    capture,
                                )
                                activeCamera = cam
                            }.onFailure { err ->
                                cameraError = err.localizedMessage ?: "No usable back camera detected."
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                InspectionReticleOverlay(modifier = Modifier.fillMaxSize())
            } else {
                // Graceful fallback when permission denied or running on an emulator without camera
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    EmptyStateCard(
                        icon = Icons.Filled.CameraAlt,
                        title = if (!hasCameraPermission) "Camera Permission Needed" else "Live Camera Unavailable",
                        description = cameraError
                            ?: "Allow camera access to inspect broken parts with the live reticle & torch — or pick a photo directly from your gallery or system camera.",
                        accent = CrimsonRedline,
                    )
                    Spacer(Modifier.height(14.dp))
                    if (!hasCameraPermission) {
                        Button(
                            onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text("Grant Camera Permission", fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        border = BorderStroke(1.dp, TelemetryEmerald),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("camera_fallback_gallery_button"),
                    ) {
                        Icon(Icons.Filled.Image, null, tint = TelemetryEmerald, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Broken-Part Photo from Gallery", color = TelemetryEmerald)
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val uri = createTempCameraUri()
                            systemCameraTempUri = uri
                            runCatching { systemCameraLauncher.launch(uri) }
                                .onFailure { cameraError = "System camera unavailable on this device." }
                        },
                        border = BorderStroke(1.dp, OfficialCyan),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(Icons.Filled.CameraAlt, null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Try System Camera App", color = OfficialCyan)
                    }
                }
            }

            // Top bar overlay
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBlack.copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("camera_close_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close part scanner", tint = PureWhite)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Text("BROKEN PART SCANNER", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                    Text(vehicleTitle, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                }
                IconButton(
                    onClick = { torchEnabled = !torchEnabled },
                    enabled = activeCamera?.cameraInfo?.hasFlashUnit() == true,
                    modifier = Modifier.testTag("camera_torch_button"),
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                        contentDescription = "Toggle flashlight",
                        tint = if (torchEnabled) OfficialCyan else SteelSilver,
                    )
                }
            }

            // Bottom shutter dock
            if (hasCameraPermission && cameraError == null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianBlack.copy(alpha = 0.78f))
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                        .align(Alignment.BottomCenter),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusPill(
                            label = if (activeAiBackend == ActiveAiBackend.UNAVAILABLE) "Setup Gemini Key" else activeAiBackend.badgeLabel,
                            color = if (activeAiBackend == ActiveAiBackend.UNAVAILABLE) AmberWarning else OfficialCyan,
                            dot = true,
                        )
                        ZoomChip(label = "1x", selected = zoomRatio < 1.5f) { zoomRatio = 1f }
                        ZoomChip(label = "2x", selected = zoomRatio >= 1.5f) { zoomRatio = 2f }
                    }

                    Text(
                        text = "Center broken part, leak, or stamped part number inside frame",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("camera_gallery_button"),
                        ) {
                            Icon(Icons.Filled.Image, "Pick from gallery", tint = TelemetryEmerald, modifier = Modifier.size(28.dp))
                        }

                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .clip(CircleShape)
                                .border(3.dp, CrimsonRedline, CircleShape)
                                .padding(6.dp)
                                .clip(CircleShape)
                                .background(if (isCapturing) GunmetalMuted else PureWhite)
                                .clickable(enabled = !isCapturing) {
                                    val capture = imageCapture ?: return@clickable
                                    isCapturing = true
                                    val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
                                    val photoFile = File(dir, "part_${System.currentTimeMillis()}.jpg")
                                    val output = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                                    capture.takePicture(
                                        output,
                                        ContextCompat.getMainExecutor(context),
                                        object : ImageCapture.OnImageSavedCallback {
                                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                                isCapturing = false
                                                onResetPartScan()
                                                capturedUri = Uri.fromFile(photoFile)
                                            }

                                            override fun onError(exception: ImageCaptureException) {
                                                isCapturing = false
                                                cameraError = exception.localizedMessage ?: "Capture failed"
                                            }
                                        },
                                    )
                                }
                                .testTag("camera_shutter_button"),
                        )

                        IconButton(
                            onClick = {
                                val uri = createTempCameraUri()
                                systemCameraTempUri = uri
                                runCatching { systemCameraLauncher.launch(uri) }
                            },
                        ) {
                            Icon(Icons.Filled.CameraAlt, "System camera", tint = OfficialCyan, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }
        } else {
            // Post-capture review & inline Gemini Multimodal Analysis
            val previewUri = capturedUri ?: return@Box
            val isAnalyzing = partScanState is PartScanUiState.Analyzing
            val hasResult = partScanState is PartScanUiState.Success

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBlack)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = {
                            capturedUri = null
                            onResetPartScan()
                        },
                        modifier = Modifier.testTag("camera_retake_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retake photo", tint = PureWhite)
                    }
                    Text(
                        text = if (hasResult) "PART IDENTIFICATION" else "REVIEW CAPTURED PART",
                        style = MaterialTheme.typography.titleLarge,
                        color = PureWhite,
                    )
                    Spacer(Modifier.width(48.dp))
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (hasResult) 220.dp else 300.dp),
                    color = CarbonSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                ) {
                    AsyncImage(
                        model = previewUri,
                        contentDescription = "Captured vehicle part preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                when (partScanState) {
                    is PartScanUiState.Analyzing -> {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("part_scan_loading_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = partScanState.statusText,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = PureWhite,
                                    )
                                }
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = OfficialCyan,
                                    trackColor = ElevatedPanel,
                                )
                                Text(
                                    text = "Identifying component, reading stamped markings, assessing damage, and suggesting OEM / aftermarket replacement numbers.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SteelSilver,
                                )
                            }
                        }
                    }

                    is PartScanUiState.Success -> {
                        PartScanResultCard(
                            result = partScanState.result,
                            backend = partScanState.backend,
                            manualCount = manualCount,
                            onCopyText = { text, toast ->
                                clipboard.setText(AnnotatedString(text))
                                onCopiedFeedback(toast)
                            },
                            onOpenSearchUrl = { suggestion ->
                                onSearchReplacementPart(suggestion, partScanState.result)
                            },
                            onOpenFullManualGuide = {
                                onContinueToManualGuide(previewUri, partNote.trim(), partScanState.result)
                            },
                            onShareReport = { onSharePartReport(partScanState.result) },
                        )
                    }

                    is PartScanUiState.SetupRequired -> {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("part_scan_setup_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = partScanState.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = AmberWarning,
                                )
                                Text(
                                    text = partScanState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SteelSilver,
                                )
                                Button(
                                    onClick = onOpenAiSettings,
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = ObsidianBlack),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("part_scan_open_settings_button"),
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open AI Settings", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    is PartScanUiState.Error -> {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("part_scan_error_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("Analysis Error", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = CrimsonRedline)
                                Text(partScanState.message, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                            }
                        }
                    }

                    PartScanUiState.Idle -> Unit
                }

                if (!hasResult) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(label = "Gemini Vision ID", color = OfficialCyan)
                        StatusPill(label = "Part # Suggestions", color = TelemetryEmerald)
                    }

                    OutlinedTextField(
                        value = partNote,
                        onValueChange = { partNote = it },
                        label = { Text("Location / symptom note (optional)") },
                        placeholder = { Text("e.g., cracked hose near throttle body, oil leak") },
                        colors = openObdTextFieldColors(),
                        maxLines = 2,
                        enabled = !isAnalyzing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("camera_part_note_input"),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            capturedUri = null
                            onResetPartScan()
                        },
                        border = BorderStroke(1.dp, HairlineDivider),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                            .testTag("camera_retake_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, null, tint = SteelSilver, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasResult) "Scan Another" else "Retake", color = SteelSilver, maxLines = 1)
                    }
                    if (!hasResult) {
                        Button(
                            onClick = { onScanPartWithGemini(previewUri, partNote.trim()) },
                            enabled = !isAnalyzing,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline, contentColor = PureWhite),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("camera_analyze_part_button"),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isAnalyzing) "Analyzing…" else "Identify w/ Gemini",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onScanPartWithGemini(previewUri, partNote.trim()) },
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp)
                                .testTag("camera_rescan_button"),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Re-Scan", color = OfficialCyan, maxLines = 1)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun InspectionReticleOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val boxSize = minOf(size.width, size.height) * 0.68f
        val left = (size.width - boxSize) / 2f
        val top = (size.height - boxSize) / 2f - 18.dp.toPx()
        val right = left + boxSize
        val bottom = top + boxSize
        val cornerLen = 30.dp.toPx()
        val stroke = 3.dp.toPx()

        val color = CrimsonRedline
        drawLine(color, Offset(left, top), Offset(left + cornerLen, top), stroke, StrokeCap.Round)
        drawLine(color, Offset(left, top), Offset(left, top + cornerLen), stroke, StrokeCap.Round)
        drawLine(color, Offset(right, top), Offset(right - cornerLen, top), stroke, StrokeCap.Round)
        drawLine(color, Offset(right, top), Offset(right, top + cornerLen), stroke, StrokeCap.Round)
        drawLine(color, Offset(left, bottom), Offset(left + cornerLen, bottom), stroke, StrokeCap.Round)
        drawLine(color, Offset(left, bottom), Offset(left, bottom - cornerLen), stroke, StrokeCap.Round)
        drawLine(color, Offset(right, bottom), Offset(right - cornerLen, bottom), stroke, StrokeCap.Round)
        drawLine(color, Offset(right, bottom), Offset(right, bottom - cornerLen), stroke, StrokeCap.Round)

        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        val cross = 10.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.55f), Offset(cx - cross, cy), Offset(cx + cross, cy), 1.5.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.55f), Offset(cx, cy - cross), Offset(cx, cy + cross), 1.5.dp.toPx())
    }
}

@Composable
private fun ZoomChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        color = if (selected) CrimsonRedline else ElevatedPanel.copy(alpha = 0.8f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, if (selected) CrimsonRedline else HairlineDivider),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) PureWhite else SteelSilver,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
