package com.example.openobd.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.data.settings.UserSettings
import com.example.openobd.domain.ai.CloudAiProvider
import com.example.openobd.domain.ai.DeviceAiCapabilities
import com.example.openobd.domain.ai.LocalLlmBackend
import com.example.openobd.domain.ai.LocalModelRuntimeStatus
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.ui.components.SectionHeader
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    modelImportStatus: String?,
    cloudTestStatus: String?,
    deviceAiCapabilities: DeviceAiCapabilities,
    localModelStatus: LocalModelRuntimeStatus,
    onRefreshDeviceAiCapabilities: () -> Unit,
    onSetLocalModelBackend: (LocalLlmBackend) -> Unit,
    onSetLocalModelMaxTokens: (Int) -> Unit,
    onWarmUpLocalModel: () -> Unit,
    onUnloadLocalModel: () -> Unit,
    onSetSimpleMode: (Boolean) -> Unit = {},
    onSetUnitSystem: (UnitSystem) -> Unit,
    onUpdateProvider: (CloudAiProvider) -> Unit,
    onSaveCloudCredentials: (String, String, String) -> Unit,
    onClearApiKey: () -> Unit,
    onTestCloudConnection: (String, String, String) -> Unit,
    onSetForceOffline: (Boolean) -> Unit,
    onImportLocalModel: (Uri) -> Unit,
    onClearLocalModel: () -> Unit,
    onSaveWifiDefaults: (String, String) -> Unit,
    onSetUsbBaudRate: (Int) -> Unit = {},
    onSetImmersiveFullScreen: (Boolean) -> Unit = {},
    onSetKeepScreenAwake: (Boolean) -> Unit = {},
    onSetShowOverLockScreen: (Boolean) -> Unit = {},
    onSetTouchLockHoldMs: (Int) -> Unit = {},
    onLockScreenNow: () -> Unit = {},
    dtcClearLocked: Boolean = true,
    onSetDtcClearLocked: (Boolean) -> Unit = {},
    obdLogSizeBytes: Long = 0L,
    onReadObdLog: () -> String = { "" },
    onClearObdLog: () -> Unit = {},
    onExportObdLog: () -> Unit = {},
    vitalStorageSummary: String = "",
    onOpenVitalSnapshots: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showLogDialog by remember { mutableStateOf(false) }
    var logDialogText by remember { mutableStateOf("") }
    var apiKey by remember(settings.cloudProvider, settings.cloudApiKey) { mutableStateOf(settings.cloudApiKey) }
    var baseUrl by remember(settings.cloudProvider, settings.cloudBaseUrl) { mutableStateOf(settings.cloudBaseUrl) }
    var modelName by remember(settings.cloudProvider, settings.cloudModelName) { mutableStateOf(settings.cloudModelName) }
    var showKey by remember { mutableStateOf(false) }

    var wifiHost by remember(settings.wifiHost) { mutableStateOf(settings.wifiHost) }
    var wifiPort by remember(settings.wifiPort) { mutableStateOf(settings.wifiPort.toString()) }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportLocalModel(uri)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("SETTINGS & GUIDES", style = MaterialTheme.typography.headlineLarge, color = PureWhite)
            Text(
                "Units, encrypted API keys, offline Gemma model, and testing walkthroughs",
                style = MaterialTheme.typography.bodySmall,
                color = GunmetalMuted,
            )
        }

        // Simple vs Pro Layout Mode Toggle (easiest first!)
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("settings_simple_pro_card"),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("APP COMPLEXITY", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                    Text(
                        if (settings.simpleModeEnabled) {
                            "Simple Mode is ON — plain-English labels, fewer buttons, and Pro tools organized inside the Tools menu."
                        } else {
                            "Pro Mode is ON — all engineering shortcuts (HDS, OBDb, opendbc, Caruspex, UDS, raw hex) are shown directly."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = settings.simpleModeEnabled,
                            onClick = { onSetSimpleMode(true) },
                            label = { Text("Simple (Recommended)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TelemetryEmerald.copy(alpha = 0.25f),
                                selectedLabelColor = TelemetryEmerald,
                            ),
                            modifier = Modifier.testTag("settings_mode_simple"),
                        )
                        FilterChip(
                            selected = !settings.simpleModeEnabled,
                            onClick = { onSetSimpleMode(false) },
                            label = { Text("Pro / Engineering") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmberWarning.copy(alpha = 0.25f),
                                selectedLabelColor = AmberWarning,
                            ),
                            modifier = Modifier.testTag("settings_mode_pro"),
                        )
                    }
                }
            }
        }

        // Units Toggle
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("MEASUREMENT UNITS", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        UnitSystem.entries.forEach { unit ->
                            val selected = settings.unitSystem == unit
                            FilterChip(
                                selected = selected,
                                onClick = { onSetUnitSystem(unit) },
                                label = { Text(unit.displayName, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonRedline,
                                    selectedLabelColor = PureWhite,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                                modifier = Modifier.testTag("unit_chip_${unit.name}"),
                            )
                        }
                    }
                }
            }
        }

        // Display, Full-Screen & Lock Screen Options
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().testTag("settings_display_lock_card"),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("DISPLAY, FULL-SCREEN & LOCK", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                    Text(
                        "Configure immersive full-screen telemetry, keep-awake, read-only lock-screen display, and touch-lock protection for mounts & track use.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Immersive Full-Screen Mode", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                            Text("Hides system status/nav bars and app navigation chrome.", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                        }
                        Switch(
                            checked = settings.immersiveFullScreen,
                            onCheckedChange = onSetImmersiveFullScreen,
                            modifier = Modifier.testTag("switch_immersive_fullscreen"),
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Keep Screen Awake", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                            Text("On by default — prevents screen sleep whenever OpenOBD AI is open.", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                        }
                        Switch(
                            checked = settings.keepScreenAwake,
                            onCheckedChange = onSetKeepScreenAwake,
                            modifier = Modifier.testTag("switch_keep_awake"),
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Show Over Lock Screen", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                            Text("Read-only telemetry visible above Android keyguard. Never bypasses device unlock.", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                        }
                        Switch(
                            checked = settings.showOverLockScreen,
                            onCheckedChange = onSetShowOverLockScreen,
                            modifier = Modifier.testTag("switch_show_over_lock"),
                        )
                    }

                    Text("Hold-to-Unlock Duration", style = MaterialTheme.typography.labelMedium, color = SteelSilver)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.example.openobd.domain.display.HoldToUnlockPreset.entries.forEach { preset ->
                            val sel = com.example.openobd.domain.display.HoldToUnlockPreset.fromMs(settings.touchLockHoldMs) == preset
                            FilterChip(
                                selected = sel,
                                onClick = { onSetTouchLockHoldMs(preset.durationMs) },
                                label = { Text(preset.label, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan,
                                    selectedLabelColor = ObsidianBlack,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                            )
                        }
                    }

                    Button(
                        onClick = onLockScreenNow,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("settings_lock_now_button"),
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Lock Touch Screen Now", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Cloud AI Credentials (EncryptedSharedPreferences)
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Cloud, null, tint = OfficialCyan)
                            Text("CLOUD AI ENGINE", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                        }
                        StatusPill(
                            label = if (settings.isKeyStorageEncrypted) "AES-256" else "UNENCRYPTED",
                            color = if (settings.isKeyStorageEncrypted) TelemetryEmerald else AmberWarning,
                            dot = false,
                        )
                    }

                    Text(
                        "Supply your own API key to unlock broken-part image identification and live official-website verification (Google Search grounding built into Gemini).",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CloudAiProvider.entries.forEach { provider ->
                            val selected = settings.cloudProvider == provider
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateProvider(provider) },
                                label = { Text(provider.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan,
                                    selectedLabelColor = ObsidianBlack,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key (stored encrypted on device)") },
                        leadingIcon = { Icon(Icons.Filled.Lock, null, tint = TelemetryEmerald) },
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "Toggle key visibility",
                                    tint = GunmetalMuted,
                                )
                            }
                        },
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_api_key_input"),
                    )

                    OutlinedTextField(
                        value = modelName,
                        onValueChange = { modelName = it },
                        label = { Text("Model Name") },
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("API Base URL") },
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveCloudCredentials(apiKey, baseUrl, modelName) },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_cloud_ai_button"),
                        ) {
                            Text("Save Key", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onTestCloudConnection(apiKey, baseUrl, modelName) },
                            border = BorderStroke(1.dp, OfficialCyan),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Test Link", color = OfficialCyan)
                        }
                        if (settings.cloudApiKey.isNotBlank()) {
                            IconButton(onClick = {
                                apiKey = ""
                                onClearApiKey()
                            }) {
                                Icon(Icons.Filled.Delete, "Clear API key", tint = CrimsonRedline)
                            }
                        }
                    }

                    cloudTestStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (status.startsWith("OK")) TelemetryEmerald else AmberWarning,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Force Offline / Local-Only Mode", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                            Text("Always route to MediaPipe Gemma even if a Cloud key is saved.", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                        }
                        Switch(
                            checked = settings.forceOfflineMode,
                            onCheckedChange = onSetForceOffline,
                            colors = SwitchDefaults.colors(checkedTrackColor = AmberWarning),
                            modifier = Modifier.testTag("force_offline_switch"),
                        )
                    }
                }
            }
        }

        // Local On-Device MediaPipe Gemma Model
        item {
            OfflineModelSettingsCard(
                settings = settings,
                capabilities = deviceAiCapabilities,
                runtimeStatus = localModelStatus,
                modelImportStatus = modelImportStatus,
                onRefreshCapabilities = onRefreshDeviceAiCapabilities,
                onSelectBackend = onSetLocalModelBackend,
                onSelectMaxTokens = onSetLocalModelMaxTokens,
                onImportModel = { modelPickerLauncher.launch(arrayOf("*/*")) },
                onWarmUpModel = onWarmUpLocalModel,
                onUnloadModel = onUnloadLocalModel,
                onClearModel = onClearLocalModel,
            )
        }

        // Default Wi-Fi OBD endpoint
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("DEFAULT WI-FI OBD-II SOCKET", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = wifiHost,
                            onValueChange = { wifiHost = it },
                            label = { Text("IP Address") },
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1.7f),
                        )
                        OutlinedTextField(
                            value = wifiPort,
                            onValueChange = { wifiPort = it.filter(Char::isDigit) },
                            label = { Text("Port") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedButton(
                        onClick = { onSaveWifiDefaults(wifiHost, wifiPort) },
                        border = BorderStroke(1.dp, HairlineDivider),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Save Default Endpoint", color = SteelSilver)
                    }
                }
            }
        }

        // Default USB Serial Baud Rate
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("USB ELM327 SERIAL BAUD RATE", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                    Text(
                        "Keep on Auto for FTDI, CH340, CP210x, PL2303 & CDC-ACM cables unless your adapter requires a fixed speed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.example.openobd.domain.transport.UsbElmCatalog.BAUD_OPTIONS.forEach { baud ->
                            val selected = settings.usbBaudRate == baud
                            FilterChip(
                                selected = selected,
                                onClick = { onSetUsbBaudRate(baud) },
                                label = {
                                    Text(
                                        com.example.openobd.domain.transport.UsbElmCatalog.formatBaudOption(baud),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.25f),
                                    selectedLabelColor = OfficialCyan,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                                modifier = Modifier.testTag("settings_usb_baud_$baud"),
                            )
                        }
                    }
                }
            }
        }

        // Built-in Step-by-Step Sideload & Simulator Guides
        item {
            SectionHeader(title = "Setup & Testing Guides")
            Spacer(Modifier.height(8.dp))
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("1. Sideloading a Quantized Gemma Model (Offline AI)", style = MaterialTheme.typography.titleSmall, color = AmberWarning)
                    Text(
                        "• Download a MediaPipe-compatible quantized model such as Gemma-3-1B-IT (.task) or Gemma-2-2B-IT (.bin) from Hugging Face (LiteRT Community).\n" +
                            "• Copy it to your phone Downloads folder and tap 'Import .bin / .task' above — the app copies it into private storage with zero broad storage permissions.\n" +
                            "• Or push via ADB for dev testing:\n  adb push gemma3-1b-it-int4.task /sdcard/Download/\n  then select it via 'Import .bin / .task'.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("2. Testing With an ELM327 Simulator (Before Real Car)", style = MaterialTheme.typography.titleSmall, color = TelemetryEmerald)
                    Text(
                        "• Built-in Mode: Open Scanner → pick any fault scenario (Lean Leak, Overheat, Thermostat Open, Weak Alternator, Idle Misfire, MAF Fault) → tap 'Launch Simulator'. Every reading travels as genuine hex ELM327 frames through the real PID parser, DTC decoder, and Anomaly Detector.\n" +
                            "• External Simulator: Run ELM327-emulator on a laptop (TCP port 35000) or pair an Arduino/CAN simulator dongle, then enter its IP:35000 under Wi-Fi OBD-II (TCP) or scan Bluetooth.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                }
            }
        }

        // Real-Vehicle Safety Lock & Persistent Diagnostic Session Log
        item {
            SectionHeader(title = "Safety Lock & Diagnostic Log")
            Spacer(Modifier.height(8.dp))
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, (if (dtcClearLocked) TelemetryEmerald else AmberWarning).copy(alpha = 0.5f)),
                modifier = Modifier.testTag("settings_safety_and_log_card"),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("DTC Clear Safety Lock", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                            Text(
                                if (dtcClearLocked) {
                                    "ON — blocks Mode 04 & UDS 14 clears so the engine light cannot turn off accidentally."
                                } else {
                                    "OFF — Mode 04 & UDS 14 fault clears are unlocked for this vehicle."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (dtcClearLocked) TelemetryEmerald else AmberWarning,
                            )
                        }
                        Switch(
                            checked = dtcClearLocked,
                            onCheckedChange = onSetDtcClearLocked,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = PureWhite,
                                checkedTrackColor = TelemetryEmerald,
                            ),
                            modifier = Modifier.testTag("settings_dtc_clear_lock_switch"),
                        )
                    }
                    HorizontalDivider(color = HairlineDivider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Vital Snapshots & Multi-Trip Storage", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                            Text(
                                vitalStorageSummary.ifBlank {
                                    val cfg = settings.vitalSnapshotConfig
                                    val perHr = (3600 / cfg.intervalSec.coerceAtLeast(1))
                                    "Auto ${if (cfg.autoRecordEnabled) "ON" else "OFF"} · every ${cfg.intervalSec}s ($perHr logs/hr) · ${cfg.maxStorageMb} MB quota"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = GunmetalMuted,
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenVitalSnapshots,
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                            modifier = Modifier.testTag("settings_open_vital_snapshots_button"),
                        ) {
                            Text("Manage", color = OfficialCyan, maxLines = 1, softWrap = false)
                        }
                    }
                    HorizontalDivider(color = HairlineDivider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val sizeKb = (obdLogSizeBytes / 1024L).coerceAtLeast(if (obdLogSizeBytes > 0L) 1L else 0L)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Persistent OBD Session Log", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                            Text(
                                "Stores connect/disconnect, TX/RX, timeout & clear traces on-device ($sizeKb KB / 512 KB cap).",
                                style = MaterialTheme.typography.bodySmall,
                                color = GunmetalMuted,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    logDialogText = onReadObdLog().ifBlank { "No OBD diagnostic log entries recorded yet." }
                                    showLogDialog = true
                                },
                                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)),
                                modifier = Modifier.testTag("settings_view_obd_log_button"),
                            ) {
                                Text("View Log", color = TelemetryEmerald, maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = onExportObdLog,
                                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                                modifier = Modifier.testTag("settings_export_obd_log_button"),
                            ) {
                                Text("Export", color = OfficialCyan, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLogDialog) {
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            containerColor = CarbonSurface,
            title = { Text("OBD Diagnostic Session Log", color = PureWhite, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .background(ObsidianBlack, RoundedCornerShape(10.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                ) {
                    Text(
                        text = logDialogText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = PureWhite,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLogDialog = false }) {
                    Text("Close", color = OfficialCyan)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("OpenOBD Log", logDialogText))
                    }) {
                        Text("Copy", color = TelemetryEmerald)
                    }
                    TextButton(onClick = {
                        onClearObdLog()
                        logDialogText = "Log cleared."
                    }) {
                        Text("Clear", color = AmberWarning)
                    }
                }
            },
        )
    }
}
