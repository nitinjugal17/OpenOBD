package com.example.openobd.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.SimulatorScenario
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.domain.transport.UsbElmCatalog
import com.example.openobd.ui.components.EmptyStateCard
import com.example.openobd.ui.components.SectionHeader
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald

@Composable
fun ScannerScreen(
    devices: List<ObdDevice>,
    isScanning: Boolean,
    scanStatus: String?,
    connection: ConnectionUiState,
    defaultWifiHost: String,
    defaultWifiPort: Int,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectDevice: (ObdDevice) -> Unit,
    onDisconnect: () -> Unit,
    onConnectWifi: (String, String) -> Unit,
    onStartSimulator: (SimulatorScenario) -> Unit,
    onSelectScenario: (SimulatorScenario) -> Unit,
    modifier: Modifier = Modifier,
    usbBaudRate: Int = UsbElmCatalog.BAUD_AUTO,
    usbHostSupported: Boolean = true,
    onRefreshUsb: () -> Unit = {},
    onSelectUsbBaudRate: (Int) -> Unit = {},
    onRetryConnection: () -> Unit = {},
    onSwitchBtTransport: (ObdDevice) -> Unit = onConnectDevice,
    onOpenCaptureGuide: (ObdDevice?) -> Unit = {},
    onOpenPerfWall: () -> Unit = {},
    onOpenPaceGuard: () -> Unit = {},
    onOpenCarXRay: () -> Unit = {},
    onOpenFogVision: () -> Unit = {},
    onOpenAndroidAuto: () -> Unit = {},
    onOpenMechObdium: () -> Unit = {},
    onOpenVpicGuides: () -> Unit = {},
    onOpenCharm: () -> Unit = {},
    onOpenStackHub: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    onOpenObscura: () -> Unit = {},
    onOpenConnectorHub: () -> Unit = {},
    onOpenMasterReport: () -> Unit = {},
    onOpenAllLibsHub: () -> Unit = {},
    onOpenVitalSnapshots: () -> Unit = {},
    vitalSummaryBadge: String = "AUTO",
    onOpenCrankAmps: () -> Unit = {},
    crankAmpsBadge: String = "LIVE A",
) {
    val context = LocalContext.current
    var wifiHost by remember(defaultWifiHost) { mutableStateOf(defaultWifiHost) }
    var wifiPort by remember(defaultWifiPort) { mutableStateOf(defaultWifiPort.toString()) }
    var showWifiOptions by remember { mutableStateOf(false) }
    var showUsbOptions by remember { mutableStateOf(false) }
    var showDemoOptions by remember { mutableStateOf(false) }
    var pendingConnectDevice by remember { mutableStateOf<ObdDevice?>(null) }

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasAllBtPermissions(): Boolean = requiredPermissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    var permissionsGranted by remember { mutableStateOf(hasAllBtPermissions()) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionsGranted = result.values.all { it }
        val pending = pendingConnectDevice
        pendingConnectDevice = null
        if (permissionsGranted) {
            if (pending != null) onConnectDevice(pending) else onStartScan()
        }
    }

    fun requestOrConnect(dev: ObdDevice) {
        val isBt = dev.transportType == TransportType.BLE || dev.transportType == TransportType.SPP
        if (!isBt || hasAllBtPermissions()) {
            onConnectDevice(dev)
        } else {
            pendingConnectDevice = dev
            permLauncher.launch(requiredPermissions)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "OPENOBD AI",
                        style = MaterialTheme.typography.displayMedium,
                        color = PureWhite,
                    )
                    Text(
                        text = "Multi-Protocol ELM327 & Konnwei Discovery",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
                val (badgeLabel, badgeColor) = when (connection.state) {
                    ConnectionState.CONNECTED -> "LINKED" to TelemetryEmerald
                    ConnectionState.CONNECTING, ConnectionState.INITIALIZING -> "INIT…" to AmberWarning
                    ConnectionState.ERROR -> "ERROR" to CrimsonRedline
                    ConnectionState.DISCONNECTED -> "OFFLINE" to GunmetalMuted
                }
                StatusPill(label = badgeLabel, color = badgeColor)
            }
        }

        // Always show explicit vehicle link health banner when not actively receiving live PIDs
        if (!connection.linkHealth.status.isHealthyLive) {
            item {
                val isLinking = connection.state == ConnectionState.CONNECTING ||
                    connection.state == ConnectionState.INITIALIZING
                com.example.openobd.ui.components.VehicleLinkStatusBanner(
                    health = connection.linkHealth,
                    onActionClick = when {
                        isLinking -> onDisconnect
                        !isScanning -> onStartScan
                        else -> null
                    },
                    actionLabel = if (isLinking) "Cancel" else "Scan",
                )
            }
        }

        // Active Init / Connection banner
        item {
            AnimatedVisibility(visible = connection.state != ConnectionState.DISCONNECTED) {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        when (connection.state) {
                            ConnectionState.CONNECTED -> TelemetryEmerald
                            ConnectionState.ERROR -> CrimsonRedline
                            else -> AmberWarning
                        }
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = connection.activeDevice?.name ?: "Adapter",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PureWhite,
                                )
                                Text(
                                    text = connection.errorMessage
                                        ?: connection.initReport?.protocolDescription
                                        ?: "Running ELM327 init handshake…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (connection.errorMessage != null) CrimsonRedline else GunmetalMuted,
                                )
                            }
                            if (connection.state == ConnectionState.CONNECTING ||
                                connection.state == ConnectionState.INITIALIZING
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = AmberWarning,
                                        strokeWidth = 2.dp,
                                    )
                                    OutlinedButton(
                                        onClick = onDisconnect,
                                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.8f)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("cancel_connect_button"),
                                    ) {
                                        Icon(Icons.Filled.Close, null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Cancel", color = AmberWarning)
                                    }
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onDisconnect,
                                    border = BorderStroke(1.dp, CrimsonRedline),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("disconnect_adapter_button"),
                                ) {
                                    Icon(Icons.Filled.Close, null, tint = CrimsonRedline, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Drop", color = CrimsonRedline)
                                }
                            }
                        }
                        if (connection.state == ConnectionState.ERROR) {
                            val activeDev = connection.activeDevice
                            val isDualModeBt = activeDev != null &&
                                (activeDev.transportType == TransportType.BLE || activeDev.transportType == TransportType.SPP) &&
                                Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(activeDev.address)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = onRetryConnection,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CrimsonRedline,
                                        contentColor = PureWhite,
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("retry_connect_button"),
                                ) {
                                    Text("Retry")
                                }
                                if (isDualModeBt) {
                                    val altLabel = if (activeDev.transportType == TransportType.BLE) "Try Classic BT" else "Try BLE"
                                    OutlinedButton(
                                        onClick = { onSwitchBtTransport(activeDev) },
                                        border = BorderStroke(1.dp, OfficialCyan),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("switch_bt_transport_button"),
                                    ) {
                                        Text(altLabel, color = OfficialCyan, maxLines = 1)
                                    }
                                }
                            }
                        }
                        if (connection.initLog.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ObsidianBlack)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                connection.initLog.takeLast(8).forEach { line ->
                                    val lineColor = when {
                                        line.startsWith("Error", ignoreCase = true) ||
                                            line.contains("TIMEOUT", ignoreCase = true) ||
                                            line.contains("DISCONNECTED", ignoreCase = true) -> CrimsonRedline
                                        line.startsWith("Warning", ignoreCase = true) ||
                                            line.startsWith("Preflight", ignoreCase = true) -> AmberWarning
                                        else -> TelemetryEmerald
                                    }
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = lineColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bluetooth Scan Action & Permission Card (Primary Action First!)
        item {
            SectionHeader(
                title = "Connect Your Car",
                subtitle = "Tap Scan to find Bluetooth / BLE OBD-II adapters (KONNWEI, ELM327, V-LINK, Veepeak)",
                trailing = {
                    val scale = if (isScanning) {
                        val pulse = rememberInfiniteTransition(label = "scan_pulse")
                        val animated by pulse.animateFloat(
                            initialValue = 1f,
                            targetValue = 1.12f,
                            animationSpec = infiniteRepeatable(
                                tween(650, easing = LinearEasing),
                                RepeatMode.Reverse,
                            ),
                            label = "scale",
                        )
                        animated
                    } else {
                        1f
                    }
                    Button(
                        onClick = {
                            if (isScanning) {
                                onStopScan()
                            } else if (hasAllBtPermissions()) {
                                permissionsGranted = true
                                onStartScan()
                            } else {
                                onRefreshUsb()
                                permLauncher.launch(requiredPermissions)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isScanning) ElevatedPanel else CrimsonRedline,
                            contentColor = PureWhite,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("bt_scan_toggle_button"),
                    ) {
                        Icon(
                            imageVector = if (isScanning) Icons.Filled.Stop else Icons.Filled.Radar,
                            contentDescription = if (isScanning) "Stop scan" else "Start scan",
                            modifier = Modifier
                                .size(18.dp)
                                .scale(scale),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isScanning) "Stop" else "Scan")
                    }
                },
            )
        }

        if (!permissionsGranted) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.BluetoothSearching, null, tint = AmberWarning)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                                    "Bluetooth Scan & Connect Required"
                                else
                                    "Location Permission Required for Legacy BT",
                                style = MaterialTheme.typography.titleSmall,
                                color = PureWhite,
                            )
                            Text(
                                text = "Grant permissions to auto-discover physical Konnwei & ELM327 dongles.",
                                style = MaterialTheme.typography.bodySmall,
                                color = GunmetalMuted,
                            )
                        }
                        OutlinedButton(
                            onClick = { permLauncher.launch(requiredPermissions) },
                            border = BorderStroke(1.dp, AmberWarning),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("grant_bt_permission_button"),
                        ) {
                            Text("Allow", color = AmberWarning)
                        }
                    }
                }
            }
        }

        if (!scanStatus.isNullOrBlank()) {
            item {
                Text(
                    text = scanStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberWarning,
                )
            }
        }

        if (devices.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Bluetooth,
                    title = if (isScanning) "Scanning BLE & Classic BT…" else "No Adapters Discovered Yet",
                    description = "Plug in a Bluetooth/BLE adapter, a USB OTG ELM327 cable, Wi-Fi TCP, or try Demo Mode below.",
                    accent = OfficialCyan,
                )
            }
        } else {
            items(devices, key = { it.id }) { dev ->
                DeviceRowCard(
                    device = dev,
                    isActive = connection.activeDevice?.id == dev.id && connection.state == ConnectionState.CONNECTED,
                    onClick = {
                        val isBt = dev.transportType == TransportType.BLE || dev.transportType == TransportType.SPP
                        if (!isBt || hasAllBtPermissions()) {
                            onConnectDevice(dev)
                        } else {
                            requestOrConnect(dev)
                            permLauncher.launch(requiredPermissions)
                        }
                    },
                )
            }
        }

        // USB OTG Serial Adapter Section (FTDI, CH340/CH341, CP210x, PL2303, CDC-ACM)
        item {
            val usbCount = devices.count { it.transportType == TransportType.USB }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.dp,
                    if (usbCount > 0) TelemetryEmerald.copy(alpha = 0.55f) else HairlineDivider,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showUsbOptions = !showUsbOptions }
                            .testTag("scanner_usb_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "USB Cable (OTG)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PureWhite,
                            )
                            Text(
                                text = when {
                                    !usbHostSupported -> "USB OTG host not advertised on this device"
                                    usbCount > 0 -> "$usbCount USB adapter(s) ready · Baud: ${UsbElmCatalog.formatBaudOption(usbBaudRate)}"
                                    else -> "FTDI, CH340, CP210x, PL2303, CDC-ACM · Baud: ${UsbElmCatalog.formatBaudOption(usbBaudRate)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (usbCount > 0) TelemetryEmerald else GunmetalMuted,
                            )
                        }
                        Icon(
                            Icons.Filled.Usb,
                            contentDescription = "USB OTG",
                            tint = if (usbCount > 0) TelemetryEmerald else OfficialCyan,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    AnimatedVisibility(visible = showUsbOptions) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Baud Rate (Auto probes 38400 → 115200 → 9600 → 57600 → 230400 → 500000):",
                                style = MaterialTheme.typography.labelSmall,
                                color = SteelSilver,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                UsbElmCatalog.BAUD_OPTIONS.forEach { baud ->
                                    val selected = usbBaudRate == baud
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectUsbBaudRate(baud) },
                                        label = { Text(UsbElmCatalog.formatBaudOption(baud), style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = OfficialCyan.copy(alpha = 0.25f),
                                            selectedLabelColor = OfficialCyan,
                                            containerColor = ElevatedPanel,
                                            labelColor = SteelSilver,
                                        ),
                                        modifier = Modifier.testTag("usb_baud_chip_$baud"),
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onRefreshUsb,
                                border = BorderStroke(1.dp, OfficialCyan),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("usb_refresh_button"),
                            ) {
                                Icon(Icons.Filled.Usb, null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Refresh USB Adapters", color = OfficialCyan)
                            }
                        }
                    }
                }
            }
        }

        // Wi-Fi OBD-II TCP Section (Compact Collapsible)
        item {
            Spacer(Modifier.height(4.dp))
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showWifiOptions = !showWifiOptions }
                            .testTag("scanner_wifi_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wi-Fi Adapter (Optional)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PureWhite)
                            Text("Default: $wifiHost:$wifiPort · tap to ${if (showWifiOptions) "hide" else "configure"}", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        }
                        Icon(Icons.Filled.Wifi, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                    }
                    AnimatedVisibility(visible = showWifiOptions) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = wifiHost,
                                    onValueChange = { wifiHost = it },
                                    label = { Text("IP Address") },
                                    singleLine = true,
                                    colors = openObdTextFieldColors(),
                                    modifier = Modifier
                                        .weight(1.7f)
                                        .testTag("wifi_host_input"),
                                )
                                OutlinedTextField(
                                    value = wifiPort,
                                    onValueChange = { wifiPort = it.filter(Char::isDigit) },
                                    label = { Text("Port") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = openObdTextFieldColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("wifi_port_input"),
                                )
                            }
                            OutlinedButton(
                                onClick = { onConnectWifi(wifiHost, wifiPort) },
                                border = BorderStroke(1.dp, OfficialCyan),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wifi_connect_button"),
                            ) {
                                Icon(Icons.Filled.Wifi, null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Connect Wi-Fi Adapter", color = OfficialCyan)
                            }
                        }
                    }
                }
            }
        }

        // Dedicated Home Page shortcut to One-Page Live Telemetry Wall
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPerfWall() }
                    .testTag("scanner_open_perf_wall"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Dashboard, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "One-Page Live Wall",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "Dyno, G-Force, EGT, Noise & all 16 vehicle vitals visible together on one screen.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("1-PAGE", TelemetryEmerald, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Interactive 3D Live Car X-Ray
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenCarXRay() }
                    .testTag("scanner_open_car_3d"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Filled.ViewInAr,
                        contentDescription = null,
                        tint = OfficialCyan,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "3D Live Car X-Ray",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "Interactive inside/outside car, live module voltage/watts & always-on noise map.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("3D LIVE", OfficialCyan, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Safe Pace Guard (live GPS speed limits, hazards & ETA)
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPaceGuard() }
                    .testTag("scanner_open_pace_guard"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Safe Pace Guard (GPS)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "Auto live GPS, road speed limits, hazards, smart ETA, full screen & always-on.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("PACE", OfficialCyan, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Android Auto Head Unit (Crankshaft-inspired)
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenAndroidAuto() }
                    .testTag("scanner_open_android_auto"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Android Auto Head Unit",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "Crankshaft-style receiver: USB AOAP, Wireless :5277, BT RFCOMM, Reverse Cam & Day/Night.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("AA HU", OfficialCyan, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to All-Libs Unified Hub, Smart Cleanup & Guided Help
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, OfficialCyan.copy(alpha = 0.85f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenAllLibsHub() }
                    .testTag("scanner_open_all_libs_hub"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Build, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "All-Libs Hub, Cleanup & Help",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = PureWhite,
                        )
                        Text(
                            "Select & run all 18 libs for detected model · Collated DTCs · Safe Cleanup & Verify · Guided Next Steps.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("ALL-18", OfficialCyan, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Master Regressive Report, OBDex & DIY Repair Manual
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenMasterReport() }
                    .testTag("scanner_open_master_report"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Build, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Master Regressive Report & Manual",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "OBDex CC0 (9,533 DTCs + 132 PIDs) · All 17 libs, trip drift, live sync & DIY Repair Manual.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("ALL-17", TelemetryEmerald, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Collated 3-Lib Report (Wal33D + gor3a + MeterApp)
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenConnectorHub() }
                    .testTag("scanner_open_connector_hub"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Collated Vehicle Report (All Libs)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "Wal33D 18.6K OEM DTCs · gor3a 31.5K engines · MeterApp 228K global rows + live OBD diff.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("1.2 MB", OfficialCyan, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to NHTSA vPIC API & iFixit Repair Guides
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenVpicGuides() }
                    .testTag("scanner_open_vpic_guides"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "NHTSA vPIC & Repair Guides",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "Free gov 17-digit VIN/WMI API + offline SQLite import + step-by-step iFixit API 2.0 guides.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("API", OfficialCyan, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Operation CHARM (charm.li) auto-fetch manuals
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenCharm() }
                    .testTag("scanner_open_charm"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "LEMON & CHARM Manuals",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "Auto-fetch 1960–2025 repair, wiring PNGs & DTC docs from lemon-manuals.la + charm.li (offline cached).",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("1960-2025", AmberWarning, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Federated 4-Layer Vehicle Stack
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenStackHub() }
                    .testTag("scanner_open_stack_hub"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Federated 4-Layer Vehicle Stack",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "IN↔Global twins · CHARM/CardiagN · opendbc/OBDb · boodmo OEM · PCB ICs · free PubChem fluids & DDL.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("4-LAYER", OfficialCyan, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Obscura Web Automation Hub (h4ckf0r0day/obscura MCP + Direct fallback)
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenObscura() }
                    .testTag("scanner_open_obscura"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Obscura Web Automation Hub",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "One-tap check & Vault pull via Obscura MCP (or Android Direct) — stops cleanly on 403/CAPTCHA.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("AUTO-PULL", OfficialCyan, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Offline Diagrams & Datasheets Vault
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenVault() }
                    .testTag("scanner_open_vault"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Offline Diagrams & Datasheets Vault",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "Cached CHARM wiring PNGs, PubChem 2D images, PDF datasheets, MIT DBCs & browser Share-Back.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("VAULT", TelemetryEmerald, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Open-Mechanic (MIT) & OBDium (GPL-3.0) offline DB
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenMechObdium() }
                    .testTag("scanner_open_mech_obdium"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Open-Mechanic & OBDium (Offline)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "4,730 DTCs (severity + J2012), 127 GME Mode-22 PIDs, 165 Mode-01 refs & 1,127 replay frames.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("51 KB", TelemetryEmerald, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Fog Vision (Internal GPU GLSL Dehazing)
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFFFFB300).copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenFogVision() }
                    .testTag("scanner_open_fog_vision"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, tint = Color(0xFFFFB300), modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Fog Vision (Internal GPU)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "Real-time GLSL dehazing, Sobel amber lane assist, night boost & compare split.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("GPU", Color(0xFFFFB300), dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Multi-Trip Vital Snapshots & Storage Analyzer
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenVitalSnapshots() }
                    .testTag("scanner_open_vital_snapshots"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Vital Snapshots & Trip Diff",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "Auto-save vital logs at interval, compare trips for discrepancies & inspect storage quota.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill(vitalSummaryBadge, TelemetryEmerald, dot = false)
                }
            }
        }

        // Dedicated Home Page shortcut to Crank Breakout & Live Amp Generation / Draw
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenCrankAmps() }
                    .testTag("scanner_open_crank_amps"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Radar, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Crank Breakout & Live Amps",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "Logs post-connect crank sag, brownouts, amps drawn, alternator generation & Ah balance.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill(crankAmpsBadge, AmberWarning, dot = false)
                }
            }
        }

        // Model-aware BLE / USB / Wi-Fi Setup Guide & Live Protocol Capture Shortcut
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenCaptureGuide(connection.activeDevice ?: devices.firstOrNull()) }
                    .testTag("scanner_open_capture_guide"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.Verified, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Adapter Setup Guide & Live Capture",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        Text(
                            "Model-specific BLE/USB/Wi-Fi pairing steps, GATT/MTU diagnostics, protocol check & raw hex sensor audit.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                    StatusPill("GUIDE", OfficialCyan, dot = false)
                }
            }
        }

        // Quiet Collapsible Demo / Simulator Card (moved below real adapters!)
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDemoOptions = !showDemoOptions }
                            .testTag("scanner_demo_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("No adapter? Try Demo Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PureWhite)
                            Text("Explore gauges & checks without plugging into a car.", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        }
                        OutlinedButton(
                            onClick = { onStartSimulator(connection.simulatorScenario) },
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("start_simulator_button"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Demo", color = OfficialCyan)
                        }
                    }
                    AnimatedVisibility(visible = showDemoOptions) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Choose a sample car scenario:", style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SimulatorScenario.entries.forEach { scenario ->
                                    val selected = connection.simulatorScenario == scenario
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectScenario(scenario) },
                                        label = { Text(scenario.displayName, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = OfficialCyan.copy(alpha = 0.25f),
                                            selectedLabelColor = OfficialCyan,
                                            containerColor = ElevatedPanel,
                                            labelColor = SteelSilver,
                                        ),
                                        modifier = Modifier.testTag("scenario_chip_${scenario.name}"),
                                    )
                                }
                            }
                            Button(
                                onClick = { onStartSimulator(connection.simulatorScenario) },
                                colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Start Demo (${connection.simulatorScenario.displayName})", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceRowCard(
    device: ObdDevice,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("obd_device_card_${device.id}"),
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            when {
                isActive -> TelemetryEmerald
                device.isKnownObdSignature -> CrimsonRedline.copy(alpha = 0.55f)
                else -> HairlineDivider
            }
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isActive -> TelemetryEmerald.copy(alpha = 0.16f)
                            device.isKnownObdSignature -> CrimsonRedline.copy(alpha = 0.15f)
                            else -> ElevatedPanel
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when {
                        isActive && device.transportType == TransportType.USB -> Icons.Filled.Usb
                        isActive -> Icons.Filled.BluetoothConnected
                        device.transportType == TransportType.USB -> Icons.Filled.Usb
                        device.transportType == TransportType.WIFI -> Icons.Filled.Wifi
                        else -> Icons.Filled.Bluetooth
                    },
                    contentDescription = device.transportType.label,
                    tint = when {
                        isActive -> TelemetryEmerald
                        device.isKnownObdSignature -> CrimsonRedline
                        else -> GunmetalMuted
                    },
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (device.isKnownObdSignature) {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = "Known OBD signature",
                            tint = TelemetryEmerald,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = device.address,
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                    Text(
                        text = device.transportType.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = OfficialCyan,
                    )
                    device.usbChipset?.let { chip ->
                        Text(
                            text = chip,
                            style = MaterialTheme.typography.labelSmall,
                            color = TelemetryEmerald,
                        )
                    }
                    device.rssi?.let {
                        Text(
                            text = "${it} dBm",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalDim,
                        )
                    }
                }
            }
            StatusPill(
                label = if (isActive) "LIVE" else (device.matchedSignature ?: "CONNECT"),
                color = if (isActive) TelemetryEmerald else if (device.isKnownObdSignature) CrimsonRedline else SteelSilver,
                dot = isActive,
            )
        }
    }
}

@Composable
fun openObdTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CrimsonRedline,
    unfocusedBorderColor = HairlineDivider,
    focusedLabelColor = CrimsonRedline,
    unfocusedLabelColor = GunmetalMuted,
    focusedTextColor = PureWhite,
    unfocusedTextColor = SteelSilver,
    cursorColor = CrimsonRedline,
    focusedContainerColor = ObsidianBlack,
    unfocusedContainerColor = ObsidianBlack,
)
