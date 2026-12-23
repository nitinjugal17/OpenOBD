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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Verified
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
) {
    val context = LocalContext.current
    var wifiHost by remember(defaultWifiHost) { mutableStateOf(defaultWifiHost) }
    var wifiPort by remember(defaultWifiPort) { mutableStateOf(defaultWifiPort.toString()) }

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
        if (permissionsGranted) onStartScan()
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
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = CrimsonRedline,
                                    strokeWidth = 2.dp,
                                )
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
                        if (connection.initLog.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ObsidianBlack)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                connection.initLog.takeLast(6).forEach { line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TelemetryEmerald,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Virtual ELM327 Simulator Card (instant test mode)
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.6f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(CrimsonContainer.copy(alpha = 0.65f), CarbonSurface)
                            )
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(CrimsonRedline.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DirectionsCar,
                                contentDescription = null,
                                tint = CrimsonRedline,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "VIRTUAL ELM327 SIMULATOR",
                                style = MaterialTheme.typography.titleLarge,
                                color = PureWhite,
                            )
                            Text(
                                text = "Test live PID hex frames, anomalies, DTC clear & AI fixes without a car.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SteelSilver,
                            )
                        }
                    }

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
                                label = {
                                    Text(
                                        text = scenario.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonRedline,
                                    selectedLabelColor = PureWhite,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = HairlineDivider,
                                    selectedBorderColor = CrimsonRedline,
                                ),
                                modifier = Modifier.testTag("scenario_chip_${scenario.name}"),
                            )
                        }
                    }

                    Button(
                        onClick = { onStartSimulator(connection.simulatorScenario) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("start_simulator_button"),
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Launch Simulator (${connection.simulatorScenario.displayName})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }

        // Bluetooth Scan Action & Permission Card
        item {
            SectionHeader(
                title = "Bluetooth & BLE Adapters",
                subtitle = "Tags KONNWEI, KDIAG, OBDII, ELM327, V-LINK, VEEPEAK & CARISTA",
                trailing = {
                    val pulse = rememberInfiniteTransition(label = "scan_pulse")
                    val scale by pulse.animateFloat(
                        initialValue = 1f,
                        targetValue = if (isScanning) 1.12f else 1f,
                        animationSpec = infiniteRepeatable(
                            tween(650, easing = LinearEasing),
                            RepeatMode.Reverse,
                        ),
                        label = "scale",
                    )
                    Button(
                        onClick = {
                            if (isScanning) {
                                onStopScan()
                            } else if (hasAllBtPermissions()) {
                                permissionsGranted = true
                                onStartScan()
                            } else {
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
                    description = "Plug your Konnwei or ELM327 adapter into the OBD-II port with ignition ON, then tap Scan — or connect via Wi-Fi TCP or the Virtual Simulator above.",
                    accent = OfficialCyan,
                )
            }
        } else {
            items(devices, key = { it.id }) { dev ->
                DeviceRowCard(
                    device = dev,
                    isActive = connection.activeDevice?.id == dev.id && connection.state == ConnectionState.CONNECTED,
                    onClick = { onConnectDevice(dev) },
                )
            }
        }

        // Wi-Fi OBD-II TCP Section
        item {
            Spacer(Modifier.height(4.dp))
            SectionHeader(
                title = "Wi-Fi OBD-II (TCP)",
                subtitle = "Connect directly to Wi-Fi ELM327 adapters (default 192.168.0.10:35000)",
            )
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
                        Text("Connect Wi-Fi OBD-II Socket", color = OfficialCyan)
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
                        isActive -> Icons.Filled.BluetoothConnected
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
