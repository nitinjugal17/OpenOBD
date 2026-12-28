package com.example.openobd.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.obd.CleanupStepStatus
import com.example.openobd.domain.obd.DtcCleanupOutcome
import com.example.openobd.domain.obd.DtcCleanupReport
import com.example.openobd.domain.obd.DtcCleanupStep
import com.example.openobd.domain.obd.EcuDeepInfo
import com.example.openobd.domain.obd.EcuLockCapability
import com.example.openobd.domain.obd.ElmProtocolOption
import com.example.openobd.domain.obd.VehicleLockState
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.ui.components.EcuHealthReportCard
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
import com.example.ui.theme.RedlineGlow
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EcuControlsScreen(
    connection: ConnectionUiState,
    ecuInfo: EcuDeepInfo?,
    isReadingEcu: Boolean,
    cleanupReport: DtcCleanupReport?,
    cleanupProgress: List<DtcCleanupStep>,
    isBusyCleanup: Boolean,
    lockState: VehicleLockState,
    unitSystem: UnitSystem,
    onRescanDeepEcu: () -> Unit,
    onSyncVinToProfile: () -> Unit,
    onRunFullCleanup: () -> Unit,
    onToggleDtcClearLock: (Boolean) -> Unit,
    onToggleEcuSettingsLock: (Boolean) -> Unit,
    onProbeBodyModule: () -> Unit,
    onSetDoorsLocked: (Boolean) -> Unit,
    onSetAutoLockSetting: (Boolean) -> Unit,
    onSetHornChirpSetting: (Boolean) -> Unit,
    onSelectProtocol: (ElmProtocolOption) -> Unit,
    onOpenTerminal: (startOnFlashTab: Boolean) -> Unit,
    onAskAiAboutEcu: (prompt: String, badge: String) -> Unit,
    onClose: () -> Unit,
    detectedVehicle: com.example.openobd.domain.obd.VehicleDetectionResult = com.example.openobd.domain.obd.VehicleDetectionResult(),
    onSetManualFuelOverride: (com.example.openobd.domain.obd.DetectedFuelType?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var showCleanupConfirm by remember { mutableStateOf(false) }
    val isConnected = connection.state == ConnectionState.CONNECTED
    val activeProtocol = remember(ecuInfo?.protocolCode) {
        ElmProtocolOption.fromAtdpn(ecuInfo?.protocolCode ?: "0")
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("ecu_controls_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("ecu_screen_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to dashboard",
                            tint = PureWhite,
                        )
                    }
                    Column {
                        Text(
                            text = "ECU, VIN & LOCKS",
                            style = MaterialTheme.typography.headlineMedium,
                            color = PureWhite,
                        )
                        Text(
                            text = connection.activeDevice?.name ?: "Disconnected",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = onRescanDeepEcu,
                    enabled = isConnected && !isReadingEcu,
                    modifier = Modifier.testTag("ecu_deep_rescan_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Deep rescan ECU",
                        tint = if (isConnected) OfficialCyan else GunmetalDim,
                    )
                }
            }
            AnimatedVisibility(visible = isReadingEcu || isBusyCleanup || lockState.isBusy) {
                LinearProgressIndicator(
                    color = OfficialCyan,
                    trackColor = HairlineDivider,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                )
            }
        }

        // Quick-launch: Command Execution Terminal & ECU Flash Workbench
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onOpenTerminal(false) },
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("ecu_open_terminal_button"),
                ) {
                    Icon(Icons.Filled.Terminal, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Terminal & Help", color = OfficialCyan, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onOpenTerminal(true) },
                    border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("ecu_open_flash_button"),
                ) {
                    Icon(Icons.Filled.Memory, null, tint = CrimsonRedline, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ECU Flash", color = CrimsonRedline, maxLines = 1)
                }
            }
        }

        // 1. Vehicle Identity & VIN Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (ecuInfo?.vinInfo != null) OfficialCyan.copy(alpha = 0.5f) else HairlineDivider),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ecu_vin_identity_card"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                            Text("VEHICLE & VIN DETAILS", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        }
                        if (ecuInfo?.vinInfo?.checkDigitValid == true) {
                            StatusPill(label = "ISO 3779 OK", color = TelemetryEmerald, dot = false)
                        } else if (ecuInfo?.vinInfo?.checkDigitValid == false) {
                            StatusPill(label = "CHECK SUM", color = AmberWarning, dot = false)
                        }
                    }

                    val vin = ecuInfo?.vinInfo
                    if (vin != null) {
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("VIN (MODE 09 PID 02)", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                Text(
                                    text = vin.vin,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.6.sp,
                                    ),
                                    color = PureWhite,
                                )
                                Text(
                                    text = vin.shortSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OfficialCyan,
                                )
                            }
                        }

                        DetailGridRow("Manufacturer", vin.manufacturer, "Model Year", vin.modelYear ?: "Unknown")
                        DetailGridRow("Region", vin.region, "WMI / Plant", "${vin.wmi} / ${vin.plantCode}")
                        DetailGridRow("Serial No.", vin.serialNumber, "Fuel Type", ecuInfo.fuelTypeLabel ?: "Not reported")
                    } else {
                        Text(
                            text = if (isConnected) {
                                "VIN not yet decoded (Mode 0902). Tap refresh or confirm ignition is ON — some pre-2005 ECUs do not expose VIN electronically."
                            } else {
                                "Connect an adapter or launch the Simulator to read VIN, manufacturer details, and ECU metadata."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }

                    HorizontalDivider(color = HairlineDivider)
                    DetailGridRow("OBD Standard", ecuInfo?.obdStandardLabel ?: "--", "Protocol", ecuInfo?.protocolName ?: connection.initReport?.protocolDescription ?: "--")
                    DetailGridRow("ECU Name", ecuInfo?.ecuName ?: "--", "Calibration ID", ecuInfo?.calibrationId ?: "--")
                    DetailGridRow("CVN", ecuInfo?.cvn ?: "--", "Adapter", ecuInfo?.adapterVersion ?: connection.initReport?.adapterVersion ?: "--")
                    if (!ecuInfo?.hardwarePartNumber.isNullOrBlank() || !ecuInfo?.softwareVersion.isNullOrBlank()) {
                        DetailGridRow(
                            "OEM Part No.",
                            ecuInfo.hardwarePartNumber ?: "--",
                            "SW Version",
                            ecuInfo.softwareVersion ?: ecuInfo.ecuArchitectureVersion ?: "--",
                        )
                    }
                    DetailGridRow(
                        "Supply Voltage",
                        ecuInfo?.batteryVoltageV?.let { String.format(Locale.US, "%.2f V", it) } ?: "--",
                        "PIDs Advertised",
                        "${ecuInfo?.supportedMode01Pids?.size ?: connection.initReport?.supportedPids?.size ?: 0} M01 / ${ecuInfo?.supportedMode09Pids?.size ?: 0} M09",
                    )

                    if (!ecuInfo?.detectedModules.isNullOrEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("DETECTED CONTROL MODULES", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ecuInfo.detectedModules.forEach { mod ->
                                    Surface(
                                        color = ElevatedPanel,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, HairlineDivider),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Filled.Memory, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(13.dp))
                                            Text(mod, style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (vin != null) {
                        OutlinedButton(
                            onClick = onSyncVinToProfile,
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync_vin_to_profile_button"),
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync VIN & OEM to Vehicle Profile", color = OfficialCyan)
                        }
                    }
                }
            }
        }

        // 1A. Auto-Detected Vehicle, Fuel Type & Tailored OBD/DBC Profile Card
        item {
            val fuel = detectedVehicle.fuelType
            val fuelTint = when (fuel) {
                com.example.openobd.domain.obd.DetectedFuelType.EV -> OfficialCyan
                com.example.openobd.domain.obd.DetectedFuelType.HYBRID_PETROL,
                com.example.openobd.domain.obd.DetectedFuelType.HYBRID_DIESEL,
                com.example.openobd.domain.obd.DetectedFuelType.PHEV -> TelemetryEmerald
                com.example.openobd.domain.obd.DetectedFuelType.DIESEL -> AmberWarning
                com.example.openobd.domain.obd.DetectedFuelType.CNG,
                com.example.openobd.domain.obd.DetectedFuelType.LPG,
                com.example.openobd.domain.obd.DetectedFuelType.E85 -> Color(0xFF9C7AFF)
                com.example.openobd.domain.obd.DetectedFuelType.TURBO_PETROL -> CrimsonRedline
                com.example.openobd.domain.obd.DetectedFuelType.PETROL -> TelemetryEmerald
                com.example.openobd.domain.obd.DetectedFuelType.UNKNOWN -> GunmetalMuted
            }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, fuelTint.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("ecu_auto_fuel_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "AUTO VEHICLE & FUEL PROFILE",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        StatusPill(
                            label = if (detectedVehicle.isManualOverride) {
                                "${fuel.shortBadge} · MANUAL"
                            } else {
                                "${fuel.shortBadge} · ${detectedVehicle.fuelConfidencePct}%"
                            },
                            color = fuelTint,
                            dot = fuel != com.example.openobd.domain.obd.DetectedFuelType.UNKNOWN,
                        )
                    }
                    DetailGridRow("Powertrain Type", detectedVehicle.vehicleTypeLabel, "Scan Profile", detectedVehicle.scanProfile.shortLabel)
                    DetailGridRow(
                        "OBDb Signal Pack",
                        detectedVehicle.matchedObdbRepo ?: "None matched",
                        "OpenDBC Map",
                        detectedVehicle.matchedDbcName ?: "None matched",
                    )
                    if (detectedVehicle.dbcMatchSource != null) {
                        Text("DBC Match: ${detectedVehicle.dbcMatchSource}", style = MaterialTheme.typography.labelSmall, color = OfficialCyan)
                    }
                    if (detectedVehicle.fuelEvidence.isNotEmpty()) {
                        Text(
                            "Evidence: ${detectedVehicle.fuelEvidence.joinToString(" · ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSilver,
                        )
                    }
                    if (detectedVehicle.recommendedChecks.isNotEmpty()) {
                        Text("Recommended Checks (${fuel.shortBadge})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = fuelTint)
                        detectedVehicle.recommendedChecks.take(4).forEach { chk ->
                            Text("• $chk", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        }
                    }
                    HorizontalDivider(color = HairlineDivider)
                    Text("Fuel Override (use for aftermarket CNG/LPG kits)", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = !detectedVehicle.isManualOverride,
                            onClick = { onSetManualFuelOverride(null) },
                            label = { Text("Auto OBD", fontSize = 11.sp) },
                            modifier = Modifier.testTag("fuel_override_AUTO"),
                        )
                        listOf(
                            com.example.openobd.domain.obd.DetectedFuelType.PETROL,
                            com.example.openobd.domain.obd.DetectedFuelType.TURBO_PETROL,
                            com.example.openobd.domain.obd.DetectedFuelType.DIESEL,
                            com.example.openobd.domain.obd.DetectedFuelType.CNG,
                            com.example.openobd.domain.obd.DetectedFuelType.LPG,
                            com.example.openobd.domain.obd.DetectedFuelType.E85,
                            com.example.openobd.domain.obd.DetectedFuelType.HYBRID_PETROL,
                            com.example.openobd.domain.obd.DetectedFuelType.EV,
                        ).forEach { ft ->
                            FilterChip(
                                selected = detectedVehicle.isManualOverride && fuel == ft,
                                onClick = { onSetManualFuelOverride(ft) },
                                label = { Text(ft.shortBadge, fontSize = 11.sp) },
                                modifier = Modifier.testTag("fuel_override_${ft.name}"),
                            )
                        }
                    }
                }
            }
        }

        // 1B. Software ECU Health, Reliability Score & Type-Specific Action Plan
        ecuInfo?.healthReport?.let { report ->
            item {
                EcuHealthReportCard(
                    report = report,
                    onAskAiForPlan = {
                        val vin = ecuInfo.vinInfo?.vin ?: "unknown"
                        val oem = ecuInfo.vinInfo?.manufacturer ?: "unknown OEM"
                        val prompt = "Review this ECU health audit and give a step-by-step action plan: " +
                            "Vehicle=$oem (VIN $vin), Type=${report.ecuType.displayName}, " +
                            "Supplier=${report.vendorHint.vendorName}, Compliance=${report.complianceLabel}, " +
                            "Score=${report.overallScore}/100 (Grade ${report.grade}, ${report.reliabilityLabel}), " +
                            "Bus=${report.metrics.responseConsistencyPct}% OK (${report.metrics.avgLatencyMs}ms avg, ${report.metrics.jitterMs}ms jitter), " +
                            "Actions=${report.recommendedActions.joinToString("; ") { it.title }}."
                        onAskAiAboutEcu(prompt, "ECU Health ${report.grade}")
                    },
                )
            }
        }

        // 2. MIL Lamp & Readiness Monitors Card (PID 0101 + counters)
        item {
            val mil = ecuInfo?.milReadiness
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (mil?.milOn == true) CrimsonRedline.copy(alpha = 0.6f) else HairlineDivider),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ecu_readiness_card"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("MIL & READINESS MONITORS", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        if (mil != null) {
                            StatusPill(
                                label = if (mil.milOn) "MIL ON (${mil.storedDtcCount})" else "MIL OFF",
                                color = if (mil.milOn) CrimsonRedline else TelemetryEmerald,
                            )
                        }
                    }

                    val distUnit = if (unitSystem == UnitSystem.METRIC) "km" else "mi"
                    val convertDist: (Double?) -> String = { km ->
                        km?.let {
                            val v = if (unitSystem == UnitSystem.METRIC) it else it * 0.621371
                            "${v.toInt()} $distUnit"
                        } ?: "--"
                    }
                    DetailGridRow(
                        "Dist Since Clear",
                        convertDist(ecuInfo?.distanceSinceClearKm),
                        "Warm-ups Since Clear",
                        ecuInfo?.warmupsSinceClear?.toString() ?: "--",
                    )
                    DetailGridRow(
                        "Dist With MIL On",
                        convertDist(ecuInfo?.distanceWithMilKm),
                        "Freeze Frame DTC",
                        ecuInfo?.freezeFrameDtc ?: "None",
                    )

                    if (mil != null) {
                        val ignitionLabel = when {
                            detectedVehicle.fuelType != com.example.openobd.domain.obd.DetectedFuelType.UNKNOWN ->
                                "${detectedVehicle.fuelType.label} · ${if (mil.compressionIgnition) "CI" else "SI"}"
                            mil.compressionIgnition -> "Diesel / CI"
                            else -> "Spark Ignition (SI)"
                        }
                        Text(
                            text = "${mil.completeCount}/${mil.supportedCount} supported monitors ready ($ignitionLabel)",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (mil.allReady) TelemetryEmerald else AmberWarning,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            mil.monitors.filter { it.supported }.forEach { mon ->
                                val tint = if (mon.complete) TelemetryEmerald else AmberWarning
                                Surface(
                                    color = tint.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
                                ) {
                                    Text(
                                        text = "${mon.name}: ${if (mon.complete) "READY" else "INC"}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                        color = tint,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Full DTC Cleanup & Post-Clear Vehicle Sync Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (lockState.dtcClearLocked) AmberWarning.copy(alpha = 0.55f) else CrimsonRedline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ecu_dtc_cleanup_card"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.CleaningServices, contentDescription = null, tint = CrimsonRedline, modifier = Modifier.size(20.dp))
                            Text("DEEP DTC CLEANUP & SYNC", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        }
                        if (lockState.dtcClearLocked) {
                            StatusPill(label = "LOCKED", color = AmberWarning, dot = false)
                        }
                    }

                    Text(
                        text = "Runs a full 5-step sequence: pre-clear snapshot, safety lock check, Mode 04 erase, EEPROM settle wait, then post-clear verification & live status re-sync across all ECU registers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )

                    if (lockState.dtcClearLocked) {
                        Surface(
                            color = AmberWarning.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "DTC Clear Safety Lock is active",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberWarning,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { onToggleDtcClearLock(false) }) {
                                    Text("Unlock", color = PureWhite, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { showCleanupConfirm = true },
                        enabled = isConnected && !isBusyCleanup,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (lockState.dtcClearLocked) ElevatedPanel else CrimsonRedline,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("run_full_dtc_cleanup_button"),
                    ) {
                        Icon(
                            imageVector = if (lockState.dtcClearLocked) Icons.Filled.Lock else Icons.Filled.CleaningServices,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isBusyCleanup) "Cleaning & Syncing..." else "Clear & Verify Sync All DTCs",
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    val stepsToShow = if (isBusyCleanup && cleanupProgress.isNotEmpty()) cleanupProgress else cleanupReport?.steps.orEmpty()
                    if (cleanupReport != null && !isBusyCleanup) {
                        val badgeColor = when (cleanupReport.outcome) {
                            DtcCleanupOutcome.VERIFIED_CLEAN -> TelemetryEmerald
                            DtcCleanupOutcome.PERMANENT_REMAIN,
                            DtcCleanupOutcome.ACTIVE_FAULT_PERSISTED,
                            DtcCleanupOutcome.LOCKED_BY_SAFETY -> AmberWarning
                            DtcCleanupOutcome.CLEAR_FAILED -> RedlineGlow
                        }
                        Surface(
                            color = badgeColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(cleanupReport.outcome.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = badgeColor)
                                Text(cleanupReport.summary, style = MaterialTheme.typography.bodySmall, color = PureWhite)
                            }
                        }
                    }

                    if (stepsToShow.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            stepsToShow.forEach { step ->
                                CleanupStepRow(step)
                            }
                        }
                    }
                }
            }
        }

        // 4. Lock & Unlock Controls Card (Safety Locks + BCM Doors/Settings)
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ecu_lock_controls_card"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Security, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                            Text("LOCK & UNLOCK SETTINGS", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        }
                        StatusPill(
                            label = lockState.bodyCapability.badge,
                            color = when (lockState.bodyCapability) {
                                EcuLockCapability.SUPPORTED_LIVE -> TelemetryEmerald
                                EcuLockCapability.SIMULATED -> OfficialCyan
                                EcuLockCapability.GATEWAY_READ_ONLY -> AmberWarning
                                else -> GunmetalMuted
                            },
                            dot = false,
                        )
                    }

                    // Safety Locks (Universal - always active on all vehicles)
                    LockSwitchRow(
                        title = "DTC Clear Safety Lock",
                        subtitle = "Block accidental Mode 04 fault erasure",
                        checked = lockState.dtcClearLocked,
                        onCheckedChange = onToggleDtcClearLock,
                        testTag = "switch_dtc_clear_lock",
                    )
                    LockSwitchRow(
                        title = "ECU Protocol Write Lock",
                        subtitle = "Protect bus protocol overrides while connected",
                        checked = lockState.ecuSettingsLocked,
                        onCheckedChange = onToggleEcuSettingsLock,
                        testTag = "switch_ecu_settings_lock",
                    )

                    HorizontalDivider(color = HairlineDivider)

                    // Vehicle Body Control Module Door Locks (Honest capability check)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Vehicle Door Locks (BCM)", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                            Text(
                                text = when (lockState.bodyCapability) {
                                    EcuLockCapability.GATEWAY_READ_ONLY -> "Protected by vehicle gateway — OEM body module does not allow OBD-II door control."
                                    EcuLockCapability.SIMULATED -> "Virtual BCM active — test lock/unlock & settings live."
                                    EcuLockCapability.SUPPORTED_LIVE -> if (lockState.doorsLocked == true) "Status: Doors Locked" else "Status: Doors Unlocked"
                                    else -> "Probe BCM first to check if this car exposes door lock routines over OBD-II."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = GunmetalMuted,
                            )
                        }
                        TextButton(
                            onClick = onProbeBodyModule,
                            enabled = isConnected && !lockState.isBusy,
                            modifier = Modifier.testTag("probe_bcm_button"),
                        ) {
                            Text("Probe", color = OfficialCyan)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onSetDoorsLocked(true) },
                            enabled = isConnected && !lockState.isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bcm_lock_doors_button"),
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Lock Doors", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onSetDoorsLocked(false) },
                            enabled = isConnected && !lockState.isBusy,
                            border = BorderStroke(1.dp, TelemetryEmerald),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bcm_unlock_doors_button"),
                        ) {
                            Icon(Icons.Filled.LockOpen, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Unlock", color = TelemetryEmerald, maxLines = 1)
                        }
                    }

                    LockSwitchRow(
                        title = "Auto-Lock at Speed",
                        subtitle = "BCM comfort setting (where exposed)",
                        checked = lockState.autoLockAtSpeed == true,
                        onCheckedChange = onSetAutoLockSetting,
                        enabled = isConnected && !lockState.isBusy,
                        testTag = "switch_auto_lock_speed",
                    )
                    LockSwitchRow(
                        title = "Lock Horn Chirp",
                        subtitle = "Audible confirmation on remote lock",
                        checked = lockState.lockHornChirp == true,
                        onCheckedChange = onSetHornChirpSetting,
                        enabled = isConnected && !lockState.isBusy,
                        testTag = "switch_horn_chirp",
                    )

                    lockState.lastActionMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = OfficialCyan,
                        )
                    }
                }
            }
        }

        // 5. Universal Protocol Settings (All Cars Worldwide)
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ecu_protocol_card"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Router, contentDescription = null, tint = SteelSilver, modifier = Modifier.size(20.dp))
                            Text("UNIVERSAL BUS PROTOCOL", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        }
                        if (lockState.ecuSettingsLocked) {
                            StatusPill(label = "LOCKED", color = AmberWarning, dot = false)
                        }
                    }

                    Text(
                        text = "Supports CAN 11/29-bit, KWP2000, ISO 9141-2, and J1850 PWM/VPW for cars worldwide. Unlock 'ECU Protocol Write Lock' above to override Auto Detect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ElmProtocolOption.entries.forEach { proto ->
                            val selected = activeProtocol == proto
                            FilterChip(
                                selected = selected,
                                enabled = isConnected && !lockState.ecuSettingsLocked && !isReadingEcu,
                                onClick = { onSelectProtocol(proto) },
                                label = {
                                    Text(
                                        text = "${proto.code}: ${proto.label}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = OfficialCyan,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = !lockState.ecuSettingsLocked,
                                    selected = selected,
                                    borderColor = HairlineDivider,
                                    selectedBorderColor = OfficialCyan,
                                ),
                                modifier = Modifier.testTag("protocol_chip_${proto.code}"),
                            )
                        }
                    }
                    Text(
                        text = "Active: ${activeProtocol.label} (${activeProtocol.regionHint})",
                        style = MaterialTheme.typography.labelSmall,
                        color = OfficialCyan,
                    )
                }
            }
        }
    }

    if (showCleanupConfirm) {
        val isLocked = lockState.dtcClearLocked
        AlertDialog(
            onDismissRequest = { showCleanupConfirm = false },
            containerColor = CarbonSurface,
            title = {
                Text(
                    if (isLocked) "Unlock & Clear All DTCs?" else "Run Full DTC Cleanup & Sync?",
                    color = PureWhite,
                )
            },
            text = {
                Text(
                    if (isLocked) {
                        "DTC Clear Safety Lock is currently ON to prevent accidental resets. Confirming will unlock Mode 04 clear, send ONE erase command (with ignition ON, engine OFF), flush the adapter repeat buffer, and re-scan Modes 03/07/0A + Readiness (0101) to verify."
                    } else {
                        "OpenOBD AI will snapshot current codes & MIL status, issue ONE Mode 04 clear, flush the adapter repeat buffer, wait for ECU registers to settle, and re-scan Modes 03/07/0A, Readiness (0101), and counters (0131/0202) to verify."
                    },
                    color = SteelSilver,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCleanupConfirm = false
                        if (isLocked) {
                            onToggleDtcClearLock(false)
                        }
                        onRunFullCleanup()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (isLocked) AmberWarning else CrimsonRedline),
                    modifier = Modifier.testTag("confirm_full_cleanup_button"),
                ) {
                    Text(
                        if (isLocked) "Unlock & Clear" else "Run Cleanup",
                        color = if (isLocked) ObsidianBlack else PureWhite,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCleanupConfirm = false }) {
                    Text("Cancel", color = GunmetalMuted)
                }
            },
        )
    }
}

@Composable
private fun DetailGridRow(
    leftLabel: String,
    leftValue: String,
    rightLabel: String,
    rightValue: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(leftLabel.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalDim)
            Text(leftValue, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = SteelSilver, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(rightLabel.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalDim)
            Text(rightValue, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = SteelSilver, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LockSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = PureWhite)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PureWhite,
                checkedTrackColor = CrimsonRedline,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun CleanupStepRow(step: DtcCleanupStep) {
    val (icon, tint) = when (step.status) {
        CleanupStepStatus.SUCCESS -> Icons.Filled.CheckCircle to TelemetryEmerald
        CleanupStepStatus.WARNING -> Icons.Filled.Warning to AmberWarning
        CleanupStepStatus.ERROR -> Icons.Filled.ErrorOutline to RedlineGlow
        CleanupStepStatus.RUNNING -> Icons.Filled.Sync to OfficialCyan
        else -> Icons.Filled.Verified to GunmetalDim
    }
    Surface(
        color = ElevatedPanel.copy(alpha = 0.7f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HairlineDivider),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp).padding(top = 2.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(step.title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Text(step.command, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalDim)
                }
                Text(step.detail, style = MaterialTheme.typography.labelSmall, color = SteelSilver)
            }
        }
    }
}
