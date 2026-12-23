package com.example.openobd.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.dyno.DynoDrivetrain
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.dyno.DynoVehiclePreset
import com.example.openobd.domain.dyno.VirtualDynoEngine
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DynoVehicleConfigCard(
    config: DynoVehicleConfig,
    unitSystem: UnitSystem,
    onUpdateConfig: (DynoVehicleConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    val baroKpa = VirtualDynoEngine.estimateBarometricKpa(config.elevationM)
    val rho = VirtualDynoEngine.computeAirDensity(config.ambientTempC, baroKpa)
    val saeCf = VirtualDynoEngine.computeSaeCorrectionFactor(config.ambientTempC, baroKpa, config.useSaeCorrection)

    val weightLabel = if (unitSystem == UnitSystem.METRIC) {
        "${config.curbWeightKg.roundToInt()} kg + ${config.occupantCargoKg.roundToInt()} kg = ${config.totalWeightKg.roundToInt()} kg"
    } else {
        val curbLb = (config.curbWeightKg * 2.20462262).roundToInt()
        val occLb = (config.occupantCargoKg * 2.20462262).roundToInt()
        "$curbLb lb + $occLb lb = ${config.totalWeightLb.roundToInt()} lb"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dyno_vehicle_config_card"),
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "VEHICLE & ENVIRONMENT",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = "$weightLabel · ${config.drivetrain.label} (${config.effectiveLossPct.roundToInt()}% loss)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SteelSilver,
                    )
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("dyno_config_expand_button"),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse vehicle settings" else "Expand vehicle settings",
                        tint = OfficialCyan,
                    )
                }
            }

            // Quick Vehicle Presets (always visible for fast tuning)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DynoVehiclePreset.entries.forEach { preset ->
                    val active = config.curbWeightKg.roundToInt() == preset.config.curbWeightKg.roundToInt() &&
                        config.drivetrain == preset.config.drivetrain
                    FilterChip(
                        selected = active,
                        onClick = {
                            onUpdateConfig(
                                preset.config.copy(
                                    ambientTempC = config.ambientTempC,
                                    elevationM = config.elevationM,
                                    useSaeCorrection = config.useSaeCorrection,
                                    includeRotationalInertia = config.includeRotationalInertia,
                                )
                            )
                        },
                        label = { Text(preset.title, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                            selectedLabelColor = PureWhite,
                            labelColor = GunmetalMuted,
                        ),
                        modifier = Modifier.testTag("dyno_preset_${preset.name}"),
                    )
                }
            }

            // Live Atmosphere Summary Strip
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    AtmoBadge("SAE CF", String.format(Locale.US, "%.3f", saeCf), if (config.useSaeCorrection) TelemetryEmerald else GunmetalMuted)
                    AtmoBadge("Air ρ", String.format(Locale.US, "%.2f kg/m³", rho), OfficialCyan)
                    AtmoBadge("Cd × A", String.format(Locale.US, "%.2f m²", config.dragCoefficientCd * config.frontalAreaM2), AmberWarning)
                    AtmoBadge("Baro", String.format(Locale.US, "%.0f kPa", baroKpa), SteelSilver)
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Curb Weight Slider
                    DynoSliderRow(
                        label = "Curb Weight",
                        valueText = if (unitSystem == UnitSystem.METRIC) "${config.curbWeightKg.roundToInt()} kg" else "${(config.curbWeightKg * 2.20462262).roundToInt()} lb",
                        value = config.curbWeightKg.toFloat(),
                        valueRange = 650f..3200f,
                        onValueChange = { onUpdateConfig(config.copy(curbWeightKg = (it / 10f).roundToInt() * 10.0)) },
                        testTag = "dyno_slider_curb_weight",
                    )
                    // Driver + Cargo Slider
                    DynoSliderRow(
                        label = "Driver + Cargo",
                        valueText = if (unitSystem == UnitSystem.METRIC) "${config.occupantCargoKg.roundToInt()} kg" else "${(config.occupantCargoKg * 2.20462262).roundToInt()} lb",
                        value = config.occupantCargoKg.toFloat(),
                        valueRange = 0f..400f,
                        onValueChange = { onUpdateConfig(config.copy(occupantCargoKg = (it / 5f).roundToInt() * 5.0)) },
                        testTag = "dyno_slider_cargo_weight",
                    )

                    // Drivetrain Loss Selector
                    Text(
                        text = "Drivetrain Loss (WHP → Crank BHP)",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DynoDrivetrain.entries.forEach { dt ->
                            FilterChip(
                                selected = config.drivetrain == dt,
                                onClick = { onUpdateConfig(config.copy(drivetrain = dt)) },
                                label = {
                                    val pct = if (dt == DynoDrivetrain.CUSTOM) config.customLossPct.roundToInt() else dt.defaultLossPct.roundToInt()
                                    Text("${dt.label} $pct%", fontSize = 11.sp)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonRedline.copy(alpha = 0.22f),
                                    selectedLabelColor = PureWhite,
                                    labelColor = GunmetalMuted,
                                ),
                                modifier = Modifier.testTag("dyno_drivetrain_${dt.name}"),
                            )
                        }
                    }

                    if (config.drivetrain == DynoDrivetrain.CUSTOM) {
                        DynoSliderRow(
                            label = "Custom Drivetrain Loss",
                            valueText = "${config.customLossPct.roundToInt()}%",
                            value = config.customLossPct.toFloat(),
                            valueRange = 2f..35f,
                            onValueChange = { onUpdateConfig(config.copy(customLossPct = it.roundToInt().toDouble())) },
                            testTag = "dyno_slider_custom_loss",
                        )
                    }

                    // Aero Cd & Frontal Area
                    DynoSliderRow(
                        label = "Drag Coefficient (Cd)",
                        valueText = String.format(Locale.US, "%.2f", config.dragCoefficientCd),
                        value = config.dragCoefficientCd.toFloat(),
                        valueRange = 0.18f..0.55f,
                        onValueChange = { onUpdateConfig(config.copy(dragCoefficientCd = (it * 100).roundToInt() / 100.0)) },
                        testTag = "dyno_slider_cd",
                    )
                    DynoSliderRow(
                        label = "Frontal Area",
                        valueText = String.format(Locale.US, "%.2f m²", config.frontalAreaM2),
                        value = config.frontalAreaM2.toFloat(),
                        valueRange = 1.6f..3.8f,
                        onValueChange = { onUpdateConfig(config.copy(frontalAreaM2 = (it * 20).roundToInt() / 20.0)) },
                        testTag = "dyno_slider_area",
                    )

                    // Ambient Temperature & Elevation
                    DynoSliderRow(
                        label = "Ambient Temp",
                        valueText = if (unitSystem == UnitSystem.METRIC) "${config.ambientTempC.roundToInt()} °C" else "${(config.ambientTempC * 9 / 5 + 32).roundToInt()} °F",
                        value = config.ambientTempC.toFloat(),
                        valueRange = -10f..50f,
                        onValueChange = { onUpdateConfig(config.copy(ambientTempC = it.roundToInt().toDouble())) },
                        testTag = "dyno_slider_temp",
                    )
                    DynoSliderRow(
                        label = "Elevation",
                        valueText = if (unitSystem == UnitSystem.METRIC) "${config.elevationM.roundToInt()} m" else "${(config.elevationM * 3.28084).roundToInt()} ft",
                        value = config.elevationM.toFloat(),
                        valueRange = 0f..3500f,
                        onValueChange = { onUpdateConfig(config.copy(elevationM = (it / 50f).roundToInt() * 50.0)) },
                        testTag = "dyno_slider_elevation",
                    )

                    // Toggles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SAE J1349 Correction", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                            Text("Normalize power for temp & elevation", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        }
                        Switch(
                            checked = config.useSaeCorrection,
                            onCheckedChange = { onUpdateConfig(config.copy(useSaeCorrection = it)) },
                            colors = SwitchDefaults.colors(checkedTrackColor = TelemetryEmerald),
                            modifier = Modifier.testTag("dyno_switch_sae"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Rotational Inertia (+6%)", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                            Text("Account for flywheel, wheels & driveline spin", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        }
                        Switch(
                            checked = config.includeRotationalInertia,
                            onCheckedChange = { onUpdateConfig(config.copy(includeRotationalInertia = it)) },
                            colors = SwitchDefaults.colors(checkedTrackColor = OfficialCyan),
                            modifier = Modifier.testTag("dyno_switch_inertia"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AtmoBadge(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalMuted)
        Text(text = value, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = color)
    }
}

@Composable
private fun DynoSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = SteelSilver)
            Text(valueText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = OfficialCyan,
                activeTrackColor = CrimsonRedline,
                inactiveTrackColor = HairlineDivider,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}
