package com.example.openobd.ui.car3d

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.openobd.domain.acoustics.AcousticAnalyzerUiState
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.car3d.Car3dCamera
import com.example.openobd.domain.car3d.Car3dDetailTarget
import com.example.openobd.domain.car3d.Car3dGuideAction
import com.example.openobd.domain.car3d.Car3dGuideStep
import com.example.openobd.domain.car3d.Car3dHubGuideEngine
import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.car3d.Car3dPartState
import com.example.openobd.domain.car3d.Car3dSceneSnapshot
import com.example.openobd.domain.car3d.Car3dTurntableEngine
import com.example.openobd.domain.car3d.CarCameraPreset
import com.example.openobd.domain.car3d.CarShellMode
import com.example.openobd.domain.car3d.ElectricalTopologySnapshot
import com.example.openobd.domain.car3d.EngineGeometrySpec
import com.example.openobd.domain.car3d.EngineInternalsCalculator
import com.example.openobd.domain.car3d.InternalLibCard
import com.example.openobd.domain.car3d.PinDisplayMode
import com.example.openobd.domain.car3d.TurntableAngleFrame
import com.example.openobd.domain.egt.EgtMonitorUiState
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.VehicleDetectionResult
import com.example.openobd.domain.obd.VehicleLockState
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.domain.transport.VehicleLinkHealth
import com.example.openobd.domain.transport.VehicleLinkStatus
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale
import kotlin.math.roundToInt

private enum class CarViewportMode(val label: String) {
    ORBIT_3D("Orbit 3D"),
    ENGINE_CUTAWAY("Pistons"),
    CAD_WIREFRAME("CAD Mesh"),
}

@Composable
fun Car3dXRayScreen(
    scene: Car3dSceneSnapshot,
    engineSpec: EngineGeometrySpec,
    electricalTopology: ElectricalTopologySnapshot,
    snapshot: VehicleHealthSnapshot?,
    egtUiState: EgtMonitorUiState,
    detectedVehicle: VehicleDetectionResult,
    dtcs: List<DtcRecord>,
    selectedPartId: Car3dPartId?,
    acousticUiState: AcousticAnalyzerUiState,
    alwaysOnNoise: Boolean,
    isRealVehicleConnected: Boolean,
    lockState: VehicleLockState = VehicleLockState(),
    workflowSteps: List<Car3dGuideStep> = emptyList(),
    internalLibs: List<InternalLibCard> = emptyList(),
    onSelectPart: (Car3dPartId) -> Unit,
    onOpenTarget: (Car3dDetailTarget) -> Unit,
    onAskAiAboutPart: (Car3dPartState) -> Unit,
    onToggleAlwaysOnNoise: (Boolean) -> Unit,
    onMicPermissionGranted: () -> Unit,
    onToggleSimNoise: () -> Unit,
    onClearNoiseLog: () -> Unit,
    onToggleHeadlights: () -> Unit = {},
    onToggleInteriorLights: () -> Unit = {},
    onToggleAc: () -> Unit = {},
    onCycleAcFan: () -> Unit = {},
    onToggleMultimedia: () -> Unit = {},
    onToggleRearDefog: () -> Unit = {},
    onStartDemo: () -> Unit = {},
    onSyncAllLibs: () -> Unit = {},
    linkHealth: VehicleLinkHealth? = null,
    connectionState: ConnectionState = if (scene.isConnected) ConnectionState.CONNECTED else ConnectionState.DISCONNECTED,
    activeDevice: ObdDevice? = null,
    initLog: List<String> = emptyList(),
    onRetryConnection: () -> Unit = {},
    onSwitchBtTransport: (ObdDevice) -> Unit = {},
    onCancelConnection: () -> Unit = {},
    onOpenScanner: (() -> Unit)? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onMicPermissionGranted()
            onToggleAlwaysOnNoise(true)
        }
    }

    fun requestToggleNoise() {
        if (alwaysOnNoise || scene.isNoiseMappingOn) {
            onToggleAlwaysOnNoise(false)
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                onToggleAlwaysOnNoise(true)
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    var viewportMode by remember { mutableStateOf(CarViewportMode.ORBIT_3D) }
    var turntableYaw by remember { mutableFloatStateOf(45f) }
    var isTopDown by remember { mutableStateOf(false) }
    var focusRequestToken by remember { mutableIntStateOf(0) }
    var showGuideBanner by remember { mutableStateOf(true) }
    var camera by remember { mutableStateOf(Car3dCamera()) }
    var activePreset by remember { mutableStateOf<CarCameraPreset?>(CarCameraPreset.HERO_3_4) }
    var animTargetCamera by remember { mutableStateOf<Car3dCamera?>(null) }
    var shellMode by remember { mutableStateOf(CarShellMode.XRAY) }
    var showEngine by remember { mutableStateOf(true) }
    var showModules by remember { mutableStateOf(true) }
    var showNoise by remember { mutableStateOf(true) }
    var pinMode by remember { mutableStateOf(PinDisplayMode.KEY) }
    var autoOrbit by remember { mutableStateOf(false) }
    var inspectorTab by remember { mutableIntStateOf(0) } // 0=Part, 1=Engine, 2=Cables, 3=Noise, 4=Hub
    var bigEngineSelectedCyl by remember { mutableIntStateOf(1) }
    var bigEngineCrankAngle by remember { mutableDoubleStateOf(18.0) }

    fun focusPartOn3d(partId: Car3dPartId) {
        onSelectPart(partId)
        if (viewportMode == CarViewportMode.CAD_WIREFRAME) {
            autoOrbit = false
            activePreset = null
            animTargetCamera = Car3dCamera.optimalFocusFor(partId)
        } else {
            val spec = Car3dTurntableEngine.optimalFocusFor(partId)
            viewportMode = CarViewportMode.ORBIT_3D
            autoOrbit = false
            isTopDown = spec.isTopDown
            if (!spec.isTopDown) turntableYaw = spec.yawDeg
            focusRequestToken += 1
        }
        inspectorTab = 0
    }

    fun executeGuideAction(action: Car3dGuideAction) {
        when (action) {
            Car3dGuideAction.OPEN_SCANNER -> onClose()
            Car3dGuideAction.START_DEMO -> onStartDemo()
            Car3dGuideAction.IDENTIFY_VEHICLE -> onSyncAllLibs()
            Car3dGuideAction.RUN_ONE_CLICK -> onOpenTarget(Car3dDetailTarget.ONE_CLICK)
            Car3dGuideAction.OPEN_DTC_AI -> onOpenTarget(Car3dDetailTarget.DTC_ANALYZER)
            Car3dGuideAction.OPEN_TPMS -> onOpenTarget(Car3dDetailTarget.TPMS)
            Car3dGuideAction.START_MIC_MAP -> requestToggleNoise()
            Car3dGuideAction.OPEN_OIL_CHECK -> onOpenTarget(Car3dDetailTarget.OIL_CHECK)
            Car3dGuideAction.ZOOM_ENGINE -> focusPartOn3d(Car3dPartId.ENGINE_BLOCK)
            Car3dGuideAction.OPEN_ECU_LOCKS -> onOpenTarget(Car3dDetailTarget.ECU_CONTROLS)
        }
    }

    LaunchedEffect(animTargetCamera) {
        val target = animTargetCamera ?: return@LaunchedEffect
        val start = camera
        val startNs = System.nanoTime()
        val durationMs = 240.0
        while (true) {
            val t = (((System.nanoTime() - startNs) / 1_000_000.0) / durationMs).toFloat().coerceIn(0f, 1f)
            val eased = 1f - (1f - t) * (1f - t)
            camera = Car3dCamera.lerp(start, target, eased)
            if (t >= 1f) {
                animTargetCamera = null
                break
            }
            withFrameNanos { }
        }
    }

    // Drive the big full-viewport piston cutaway only when visible & running (no restart on RPM ticks)
    val liveRpm = (snapshot?.rpm ?: 0.0).takeIf { scene.isConnected } ?: 0.0
    val latestLiveRpm by rememberUpdatedState(liveRpm)
    val isCutawayRunning = viewportMode == CarViewportMode.ENGINE_CUTAWAY && liveRpm >= 80.0
    LaunchedEffect(isCutawayRunning) {
        if (!isCutawayRunning) return@LaunchedEffect
        var prevNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (prevNanos == 0L) {
                    prevNanos = nanos
                    return@withFrameNanos
                }
                val dt = ((nanos - prevNanos) / 1_000_000_000.0).coerceIn(0.0, 0.05)
                prevNanos = nanos
                bigEngineCrankAngle = EngineInternalsCalculator.normalize720(bigEngineCrankAngle + dt * (180.0 + (latestLiveRpm / 6500.0) * 620.0))
            }
        }
    }

    val selectedPart = (selectedPartId ?: Car3dPartId.ENGINE_BLOCK).let { id ->
        scene.partById(id) ?: scene.parts.firstOrNull()
    }

    fun applyPreset(preset: CarCameraPreset) {
        autoOrbit = false
        activePreset = preset
        animTargetCamera = Car3dCamera(preset.yawDeg, preset.pitchDeg, preset.zoom, preset.panY)
    }

    Surface(
        color = ObsidianBlack,
        modifier = modifier.fillMaxSize().testTag("car3d_xray_screen"),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Header
            Surface(color = CarbonSurface, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("car3d_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "3D LIVE CAR X-RAY",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Black,
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val badgeText = when {
                                connectionState == ConnectionState.CONNECTING -> "CONNECTING…"
                                connectionState == ConnectionState.INITIALIZING -> "INIT…"
                                connectionState == ConnectionState.ERROR -> "CONN FAILED"
                                linkHealth?.status == VehicleLinkStatus.CONNECTION_LOST -> "LINK LOST"
                                linkHealth?.status == VehicleLinkStatus.VEHICLE_UNAVAILABLE -> "ECU NO RESP"
                                !scene.isConnected -> "OFFLINE"
                                scene.isSimulated -> "SIM · ${scene.fuelType.shortBadge}"
                                else -> "LIVE · ${scene.fuelType.shortBadge}"
                            }
                            val badgeColor = when {
                                connectionState == ConnectionState.CONNECTING ||
                                    connectionState == ConnectionState.INITIALIZING ||
                                    linkHealth?.status == VehicleLinkStatus.VEHICLE_UNAVAILABLE -> AmberWarning
                                connectionState == ConnectionState.ERROR ||
                                    linkHealth?.status == VehicleLinkStatus.CONNECTION_LOST -> CrimsonRedline
                                !scene.isConnected -> GunmetalMuted
                                scene.isSimulated -> OfficialCyan
                                else -> TelemetryEmerald
                            }
                            Surface(
                                color = badgeColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.65f)),
                            ) {
                                Text(
                                    text = badgeText,
                                    color = badgeColor,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(
                            text = when {
                                connectionState == ConnectionState.CONNECTING ||
                                    connectionState == ConnectionState.INITIALIZING ->
                                    linkHealth?.headline ?: "Connecting to ${activeDevice?.name ?: "OBD-II adapter"}…"
                                connectionState == ConnectionState.ERROR ->
                                    linkHealth?.detail?.takeIf { it.isNotBlank() }
                                        ?: "Connection failed — tap Retry, switch BT mode, or open Scanner."
                                else -> buildString {
                                    append(scene.vehicleTitle)
                                    append(" · ")
                                    append(scene.rpm?.let { "${it.roundToInt()} RPM" } ?: "-- RPM")
                                    append(" · ")
                                    append(scene.busVoltageV?.let { String.format(Locale.US, "%.1fV", it) } ?: "-- V")
                                    append(" · ")
                                    append(scene.powerBreakdown.totalCurrentA?.let { String.format(Locale.US, "%.1fA", it) } ?: "-- A")
                                    append(" · ")
                                    append(scene.activeNoiseDb?.let { String.format(Locale.US, "%.0fdB", it) } ?: "Mic Off")
                                }
                            },
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (connectionState == ConnectionState.ERROR) CrimsonRedline else GunmetalMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        color = if (alwaysOnNoise || scene.isNoiseMappingOn) TelemetryEmerald.copy(alpha = 0.22f) else ElevatedPanel,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (alwaysOnNoise || scene.isNoiseMappingOn) TelemetryEmerald else HairlineDivider),
                        modifier = Modifier.testTag("car3d_header_mic_btn"),
                        onClick = { requestToggleNoise() },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (alwaysOnNoise || scene.isNoiseMappingOn) Icons.Filled.Mic else Icons.Filled.MicOff,
                                contentDescription = "Toggle live noise mapping",
                                tint = if (alwaysOnNoise || scene.isNoiseMappingOn) TelemetryEmerald else GunmetalMuted,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = if (alwaysOnNoise || scene.isNoiseMappingOn) "MIC ON" else "MIC",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (alwaysOnNoise || scene.isNoiseMappingOn) TelemetryEmerald else GunmetalMuted,
                            )
                        }
                    }
                    if (!showGuideBanner && workflowSteps.isNotEmpty()) {
                        IconButton(onClick = { showGuideBanner = true }, modifier = Modifier.size(34.dp).testTag("car3d_show_guide_btn")) {
                            Icon(Icons.Filled.Explore, contentDescription = "Show step guide", tint = OfficialCyan, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (viewportMode != CarViewportMode.ENGINE_CUTAWAY) {
                        IconButton(onClick = { autoOrbit = !autoOrbit }, modifier = Modifier.size(36.dp).testTag("car3d_auto_orbit_btn")) {
                            Icon(
                                imageVector = Icons.Filled.Sync,
                                contentDescription = "Auto-orbit",
                                tint = if (autoOrbit) OfficialCyan else GunmetalMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Compact Live Vehicle Systems Status Strip (tappable chips!)
            Surface(color = Color(0xFF0E131B), border = BorderStroke(0.5.dp, HairlineDivider)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val coolColor = if (scene.isCoolingStatusLabel == "OVERHEAT") CrimsonRedline else if (scene.isCoolingActive) OfficialCyan else GunmetalMuted
                    StatusPillChip("COOLING: ${scene.isCoolingStatusLabel}", coolColor, "status_chip_cooling") {
                        onSelectPart(Car3dPartId.COOLING_RADIATOR); inspectorTab = 0
                    }
                    val chgColor = if (!scene.isConnected) GunmetalMuted else if (scene.isChargingActive) TelemetryEmerald else AmberWarning
                    StatusPillChip("CHARGE: ${scene.isChargingStatusLabel}", chgColor, "status_chip_charging") {
                        onSelectPart(Car3dPartId.BATTERY_12V_ALT); inspectorTab = 0
                    }
                    val doorCol = when (scene.doorLockLabel) {
                        "LOCKED" -> TelemetryEmerald
                        "UNLOCKED" -> AmberWarning
                        "READ-ONLY" -> CrimsonRedline
                        else -> GunmetalMuted
                    }
                    StatusPillChip("DOORS: ${scene.doorLockLabel}", doorCol, "status_chip_doors") {
                        onSelectPart(Car3dPartId.DOORS_AND_LOCKS); inspectorTab = 0
                    }
                    StatusPillChip("A/C: ${scene.acStatusLabel}", if (scene.powerBreakdown.resolvedAcOn) OfficialCyan else GunmetalMuted, "status_chip_ac") {
                        onSelectPart(Car3dPartId.AC_CLIMATE_UNIT); inspectorTab = 0
                    }
                    StatusPillChip("LIGHTS: ${scene.interiorLightsLabel}", if (scene.powerBreakdown.resolvedInteriorLightsOn) AmberWarning else GunmetalMuted, "status_chip_lights") {
                        onSelectPart(Car3dPartId.INTERIOR_LIGHTING); inspectorTab = 0
                    }
                    StatusPillChip("MEDIA: ${scene.multimediaLabel}", if (scene.powerBreakdown.resolvedMultimediaOn) TelemetryEmerald else GunmetalMuted, "status_chip_media") {
                        onSelectPart(Car3dPartId.MULTIMEDIA_AUDIO); inspectorTab = 0
                    }
                    val tpmsTotal = if (scene.hasSpareTpms) 5 else 4
                    val tpmsLive = scene.tpmsActiveCount + (if (scene.hasSpareTpms) 1 else 0)
                    StatusPillChip("TPMS: $tpmsLive/$tpmsTotal", if (tpmsLive >= 4) TelemetryEmerald else if (tpmsLive > 0) AmberWarning else GunmetalMuted, "status_chip_tpms") {
                        onSelectPart(Car3dPartId.WHEEL_FL); inspectorTab = 0
                    }
                    val srsCol = when {
                        scene.srsStatusLabel.contains("DTC") -> CrimsonRedline
                        scene.srsStatusLabel == "CLEAN" || scene.srsStatusLabel == "ARMED" -> TelemetryEmerald
                        else -> GunmetalMuted
                    }
                    StatusPillChip("SRS: ${scene.srsStatusLabel}", srsCol, "status_chip_srs") {
                        onSelectPart(Car3dPartId.SRS_AIRBAG); inspectorTab = 0
                    }
                    val extLgtCol = if (scene.exteriorLightsLabel.startsWith("FAULT")) CrimsonRedline else if (scene.exteriorLightsLabel.startsWith("ON")) AmberWarning else GunmetalMuted
                    StatusPillChip("EXT LGT: ${scene.exteriorLightsLabel}", extLgtCol, "status_chip_ext_lights") {
                        onSelectPart(Car3dPartId.EXTERIOR_LIGHTING_LCM); inspectorTab = 0
                    }
                    val bmsCol = if (scene.bmsStatusLabel.startsWith("N/A")) GunmetalMuted else if (scene.bmsStatusLabel.contains("DTC")) CrimsonRedline else OfficialCyan
                    StatusPillChip("BMS: ${scene.bmsStatusLabel}", bmsCol, "status_chip_bms") {
                        onSelectPart(Car3dPartId.HV_BATTERY_BMS); inspectorTab = 0
                    }
                    scene.steeringAngleDeg?.let { ang ->
                        StatusPillChip("SAS: ${String.format(Locale.US, "%+.0f°", ang)}", OfficialCyan, "status_chip_sas") {
                            onSelectPart(Car3dPartId.EPS_STEERING); inspectorTab = 0
                        }
                    }
                    StatusPillChip("ECUs: ${scene.moduleDirectory.size}", OfficialCyan, "status_chip_ecus") {
                        inspectorTab = 5
                    }
                    if (scene.hasDualIntake) {
                        StatusPillChip("DUAL INTAKE", OfficialCyan, "status_chip_dual_intake") {
                            onSelectPart(Car3dPartId.INTAKE_TURBO); inspectorTab = 0
                        }
                    }
                }
            }

            // Live Connection / Error / Unavailable Action Strip (never leave 3D Car silently stuck on OFFLINE)
            val showLinkStrip = linkHealth != null && (
                connectionState != ConnectionState.CONNECTED ||
                    linkHealth.status == VehicleLinkStatus.VEHICLE_UNAVAILABLE
                )
            if (showLinkStrip) {
                val stripAccent = when (linkHealth.status) {
                    VehicleLinkStatus.CONNECTING, VehicleLinkStatus.VEHICLE_UNAVAILABLE -> AmberWarning
                    VehicleLinkStatus.CONNECTION_FAILED,
                    VehicleLinkStatus.CONNECTION_LOST,
                    VehicleLinkStatus.DISCOVERY_FAILED,
                    -> CrimsonRedline
                    else -> OfficialCyan
                }
                val isDualModeBt = activeDevice != null &&
                    (activeDevice.transportType == TransportType.BLE || activeDevice.transportType == TransportType.SPP) &&
                    Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(activeDevice.address)
                val isLinking = connectionState == ConnectionState.CONNECTING ||
                    connectionState == ConnectionState.INITIALIZING
                Surface(
                    color = stripAccent.copy(alpha = 0.12f),
                    border = BorderStroke(0.5.dp, stripAccent.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().testTag("car3d_link_status_strip"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = linkHealth.headline,
                                color = PureWhite,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = initLog.lastOrNull()?.takeIf { isLinking || connectionState == ConnectionState.ERROR }
                                ?: linkHealth.detail
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    color = if (connectionState == ConnectionState.ERROR) Color(0xFFFFB4AB) else GunmetalMuted,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (isLinking) {
                            StatusPillChip("Cancel", AmberWarning, "car3d_link_cancel_btn") { onCancelConnection() }
                        } else {
                            if (connectionState == ConnectionState.ERROR ||
                                linkHealth.status == VehicleLinkStatus.VEHICLE_UNAVAILABLE ||
                                linkHealth.status == VehicleLinkStatus.CONNECTION_LOST
                            ) {
                                StatusPillChip("Retry", CrimsonRedline, "car3d_link_retry_btn") { onRetryConnection() }
                            }
                            if (connectionState == ConnectionState.ERROR && isDualModeBt) {
                                val altLabel = if (activeDevice.transportType == TransportType.BLE) "Try Classic BT" else "Try BLE"
                                StatusPillChip(altLabel, OfficialCyan, "car3d_link_alt_bt_btn") { onSwitchBtTransport(activeDevice) }
                            }
                            StatusPillChip("Scanner", OfficialCyan, "car3d_link_scanner_btn") { (onOpenScanner ?: onClose)() }
                            if (connectionState == ConnectionState.DISCONNECTED) {
                                StatusPillChip("Try Demo", TelemetryEmerald, "car3d_link_demo_btn") { onStartDemo() }
                            }
                        }
                    }
                }
            }

            // Always-available contextual step-by-step Guide Strip (suppress duplicate connect prompt when link strip is shown)
            if (showGuideBanner && workflowSteps.isNotEmpty() && !showLinkStrip) {
                val nextStep = Car3dHubGuideEngine.primaryNextStep(workflowSteps)
                Car3dGuideBanner(
                    step = nextStep,
                    totalSteps = workflowSteps.size,
                    onExecuteAction = ::executeGuideAction,
                    onOpenGuideHub = { inspectorTab = 4 },
                    onDismiss = { showGuideBanner = false },
                )
            }

            // Responsive Body
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isWide = maxWidth >= 760.dp

                val viewportBlock: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (viewportMode) {
                                CarViewportMode.ORBIT_3D -> Car3dTurntableViewport(
                                    scene = scene,
                                    engineSpec = engineSpec,
                                    topology = electricalTopology,
                                    selectedPartId = selectedPart?.id,
                                    yawDeg = turntableYaw,
                                    isTopDown = isTopDown,
                                    autoOrbit = autoOrbit,
                                    showCables = showModules,
                                    showNoise = showNoise,
                                    pinMode = pinMode,
                                    focusRequestToken = focusRequestToken,
                                    onYawChange = { turntableYaw = it },
                                    onSelectPart = { id ->
                                        onSelectPart(id)
                                        inspectorTab = 0
                                    },
                                    onExitTopDown = { isTopDown = false },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                CarViewportMode.CAD_WIREFRAME -> Car3dModelCanvas(
                                    scene = scene,
                                    camera = camera,
                                    selectedPartId = selectedPart?.id,
                                    shellMode = shellMode,
                                    showEngineInterior = showEngine,
                                    showModulesAndPower = showModules,
                                    showAcousticHeatmap = showNoise,
                                    pinMode = pinMode,
                                    autoOrbit = autoOrbit,
                                    onCameraDrag = { dYaw, dPitch, zoomScale ->
                                        if (zoomScale != 1f || dPitch != 0f || dYaw != 0f) {
                                            animTargetCamera = null
                                            activePreset = null
                                            camera = camera.copy(
                                                yawDeg = camera.yawDeg + dYaw,
                                                pitchDeg = camera.pitchDeg + dPitch,
                                                zoom = camera.zoom * zoomScale,
                                            ).clamped()
                                        }
                                    },
                                    onResetCamera = { applyPreset(CarCameraPreset.HERO_3_4) },
                                    onSelectPart = { id ->
                                        onSelectPart(id)
                                        inspectorTab = 0
                                    },
                                    engineSpec = engineSpec,
                                    topology = electricalTopology,
                                    onFocusPart = ::focusPartOn3d,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                CarViewportMode.ENGINE_CUTAWAY -> {
                                    val liveEng = remember(engineSpec, snapshot, egtUiState, detectedVehicle, dtcs, bigEngineCrankAngle, scene.isConnected, scene.isSimulated) {
                                        EngineInternalsCalculator.calculate(
                                            spec = engineSpec,
                                            snapshot = snapshot,
                                            egtUiState = egtUiState,
                                            detectedVehicle = detectedVehicle,
                                            dtcs = dtcs,
                                            crankAngleDeg = bigEngineCrankAngle,
                                            isConnected = scene.isConnected,
                                            isSimulated = scene.isSimulated,
                                        )
                                    }
                                    EngineInternalsCutawayCanvas(
                                        engine = liveEng,
                                        selectedCylinder = bigEngineSelectedCyl,
                                        onSelectCylinder = {
                                            bigEngineSelectedCyl = it
                                            inspectorTab = 1
                                        },
                                        modifier = Modifier.fillMaxSize().padding(10.dp),
                                    )
                                }
                            }

                            // Top-right Zoom, Focus Selected & Reset controls (exact parity with Orbit 3D!)
                            if (viewportMode == CarViewportMode.CAD_WIREFRAME) {
                                Surface(
                                    color = Color(0xCC0D1117),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, HairlineDivider),
                                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        IconButton(onClick = { camera = camera.copy(zoom = camera.zoom + 0.25f).clamped() }, modifier = Modifier.size(40.dp).testTag("cad_zoom_in")) {
                                            Icon(Icons.Filled.Add, contentDescription = "Zoom in", tint = PureWhite, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { camera = camera.copy(zoom = camera.zoom - 0.25f).clamped() }, modifier = Modifier.size(40.dp).testTag("cad_zoom_out")) {
                                            Icon(Icons.Filled.Remove, contentDescription = "Zoom out", tint = PureWhite, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                val id = selectedPart?.id ?: Car3dPartId.ENGINE_BLOCK
                                                focusPartOn3d(id)
                                            },
                                            modifier = Modifier.size(40.dp).testTag("cad_focus_selected"),
                                        ) {
                                            Icon(Icons.Filled.MyLocation, contentDescription = "Focus selected part", tint = AmberWarning, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { applyPreset(CarCameraPreset.HERO_3_4) }, modifier = Modifier.size(40.dp).testTag("cad_reset_view")) {
                                            Icon(Icons.Filled.CenterFocusStrong, contentDescription = "Reset view", tint = OfficialCyan, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }

                            // Mode hint badge (top-left, CAD matches Orbit 3D live LOD pill!)
                            if (viewportMode != CarViewportMode.ORBIT_3D) {
                                val cadLod = com.example.openobd.domain.car3d.DetailLod.fromZoom(camera.zoom)
                                Surface(
                                    color = Color(0xCC0D1117),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        (if (viewportMode == CarViewportMode.CAD_WIREFRAME && cadLod == com.example.openobd.domain.car3d.DetailLod.COMPONENT) OfficialCyan else HairlineDivider).copy(alpha = 0.75f),
                                    ),
                                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                                ) {
                                    Text(
                                        text = when (viewportMode) {
                                            CarViewportMode.CAD_WIREFRAME -> buildString {
                                                append(String.format(Locale.US, "CAD %s · Y%+.0f° P%.0f° · %.1f× · %s", engineSpec.layoutLabel, camera.yawDeg, camera.pitchDeg, camera.zoom, cadLod.label.uppercase(Locale.US)))
                                                if (cadLod == com.example.openobd.domain.car3d.DetailLod.OVERVIEW) append(" · Drag 3D / Pinch")
                                            }
                                            CarViewportMode.ENGINE_CUTAWAY -> "${engineSpec.layoutLabel} ${String.format(Locale.US, "%.1fL", engineSpec.displacementLiters)} · ${engineSpec.pistonCount}P/${engineSpec.valveCount}V · Bore ${String.format(Locale.US, "%.1f", engineSpec.boreMm)} × Stroke ${String.format(Locale.US, "%.1f", engineSpec.strokeMm)} mm"
                                            CarViewportMode.ORBIT_3D -> ""
                                        },
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = if (viewportMode == CarViewportMode.CAD_WIREFRAME && cadLod == com.example.openobd.domain.car3d.DetailLod.COMPONENT) OfficialCyan else GunmetalMuted,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        // Viewport Mode (always pinned) + Scrollable Presets & Layers Row
                        Surface(color = CarbonSurface, border = BorderStroke(0.5.dp, HairlineDivider)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CarViewportMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = viewportMode == mode,
                                            onClick = {
                                                viewportMode = mode
                                                if (mode == CarViewportMode.ENGINE_CUTAWAY) inspectorTab = 1
                                            },
                                            label = { Text(mode.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = OfficialCyan.copy(alpha = 0.28f),
                                                selectedLabelColor = OfficialCyan,
                                                containerColor = ElevatedPanel,
                                                labelColor = GunmetalMuted,
                                            ),
                                            modifier = Modifier.height(30.dp).testTag("car3d_mode_${mode.name.lowercase(Locale.US)}"),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                                Box(modifier = Modifier.width(1.dp).height(20.dp).background(HairlineDivider))
                                Spacer(Modifier.width(6.dp))
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                if (viewportMode == CarViewportMode.ORBIT_3D) {
                                    TurntableAngleFrame.RING.forEach { frame ->
                                        val isCur = !isTopDown && Car3dTurntableEngine.nearestFrame(turntableYaw) == frame
                                        FilterChip(
                                            selected = isCur,
                                            onClick = {
                                                autoOrbit = false
                                                isTopDown = false
                                                turntableYaw = frame.yawDeg
                                            },
                                            label = { Text(frame.shortLabel, fontSize = 10.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                                selectedLabelColor = OfficialCyan,
                                                containerColor = ElevatedPanel,
                                                labelColor = GunmetalMuted,
                                            ),
                                            modifier = Modifier.height(30.dp).testTag("car3d_tt_${frame.yawDeg.toInt()}"),
                                        )
                                    }
                                    FilterChip(
                                        selected = isTopDown,
                                        onClick = {
                                            autoOrbit = false
                                            isTopDown = true
                                        },
                                        label = { Text("Top", fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                            selectedLabelColor = OfficialCyan,
                                            containerColor = ElevatedPanel,
                                            labelColor = GunmetalMuted,
                                        ),
                                        modifier = Modifier.height(30.dp).testTag("car3d_tt_top"),
                                    )
                                } else if (viewportMode == CarViewportMode.CAD_WIREFRAME) {
                                    CarCameraPreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = activePreset == preset,
                                            onClick = { applyPreset(preset) },
                                            label = { Text(preset.label, fontSize = 10.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                                selectedLabelColor = OfficialCyan,
                                                containerColor = ElevatedPanel,
                                                labelColor = GunmetalMuted,
                                            ),
                                            modifier = Modifier.height(30.dp).testTag("car3d_cam_${preset.name.lowercase(Locale.US)}"),
                                        )
                                    }
                                    FilterChip(
                                        selected = shellMode != CarShellMode.HIDDEN,
                                        onClick = {
                                            shellMode = when (shellMode) {
                                                CarShellMode.XRAY -> CarShellMode.SOLID
                                                CarShellMode.SOLID -> CarShellMode.HIDDEN
                                                CarShellMode.HIDDEN -> CarShellMode.XRAY
                                            }
                                        },
                                        label = { Text("Shell: ${shellMode.label}", fontSize = 10.sp, maxLines = 1) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = OfficialCyan.copy(alpha = 0.20f),
                                            selectedLabelColor = OfficialCyan,
                                            containerColor = ElevatedPanel,
                                            labelColor = GunmetalMuted,
                                        ),
                                        modifier = Modifier.height(30.dp).testTag("cad_shell_toggle"),
                                    )
                                    FilterChip(
                                        selected = showEngine,
                                        onClick = { showEngine = !showEngine },
                                        label = { Text("Drivetrain", fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = AmberWarning.copy(alpha = 0.22f),
                                            selectedLabelColor = AmberWarning,
                                        ),
                                        modifier = Modifier.height(30.dp),
                                    )
                                }
                                if (viewportMode != CarViewportMode.ENGINE_CUTAWAY) {
                                    FilterChip(
                                        selected = showModules,
                                        onClick = { showModules = !showModules },
                                        label = { Text("Cables", fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                                            selectedLabelColor = TelemetryEmerald,
                                        ),
                                        modifier = Modifier.height(30.dp),
                                    )
                                    FilterChip(
                                        selected = showNoise,
                                        onClick = { showNoise = !showNoise },
                                        label = { Text("Noise", fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonRedline.copy(alpha = 0.22f),
                                            selectedLabelColor = CrimsonRedline,
                                        ),
                                        modifier = Modifier.height(30.dp),
                                    )
                                    FilterChip(
                                        selected = pinMode != PinDisplayMode.OFF,
                                        onClick = {
                                            pinMode = when (pinMode) {
                                                PinDisplayMode.KEY -> PinDisplayMode.ALL
                                                PinDisplayMode.ALL -> PinDisplayMode.OFF
                                                PinDisplayMode.OFF -> PinDisplayMode.KEY
                                            }
                                        },
                                        label = { Text(pinMode.label, fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = OfficialCyan.copy(alpha = 0.20f),
                                            selectedLabelColor = OfficialCyan,
                                        ),
                                        modifier = Modifier.height(30.dp),
                                    )
                                }
                                }
                            }
                        }
                    }
                }

                val inspectorBlock: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod.background(ObsidianBlack)) {
                        SecondaryTabRow(
                            selectedTabIndex = inspectorTab,
                            containerColor = CarbonSurface,
                            contentColor = OfficialCyan,
                        ) {
                            Tab(
                                selected = inspectorTab == 0,
                                onClick = { inspectorTab = 0 },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Filled.Build, null, modifier = Modifier.size(12.dp))
                                        Text("Part", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                },
                                modifier = Modifier.testTag("car3d_tab_part"),
                            )
                            Tab(
                                selected = inspectorTab == 1,
                                onClick = { inspectorTab = 1 },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Filled.SettingsInputComponent, null, modifier = Modifier.size(12.dp))
                                        Text("Engine", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                },
                                modifier = Modifier.testTag("car3d_tab_engine"),
                            )
                            Tab(
                                selected = inspectorTab == 2,
                                onClick = { inspectorTab = 2 },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Filled.Cable, null, modifier = Modifier.size(12.dp))
                                        Text("Cables", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                },
                                modifier = Modifier.testTag("car3d_tab_cables"),
                            )
                            Tab(
                                selected = inspectorTab == 3,
                                onClick = { inspectorTab = 3 },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Filled.GraphicEq, null, modifier = Modifier.size(12.dp))
                                        Text("Noise", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                },
                                modifier = Modifier.testTag("car3d_tab_noise"),
                            )
                            Tab(
                                selected = inspectorTab == 4,
                                onClick = { inspectorTab = 4 },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Filled.Apps, null, modifier = Modifier.size(12.dp))
                                        Text("Hub", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                },
                                modifier = Modifier.testTag("car3d_tab_hub"),
                            )
                            Tab(
                                selected = inspectorTab == 5,
                                onClick = { inspectorTab = 5 },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Filled.Memory, null, modifier = Modifier.size(12.dp))
                                        Text("ECUs", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                },
                                modifier = Modifier.testTag("car3d_tab_ecus"),
                            )
                        }

                        when (inspectorTab) {
                            0 -> Car3dPartInspectorPanel(
                                part = selectedPart,
                                allParts = scene.parts,
                                scene = scene,
                                engineSpec = engineSpec,
                                lockState = lockState,
                                onSelectPart = onSelectPart,
                                onFocusPartOn3d = ::focusPartOn3d,
                                onOpenTarget = onOpenTarget,
                                onAskAiAboutPart = onAskAiAboutPart,
                                onToggleHeadlights = onToggleHeadlights,
                                onToggleInteriorLights = onToggleInteriorLights,
                                onToggleAc = onToggleAc,
                                onCycleAcFan = onCycleAcFan,
                                onToggleMultimedia = onToggleMultimedia,
                                onToggleRearDefog = onToggleRearDefog,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                            1 -> EngineInternalsPanel(
                                spec = engineSpec,
                                snapshot = snapshot,
                                egtUiState = egtUiState,
                                detectedVehicle = detectedVehicle,
                                dtcs = dtcs,
                                isConnected = scene.isConnected,
                                isSimulated = scene.isSimulated,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                            2 -> ElectricalCableMapPanel(
                                topology = electricalTopology,
                                onSelectPart = { id ->
                                    // Keep user on Cables tab so the selected cable card remains readable
                                    onSelectPart(id)
                                },
                                onInspectPart = { id ->
                                    onSelectPart(id)
                                    inspectorTab = 0
                                },
                                onOpenTarget = onOpenTarget,
                                onToggleHeadlights = onToggleHeadlights,
                                onToggleInteriorLights = onToggleInteriorLights,
                                onToggleAc = onToggleAc,
                                onCycleAcFan = onCycleAcFan,
                                onToggleMultimedia = onToggleMultimedia,
                                onToggleRearDefog = onToggleRearDefog,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                            3 -> Car3dNoiseMapPanel(
                                scene = scene,
                                acousticUiState = acousticUiState,
                                alwaysOnNoise = alwaysOnNoise,
                                isRealVehicleConnected = isRealVehicleConnected,
                                onToggleAlwaysOnNoise = { requestToggleNoise() },
                                onToggleSimNoise = onToggleSimNoise,
                                onClearNoiseLog = onClearNoiseLog,
                                onOpenFullAcoustics = { onOpenTarget(Car3dDetailTarget.ACOUSTICS) },
                                onFocusPart = { id ->
                                    focusPartOn3d(id)
                                },
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                            4 -> Car3dHubPanel(
                                steps = workflowSteps,
                                libs = internalLibs,
                                onExecuteGuideAction = ::executeGuideAction,
                                onSyncAllLibs = onSyncAllLibs,
                                onFocusPart = ::focusPartOn3d,
                                onOpenTarget = onOpenTarget,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                            else -> Car3dAllModulesPanel(
                                scene = scene,
                                selectedPartId = selectedPart?.id,
                                onFocusPart = ::focusPartOn3d,
                                onSelectPart = onSelectPart,
                                onOpenTarget = onOpenTarget,
                                onSyncAllLibs = onSyncAllLibs,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        }
                    }
                }

                if (isWide) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        viewportBlock(Modifier.weight(0.58f).fillMaxHeight())
                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(HairlineDivider))
                        inspectorBlock(Modifier.weight(0.42f).fillMaxHeight())
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        viewportBlock(Modifier.weight(0.46f).fillMaxWidth())
                        Box(modifier = Modifier.height(1.dp).fillMaxWidth().background(HairlineDivider))
                        inspectorBlock(Modifier.weight(0.54f).fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPillChip(
    label: String,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        onClick = onClick,
        modifier = Modifier.testTag(tag),
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}
