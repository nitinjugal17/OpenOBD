package com.example.openobd.ui.androidauto

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CameraRear
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.openobd.domain.androidauto.AaDayNightMode
import com.example.openobd.domain.androidauto.AaDriverPosition
import com.example.openobd.domain.androidauto.AaFrameLogEntry
import com.example.openobd.domain.androidauto.AaFrameRate
import com.example.openobd.domain.androidauto.AaHeadUnitState
import com.example.openobd.domain.androidauto.AaLoopbackReport
import com.example.openobd.domain.androidauto.AaSessionPhase
import com.example.openobd.domain.androidauto.AaVideoResolution
import com.example.openobd.domain.androidauto.AndroidAutoConfig
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.TelemetryEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AaTab(val label: String) {
    LAUNCHER("Launcher"),
    PROJECTION("Projection"),
    SETTINGS("Settings"),
    DIAGNOSTICS("Diag"),
}

/**
 * Crankshaft-inspired Android Auto Head Unit Receiver screen.
 * Supports Day/Night switching, USB Host AOAP, Wireless TCP `:5277`, BT RFCOMM bootstrap,
 * hardware H.264 `SurfaceView` projection with touch/key forwarding, Reverse Camera overlay
 * with parking guidelines, OBD sensor bridge chips, and built-in TCP+TLS loopback self-test.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AndroidAutoHeadUnitScreen(
    state: AaHeadUnitState,
    config: AndroidAutoConfig,
    onUpdateConfig: (AndroidAutoConfig) -> Unit,
    onStartUsbAoap: () -> Unit,
    onRefreshUsb: () -> Unit,
    onConnectWirelessClient: (String, Int) -> Unit,
    onToggleWirelessServer: () -> Unit,
    onToggleBtRfcomm: () -> Unit,
    onRunLoopbackTest: () -> Unit,
    onDisconnect: () -> Unit,
    onAttachSurface: (android.view.Surface, Int, Int) -> Unit,
    onDetachSurface: () -> Unit,
    onSurfaceTouch: (Int, Int, List<Triple<Float, Float, Int>>, Int, Int) -> Unit,
    onSendKey: (Int) -> Unit,
    onToggleDayNight: () -> Unit,
    onToggleReverseCam: () -> Unit,
    onImportCert: (Uri, String) -> Unit,
    onClearCert: () -> Unit,
    onClearFrameLog: () -> Unit,
    onOpenFogVision: () -> Unit,
    onOpenPaceGuard: () -> Unit,
    onOpenCarXRay: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenTpms: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler {
        if (state.isReverseCamVisible) onToggleReverseCam() else onClose()
    }

    var activeTab by remember { mutableStateOf(AaTab.LAUNCHER) }
    var wirelessHostInput by remember(config.wirelessHost) { mutableStateOf(config.wirelessHost) }
    var wirelessPortInput by remember(config.wirelessPort) { mutableStateOf(config.wirelessPort.toString()) }
    var pendingCertUri by remember { mutableStateOf<Uri?>(null) }
    var certPasswordInput by remember { mutableStateOf("") }

    val isNight = state.isNightActive
    val bgColor = if (isNight) Color(0xFF070A0F) else Color(0xFFF1F5F9)
    val surfaceColor = if (isNight) Color(0xFF101620) else Color(0xFFFFFFFF)
    val cardColor = if (isNight) Color(0xFF161E2B) else Color(0xFFE8EEF5)
    val borderColor = if (isNight) Color(0xFF263345) else Color(0xFFCBD5E1)
    val textPrimary = if (isNight) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val textSecondary = if (isNight) Color(0xFF94A3B8) else Color(0xFF475569)

    val context = LocalContext.current
    val btPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) onToggleBtRfcomm()
    }
    val certPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            certPasswordInput = ""
            pendingCertUri = uri
        }
    }

    val phaseColor = when (state.phase) {
        AaSessionPhase.PROJECTION_ACTIVE -> TelemetryEmerald
        AaSessionPhase.WAITING, AaSessionPhase.CONNECTING,
        AaSessionPhase.VERSION_NEGOTIATION, AaSessionPhase.TLS_HANDSHAKE,
        AaSessionPhase.SERVICE_DISCOVERY, -> OfficialCyan
        AaSessionPhase.ERROR -> CrimsonRedline
        else -> textSecondary
    }

    Box(modifier = modifier.fillMaxSize().background(bgColor).testTag("android_auto_screen")) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Crankshaft Cockpit Header
            Surface(color = surfaceColor, tonalElevation = 2.dp, shadowElevation = 4.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.size(40.dp).testTag("aa_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = textPrimary)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "Android Auto",
                                    color = textPrimary,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Surface(
                                    color = phaseColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, phaseColor.copy(alpha = 0.5f)),
                                ) {
                                    Text(
                                        text = if (state.stats.isTestMode && state.phase == AaSessionPhase.DISCONNECTED) "TEST READY" else state.phase.label.uppercase(Locale.US),
                                        color = phaseColor,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = state.statusText,
                                color = textSecondary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = onToggleDayNight,
                            modifier = Modifier.size(40.dp).testTag("aa_day_night_toggle"),
                        ) {
                            Icon(
                                if (isNight) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                                contentDescription = "Toggle Day/Night",
                                tint = if (isNight) AmberWarning else OfficialCyan,
                            )
                        }
                        IconButton(
                            onClick = onToggleReverseCam,
                            modifier = Modifier.size(40.dp).testTag("aa_reverse_cam_button"),
                        ) {
                            Icon(
                                Icons.Filled.CameraRear,
                                contentDescription = "Reverse Camera",
                                tint = if (state.isReverseCamVisible) CrimsonRedline else OfficialCyan,
                            )
                        }
                    }

                    // Tab Bar
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AaTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Surface(
                                color = if (selected) OfficialCyan else cardColor,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) OfficialCyan else borderColor),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { activeTab = tab }
                                    .testTag("aa_tab_${tab.name.lowercase(Locale.US)}"),
                            ) {
                                Text(
                                    text = tab.label,
                                    color = if (selected) Color(0xFF041016) else textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(vertical = 8.dp).padding(horizontal = 4.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }

            // Tab Body
            when (activeTab) {
                AaTab.LAUNCHER -> AaLauncherTab(
                    state = state,
                    config = config,
                    wirelessHost = wirelessHostInput,
                    wirelessPort = wirelessPortInput,
                    onWirelessHostChange = { wirelessHostInput = it },
                    onWirelessPortChange = { wirelessPortInput = it },
                    surfaceColor = surfaceColor,
                    cardColor = cardColor,
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onStartUsbAoap = onStartUsbAoap,
                    onRefreshUsb = onRefreshUsb,
                    onConnectWirelessClient = {
                        val port = wirelessPortInput.toIntOrNull() ?: AndroidAutoConfig.DEFAULT_AAP_PORT
                        onUpdateConfig(config.copy(wirelessHost = wirelessHostInput, wirelessPort = port))
                        onConnectWirelessClient(wirelessHostInput, port)
                        activeTab = AaTab.PROJECTION
                    },
                    onToggleWirelessServer = onToggleWirelessServer,
                    onToggleBtRfcomm = {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                        ) {
                            btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        } else {
                            onToggleBtRfcomm()
                        }
                    },
                    onRunLoopbackTest = onRunLoopbackTest,
                    onDisconnect = onDisconnect,
                    onOpenProjection = { activeTab = AaTab.PROJECTION },
                    onToggleReverseCam = onToggleReverseCam,
                    onOpenFogVision = onOpenFogVision,
                    onOpenPaceGuard = onOpenPaceGuard,
                    onOpenCarXRay = onOpenCarXRay,
                    onOpenBattery = onOpenBattery,
                    onOpenTpms = onOpenTpms,
                    onOpenLiveDashboard = onClose,
                )

                AaTab.PROJECTION -> AaProjectionTab(
                    state = state,
                    config = config,
                    surfaceColor = surfaceColor,
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onAttachSurface = onAttachSurface,
                    onDetachSurface = onDetachSurface,
                    onSurfaceTouch = onSurfaceTouch,
                    onSendKey = onSendKey,
                    onToggleDayNight = onToggleDayNight,
                    onToggleReverseCam = onToggleReverseCam,
                    onDisconnect = onDisconnect,
                    onRunLoopbackTest = onRunLoopbackTest,
                )

                AaTab.SETTINGS -> AaSettingsTab(
                    state = state,
                    config = config,
                    onUpdateConfig = onUpdateConfig,
                    surfaceColor = surfaceColor,
                    cardColor = cardColor,
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onPickCert = { certPicker.launch(arrayOf("*/*")) },
                    onClearCert = onClearCert,
                )

                AaTab.DIAGNOSTICS -> AaDiagnosticsTab(
                    state = state,
                    surfaceColor = surfaceColor,
                    cardColor = cardColor,
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onRunLoopbackTest = onRunLoopbackTest,
                    onClearFrameLog = onClearFrameLog,
                )
            }
        }

        // Reverse Camera Overlay (Crankshaft Rear-Gear View)
        if (state.isReverseCamVisible) {
            AaReverseCameraOverlay(
                mirror = config.reverseCamMirror,
                showGuidelines = config.reverseCamGuidelines,
                onToggleMirror = { onUpdateConfig(config.copy(reverseCamMirror = !config.reverseCamMirror)) },
                onToggleGuidelines = { onUpdateConfig(config.copy(reverseCamGuidelines = !config.reverseCamGuidelines)) },
                onOpenFogVision = {
                    onToggleReverseCam()
                    onOpenFogVision()
                },
                onClose = onToggleReverseCam,
            )
        }
    }

    // Custom PKCS#12 password dialog
    pendingCertUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingCertUri = null },
            title = { Text("Import PKCS#12 Certificate") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter keystore password (leave blank if unprotected).", fontSize = 12.sp)
                    OutlinedTextField(
                        value = certPasswordInput,
                        onValueChange = { certPasswordInput = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onImportCert(uri, certPasswordInput)
                    pendingCertUri = null
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { pendingCertUri = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AaLauncherTab(
    state: AaHeadUnitState,
    config: AndroidAutoConfig,
    wirelessHost: String,
    wirelessPort: String,
    onWirelessHostChange: (String) -> Unit,
    onWirelessPortChange: (String) -> Unit,
    surfaceColor: Color,
    cardColor: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    onStartUsbAoap: () -> Unit,
    onRefreshUsb: () -> Unit,
    onConnectWirelessClient: () -> Unit,
    onToggleWirelessServer: () -> Unit,
    onToggleBtRfcomm: () -> Unit,
    onRunLoopbackTest: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenProjection: () -> Unit,
    onToggleReverseCam: () -> Unit,
    onOpenFogVision: () -> Unit,
    onOpenPaceGuard: () -> Unit,
    onOpenCarXRay: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenTpms: () -> Unit,
    onOpenLiveDashboard: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Live OBD Sensor Bridge Strip
        item {
            Surface(
                color = surfaceColor,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("OBD → ANDROID AUTO SENSOR BRIDGE", fontSize = 10.sp, fontWeight = FontWeight.Black, color = OfficialCyan, letterSpacing = 0.6.sp)
                        Text(
                            if (state.sensorSnapshot.obdConnected) "LIVE VEHICLE" else "NO OBD LINK",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.sensorSnapshot.obdConnected) TelemetryEmerald else AmberWarning,
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SensorChip("SPEED", state.sensorSnapshot.speedLabel(), OfficialCyan, cardColor, textPrimary, textSecondary)
                        SensorChip("RPM", state.sensorSnapshot.rpmLabel(), AmberWarning, cardColor, textPrimary, textSecondary)
                        SensorChip("FUEL", state.sensorSnapshot.fuelLabel(), TelemetryEmerald, cardColor, textPrimary, textSecondary)
                        SensorChip("THEME", if (state.isNightActive) "NIGHT" else "DAY", if (state.isNightActive) AmberWarning else OfficialCyan, cardColor, textPrimary, textSecondary)
                        SensorChip("SIDE", config.driverPosition.shortLabel, OfficialCyan, cardColor, textPrimary, textSecondary)
                        SensorChip("VIDEO", "${config.resolution.width}×${config.resolution.height} @${config.frameRate.fps}", textSecondary, cardColor, textPrimary, textSecondary)
                        state.ambientLux?.let { lux ->
                            SensorChip("LIGHT", String.format(Locale.US, "%.0f lx", lux), textSecondary, cardColor, textPrimary, textSecondary)
                        }
                    }
                }
            }
        }

        // Primary Connection Actions
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LauncherActionTile(
                    title = "USB Host AOAP",
                    subtitle = if (state.attachedUsbPhones.isEmpty()) "No phone attached" else state.attachedUsbPhones.first(),
                    icon = Icons.Filled.Usb,
                    accent = OfficialCyan,
                    cardColor = surfaceColor,
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onClick = onStartUsbAoap,
                    modifier = Modifier.weight(1f).testTag("aa_usb_aoap_button"),
                )
                LauncherActionTile(
                    title = if (state.tcpServerListening) "Stop :5277 Server" else "Wireless :5277 Server",
                    subtitle = if (state.tcpServerListening) "Listening for phone…" else "Wait for Wireless AA",
                    icon = Icons.Filled.Wifi,
                    accent = if (state.tcpServerListening) TelemetryEmerald else AmberWarning,
                    cardColor = surfaceColor,
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onClick = onToggleWirelessServer,
                    modifier = Modifier.weight(1f).testTag("aa_tcp_server_button"),
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LauncherActionTile(
                    title = if (state.btRfcommListening) "Stop BT RFCOMM" else "BT RFCOMM Handoff",
                    subtitle = state.btRfcommStatus,
                    icon = Icons.Filled.Bluetooth,
                    accent = if (state.btRfcommListening) TelemetryEmerald else OfficialCyan,
                    cardColor = surfaceColor,
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onClick = onToggleBtRfcomm,
                    modifier = Modifier.weight(1f).testTag("aa_bt_rfcomm_button"),
                )
                LauncherActionTile(
                    title = "Reverse Camera",
                    subtitle = "Mirror + guide lines",
                    icon = Icons.Filled.CameraRear,
                    accent = CrimsonRedline,
                    cardColor = surfaceColor,
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onClick = onToggleReverseCam,
                    modifier = Modifier.weight(1f).testTag("aa_launcher_rev_cam"),
                )
            }
        }

        // Wireless TCP Client (Phone Developer Head Unit Server :5277)
        item {
            Surface(
                color = surfaceColor,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Wireless Client (Phone AA Developer Server)", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(
                        "On phone: Android Auto Settings → Developer → Start head unit server (port 5277).",
                        color = textSecondary,
                        fontSize = 11.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = wirelessHost,
                            onValueChange = onWirelessHostChange,
                            label = { Text("Phone IP") },
                            singleLine = true,
                            colors = outlinedColors(textPrimary, borderColor),
                            modifier = Modifier.weight(1.7f),
                        )
                        OutlinedTextField(
                            value = wirelessPort,
                            onValueChange = onWirelessPortChange,
                            label = { Text("Port") },
                            singleLine = true,
                            colors = outlinedColors(textPrimary, borderColor),
                            modifier = Modifier.weight(0.8f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onConnectWirelessClient,
                            colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Connect :5277", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onRefreshUsb,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, borderColor),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Scan USB", tint = textPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Scan USB", color = textPrimary, fontSize = 12.sp)
                        }
                        if (state.phase != AaSessionPhase.DISCONNECTED) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, CrimsonRedline),
                            ) {
                                Text("Stop", color = CrimsonRedline, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Loopback Self-Test Card (Honestly marked TEST)
        item {
            Surface(
                color = surfaceColor,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, (state.loopbackReport?.let { if (it.passed) TelemetryEmerald else CrimsonRedline } ?: OfficialCyan).copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Protocol Loopback Self-Test (TEST)", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Runs real 127.0.0.1 TCP + TLSv1.2 + AAP v1.7 handshake", color = textSecondary, fontSize = 11.sp)
                        }
                        Button(
                            onClick = onRunLoopbackTest,
                            enabled = !state.loopbackRunning,
                            colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF04140D)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("aa_loopback_test_button"),
                        ) {
                            if (state.loopbackRunning) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF04140D))
                            } else {
                                Text("Run Test", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                    state.loopbackReport?.let { report ->
                        LoopbackReportView(report, textPrimary, textSecondary, cardColor)
                    }
                }
            }
        }

        // OpenOBD Car Apps Dock (Crankshaft-style large tiles)
        item {
            Text(
                "OPENOBD CAR APPS",
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp,
                color = textSecondary,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CarAppShortcut("Live Gauges", Icons.Filled.Speed, OfficialCyan, surfaceColor, borderColor, textPrimary, onOpenLiveDashboard)
                CarAppShortcut("Projection", Icons.Filled.VerifiedUser, TelemetryEmerald, surfaceColor, borderColor, textPrimary, onOpenProjection)
                CarAppShortcut("Pace Guard", Icons.Filled.Shield, OfficialCyan, surfaceColor, borderColor, textPrimary, onOpenPaceGuard)
                CarAppShortcut("Fog Vision", Icons.Filled.Visibility, AmberWarning, surfaceColor, borderColor, textPrimary, onOpenFogVision)
                CarAppShortcut("3D Car X-Ray", Icons.Filled.DirectionsCar, OfficialCyan, surfaceColor, borderColor, textPrimary, onOpenCarXRay)
                CarAppShortcut("Battery/Amps", Icons.Filled.BatteryChargingFull, TelemetryEmerald, surfaceColor, borderColor, textPrimary, onOpenBattery)
                CarAppShortcut("TPMS", Icons.Filled.TireRepair, AmberWarning, surfaceColor, borderColor, textPrimary, onOpenTpms)
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun AaProjectionTab(
    state: AaHeadUnitState,
    config: AndroidAutoConfig,
    surfaceColor: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    onAttachSurface: (android.view.Surface, Int, Int) -> Unit,
    onDetachSurface: () -> Unit,
    onSurfaceTouch: (Int, Int, List<Triple<Float, Float, Int>>, Int, Int) -> Unit,
    onSendKey: (Int) -> Unit,
    onToggleDayNight: () -> Unit,
    onToggleReverseCam: () -> Unit,
    onDisconnect: () -> Unit,
    onRunLoopbackTest: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                onAttachSurface(holder.surface, width, height)
                            }
                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
                                onAttachSurface(holder.surface, w, h)
                            }
                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                onDetachSurface()
                            }
                        })
                        setOnTouchListener { view, ev ->
                            val ptrs = (0 until ev.pointerCount).map { idx ->
                                Triple(ev.getX(idx), ev.getY(idx), ev.getPointerId(idx))
                            }
                            onSurfaceTouch(ev.actionMasked, ev.actionIndex, ptrs, view.width, view.height)
                            true
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            if (!state.videoStreamConfigured) {
                Surface(
                    color = Color(0xCC0C121B),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(36.dp))
                        Text(
                            "Waiting for H.264 Android Auto Stream",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                        Text(
                            "Target: ${config.resolution.label} · ${config.frameRate.label} · ${config.driverPosition.shortLabel}\nConnect phone via USB AOAP or TCP :5277. Note: consumer Google Gearhead enforces GAL root certificate pinning; self-signed cert works for DHU/dev/loopback.",
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Button(
                            onClick = onRunLoopbackTest,
                            colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF04140D)),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Verify Protocol (Loopback TEST)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Crankshaft Steering / Soft-Key Bar
        Surface(color = surfaceColor, border = BorderStroke(1.dp, borderColor)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DockKeyButton(Icons.Filled.Home, "Home", textPrimary) { onSendKey(KeyEvent.KEYCODE_HOME) }
                DockKeyButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", textPrimary) { onSendKey(KeyEvent.KEYCODE_BACK) }
                DockKeyButton(Icons.Filled.Mic, "Voice", OfficialCyan) { onSendKey(KeyEvent.KEYCODE_SEARCH) }
                DockKeyButton(Icons.Filled.PlayArrow, "Play", TelemetryEmerald) { onSendKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
                DockKeyButton(Icons.Filled.SkipNext, "Next", textPrimary) { onSendKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
                DockKeyButton(Icons.Filled.Navigation, "Nav", OfficialCyan) { onSendKey(KeyEvent.KEYCODE_NAVIGATE_NEXT) }
                DockKeyButton(if (state.isNightActive) Icons.Filled.DarkMode else Icons.Filled.LightMode, "Theme", AmberWarning, onToggleDayNight)
                DockKeyButton(Icons.Filled.CameraRear, "Cam", CrimsonRedline, onToggleReverseCam)
                DockKeyButton(Icons.Filled.Close, "Stop", CrimsonRedline, onDisconnect)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AaSettingsTab(
    state: AaHeadUnitState,
    config: AndroidAutoConfig,
    onUpdateConfig: (AndroidAutoConfig) -> Unit,
    surfaceColor: Color,
    cardColor: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    onPickCert: () -> Unit,
    onClearCert: () -> Unit,
) {
    var ssid by remember(config.wifiHotspotSsid) { mutableStateOf(config.wifiHotspotSsid) }
    var pwd by remember(config.wifiHotspotPassword) { mutableStateOf(config.wifiHotspotPassword) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SettingsCard("Video & Display", surfaceColor, borderColor, textPrimary) {
                Text("Resolution", fontSize = 11.sp, color = textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AaVideoResolution.entries.forEach { res ->
                        FilterChip(
                            selected = config.resolution == res,
                            onClick = { onUpdateConfig(config.copy(resolution = res)) },
                            label = { Text(res.label, fontSize = 11.sp) },
                            colors = chipColors(),
                        )
                    }
                }
                Text("Frame Rate", fontSize = 11.sp, color = textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AaFrameRate.entries.forEach { fps ->
                        FilterChip(
                            selected = config.frameRate == fps,
                            onClick = { onUpdateConfig(config.copy(frameRate = fps)) },
                            label = { Text(fps.label, fontSize = 11.sp) },
                            colors = chipColors(),
                        )
                    }
                }
                Text("Display Density: ${config.dpi} DPI", fontSize = 11.sp, color = textSecondary)
                Slider(
                    value = config.dpi.toFloat(),
                    onValueChange = { onUpdateConfig(config.copy(dpi = it.toInt())) },
                    valueRange = 120f..320f,
                    colors = SliderDefaults.colors(thumbColor = OfficialCyan, activeTrackColor = OfficialCyan),
                )
            }
        }

        item {
            SettingsCard("Cockpit & Driver Position", surfaceColor, borderColor, textPrimary) {
                Text("Driver Side (RHD for India/UK)", fontSize = 11.sp, color = textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AaDriverPosition.entries.forEach { pos ->
                        FilterChip(
                            selected = config.driverPosition == pos,
                            onClick = { onUpdateConfig(config.copy(driverPosition = pos)) },
                            label = { Text(pos.label, fontSize = 11.sp) },
                            colors = chipColors(),
                        )
                    }
                }
                Text("Day / Night Auto-Switch", fontSize = 11.sp, color = textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AaDayNightMode.entries.forEach { mode ->
                        FilterChip(
                            selected = config.dayNightMode == mode,
                            onClick = { onUpdateConfig(config.copy(dayNightMode = mode)) },
                            label = { Text(mode.label, fontSize = 11.sp) },
                            colors = chipColors(),
                            modifier = Modifier.testTag("aa_dn_${mode.name.lowercase(Locale.US)}"),
                        )
                    }
                }
                ToggleRow("Auto-launch on USB phone attach", config.autoLaunchOnUsb, textPrimary) {
                    onUpdateConfig(config.copy(autoLaunchOnUsb = it))
                }
                ToggleRow("Keep screen awake while open", config.keepScreenAwake, textPrimary) {
                    onUpdateConfig(config.copy(keepScreenAwake = it))
                }
            }
        }

        item {
            SettingsCard("Audio & Microphone Channels", surfaceColor, borderColor, textPrimary) {
                ToggleRow("Media Audio (48 kHz Stereo PCM)", config.audioMediaEnabled, textPrimary) {
                    onUpdateConfig(config.copy(audioMediaEnabled = it))
                }
                ToggleRow("Navigation Guidance (16 kHz Mono)", config.audioGuidanceEnabled, textPrimary) {
                    onUpdateConfig(config.copy(audioGuidanceEnabled = it))
                }
                ToggleRow("System Alerts Audio (16 kHz Mono)", config.audioSystemEnabled, textPrimary) {
                    onUpdateConfig(config.copy(audioSystemEnabled = it))
                }
                ToggleRow("Microphone Pass-through (Voice)", config.micEnabled, textPrimary) {
                    onUpdateConfig(config.copy(micEnabled = it))
                }
            }
        }

        item {
            SettingsCard("Reverse Camera & Wireless AP", surfaceColor, borderColor, textPrimary) {
                ToggleRow("Mirror flip reverse camera", config.reverseCamMirror, textPrimary) {
                    onUpdateConfig(config.copy(reverseCamMirror = it))
                }
                ToggleRow("Show colored parking guidelines", config.reverseCamGuidelines, textPrimary) {
                    onUpdateConfig(config.copy(reverseCamGuidelines = it))
                }
                OutlinedTextField(
                    value = ssid,
                    onValueChange = {
                        ssid = it
                        onUpdateConfig(config.copy(wifiHotspotSsid = it))
                    },
                    label = { Text("Hotspot SSID (optional for BT RFCOMM)") },
                    singleLine = true,
                    colors = outlinedColors(textPrimary, borderColor),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pwd,
                    onValueChange = {
                        pwd = it
                        onUpdateConfig(config.copy(wifiHotspotPassword = it))
                    },
                    label = { Text("Hotspot Password (WPA2)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = outlinedColors(textPrimary, borderColor),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item {
            SettingsCard("TLS Head Unit Certificate", surfaceColor, borderColor, textPrimary) {
                Surface(color = cardColor, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = if (state.certIsCustom) TelemetryEmerald else AmberWarning, modifier = Modifier.size(18.dp))
                        Text(state.certSummary, color = textPrimary, fontSize = 11.sp)
                    }
                }
                Text(
                    "Transparency note: OpenOBD AI ships zero proprietary OEM keys. Retail Google Android Auto (Gearhead) validates against Google's embedded GAL root cert. Self-signed RSA-2048 works for Android Auto DHU/dev servers, custom builds, and loopback testing. Import your own authorized .p12/.pfx cert below if needed.",
                    color = textSecondary,
                    fontSize = 10.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPickCert, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, OfficialCyan)) {
                        Text("Import .p12 / .pfx", color = OfficialCyan, fontSize = 12.sp)
                    }
                    if (state.certIsCustom) {
                        OutlinedButton(onClick = onClearCert, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, CrimsonRedline)) {
                            Text("Reset Self-Signed", color = CrimsonRedline, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AaDiagnosticsTab(
    state: AaHeadUnitState,
    surfaceColor: Color,
    cardColor: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    onRunLoopbackTest: () -> Unit,
    onClearFrameLog: () -> Unit,
) {
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SettingsCard("Session Metrics", surfaceColor, borderColor, textPrimary) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SensorChip("TX", "${state.stats.framesTx} f / ${state.stats.bytesTx} B", OfficialCyan, cardColor, textPrimary, textSecondary)
                    SensorChip("RX", "${state.stats.framesRx} f / ${state.stats.bytesRx} B", TelemetryEmerald, cardColor, textPrimary, textSecondary)
                    SensorChip("VIDEO", "${state.stats.videoFramesDecoded} decoded", AmberWarning, cardColor, textPrimary, textSecondary)
                    SensorChip("AUDIO", "${state.stats.audioChunksPlayed} chunks", OfficialCyan, cardColor, textPrimary, textSecondary)
                    SensorChip("PING", state.stats.pingLatencyMs?.let { "${it} ms" } ?: "--", TelemetryEmerald, cardColor, textPrimary, textSecondary)
                    SensorChip("AAP", if (state.stats.protocolMajor > 0) "${state.stats.protocolMajor}.${state.stats.protocolMinor}" else "--", textSecondary, cardColor, textPrimary, textSecondary)
                    SensorChip("AUDIO FOCUS", state.audioFocusState, textSecondary, cardColor, textPrimary, textSecondary)
                    SensorChip("NAV FOCUS", if (state.navFocusActive) "PROJECTED" else "NATIVE", textSecondary, cardColor, textPrimary, textSecondary)
                }
                if (state.stats.activeChannels.isNotEmpty()) {
                    Text(
                        "Open channels: ${state.stats.activeChannels.joinToString { com.example.openobd.domain.androidauto.AapConstants.channelName(it) }}",
                        color = TelemetryEmerald,
                        fontSize = 11.sp,
                    )
                }
                state.stats.lastError?.let { err ->
                    Text("Last error: $err", color = CrimsonRedline, fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRunLoopbackTest,
                        enabled = !state.loopbackRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF04140D)),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(if (state.loopbackRunning) "Running…" else "Run Loopback TEST", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = onClearFrameLog, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, borderColor)) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = textPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear Log", color = textPrimary, fontSize = 12.sp)
                    }
                }
            }
        }

        state.loopbackReport?.let { report ->
            item {
                LoopbackReportView(report, textPrimary, textSecondary, surfaceColor)
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Terminal, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                Text("AAP PROTOCOL FRAME LOG (${state.frameLog.size})", fontSize = 10.sp, fontWeight = FontWeight.Black, color = textSecondary, letterSpacing = 0.6.sp)
            }
        }

        if (state.frameLog.isEmpty()) {
            item {
                Surface(color = surfaceColor, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth()) {
                    Text("No frames yet. Run the Loopback TEST or connect a phone.", color = textSecondary, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
                }
            }
        } else {
            items(state.frameLog.asReversed()) { entry ->
                FrameLogRow(entry, timeFmt, surfaceColor, borderColor, textPrimary, textSecondary)
            }
        }
    }
}

@Composable
private fun AaReverseCameraOverlay(
    mirror: Boolean,
    showGuidelines: Boolean,
    onToggleMirror: () -> Unit,
    onToggleGuidelines: () -> Unit,
    onOpenFogVision: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
    }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(hasCameraPerm, lifecycleOwner) {
        var provider: ProcessCameraProvider? = null
        if (hasCameraPerm) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                runCatching {
                    val p = future.get()
                    provider = p
                    val selector = if (p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    }
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    p.unbindAll()
                    p.bindToLifecycle(lifecycleOwner, selector, preview)
                }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose {
            runCatching { provider?.unbindAll() }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black).testTag("aa_reverse_cam_overlay")) {
        if (hasCameraPerm) {
            AndroidView(
                factory = { previewView },
                update = { it.scaleX = if (mirror) -1f else 1f },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.CameraRear, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(42.dp))
                Text("Camera permission needed for live reverse view", color = Color.White, fontWeight = FontWeight.Bold)
                Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("Grant Camera Permission")
                }
            }
        }

        if (showGuidelines) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val leftBottom = Offset(w * 0.14f, h * 0.94f)
                val rightBottom = Offset(w * 0.86f, h * 0.94f)
                val leftTop = Offset(w * 0.34f, h * 0.48f)
                val rightTop = Offset(w * 0.66f, h * 0.48f)
                val path = Path().apply {
                    moveTo(leftBottom.x, leftBottom.y); lineTo(leftTop.x, leftTop.y)
                    moveTo(rightBottom.x, rightBottom.y); lineTo(rightTop.x, rightTop.y)
                }
                drawPath(path, Color.White.copy(alpha = 0.75f), style = Stroke(width = 6f, cap = StrokeCap.Round))
                // Green far line
                drawLine(TelemetryEmerald, Offset(w * 0.32f, h * 0.54f), Offset(w * 0.68f, h * 0.54f), strokeWidth = 6f)
                // Amber mid line
                drawLine(AmberWarning, Offset(w * 0.25f, h * 0.70f), Offset(w * 0.75f, h * 0.70f), strokeWidth = 8f)
                // Red bumper line
                drawLine(CrimsonRedline, Offset(w * 0.17f, h * 0.87f), Offset(w * 0.83f, h * 0.87f), strokeWidth = 10f)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color(0xAA000000))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("REVERSE CAMERA · CHECK SURROUNDINGS", color = AmberWarning, fontWeight = FontWeight.Black, fontSize = 11.sp)
            IconButton(onClick = onClose, modifier = Modifier.testTag("aa_reverse_cam_close")) {
                Icon(Icons.Filled.Close, contentDescription = "Close Reverse Camera", tint = Color.White)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color(0xAA000000))
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            OutlinedButton(onClick = onToggleMirror, border = BorderStroke(1.dp, OfficialCyan)) {
                Text(if (mirror) "Mirror: ON" else "Mirror: OFF", color = Color.White, fontSize = 11.sp)
            }
            OutlinedButton(onClick = onToggleGuidelines, border = BorderStroke(1.dp, TelemetryEmerald)) {
                Text(if (showGuidelines) "Guides: ON" else "Guides: OFF", color = Color.White, fontSize = 11.sp)
            }
            Button(
                onClick = onOpenFogVision,
                colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = Color.Black),
            ) {
                Text("USB / Wi-Fi / Fog GPU", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LoopbackReportView(
    report: AaLoopbackReport,
    textPrimary: Color,
    textSecondary: Color,
    cardColor: Color,
) {
    Surface(
        color = cardColor,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (report.passed) TelemetryEmerald.copy(alpha = 0.6f) else CrimsonRedline.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth().testTag("aa_loopback_report"),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                report.summary,
                color = if (report.passed) TelemetryEmerald else CrimsonRedline,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
            )
            report.steps.forEach { st ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        if (st.passed) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = if (st.passed) TelemetryEmerald else CrimsonRedline,
                        modifier = Modifier.size(14.dp),
                    )
                    Text("${st.name}: ", color = textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(st.detail, color = textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun FrameLogRow(
    entry: AaFrameLogEntry,
    timeFmt: SimpleDateFormat,
    surfaceColor: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
) {
    val dirColor = if (entry.direction == "TX") OfficialCyan else TelemetryEmerald
    Surface(
        color = surfaceColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(timeFmt.format(Date(entry.timestampMs)), color = textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            Surface(color = dirColor.copy(alpha = 0.18f), shape = RoundedCornerShape(4.dp)) {
                Text(entry.direction, color = dirColor, fontSize = 9.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
            }
            Text(entry.channelName, color = textPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            if (entry.encrypted) {
                Icon(Icons.Filled.Lock, contentDescription = "TLS", tint = AmberWarning, modifier = Modifier.size(11.dp))
            }
            Text(entry.summary, color = textSecondary, fontSize = 10.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${entry.byteCount}B", color = textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun LauncherActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    cardColor: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = cardColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier.size(36.dp).background(accent.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Text(title, color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = textSecondary, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CarAppShortcut(
    title: String,
    icon: ImageVector,
    tint: Color,
    surfaceColor: Color,
    borderColor: Color,
    textPrimary: Color,
    onClick: () -> Unit,
) {
    Surface(
        color = surfaceColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(title, color = textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SensorChip(
    label: String,
    value: String,
    accent: Color,
    bg: Color,
    textPrimary: Color,
    textSecondary: Color,
) {
    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) {
            Text(label, color = textSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Text(value, color = textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun DockKeyButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(label, color = tint.copy(alpha = 0.9f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SettingsCard(
    title: String,
    surfaceColor: Color,
    borderColor: Color,
    textPrimary: Color,
    content: @Composable () -> Unit,
) {
    Surface(
        color = surfaceColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            content()
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, textPrimary: Color, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041016), checkedTrackColor = OfficialCyan),
        )
    }
}

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
    selectedLabelColor = OfficialCyan,
)

@Composable
private fun outlinedColors(textPrimary: Color, borderColor: Color) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = OfficialCyan,
    unfocusedBorderColor = borderColor,
    focusedTextColor = textPrimary,
    unfocusedTextColor = textPrimary,
)
