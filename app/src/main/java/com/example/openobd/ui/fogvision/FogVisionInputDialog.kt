package com.example.openobd.ui.fogvision

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.openobd.data.fogvision.WifiMjpegStreamClient
import com.example.openobd.domain.fogvision.FogVisionCameraChoice
import com.example.openobd.domain.fogvision.FogVisionMountTransform
import com.example.openobd.domain.fogvision.FogVisionScaleMode
import com.example.openobd.domain.fogvision.FogVisionSourceMode
import com.example.openobd.domain.fogvision.UsbCameraDeviceInfo
import com.example.openobd.domain.fogvision.UsbStreamModeOption
import com.example.openobd.domain.fogvision.WifiCameraProfile
import com.example.openobd.domain.fogvision.WifiCameraStreamType
import com.example.openobd.domain.fogvision.WifiCameraUrlParser
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald
import kotlinx.coroutines.launch

private val DialogBg = Color(0xFF14151A)
private val CardBg = Color(0xFF1C1F26)
private val Amber = Color(0xFFFFB300)
private val BorderCol = Color(0xFF343944)

/**
 * Unified Camera Input & Mounting configuration dialog for Fog Vision:
 * - Orientation & mount transform (`Auto`, `0°/90°/180°/270°`, `Mirror H`, `Flip V`, `Fit/Fill`)
 * - Built-in & OS-exposed Camera2 lenses (Back, Front, External USB HAL)
 * - Direct USB OTG UVC cameras (webcams, dashcams, borescopes, HDMI capture cards)
 * - Wi-Fi / Dashcam / IP cameras (`rtsp://`, `http://` MJPEG, JPEG Snapshot + Gateway probe)
 */
@Composable
fun FogVisionInputDialog(
    sourceMode: FogVisionSourceMode,
    mountTransform: FogVisionMountTransform,
    builtInCameras: List<FogVisionCameraChoice>,
    selectedCameraId: String?,
    usbCameras: List<UsbCameraDeviceInfo>,
    selectedUsbDeviceName: String?,
    activeUsbModes: List<UsbStreamModeOption>,
    selectedUsbMode: UsbStreamModeOption?,
    savedWifiCameras: List<WifiCameraProfile>,
    selectedWifiCameraId: String?,
    onUpdateMount: (FogVisionMountTransform) -> Unit,
    onSelectBuiltInCamera: (String) -> Unit,
    onRefreshUsb: () -> Unit,
    onConnectUsbCamera: (UsbCameraDeviceInfo) -> Unit,
    onSelectUsbMode: (UsbStreamModeOption) -> Unit,
    onSaveAndConnectWifi: (WifiCameraProfile) -> Unit,
    onSelectWifiCamera: (WifiCameraProfile) -> Unit,
    onDeleteWifiCamera: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val existingActive = savedWifiCameras.firstOrNull { it.id == selectedWifiCameraId }
    var wifiName by remember(selectedWifiCameraId) { mutableStateOf(existingActive?.name ?: "Dashcam Wi-Fi") }
    var wifiUrl by remember(selectedWifiCameraId) { mutableStateOf(existingActive?.url ?: "rtsp://192.168.1.254:554/live") }
    var wifiUser by remember(selectedWifiCameraId) { mutableStateOf(existingActive?.username.orEmpty()) }
    var wifiPass by remember(selectedWifiCameraId) { mutableStateOf(existingActive?.password.orEmpty()) }
    var wifiType by remember(selectedWifiCameraId) { mutableStateOf(existingActive?.streamType ?: WifiCameraStreamType.AUTO) }
    var rtspTcp by remember(selectedWifiCameraId) { mutableStateOf(existingActive?.rtspUseTcp ?: true) }
    var wifiError by remember { mutableStateOf<String?>(null) }
    var isProbing by remember { mutableStateOf(false) }
    var probedUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var probeNote by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = DialogBg,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Amber.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 680.dp)
                .testTag("fog_vision_input_dialog"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Camera Inputs & Mount", color = Amber, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Built-in · USB OTG (UVC) · Wi-Fi RTSP / MJPEG · Orientation & Mirror",
                            color = Color(0xFFB0B6C2),
                            fontSize = 11.sp,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = PureWhite)
                    }
                }

                HorizontalDivider(color = BorderCol)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // ── 1. Mount & Orientation ───────────────────────────────
                    Surface(
                        color = CardBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderCol),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.RotateRight, contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
                                    Text("MOUNT & ORIENTATION", color = Amber, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                                TextButton(onClick = { onUpdateMount(FogVisionMountTransform.DEFAULT) }) {
                                    Text("Reset", color = OfficialCyan, fontSize = 11.sp)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Auto-rotate from camera / display sensor", color = PureWhite, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = mountTransform.autoRotate,
                                    onCheckedChange = { onUpdateMount(mountTransform.copy(autoRotate = it)) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Amber),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(0, 90, 180, 270).forEach { deg ->
                                    FilterChip(
                                        selected = mountTransform.rotationOffsetDeg == deg,
                                        onClick = { onUpdateMount(mountTransform.copy(rotationOffsetDeg = deg)) },
                                        label = { Text(if (deg == 0) "0° Base" else "+$deg°", fontSize = 11.sp) },
                                        colors = chipColors(Amber),
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FilterChip(
                                    selected = mountTransform.mirrorH,
                                    onClick = { onUpdateMount(mountTransform.copy(mirrorH = !mountTransform.mirrorH)) },
                                    leadingIcon = { Icon(Icons.Filled.Flip, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    label = { Text("Mirror H (Rear)", fontSize = 11.sp) },
                                    colors = chipColors(OfficialCyan),
                                    modifier = Modifier.testTag("fv_mount_mirror_h"),
                                )
                                FilterChip(
                                    selected = mountTransform.flipV,
                                    onClick = { onUpdateMount(mountTransform.copy(flipV = !mountTransform.flipV)) },
                                    label = { Text("Flip V (Inverted)", fontSize = 11.sp) },
                                    colors = chipColors(OfficialCyan),
                                    modifier = Modifier.testTag("fv_mount_flip_v"),
                                )
                                FogVisionScaleMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = mountTransform.scaleMode == mode,
                                        onClick = { onUpdateMount(mountTransform.copy(scaleMode = mode)) },
                                        label = { Text(mode.label, fontSize = 11.sp) },
                                        colors = chipColors(TelemetryEmerald),
                                    )
                                }
                            }
                        }
                    }

                    // ── 2. Built-in & OS-External Cameras (Camera2) ──────────
                    Surface(
                        color = CardBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderCol),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(18.dp))
                                Text("BUILT-IN & EXTERNAL LENSES (CAMERA2)", color = TelemetryEmerald, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                            if (builtInCameras.isEmpty()) {
                                Text("No Camera2 sensors reported on this device.", color = Color(0xFF9EA5B2), fontSize = 11.5.sp)
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    builtInCameras.forEach { cam ->
                                        val isActive = sourceMode == FogVisionSourceMode.CAMERA &&
                                            (selectedCameraId == cam.id || (selectedCameraId == null && cam == builtInCameras.first()))
                                        FilterChip(
                                            selected = isActive,
                                            onClick = { onSelectBuiltInCamera(cam.id) },
                                            label = { Text("${cam.label} · ${cam.sensorOrientationDeg}°", fontSize = 11.sp) },
                                            colors = chipColors(TelemetryEmerald),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── 3. Direct USB OTG Cameras (UVC) ──────────────────────
                    Surface(
                        color = CardBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderCol),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Usb, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                                    Text("USB OTG CAMERAS (UVC)", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                                TextButton(onClick = onRefreshUsb) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Scan USB", color = OfficialCyan, fontSize = 11.sp)
                                }
                            }
                            if (usbCameras.isEmpty()) {
                                Text(
                                    "No USB Video Class (UVC) cameras detected. Plug in any USB webcam, dashcam, borescope/endoscope, night-vision cam, or HDMI-to-USB capture dongle via OTG (powered hub recommended for 1080p cameras).",
                                    color = Color(0xFF9EA5B2),
                                    fontSize = 11.sp,
                                )
                            } else {
                                usbCameras.forEach { dev ->
                                    val isActive = sourceMode == FogVisionSourceMode.USB_UVC && selectedUsbDeviceName == dev.deviceName
                                    Surface(
                                        color = if (isActive) OfficialCyan.copy(alpha = 0.14f) else Color(0xFF14171D),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, if (isActive) OfficialCyan else BorderCol),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(dev.displayName, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "USB ${dev.vidPidHex} · ${dev.interfaceSummary} · ${if (dev.hasPermission) "Permitted" else "Tap to allow"}",
                                                    color = if (dev.hasPermission) TelemetryEmerald else Amber,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                )
                                            }
                                            Button(
                                                onClick = { onConnectUsbCamera(dev) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (isActive) TelemetryEmerald else OfficialCyan,
                                                    contentColor = Color.Black,
                                                ),
                                                modifier = Modifier.height(32.dp),
                                            ) {
                                                Text(
                                                    when {
                                                        isActive -> "Active"
                                                        dev.hasPermission -> "Connect"
                                                        else -> "Allow"
                                                    },
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (activeUsbModes.isNotEmpty()) {
                                Text("USB Resolution / Format", color = Color(0xFFB0B6C2), fontSize = 10.5.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    activeUsbModes.take(10).forEach { m ->
                                        FilterChip(
                                            selected = selectedUsbMode == m,
                                            onClick = { onSelectUsbMode(m) },
                                            label = { Text(m.label, fontSize = 10.sp) },
                                            colors = chipColors(OfficialCyan),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── 4. Wi-Fi / Dashcam / IP Camera (RTSP / MJPEG / Shot) ─
                    Surface(
                        color = CardBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderCol),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Wifi, contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
                                    Text("WI-FI / DASHCAM / IP CAMERA", color = Amber, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                                TextButton(
                                    enabled = !isProbing,
                                    onClick = {
                                        isProbing = true
                                        probeNote = "Checking Wi-Fi gateway ports (554/8554/81/8080/80)…"
                                        scope.launch {
                                            val found = WifiMjpegStreamClient.probeGatewayCameraUrls(context)
                                            probedUrls = found
                                            probeNote = if (found.isEmpty()) {
                                                "No open camera ports on gateway — enter the camera IP manually."
                                            } else {
                                                "Found ${found.size} endpoint(s) — tap one below:"
                                            }
                                            isProbing = false
                                        }
                                    },
                                ) {
                                    Icon(Icons.Filled.Radar, contentDescription = null, tint = Amber, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isProbing) "Probing…" else "Probe AP", color = Amber, fontSize = 11.sp)
                                }
                            }

                            probeNote?.let { note ->
                                Text(note, color = Color(0xFFFFD27A), fontSize = 10.5.sp)
                            }
                            if (probedUrls.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    probedUrls.forEach { u ->
                                        FilterChip(
                                            selected = wifiUrl == u,
                                            onClick = {
                                                wifiUrl = u
                                                wifiType = WifiCameraUrlParser.inferStreamType(u)
                                                wifiError = null
                                            },
                                            label = { Text(u, fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                                            colors = chipColors(TelemetryEmerald),
                                        )
                                    }
                                }
                            }

                            // Quick presets
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                WifiCameraUrlParser.MOUNT_PRESETS.forEach { p ->
                                    FilterChip(
                                        selected = wifiUrl == p.sampleUrl,
                                        onClick = {
                                            wifiName = p.label
                                            wifiUrl = p.sampleUrl
                                            wifiType = p.streamType
                                            wifiError = null
                                        },
                                        label = { Text(p.label, fontSize = 10.5.sp) },
                                        colors = chipColors(Amber),
                                    )
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = wifiName,
                                    onValueChange = { wifiName = it },
                                    label = { Text("Label", fontSize = 10.sp) },
                                    singleLine = true,
                                    colors = wifiFieldColors(),
                                    modifier = Modifier.weight(0.38f),
                                )
                                OutlinedTextField(
                                    value = wifiUrl,
                                    onValueChange = {
                                        wifiUrl = it
                                        wifiError = null
                                    },
                                    label = { Text("Stream URL (rtsp:// or http://)", fontSize = 10.sp) },
                                    singleLine = true,
                                    colors = wifiFieldColors(),
                                    modifier = Modifier.weight(0.62f).testTag("fv_wifi_url_input"),
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = wifiUser,
                                    onValueChange = { wifiUser = it },
                                    label = { Text("Username (optional)", fontSize = 10.sp) },
                                    singleLine = true,
                                    colors = wifiFieldColors(),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = wifiPass,
                                    onValueChange = { wifiPass = it },
                                    label = { Text("Password (optional)", fontSize = 10.sp) },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    colors = wifiFieldColors(),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                WifiCameraStreamType.entries.forEach { t ->
                                    FilterChip(
                                        selected = wifiType == t,
                                        onClick = { wifiType = t },
                                        label = { Text(t.label, fontSize = 10.5.sp) },
                                        colors = chipColors(Amber),
                                    )
                                }
                                if (wifiType == WifiCameraStreamType.RTSP ||
                                    (wifiType == WifiCameraStreamType.AUTO && wifiUrl.trim().startsWith("rtsp", ignoreCase = true))
                                ) {
                                    FilterChip(
                                        selected = rtspTcp,
                                        onClick = { rtspTcp = true },
                                        label = { Text("RTP/TCP", fontSize = 10.5.sp) },
                                        colors = chipColors(OfficialCyan),
                                    )
                                    FilterChip(
                                        selected = !rtspTcp,
                                        onClick = { rtspTcp = false },
                                        label = { Text("RTP/UDP", fontSize = 10.5.sp) },
                                        colors = chipColors(OfficialCyan),
                                    )
                                }
                            }

                            wifiError?.let { err ->
                                Text(err, color = CrimsonRedline, fontSize = 11.sp)
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val parsed = WifiCameraUrlParser.parse(wifiUrl)
                                        if (parsed.isFailure) {
                                            wifiError = parsed.exceptionOrNull()?.message ?: "Invalid URL"
                                            return@Button
                                        }
                                        val p = parsed.getOrThrow()
                                        val profile = WifiCameraProfile(
                                            id = "wifi_${p.normalizedUrl.hashCode()}",
                                            name = wifiName.trim().ifBlank { p.host },
                                            url = p.normalizedUrl,
                                            streamType = wifiType,
                                            username = wifiUser.trim(),
                                            password = wifiPass,
                                            rtspUseTcp = rtspTcp,
                                        )
                                        onSaveAndConnectWifi(profile)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Color.Black),
                                    modifier = Modifier.weight(1f).testTag("fv_wifi_connect_btn"),
                                ) {
                                    Text("Connect & Save Wi-Fi Cam", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = onDismiss,
                                    border = BorderStroke(1.dp, BorderCol),
                                ) {
                                    Text("Close", color = PureWhite, fontSize = 12.sp)
                                }
                            }

                            if (savedWifiCameras.isNotEmpty()) {
                                HorizontalDivider(color = BorderCol)
                                Text("Saved Wi-Fi Cameras", color = Color(0xFFB0B6C2), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                savedWifiCameras.forEach { cam ->
                                    val isActive = sourceMode == FogVisionSourceMode.WIFI_CAMERA && cam.id == selectedWifiCameraId
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectWifiCamera(cam) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${cam.name} · ${cam.resolvedStreamType.label}${if (isActive) " (Active)" else ""}",
                                                color = if (isActive) TelemetryEmerald else PureWhite,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                cam.redactedUrl,
                                                color = Color(0xFF9EA5B2),
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(onClick = { onDeleteWifiCamera(cam.id) }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete camera", tint = CrimsonRedline, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun chipColors(accent: Color) = FilterChipDefaults.filterChipColors(
    selectedContainerColor = accent.copy(alpha = 0.24f),
    selectedLabelColor = accent,
    containerColor = Color(0xFF14171D),
    labelColor = Color(0xFFD5DAE3),
)

@Composable
private fun wifiFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Amber,
    unfocusedBorderColor = BorderCol,
    focusedLabelColor = Amber,
    unfocusedLabelColor = Color(0xFF9EA5B2),
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedContainerColor = Color(0xFF111318),
    unfocusedContainerColor = Color(0xFF111318),
)
