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
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.tpms.DrivetrainLayout
import com.example.openobd.domain.tpms.TireLoadConfig
import com.example.openobd.domain.tpms.TireSpeedRating
import com.example.openobd.domain.tpms.TpmsDiscrepancy
import com.example.openobd.domain.tpms.TpmsFuelType
import com.example.openobd.domain.tpms.TpmsMassUnit
import com.example.openobd.domain.tpms.TpmsMonitoringConfig
import com.example.openobd.domain.tpms.TpmsObdVehicleContext
import com.example.openobd.domain.tpms.TpmsPressureUnit
import com.example.openobd.domain.tpms.TpmsTempUnit
import com.example.openobd.domain.tpms.TpmsUnitConverter
import com.example.openobd.domain.tpms.TpmsVolumeUnit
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

@Composable
internal fun WorldwideUnitQuickBar(
    config: TpmsMonitoringConfig,
    onUpdateConfig: (TpmsMonitoringConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("tpms_worldwide_unit_bar"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TpmsPressureUnit.entries.forEach { unit ->
            val selected = config.pressureUnit == unit
            FilterChip(
                selected = selected,
                onClick = { onUpdateConfig(config.copy(pressureUnit = unit)) },
                label = {
                    Text(
                        unit.shortUnit,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = OfficialCyan.copy(alpha = 0.24f),
                    selectedLabelColor = OfficialCyan,
                    containerColor = CarbonSurface,
                    labelColor = SteelSilver,
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("tpms_unit_pressure_${unit.name}"),
            )
        }
        FilterChip(
            selected = config.tempUnit == TpmsTempUnit.FAHRENHEIT,
            onClick = {
                val next = if (config.tempUnit == TpmsTempUnit.CELSIUS) TpmsTempUnit.FAHRENHEIT else TpmsTempUnit.CELSIUS
                onUpdateConfig(config.copy(tempUnit = next))
            },
            label = {
                Text(
                    config.tempUnit.shortUnit,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = AmberWarning.copy(alpha = 0.22f),
                selectedLabelColor = AmberWarning,
                containerColor = CarbonSurface,
                labelColor = TelemetryEmerald,
            ),
            modifier = Modifier
                .height(48.dp)
                .testTag("tpms_unit_temp_toggle"),
        )
        FilterChip(
            selected = config.massUnit == TpmsMassUnit.LB,
            onClick = {
                val next = if (config.massUnit == TpmsMassUnit.KG) TpmsMassUnit.LB else TpmsMassUnit.KG
                onUpdateConfig(config.copy(massUnit = next))
            },
            label = {
                Text(
                    config.massUnit.shortUnit,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = TelemetryEmerald.copy(alpha = 0.2f),
                selectedLabelColor = TelemetryEmerald,
                containerColor = CarbonSurface,
                labelColor = SteelSilver,
            ),
            modifier = Modifier
                .height(48.dp)
                .testTag("tpms_unit_mass_toggle"),
        )
        FilterChip(
            selected = config.volumeUnit == TpmsVolumeUnit.GALLONS,
            onClick = {
                val next = if (config.volumeUnit == TpmsVolumeUnit.LITERS) TpmsVolumeUnit.GALLONS else TpmsVolumeUnit.LITERS
                onUpdateConfig(config.copy(volumeUnit = next))
            },
            label = {
                Text(
                    config.volumeUnit.shortUnit,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = TelemetryEmerald.copy(alpha = 0.2f),
                selectedLabelColor = TelemetryEmerald,
                containerColor = CarbonSurface,
                labelColor = SteelSilver,
            ),
            modifier = Modifier
                .height(48.dp)
                .testTag("tpms_unit_volume_toggle"),
        )
    }
}

@Composable
internal fun PersistentDiscrepancyBanner(
    discrepancies: List<TpmsDiscrepancy>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (discrepancies.isEmpty()) return
    val critCount = discrepancies.count { it.severity == WheelActionSeverity.CRITICAL }
    val warnCount = discrepancies.count { it.severity == WheelActionSeverity.WARNING }
    val accent = if (critCount > 0) CrimsonRedline else AmberWarning
    val top = discrepancies.first()
    val badge = when {
        critCount > 0 -> "$critCount CRIT"
        warnCount > 0 -> "$warnCount WARN"
        else -> "${discrepancies.size} INFO"
    }

    Surface(
        onClick = onClick,
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("tpms_persistent_discrepancy_banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "Active discrepancy alert",
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = top.title,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (discrepancies.size > 1) {
                    Text(
                        text = "+${discrepancies.size - 1} more alert(s) · Tap to inspect",
                        style = MaterialTheme.typography.labelSmall,
                        color = SteelSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            StatusPill(label = badge, color = accent, dot = critCount > 0)
        }
    }
}

@Composable
internal fun ObdVehicleDetailsCard(
    context: TpmsObdVehicleContext,
    loadConfig: TireLoadConfig,
    monitoringConfig: TpmsMonitoringConfig,
    isSyncing: Boolean,
    onSyncObd: () -> Unit,
    onEditCarDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val badgeColor = when {
        context.isObdConnected && context.hasLiveTelemetry -> TelemetryEmerald
        context.isObdConnected -> OfficialCyan
        context.hasSavedIdentity -> AmberWarning
        else -> GunmetalMuted
    }
    val imperialSpeed = monitoringConfig.massUnit == TpmsMassUnit.LB
    val tireSpec = remember(loadConfig.tireSizeCode) {
        TpmsUnitConverter.parseTireSizeSpec(loadConfig.tireSizeCode)
    }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("tpms_obd_vehicle_card"),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.DirectionsCar, null, tint = badgeColor, modifier = Modifier.size(18.dp))
                    Text(
                        text = "VEHICLE & OBD TELEMETRY",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                        color = badgeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusPill(label = context.sourceBadge, color = badgeColor, dot = context.isObdConnected)
            }

            Text(
                text = context.displayTitle(),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = PureWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val identityLine = buildList {
                if (context.vin.isNotBlank()) add("VIN ${context.vin}")
                if (context.obdProtocol.isNotBlank()) add(context.obdProtocol)
                if (context.ecuName.isNotBlank()) add(context.ecuName)
                if (context.obdFuelType.isNotBlank()) add(context.obdFuelType)
            }.joinToString(" · ")
            if (identityLine.isNotBlank()) {
                Text(
                    text = identityLine,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = SteelSilver,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Live / Saved telemetry chips row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val ambC = context.effectiveAmbientTempC ?: loadConfig.ambientTempC
                val ambLabel = if (context.liveAmbientTempC != null) "OBD Amb" else if (context.liveIntakeTempC != null) "OBD IAT" else "Ambient"
                SpecPill(
                    label = "$ambLabel ${TpmsUnitConverter.formatTemp(ambC, monitoringConfig.tempUnit)}",
                    color = if (ambC <= 4.0) AmberWarning else OfficialCyan,
                )
                val fuelPct = context.liveFuelLevelPct ?: loadConfig.fuelFillPct
                SpecPill(
                    label = "${if (context.liveFuelLevelPct != null) "OBD Fuel" else "Fuel"} $fuelPct%",
                    color = TelemetryEmerald,
                )
                context.liveSpeedKmh?.let { spd ->
                    val maxKmh = loadConfig.speedRating.maxKmh
                    val spdColor = when {
                        spd >= maxKmh -> CrimsonRedline
                        spd >= maxKmh * 0.90 -> AmberWarning
                        else -> OfficialCyan
                    }
                    SpecPill(
                        label = "${TpmsUnitConverter.formatSpeed(spd, imperialSpeed)} / ${TpmsUnitConverter.formatSpeed(maxKmh.toDouble(), imperialSpeed)} (${loadConfig.speedRating.code})",
                        color = spdColor,
                    )
                } ?: SpecPill(
                    label = "Rating ${loadConfig.speedRating.code} (${TpmsUnitConverter.formatSpeed(loadConfig.speedRating.maxKmh.toDouble(), imperialSpeed)})",
                    color = SteelSilver,
                )
                context.liveBatteryVoltageV?.let { v ->
                    SpecPill(label = "${"%.1f".format(Locale.US, v)} V", color = TelemetryEmerald)
                }
                if (tireSpec != null) {
                    SpecPill(
                        label = "${tireSpec.normalizedCode} · ${"%.0f".format(Locale.US, tireSpec.overallDiameterMm)}mm OD",
                        color = OfficialCyan,
                    )
                }
                if (loadConfig.nitrogenFilled) {
                    SpecPill(label = "N₂ FILL", color = TelemetryEmerald)
                }
                loadConfig.measuredTreadDepthMm?.let { mm ->
                    val tc = if (mm <= 1.6) CrimsonRedline else if (mm <= loadConfig.minTreadDepthMm) AmberWarning else TelemetryEmerald
                    SpecPill(label = "Tread ${"%.1f".format(Locale.US, mm)}mm", color = tc)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onSyncObd,
                    enabled = context.isObdConnected && !isSyncing,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (context.isObdConnected) TelemetryEmerald.copy(alpha = 0.7f) else HairlineDivider),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("tpms_sync_obd_vehicle_button"),
                ) {
                    Icon(
                        Icons.Filled.Sync,
                        contentDescription = null,
                        tint = if (context.isObdConnected) TelemetryEmerald else GunmetalMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isSyncing) "Syncing…" else "Sync OBD",
                        color = if (context.isObdConnected) TelemetryEmerald else GunmetalMuted,
                        maxLines = 1,
                    )
                }
                Button(
                    onClick = onEditCarDetails,
                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("tpms_save_car_details_button"),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save / Edit Car", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SpecPill(label: String, color: androidx.compose.ui.graphics.Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            maxLines = 1,
        )
    }
}

@Composable
internal fun WorldwideUnitConverterCard(
    monitoringConfig: TpmsMonitoringConfig,
    loadConfig: TireLoadConfig,
    modifier: Modifier = Modifier,
) {
    var inputPressureText by remember(monitoringConfig.pressureUnit) {
        mutableStateOf(TpmsUnitConverter.formatPressureValueOnly(loadConfig.placardFrontPsi, monitoringConfig.pressureUnit))
    }
    var inputPressureUnit by remember(monitoringConfig.pressureUnit) {
        mutableStateOf(monitoringConfig.pressureUnit)
    }
    var inputTempText by remember(monitoringConfig.tempUnit) {
        mutableStateOf("%.0f".format(Locale.US, TpmsUnitConverter.fromCelsius(loadConfig.ambientTempC, monitoringConfig.tempUnit)))
    }
    var inputTempUnit by remember(monitoringConfig.tempUnit) {
        mutableStateOf(monitoringConfig.tempUnit)
    }
    var tireSizeText by remember(loadConfig.tireSizeCode) {
        mutableStateOf(loadConfig.tireSizeCode.ifBlank { "205/55 R16" })
    }

    val enteredPsi = remember(inputPressureText, inputPressureUnit) {
        inputPressureText.trim().toDoubleOrNull()?.let { TpmsUnitConverter.toPsi(it, inputPressureUnit) }
    }
    val enteredTempC = remember(inputTempText, inputTempUnit) {
        inputTempText.trim().toDoubleOrNull()?.let { TpmsUnitConverter.toCelsius(it, inputTempUnit) }
    }
    val decodedSize = remember(tireSizeText) {
        TpmsUnitConverter.parseTireSizeSpec(tireSizeText)
    }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("tpms_worldwide_converter_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Tune, null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                Text(
                    "WORLDWIDE TIRE UNIT CONVERTER & SPEC DECODER",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
                    color = OfficialCyan,
                )
            }

            // Pressure converter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = inputPressureText,
                    onValueChange = { inputPressureText = it },
                    label = { Text("Pressure (${inputPressureUnit.shortUnit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = openObdTextFieldColors(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tpms_converter_pressure_input"),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TpmsPressureUnit.entries.forEach { u ->
                    FilterChip(
                        selected = inputPressureUnit == u,
                        onClick = { inputPressureUnit = u },
                        label = { Text(u.shortUnit, maxLines = 1) },
                        modifier = Modifier.height(48.dp),
                    )
                }
            }
            if (enteredPsi != null && enteredPsi > 0.0) {
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = TpmsUnitConverter.formatAllPressures(enteredPsi),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                        color = TelemetryEmerald,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            // Temperature converter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = inputTempText,
                    onValueChange = { inputTempText = it },
                    label = { Text("Temp (${inputTempUnit.shortUnit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = openObdTextFieldColors(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tpms_converter_temp_input"),
                )
                FilterChip(
                    selected = inputTempUnit == TpmsTempUnit.CELSIUS,
                    onClick = { inputTempUnit = TpmsTempUnit.CELSIUS },
                    label = { Text("°C") },
                    modifier = Modifier.height(48.dp),
                )
                FilterChip(
                    selected = inputTempUnit == TpmsTempUnit.FAHRENHEIT,
                    onClick = { inputTempUnit = TpmsTempUnit.FAHRENHEIT },
                    label = { Text("°F") },
                    modifier = Modifier.height(48.dp),
                )
            }
            if (enteredTempC != null) {
                Text(
                    text = "${TpmsUnitConverter.formatTemp(enteredTempC, TpmsTempUnit.CELSIUS, 1)}  =  ${TpmsUnitConverter.formatTemp(enteredTempC, TpmsTempUnit.FAHRENHEIT, 1)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
                    color = AmberWarning,
                )
            }

            // Tire size decoder
            OutlinedTextField(
                value = tireSizeText,
                onValueChange = { tireSizeText = it },
                label = { Text("ISO Tire Size Decoder (e.g. 205/55 R16)") },
                singleLine = true,
                colors = openObdTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tpms_converter_tiresize_input"),
            )
            if (decodedSize != null) {
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${decodedSize.normalizedCode}  ·  Sidewall ${"%.1f".format(Locale.US, decodedSize.sidewallMm)} mm",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                            color = OfficialCyan,
                        )
                        Text(
                            text = "OD ${"%.0f".format(Locale.US, decodedSize.overallDiameterMm)} mm (${"%.2f".format(Locale.US, decodedSize.overallDiameterMm / 25.4)} in)  ·  Circ ${"%.0f".format(Locale.US, decodedSize.circumferenceMm)} mm",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = SteelSilver,
                        )
                        Text(
                            text = "${"%.0f".format(Locale.US, decodedSize.revsPerKm)} rev/km  ·  ${"%.0f".format(Locale.US, decodedSize.revsPerMile)} rev/mi",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = GunmetalMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SaveCarDetailsDialog(
    currentProfile: VehicleProfile,
    currentLoadConfig: TireLoadConfig,
    currentMonitoringConfig: TpmsMonitoringConfig,
    isObdConnected: Boolean,
    onSave: (
        profile: VehicleProfile,
        loadConfig: TireLoadConfig,
        spareTargetPsi: Double,
        spareEnabled: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val pUnit = currentMonitoringConfig.pressureUnit
    val mUnit = currentMonitoringConfig.massUnit
    val vUnit = currentMonitoringConfig.volumeUnit

    var year by remember { mutableStateOf(currentProfile.year) }
    var make by remember { mutableStateOf(currentProfile.make) }
    var model by remember { mutableStateOf(currentProfile.model) }
    var engine by remember { mutableStateOf(currentProfile.engine) }
    var vin by remember { mutableStateOf(currentProfile.vin) }

    var curbMassText by remember {
        mutableStateOf(TpmsUnitConverter.fromKg(currentLoadConfig.curbWeightKg, mUnit).toInt().toString())
    }
    var drivetrain by remember { mutableStateOf(currentLoadConfig.drivetrain) }
    var fuelType by remember { mutableStateOf(currentLoadConfig.fuelType) }
    var tankText by remember {
        mutableStateOf(
            if (vUnit == TpmsVolumeUnit.LITERS) {
                currentLoadConfig.fuelTankLiters.toInt().toString()
            } else {
                "%.1f".format(Locale.US, TpmsUnitConverter.fromLiters(currentLoadConfig.fuelTankLiters, vUnit))
            }
        )
    }
    var placardFrontText by remember {
        mutableStateOf(TpmsUnitConverter.formatPressureValueOnly(currentLoadConfig.placardFrontPsi, pUnit))
    }
    var placardRearText by remember {
        mutableStateOf(TpmsUnitConverter.formatPressureValueOnly(currentLoadConfig.placardRearPsi, pUnit))
    }
    var spareTargetText by remember {
        mutableStateOf(TpmsUnitConverter.formatPressureValueOnly(currentMonitoringConfig.spareTargetPsi, pUnit))
    }
    var spareEnabled by remember { mutableStateOf(currentMonitoringConfig.spareEnabled) }
    var tireSizeText by remember { mutableStateOf(currentLoadConfig.tireSizeCode) }
    var loadIndexText by remember { mutableStateOf(currentLoadConfig.tireLoadIndex.toString()) }
    var speedRating by remember { mutableStateOf(currentLoadConfig.speedRating) }
    var treadDepthText by remember {
        mutableStateOf(currentLoadConfig.measuredTreadDepthMm?.let { "%.1f".format(Locale.US, it) }.orEmpty())
    }
    var nitrogenFilled by remember { mutableStateOf(currentLoadConfig.nitrogenFilled) }

    val sizePreview = remember(tireSizeText) { TpmsUnitConverter.parseTireSizeSpec(tireSizeText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        title = {
            Text(
                if (isObdConnected) "Save / Edit Car & Tire Details" else "Save Car Details (Offline)",
                color = PureWhite,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Stored securely on-device and used automatically across TPMS monitoring & load calculations even when OBD is disconnected.",
                    style = MaterialTheme.typography.labelSmall,
                    color = SteelSilver,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = year,
                        onValueChange = { year = it.take(4) },
                        label = { Text("Year") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(0.7f).testTag("car_dialog_year_input"),
                    )
                    OutlinedTextField(
                        value = make,
                        onValueChange = { make = it },
                        label = { Text("Make") },
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(1.3f).testTag("car_dialog_make_input"),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Model") },
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(1f).testTag("car_dialog_model_input"),
                    )
                    OutlinedTextField(
                        value = engine,
                        onValueChange = { engine = it },
                        label = { Text("Engine") },
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = vin,
                    onValueChange = { vin = it.uppercase(Locale.US).take(17) },
                    label = { Text("VIN (optional)") },
                    singleLine = true,
                    colors = openObdTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("car_dialog_vin_input"),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = curbMassText,
                        onValueChange = { curbMassText = it },
                        label = { Text("Curb (${mUnit.shortUnit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = tankText,
                        onValueChange = { tankText = it },
                        label = { Text("Tank (${vUnit.shortUnit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                }

                Text("Drivetrain", style = MaterialTheme.typography.labelMedium, color = OfficialCyan)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DrivetrainLayout.entries.forEach { d ->
                        FilterChip(
                            selected = drivetrain == d,
                            onClick = { drivetrain = d },
                            label = { Text(d.name, maxLines = 1) },
                            modifier = Modifier.height(48.dp),
                        )
                    }
                }

                Text("Fuel Type", style = MaterialTheme.typography.labelMedium, color = OfficialCyan)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TpmsFuelType.entries.forEach { ft ->
                        FilterChip(
                            selected = fuelType == ft,
                            onClick = { fuelType = ft },
                            label = { Text(ft.name, maxLines = 1) },
                            modifier = Modifier.height(48.dp),
                        )
                    }
                }

                Text("Placard & Spare Target (${pUnit.shortUnit})", style = MaterialTheme.typography.labelMedium, color = OfficialCyan)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = placardFrontText,
                        onValueChange = { placardFrontText = it },
                        label = { Text("Front") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = placardRearText,
                        onValueChange = { placardRearText = it },
                        label = { Text("Rear") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = spareTargetText,
                        onValueChange = { spareTargetText = it },
                        label = { Text("Spare") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                }

                OutlinedTextField(
                    value = tireSizeText,
                    onValueChange = { tireSizeText = it },
                    label = { Text("Tire Size (e.g. 205/55 R16)") },
                    singleLine = true,
                    colors = openObdTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("car_dialog_tiresize_input"),
                )
                sizePreview?.let {
                    Text(
                        "${it.normalizedCode} · OD ${"%.0f".format(Locale.US, it.overallDiameterMm)} mm · ${"%.0f".format(Locale.US, it.revsPerKm)} rev/km",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = TelemetryEmerald,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = loadIndexText,
                        onValueChange = { loadIndexText = it },
                        label = { Text("Load Index") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = treadDepthText,
                        onValueChange = { treadDepthText = it },
                        label = { Text("Tread (mm)") },
                        placeholder = { Text("e.g. 5.5") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = openObdTextFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                }

                Text("Speed Rating (${speedRating.maxKmh} km/h / ${speedRating.maxMph} mph)", style = MaterialTheme.typography.labelMedium, color = OfficialCyan)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TireSpeedRating.entries.forEach { sr ->
                        FilterChip(
                            selected = speedRating == sr,
                            onClick = { speedRating = sr },
                            label = { Text("${sr.code} (${sr.maxKmh})", maxLines = 1) },
                            modifier = Modifier.height(48.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Monitor Spare / Stepney (SP)", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    Switch(
                        checked = spareEnabled,
                        onCheckedChange = { spareEnabled = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = AmberWarning),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Nitrogen Filled Tires (N₂)", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    Switch(
                        checked = nitrogenFilled,
                        onCheckedChange = { nitrogenFilled = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = TelemetryEmerald),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val curbKg = curbMassText.trim().toDoubleOrNull()?.let { TpmsUnitConverter.toKg(it, mUnit) }
                        ?: currentLoadConfig.curbWeightKg
                    val tankL = tankText.trim().toDoubleOrNull()?.let { TpmsUnitConverter.toLiters(it, vUnit) }
                        ?: currentLoadConfig.fuelTankLiters
                    val pFront = placardFrontText.trim().toDoubleOrNull()?.let { TpmsUnitConverter.toPsi(it, pUnit) }
                        ?: currentLoadConfig.placardFrontPsi
                    val pRear = placardRearText.trim().toDoubleOrNull()?.let { TpmsUnitConverter.toPsi(it, pUnit) }
                        ?: currentLoadConfig.placardRearPsi
                    val pSpare = spareTargetText.trim().toDoubleOrNull()?.let { TpmsUnitConverter.toPsi(it, pUnit) }
                        ?: currentMonitoringConfig.spareTargetPsi
                    val nextProfile = currentProfile.copy(
                        year = year,
                        make = make,
                        model = model,
                        engine = engine,
                        vin = vin,
                    )
                    val nextLoad = currentLoadConfig.copy(
                        curbWeightKg = curbKg.coerceIn(600.0, 4500.0),
                        drivetrain = drivetrain,
                        fuelType = fuelType,
                        fuelTankLiters = tankL.coerceIn(0.0, 180.0),
                        placardFrontPsi = pFront.coerceIn(20.0, 80.0),
                        placardRearPsi = pRear.coerceIn(20.0, 80.0),
                        tireSizeCode = tireSizeText.trim().uppercase(Locale.US),
                        tireLoadIndex = loadIndexText.trim().toIntOrNull()?.coerceIn(82, 120) ?: currentLoadConfig.tireLoadIndex,
                        speedRating = speedRating,
                        measuredTreadDepthMm = treadDepthText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.coerceIn(0.0, 14.0),
                        nitrogenFilled = nitrogenFilled,
                    )
                    onSave(nextProfile, nextLoad, pSpare.coerceIn(20.0, 80.0), spareEnabled)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                modifier = Modifier.height(48.dp).testTag("car_dialog_save_button"),
            ) {
                Text("Save Car Details", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = SteelSilver)
            }
        },
    )
}
