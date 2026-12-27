package com.example.openobd.ui.tpms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.tpms.DiscoveredTpmsDevice
import com.example.openobd.domain.tpms.SavedTpmsSensor
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TirePressureCalculator
import com.example.openobd.domain.tpms.TpmsDecoderProfile
import com.example.openobd.domain.tpms.TpmsDiscrepancy
import com.example.openobd.domain.tpms.TpmsMonitoringConfig
import com.example.openobd.domain.tpms.TpmsPressureUnit
import com.example.openobd.domain.tpms.TpmsProtocolParser
import com.example.openobd.domain.tpms.TpmsSensorReading
import com.example.openobd.domain.tpms.TpmsTempUnit
import com.example.openobd.domain.tpms.TpmsUnitConverter
import com.example.openobd.domain.tpms.WheelActionSeverity
import com.example.openobd.ui.components.StatusPill
import com.example.openobd.ui.openObdTextFieldColors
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
import java.util.Locale
import kotlin.math.abs

internal fun formatTpmsPressure(psi: Double, unitSystem: UnitSystem): String = when (unitSystem) {
    UnitSystem.IMPERIAL -> TpmsUnitConverter.formatPressure(psi, TpmsPressureUnit.PSI)
    UnitSystem.METRIC -> TpmsUnitConverter.formatPressure(psi, TpmsPressureUnit.BAR)
}

internal fun formatTpmsPressure(psi: Double, unit: TpmsPressureUnit): String =
    TpmsUnitConverter.formatPressure(psi, unit)

internal fun formatTpmsTemp(tempC: Double, unit: TpmsTempUnit): String =
    TpmsUnitConverter.formatTemp(tempC, unit)

internal fun formatTpmsAge(timestampMs: Long?, nowMs: Long): String {
    if (timestampMs == null || timestampMs <= 0L) return "never"
    val diffSec = ((nowMs - timestampMs).coerceAtLeast(0L)) / 1000L
    return when {
        diffSec < 3L -> "just now"
        diffSec < 60L -> "${diffSec}s ago"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86_400L -> "${diffSec / 3600L}h ago"
        else -> "${diffSec / 86_400L}d ago"
    }
}

@Composable
internal fun DiscrepancyMonitorCard(
    discrepancies: List<TpmsDiscrepancy>,
    readings: Map<TirePosition, TpmsSensorReading>,
    monitoringConfig: TpmsMonitoringConfig,
    unitSystem: UnitSystem,
    lastMonitorTickMs: Long,
    mappedWheelCount: Int = 0,
    totalWheelSlots: Int = if (monitoringConfig.spareEnabled) 5 else 4,
    unmappedDiscoveredCount: Int = 0,
    isScanning: Boolean = false,
    undecodedMappedCount: Int = 0,
) {
    val critCount = discrepancies.count { it.severity == WheelActionSeverity.CRITICAL }
    val warnCount = discrepancies.count { it.severity == WheelActionSeverity.WARNING }
    val headerAccent = when {
        critCount > 0 -> CrimsonRedline
        warnCount > 0 -> AmberWarning
        discrepancies.isNotEmpty() -> AmberWarning
        readings.isNotEmpty() -> TelemetryEmerald
        else -> OfficialCyan
    }

    val fl = readings[TirePosition.FL]
    val fr = readings[TirePosition.FR]
    val rl = readings[TirePosition.RL]
    val rr = readings[TirePosition.RR]
    val sp = readings[TirePosition.SPARE]
    val frontDeltaP = if (fl != null && fr != null) abs(fl.pressurePsi - fr.pressurePsi) else null
    val frontDeltaT = if (fl != null && fr != null) abs(fl.temperatureC - fr.temperatureC) else null
    val rearDeltaP = if (rl != null && rr != null) abs(rl.pressurePsi - rr.pressurePsi) else null
    val rearDeltaT = if (rl != null && rr != null) abs(rl.temperatureC - rr.temperatureC) else null

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, headerAccent.copy(alpha = if (critCount > 0) 0.8f else 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tpms_discrepancy_monitor_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "CONTINUOUS DISCREPANCY MONITOR",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                        color = headerAccent,
                    )
                    Text(
                        buildString {
                            append(if (monitoringConfig.continuousMonitorEnabled) "Active watch" else "Screen-only")
                            append(" · ΔP≥${TpmsUnitConverter.formatPressure(monitoringConfig.maxPressureDeltaPsi, monitoringConfig.pressureUnit)}")
                            append(" · ΔT≥${TpmsUnitConverter.formatTempDelta(monitoringConfig.maxTempDeltaC, monitoringConfig.tempUnit)}")
                            append(" · Max ${TpmsUnitConverter.formatTemp(monitoringConfig.maxTireTempC, monitoringConfig.tempUnit)}")
                            if (lastMonitorTickMs > 0L) append(" · live")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusPill(
                    label = when {
                        critCount > 0 -> "$critCount CRIT"
                        discrepancies.isNotEmpty() -> "${discrepancies.size} WARN"
                        readings.isNotEmpty() -> "NOMINAL"
                        mappedWheelCount > 0 -> "WAITING"
                        else -> "SETUP"
                    },
                    color = headerAccent,
                    dot = monitoringConfig.continuousMonitorEnabled,
                )
            }

            if (mappedWheelCount > 0 || unmappedDiscoveredCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusPill(
                        label = "$mappedWheelCount/$totalWheelSlots MAPPED",
                        color = if (mappedWheelCount > 0) TelemetryEmerald else GunmetalMuted,
                        dot = false,
                    )
                    if (unmappedDiscoveredCount > 0) {
                        StatusPill(
                            label = "$unmappedDiscoveredCount UNMAPPED IGNORED",
                            color = OfficialCyan,
                            dot = false,
                        )
                    }
                }
            }

            // Axle & Stepney delta chips
            if (frontDeltaP != null || rearDeltaP != null || sp != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (frontDeltaP != null && frontDeltaT != null) {
                        val bad = frontDeltaP >= monitoringConfig.maxPressureDeltaPsi || frontDeltaT >= monitoringConfig.maxTempDeltaC
                        DeltaChip(
                            label = "Front Δ ${formatTpmsPressure(frontDeltaP, monitoringConfig.pressureUnit)} · ${TpmsUnitConverter.formatTempDelta(frontDeltaT, monitoringConfig.tempUnit)}",
                            highlighted = bad,
                        )
                    }
                    if (rearDeltaP != null && rearDeltaT != null) {
                        val bad = rearDeltaP >= monitoringConfig.maxPressureDeltaPsi || rearDeltaT >= monitoringConfig.maxTempDeltaC
                        DeltaChip(
                            label = "Rear Δ ${formatTpmsPressure(rearDeltaP, monitoringConfig.pressureUnit)} · ${TpmsUnitConverter.formatTempDelta(rearDeltaT, monitoringConfig.tempUnit)}",
                            highlighted = bad,
                        )
                    }
                    if (monitoringConfig.spareEnabled && sp != null) {
                        val roadAvg = TirePosition.ROAD_WHEELS.mapNotNull { readings[it]?.pressurePsi }.average()
                        val bad = !roadAvg.isNaN() && !monitoringConfig.isSpaceSaverSpare && sp.pressurePsi < roadAvg - 4.0
                        DeltaChip(
                            label = "Stepney ${formatTpmsPressure(sp.pressurePsi, monitoringConfig.pressureUnit)} (${formatTpmsTemp(sp.temperatureC, monitoringConfig.tempUnit)})",
                            highlighted = bad,
                        )
                    }
                }
            }

            if (discrepancies.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (readings.isNotEmpty()) TelemetryEmerald else GunmetalMuted,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        when {
                            readings.isNotEmpty() -> "All monitored tires nominal — no discrepancies detected."
                            mappedWheelCount == 0 -> "No wheel sensors mapped yet. Tap Scan BLE and map each sensor to FL/FR/RL/RR/SP (or tap a wheel card). Leave 'Dedicated Receiver Bridge' OFF for valve sensors."
                            undecodedMappedCount > 0 -> "Receiving raw BLE packets from $undecodedMappedCount mapped sensor(s), but the current decoder did not recognize the bytes. Tap Edit on the saved sensor to switch Decoder Format Profile (or view RAW-UNDECODED in Sensors & Spec)."
                            !isScanning -> "BLE scan is paused — tap Scan BLE to receive live broadcasts from your $mappedWheelCount mapped sensor(s)."
                            else -> "Scanning for live packets from $mappedWheelCount mapped sensor(s). Valve sensors typically broadcast every 30–60 s or when wheels rotate."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (readings.isNotEmpty()) TelemetryEmerald else SteelSilver,
                    )
                }
            } else {
                discrepancies.forEach { d ->
                    val dColor = when (d.severity) {
                        WheelActionSeverity.CRITICAL -> CrimsonRedline
                        WheelActionSeverity.WARNING -> AmberWarning
                        WheelActionSeverity.ADJUST -> OfficialCyan
                        WheelActionSeverity.OK -> TelemetryEmerald
                    }
                    Surface(
                        color = dColor.copy(alpha = 0.11f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, dColor.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tpms_discrepancy_${d.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(Icons.Filled.Warning, null, tint = dColor, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        d.title,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = dColor,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        d.category.label.uppercase(Locale.US),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                        color = dColor.copy(alpha = 0.9f),
                                    )
                                }
                                Text(d.detail, style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                                if (d.affectedPositions.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        d.affectedPositions.forEach { pos ->
                                            Surface(
                                                color = dColor.copy(alpha = 0.2f),
                                                shape = RoundedCornerShape(4.dp),
                                            ) {
                                                Text(
                                                    pos.shortLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                                    color = dColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                )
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
}

@Composable
private fun DeltaChip(label: String, highlighted: Boolean) {
    val c = if (highlighted) AmberWarning else TelemetryEmerald
    Surface(
        color = c.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, c.copy(alpha = 0.5f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
            color = c,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
internal fun AddEditTpmsSensorDialog(
    initialAddress: String,
    initialName: String,
    initialSensorId: String = "",
    initialIsReceiver: Boolean,
    existingSaved: List<SavedTpmsSensor>,
    editingOriginalAddress: String? = null,
    initialPosition: TirePosition? = null,
    rawPreviewHex: String = "",
    rawCompanyIds: List<Int> = emptyList(),
    rawServiceUuids: List<String> = emptyList(),
    rawAdHex: String = "",
    discoveredDevices: List<DiscoveredTpmsDevice> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (
        address: String,
        name: String,
        position: TirePosition,
        sensorId: String,
        isReceiverGatt: Boolean,
        decoderProfile: TpmsDecoderProfile,
        pressureOffsetPsi: Double,
        tempOffsetC: Double,
        notes: String,
        enabled: Boolean,
        previousAddress: String?,
        aesKeyHex: String,
    ) -> Unit,
) {
    val prior = remember(initialAddress, initialSensorId, editingOriginalAddress, existingSaved) {
        val key = editingOriginalAddress?.takeIf { it.isNotBlank() } ?: initialAddress
        TpmsProtocolParser.resolveSavedSensor(existingSaved, key, initialSensorId)
    }
    var address by remember { mutableStateOf(prior?.address ?: initialAddress) }
    var name by remember { mutableStateOf(prior?.name ?: initialName) }
    var sensorId by remember { mutableStateOf(prior?.sensorId?.ifBlank { initialSensorId } ?: initialSensorId) }
    var selectedPos by remember {
        mutableStateOf(
            prior?.position
                ?: initialPosition
                ?: TirePosition.entries.firstOrNull { pos ->
                    existingSaved.none { !it.isReceiverGatt && it.position == pos }
                }
                ?: TirePosition.FL
        )
    }
    var isReceiver by remember { mutableStateOf(prior?.isReceiverGatt ?: initialIsReceiver) }
    var decoderProfile by remember { mutableStateOf(prior?.decoderProfile ?: TpmsDecoderProfile.AUTO) }
    var pressureOffsetText by remember {
        mutableStateOf(prior?.pressureOffsetPsi?.takeIf { it != 0.0 }?.let { "%.1f".format(Locale.US, it) }.orEmpty())
    }
    var tempOffsetText by remember {
        mutableStateOf(prior?.tempOffsetC?.takeIf { it != 0.0 }?.let { "%.1f".format(Locale.US, it) }.orEmpty())
    }
    var notes by remember { mutableStateOf(prior?.notes.orEmpty()) }
    var aesKeyHex by remember { mutableStateOf(prior?.aesKeyHex.orEmpty()) }
    var enabled by remember { mutableStateOf(prior?.enabled ?: true) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val clipboard = LocalClipboardManager.current
    var copiedHexHint by remember { mutableStateOf(false) }

    val matchedNearby = remember(address, sensorId, discoveredDevices) {
        if (discoveredDevices.isEmpty() || (address.isBlank() && sensorId.isBlank())) null
        else {
            val probe = SavedTpmsSensor(
                address = address.trim(),
                name = name,
                sensorId = sensorId.trim(),
                position = selectedPos,
            )
            discoveredDevices.firstOrNull { d ->
                TpmsProtocolParser.resolveSavedSensor(listOf(probe), d.address, d.previewSensorId) != null
            }
        }
    }
    val effectiveHex = matchedNearby?.rawPreviewHex.orEmpty().ifBlank { rawPreviewHex }
    val effectiveCompanyIds = remember(matchedNearby, rawCompanyIds, prior) {
        val list = (matchedNearby?.mfgCompanyIds.orEmpty() + rawCompanyIds + listOfNotNull(prior?.lastMfgCompanyId)).distinct()
        matchedNearby?.previewCompanyId?.let { listOf(it) + list.filterNot { cid -> cid == it } } ?: list
    }
    val effectiveServiceUuids = remember(matchedNearby, rawServiceUuids, prior) {
        (matchedNearby?.serviceUuids.orEmpty() + rawServiceUuids + prior?.lastServiceUuids.orEmpty()).distinct()
    }
    val effectiveAdHex = matchedNearby?.rawAdHex.orEmpty().ifBlank { rawAdHex }

    val occupantAtSelected = remember(selectedPos, existingSaved, prior, isReceiver) {
        if (isReceiver) null
        else existingSaved.firstOrNull {
            !it.isReceiverGatt &&
                it.position == selectedPos &&
                !it.address.equals(prior?.address ?: "", ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        title = {
            Text(
                if (prior != null) "Edit TPMS Sensor Mapping" else "Add TPMS Sensor",
                color = PureWhite,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = address,
                    onValueChange = {
                        address = it
                        errorText = null
                    },
                    label = { Text("BLE MAC or Sensor ID") },
                    placeholder = { Text("AA:BB:CC:DD:EE:FF or A1B2C3") },
                    singleLine = true,
                    colors = openObdTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("tpms_dialog_address_input"),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Friendly Label") },
                    placeholder = { Text("Front Left Valve / Stepney") },
                    singleLine = true,
                    colors = openObdTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("tpms_dialog_name_input"),
                )
                if (matchedNearby != null && !matchedNearby.address.equals(address.trim(), ignoreCase = true)) {
                    Surface(
                        color = OfficialCyan.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Nearby BLE Match: ${matchedNearby.name}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = OfficialCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${matchedNearby.address}${matchedNearby.rssi?.let { " · $it dBm" }.orEmpty()}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = SteelSilver,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                onClick = {
                                    address = matchedNearby.address
                                    if (sensorId.isBlank()) {
                                        sensorId = matchedNearby.previewSensorId.ifBlank {
                                            matchedNearby.address.replace(":", "").takeLast(6)
                                        }
                                    }
                                    if (name.isBlank()) name = matchedNearby.name
                                    errorText = null
                                },
                                modifier = Modifier.height(48.dp).testTag("tpms_dialog_use_real_mac"),
                            ) {
                                Text("Use MAC", color = OfficialCyan, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = sensorId,
                    onValueChange = { sensorId = it },
                    label = { Text("Optional Hex Sensor ID (tracks MAC changes)") },
                    placeholder = { Text("e.g. A10F21 / 108A78") },
                    singleLine = true,
                    colors = openObdTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("tpms_dialog_sensorid_input"),
                )

                Text("Assign Wheel Position (incl. Stepney / Spare)", style = MaterialTheme.typography.labelMedium, color = OfficialCyan)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    TirePosition.ROAD_WHEELS.forEach { pos ->
                        FilterChip(
                            selected = selectedPos == pos,
                            onClick = { selectedPos = pos },
                            label = { Text(pos.shortLabel, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.25f),
                                selectedLabelColor = OfficialCyan,
                                containerColor = ElevatedPanel,
                                labelColor = SteelSilver,
                            ),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("tpms_dialog_pos_${pos.shortLabel}"),
                        )
                    }
                }
                FilterChip(
                    selected = selectedPos == TirePosition.SPARE,
                    onClick = { selectedPos = TirePosition.SPARE },
                    label = { Text("SP · Spare / Stepney Tire", maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AmberWarning.copy(alpha = 0.24f),
                        selectedLabelColor = AmberWarning,
                        containerColor = ElevatedPanel,
                        labelColor = SteelSilver,
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tpms_dialog_pos_SP"),
                )
                if (occupantAtSelected != null) {
                    Text(
                        "Note: ${occupantAtSelected.name} is currently on ${selectedPos.shortLabel} — saving will swap/move it safely.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberWarning,
                    )
                }

                Text("Decoder Format Profile", style = MaterialTheme.typography.labelMedium, color = OfficialCyan)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TpmsDecoderProfile.entries.forEach { prof ->
                        FilterChip(
                            selected = decoderProfile == prof,
                            onClick = { decoderProfile = prof },
                            label = { Text(prof.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                                selectedLabelColor = TelemetryEmerald,
                                containerColor = ElevatedPanel,
                                labelColor = SteelSilver,
                            ),
                            modifier = Modifier.height(48.dp).testTag("tpms_dialog_decoder_${prof.name}"),
                        )
                    }
                }
                Text(decoderProfile.description, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                val encryptedFrame = remember(effectiveHex, effectiveAdHex, effectiveCompanyIds, matchedNearby, address, effectiveServiceUuids) {
                    val previewTargetHex = effectiveHex.ifBlank { effectiveAdHex }
                    if (previewTargetHex.isBlank()) null
                    else {
                        val previewBytes = previewTargetHex.split(Regex("\\s+")).mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()
                        val previewMac = matchedNearby?.address ?: address.ifBlank { "PREVIEW" }
                        val cids: List<Int?> = if (effectiveCompanyIds.isEmpty()) listOf(null) else effectiveCompanyIds
                        cids.firstNotNullOfOrNull { cid ->
                            TpmsProtocolParser.detectEncryptedFfe0MacFrame(
                                bytes = previewBytes,
                                companyId = cid,
                                deviceAddress = previewMac,
                                serviceUuids = effectiveServiceUuids,
                                rawAdHex = effectiveAdHex,
                            )
                        }
                    }
                }
                if (effectiveHex.isNotBlank() || effectiveAdHex.isNotBlank()) {
                    val previewTargetHex = effectiveHex.ifBlank { effectiveAdHex }
                    val previewBytes = remember(previewTargetHex) {
                        previewTargetHex.split(Regex("\\s+")).mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()
                    }
                    val previewMac = matchedNearby?.address ?: address.ifBlank { "PREVIEW" }
                    val previewName = matchedNearby?.name ?: name
                    val cleanKey = remember(aesKeyHex) { TpmsProtocolParser.normalizeAes128KeyHex(aesKeyHex) }
                    val decryptedPreview = remember(encryptedFrame, cleanKey, previewMac, previewTargetHex) {
                        if (encryptedFrame != null && cleanKey.length == 32) {
                            TpmsProtocolParser.tryDecryptFfe0Aes128Block(
                                cipherBlock = encryptedFrame.cipherBlockBytes,
                                aesKeyHex = cleanKey,
                                deviceAddress = previewMac,
                                rawFrameHex = previewTargetHex,
                            )
                        } else null
                    }
                    val livePreviewDecode = remember(previewBytes, effectiveCompanyIds, effectiveServiceUuids, decoderProfile, previewMac, previewName, cleanKey, effectiveAdHex) {
                        if (previewBytes.size < 6) null
                        else {
                            val cids: List<Int?> = if (effectiveCompanyIds.isEmpty()) listOf(null) else effectiveCompanyIds
                            cids.firstNotNullOfOrNull { cid ->
                                TpmsProtocolParser.parseManufacturerAdvertisement(
                                    bytes = previewBytes,
                                    deviceAddress = previewMac,
                                    forcedProfile = decoderProfile,
                                    companyId = cid,
                                    deviceName = previewName,
                                    serviceUuids = effectiveServiceUuids,
                                    aesKeyHex = cleanKey,
                                    rawAdHex = effectiveAdHex,
                                )
                            }
                        }
                    }
                    val matchingProfiles = remember(previewBytes, effectiveCompanyIds, effectiveServiceUuids, previewMac, previewName) {
                        TpmsProtocolParser.detectMatchingProfiles(
                            bytes = previewBytes,
                            deviceAddress = previewMac,
                            companyIds = effectiveCompanyIds,
                            deviceName = previewName,
                            serviceUuids = effectiveServiceUuids,
                        )
                    }
                    val suggested = matchingProfiles.firstOrNull { it.first != decoderProfile }
                    val cidLabel = effectiveCompanyIds.takeIf { it.isNotEmpty() }
                        ?.joinToString(",") { "0x%04X".format(Locale.US, it) } ?: "none"
                    val uuidLabel = effectiveServiceUuids.take(3)
                        .joinToString(",") { it.substringAfter("0000").take(4).uppercase(Locale.US) }
                        .ifEmpty { "none" }
                    val hasFfe0 = effectiveServiceUuids.any { it.contains("ffe0", ignoreCase = true) }

                    Surface(
                        color = ElevatedPanel,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (livePreviewDecode != null) TelemetryEmerald.copy(alpha = 0.65f) else AmberWarning.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "MAC: $previewMac · CID: $cidLabel · UUID: $uuidLabel",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                    color = OfficialCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        val diag = buildString {
                                            append("MAC=").append(previewMac)
                                            append(" NAME=").append(previewName)
                                            append(" CID=").append(cidLabel)
                                            append(" UUID=").append(uuidLabel)
                                            append(" HEX=").append(previewTargetHex)
                                            if (effectiveAdHex.isNotBlank() && effectiveAdHex != previewTargetHex) {
                                                append(" AD=").append(effectiveAdHex)
                                            }
                                        }
                                        copiedHexHint = copyTpmsTextSafely(clipboard, diag)
                                    },
                                    modifier = Modifier.testTag("tpms_dialog_copy_hex"),
                                ) {
                                    Icon(Icons.Filled.ContentCopy, "Copy raw BLE diagnostics", tint = if (copiedHexHint) TelemetryEmerald else SteelSilver, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(
                                "RAW HEX: $previewTargetHex",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                color = SteelSilver,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (livePreviewDecode != null) {
                                    "Decoded [${livePreviewDecode.decoderUsed}]: ${"%.1f".format(Locale.US, livePreviewDecode.pressurePsi)} PSI · ${livePreviewDecode.temperatureC.toInt()}°C${livePreviewDecode.batteryPct?.let { " · $it%" }.orEmpty()}"
                                } else if (suggested != null) {
                                    "No match with ${decoderProfile.label}, but ${suggested.first.label} decodes ${"%.1f".format(Locale.US, suggested.second.pressurePsi)} PSI · ${suggested.second.temperatureC.toInt()}°C."
                                } else if (encryptedFrame != null && decryptedPreview != null) {
                                    "AES-128 decrypted 16B plaintext: ${decryptedPreview.second} (no open PSI/°C layout matched — check byte order)."
                                } else if (encryptedFrame != null) {
                                    "Confirmed encrypted 0xFFE0 broadcast (MAC + 16-byte AES-128 block). Enter the sensor's 32-hex-char pairing key below to decrypt live PSI & °C. Cipher: ${encryptedFrame.cipherBlockHex}"
                                } else if (hasFfe0) {
                                    "No open-broadcast match (${previewBytes.size}B, CID $cidLabel). 0xFFE0 can be a custom broadcast format or GATT notifications — tap Copy or use Inspect GATT & Debug HUD to view the raw bytes."
                                } else {
                                    "No match with ${decoderProfile.label} across ${previewBytes.size}B — try another profile above, tap Copy, or open Debug HUD to inspect this sensor's raw bytes."
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (livePreviewDecode != null) TelemetryEmerald else AmberWarning,
                            )
                            if (suggested != null && livePreviewDecode == null) {
                                OutlinedButton(
                                    onClick = { decoderProfile = suggested.first },
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(48.dp).testTag("tpms_dialog_apply_suggested"),
                                ) {
                                    Text("Use ${suggested.first.label}", color = TelemetryEmerald, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (copiedHexHint) {
                                Text("Copied BLE MAC, CID, UUID & raw HEX.", style = MaterialTheme.typography.labelSmall, color = TelemetryEmerald)
                            }
                        }
                    }
                }

                val showAesField = encryptedFrame != null ||
                    decoderProfile == TpmsDecoderProfile.JK_TREEL_SMART ||
                    aesKeyHex.isNotBlank() ||
                    effectiveServiceUuids.any { it.contains("ffe0", ignoreCase = true) }
                if (showAesField) {
                    OutlinedTextField(
                        value = aesKeyHex,
                        onValueChange = { aesKeyHex = TpmsProtocolParser.normalizeAes128KeyHex(it) },
                        label = { Text("AES-128 Key (optional · 32 hex chars)") },
                        placeholder = { Text("Required only for encrypted 0xFFE0 sensors") },
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("tpms_dialog_aes_key_input"),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = pressureOffsetText,
                        onValueChange = { pressureOffsetText = it },
                        label = { Text("PSI Trim (±15)") },
                        placeholder = { Text("0.0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(1f).testTag("tpms_dialog_psi_offset_input"),
                    )
                    OutlinedTextField(
                        value = tempOffsetText,
                        onValueChange = { tempOffsetText = it },
                        label = { Text("Temp °C Trim") },
                        placeholder = { Text("0.0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(1f).testTag("tpms_dialog_temp_offset_input"),
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (valve position, tire brand, etc.)") },
                    singleLine = true,
                    colors = openObdTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("tpms_dialog_notes_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sensor Enabled", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                        Text("Pause alerts without deleting saved mapping", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = TelemetryEmerald),
                        modifier = Modifier.testTag("tpms_dialog_enabled_switch"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dedicated Receiver Bridge (ESP32/UART)", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                        Text("Leave OFF for BLE valve-cap & internal wheel sensors", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                    }
                    Switch(
                        checked = isReceiver,
                        onCheckedChange = { isReceiver = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = OfficialCyan),
                        modifier = Modifier.testTag("tpms_dialog_receiver_switch"),
                    )
                }

                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = CrimsonRedline)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val norm = TpmsProtocolParser.normalizeTpmsAddressOrId(address)
                    val pOff = pressureOffsetText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull() ?: 0.0
                    val tOff = tempOffsetText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull() ?: 0.0
                    val cleanKey = TpmsProtocolParser.normalizeAes128KeyHex(aesKeyHex)
                    if (norm == null) {
                        errorText = "Enter a valid BLE MAC (AA:BB:CC:DD:EE:FF) or 4–12 char hex ID."
                    } else if (pressureOffsetText.isNotBlank() && pressureOffsetText.trim().toDoubleOrNull() == null) {
                        errorText = "PSI Trim must be a valid number (e.g. -0.5 or 1.0)."
                    } else if (tempOffsetText.isNotBlank() && tempOffsetText.trim().toDoubleOrNull() == null) {
                        errorText = "Temp Trim must be a valid number (e.g. -2 or 1.5)."
                    } else if (cleanKey.isNotEmpty() && cleanKey.length != 32) {
                        errorText = "AES-128 key must be empty or exactly 32 hex characters."
                    } else {
                        onConfirm(
                            norm,
                            name.ifBlank { "TPMS ${selectedPos.shortLabel}" },
                            selectedPos,
                            sensorId,
                            isReceiver,
                            decoderProfile,
                            pOff,
                            tOff,
                            notes,
                            enabled,
                            prior?.address,
                            cleanKey,
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                modifier = Modifier.height(48.dp).testTag("tpms_dialog_save_button"),
            ) {
                Text(
                    when {
                        prior != null -> "Save Changes"
                        isReceiver -> "Save & Link"
                        else -> "Save & Monitor"
                    },
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp).testTag("tpms_dialog_cancel_button"),
            ) {
                Text("Cancel", color = SteelSilver)
            }
        },
    )
}

@Composable
internal fun ReassignWheelDialog(
    sensor: SavedTpmsSensor,
    existingSaved: List<SavedTpmsSensor>,
    onSelectPosition: (TirePosition) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        title = {
            Text("Reassign ${sensor.name}", color = PureWhite, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Choose the wheel this sensor is mounted on. Selecting an occupied wheel swaps both sensors automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SteelSilver,
                )
                TirePosition.entries.forEach { pos ->
                    val occupant = existingSaved.firstOrNull {
                        !it.isReceiverGatt &&
                            it.position == pos &&
                            !it.address.equals(sensor.address, ignoreCase = true)
                    }
                    val isCurrent = sensor.position == pos
                    Surface(
                        onClick = { onSelectPosition(pos) },
                        color = if (isCurrent) OfficialCyan.copy(alpha = 0.2f) else ElevatedPanel,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            when {
                                isCurrent -> OfficialCyan
                                pos.isSpare -> AmberWarning.copy(alpha = 0.55f)
                                else -> HairlineDivider
                            },
                        ),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tpms_reassign_pos_${pos.shortLabel}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    pos.shortLabel,
                                    color = if (pos.isSpare) AmberWarning else OfficialCyan,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(pos.fullLabel, color = PureWhite, style = MaterialTheme.typography.bodySmall)
                            }
                            when {
                                isCurrent -> Text("CURRENT", style = MaterialTheme.typography.labelSmall, color = OfficialCyan, fontWeight = FontWeight.Bold)
                                occupant != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Filled.SwapHoriz, null, tint = AmberWarning, modifier = Modifier.size(14.dp))
                                    Text("SWAP ${occupant.name.take(12)}", style = MaterialTheme.typography.labelSmall, color = AmberWarning, maxLines = 1)
                                }
                                else -> Text("FREE", style = MaterialTheme.typography.labelSmall, color = TelemetryEmerald)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Close", color = SteelSilver)
            }
        },
    )
}

@Composable
internal fun MonitoringRulesCard(
    config: TpmsMonitoringConfig,
    onUpdateConfig: (TpmsMonitoringConfig) -> Unit,
) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().testTag("tpms_monitoring_rules_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "MONITORING, STEPNEY & DISCREPANCY RULES",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                color = OfficialCyan,
            )

            RuleSwitchRow(
                title = "Continuous Monitoring",
                subtitle = "Keep scanning & checking staleness/alerts even when leaving TPMS screen",
                checked = config.continuousMonitorEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(continuousMonitorEnabled = it)) },
                testTag = "tpms_rule_continuous_switch",
            )
            RuleSwitchRow(
                title = "Auto-discover All BLE Sensors",
                subtitle = "Include unnamed & custom-ID valve sensors during scan",
                checked = config.autoIncludeAllBleSensors,
                onCheckedChange = { onUpdateConfig(config.copy(autoIncludeAllBleSensors = it)) },
                testTag = "tpms_rule_all_ble_switch",
            )
            RuleSwitchRow(
                title = "Monitor Spare / Stepney Tire (SP)",
                subtitle = "Show 5th wheel card & alert on spare under-inflation",
                checked = config.spareEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(spareEnabled = it)) },
                testTag = "tpms_rule_spare_switch",
            )

            if (config.spareEnabled) {
                RuleSwitchRow(
                    title = "Space-Saver Spare (Donut)",
                    subtitle = "Skips comparing spare directly to road-tire average",
                    checked = config.isSpaceSaverSpare,
                    onCheckedChange = { onUpdateConfig(config.copy(isSpaceSaverSpare = it)) },
                    testTag = "tpms_rule_space_saver_switch",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Spare (Stepney) Target Pressure", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                        Text("Recommended 35–60 PSI depending on full-size vs donut", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onUpdateConfig(config.copy(spareTargetPsi = (config.spareTargetPsi - 1.0).coerceAtLeast(20.0))) },
                            modifier = Modifier.testTag("tpms_spare_target_minus"),
                        ) {
                            Icon(Icons.Filled.Remove, "Decrease spare target", tint = PureWhite)
                        }
                        Text(
                            TpmsUnitConverter.formatPressure(config.spareTargetPsi, config.pressureUnit),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                            color = AmberWarning,
                        )
                        IconButton(
                            onClick = { onUpdateConfig(config.copy(spareTargetPsi = (config.spareTargetPsi + 1.0).coerceAtMost(80.0))) },
                            modifier = Modifier.testTag("tpms_spare_target_plus"),
                        ) {
                            Icon(Icons.Filled.Add, "Increase spare target", tint = PureWhite)
                        }
                    }
                }
            }

            RuleSwitchRow(
                title = "Auto-sync Live OBD Vehicle Data",
                subtitle = "Pulls ambient temp (0146), fuel level (012F), speed & VIN when connected",
                checked = config.autoSyncObdVehicleDetails,
                onCheckedChange = { onUpdateConfig(config.copy(autoSyncObdVehicleDetails = it)) },
                testTag = "tpms_rule_obd_sync_switch",
            )
            RuleSwitchRow(
                title = "Check Tire Speed Rating Limit",
                subtitle = "Alert when live OBD speed approaches or exceeds tire rating",
                checked = config.checkSpeedRatingLimit,
                onCheckedChange = { onUpdateConfig(config.copy(checkSpeedRatingLimit = it)) },
                testTag = "tpms_rule_speed_rating_switch",
            )

            Text("Worldwide Pressure Unit", style = MaterialTheme.typography.labelMedium, color = OfficialCyan)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TpmsPressureUnit.entries.forEach { u ->
                    FilterChip(
                        selected = config.pressureUnit == u,
                        onClick = { onUpdateConfig(config.copy(pressureUnit = u)) },
                        label = { Text(u.label, maxLines = 1) },
                        modifier = Modifier.height(48.dp),
                    )
                }
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Low Pressure Critical Δ", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    Text("-${TpmsUnitConverter.formatPressure(config.lowPressureWarnDeltaPsi, config.pressureUnit)}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = CrimsonRedline)
                }
                Slider(
                    value = config.lowPressureWarnDeltaPsi.toFloat(),
                    onValueChange = { onUpdateConfig(config.copy(lowPressureWarnDeltaPsi = (Math.round(it * 2) / 2.0))) },
                    valueRange = 2f..15f,
                    colors = SliderDefaults.colors(thumbColor = CrimsonRedline, activeTrackColor = CrimsonRedline),
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("High Pressure Warning Δ", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    Text("+${TpmsUnitConverter.formatPressure(config.highPressureWarnDeltaPsi, config.pressureUnit)}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = AmberWarning)
                }
                Slider(
                    value = config.highPressureWarnDeltaPsi.toFloat(),
                    onValueChange = { onUpdateConfig(config.copy(highPressureWarnDeltaPsi = (Math.round(it * 2) / 2.0))) },
                    valueRange = 2f..15f,
                    colors = SliderDefaults.colors(thumbColor = AmberWarning, activeTrackColor = AmberWarning),
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Max Axle Pressure Δ Alert", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    Text(TpmsUnitConverter.formatPressure(config.maxPressureDeltaPsi, config.pressureUnit), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = AmberWarning)
                }
                Slider(
                    value = config.maxPressureDeltaPsi.toFloat(),
                    onValueChange = { onUpdateConfig(config.copy(maxPressureDeltaPsi = (Math.round(it * 2) / 2.0))) },
                    valueRange = 1f..10f,
                    colors = SliderDefaults.colors(thumbColor = AmberWarning, activeTrackColor = AmberWarning),
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Max Tire Temperature Alert", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    Text(TpmsUnitConverter.formatTemp(config.maxTireTempC, config.tempUnit), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = CrimsonRedline)
                }
                Slider(
                    value = config.maxTireTempC.toFloat(),
                    onValueChange = { onUpdateConfig(config.copy(maxTireTempC = it.toInt().toDouble())) },
                    valueRange = 50f..95f,
                    colors = SliderDefaults.colors(thumbColor = CrimsonRedline, activeTrackColor = CrimsonRedline),
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Max Axle Temp Δ Alert", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    Text(TpmsUnitConverter.formatTempDelta(config.maxTempDeltaC, config.tempUnit), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = AmberWarning)
                }
                Slider(
                    value = config.maxTempDeltaC.toFloat(),
                    onValueChange = { onUpdateConfig(config.copy(maxTempDeltaC = it.toInt().toDouble())) },
                    valueRange = 4f..25f,
                    colors = SliderDefaults.colors(thumbColor = AmberWarning, activeTrackColor = AmberWarning),
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Signal Stale Timeout", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    Text("${config.staleTimeoutSec}s", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = OfficialCyan)
                }
                Slider(
                    value = config.staleTimeoutSec.toFloat(),
                    onValueChange = { onUpdateConfig(config.copy(staleTimeoutSec = it.toInt())) },
                    valueRange = 30f..600f,
                    colors = SliderDefaults.colors(thumbColor = OfficialCyan, activeTrackColor = OfficialCyan),
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Low Battery Alert Threshold", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    Text("${config.lowBatteryThresholdPct}%", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = TelemetryEmerald)
                }
                Slider(
                    value = config.lowBatteryThresholdPct.toFloat(),
                    onValueChange = { onUpdateConfig(config.copy(lowBatteryThresholdPct = it.toInt())) },
                    valueRange = 10f..40f,
                    colors = SliderDefaults.colors(thumbColor = TelemetryEmerald, activeTrackColor = TelemetryEmerald),
                )
            }
        }
    }
}

@Composable
private fun RuleSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = PureWhite)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = TelemetryEmerald),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
internal fun SecureBackupCard(
    savedCount: Int,
    isEncrypted: Boolean,
    onExportBackupJson: () -> String,
    onImportBackupJson: (String) -> Boolean,
) {
    val clipboard = LocalClipboardManager.current
    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().testTag("tpms_secure_backup_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Lock, null, tint = TelemetryEmerald, modifier = Modifier.size(16.dp))
                    Text(
                        "SECURE STORAGE & BACKUP",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = TelemetryEmerald,
                    )
                }
                StatusPill(if (isEncrypted) "ENCRYPTED" else "LOCAL", if (isEncrypted) TelemetryEmerald else AmberWarning, dot = false)
            }
            Text(
                "$savedCount saved sensor mapping(s) & rules stored securely on this device (${if (isEncrypted) "encrypted local storage" else "private app storage"}).",
                style = MaterialTheme.typography.bodySmall,
                color = SteelSilver,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        val json = onExportBackupJson()
                        feedback = if (copyTpmsTextSafely(clipboard, json)) {
                            "Copied backup JSON to clipboard."
                        } else {
                            "Copy failed — try again."
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("tpms_export_backup_button"),
                ) {
                    Icon(Icons.Filled.ContentCopy, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Backup", color = OfficialCyan, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        importText = ""
                        showImportDialog = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("tpms_import_backup_button"),
                ) {
                    Icon(Icons.Filled.FileDownload, null, tint = TelemetryEmerald, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore JSON", color = TelemetryEmerald, maxLines = 1)
                }
            }
            feedback?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = TelemetryEmerald)
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = CarbonSurface,
            title = { Text("Restore TPMS Backup", color = PureWhite, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Paste your exported TPMS JSON backup below:", style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        placeholder = { Text("{\"version\":1,\"sensors\":[...]}") },
                        minLines = 4,
                        maxLines = 8,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("tpms_import_json_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onImportBackupJson(importText)) {
                            feedback = "Backup restored and saved securely."
                            showImportDialog = false
                        } else {
                            feedback = "Import failed — verify valid TPMS JSON."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                    modifier = Modifier.height(48.dp).testTag("tpms_import_confirm_button"),
                ) {
                    Text("Restore", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }, modifier = Modifier.height(48.dp)) {
                    Text("Cancel", color = SteelSilver)
                }
            },
        )
    }
}
