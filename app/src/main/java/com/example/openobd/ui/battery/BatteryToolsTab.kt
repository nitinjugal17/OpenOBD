package com.example.openobd.ui.battery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.battery.BatteryRatingStandard
import com.example.openobd.domain.battery.BatteryTestAnalyzer
import com.example.openobd.domain.battery.BatteryTesterUiState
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

@Composable
internal fun BatteryToolsAndBmsTab(
    state: BatteryTesterUiState,
    isObdConnected: Boolean = false,
    onProbeObdBatteryBms: () -> Unit = {},
    onEvaluateParasiticDraw: (Double, Double) -> Unit,
    onEvaluateCableDrop: (Double, Double?) -> Unit,
    onToggleBmsItem: (String) -> Unit,
    onOpenTpmsScreen: () -> Unit,
) {
    var drawMaText by remember {
        mutableStateOf(
            state.liveReading?.currentA?.let { "%.0f".format(Locale.US, abs(it) * 1000.0) } ?: "38"
        )
    }
    var ahText by remember { mutableStateOf("70") }
    var dropVText by remember { mutableStateOf("0.12") }
    var dropAmpsText by remember { mutableStateOf("120") }

    val checklist = remember(state.config.chemistry) {
        BatteryTestAnalyzer.bmsReplacementChecklist(state.config.chemistry)
    }
    val doneCount = checklist.count { it.id in state.bmsChecklistDoneIds }
    val reserveMin = remember(state.config) {
        BatteryTestAnalyzer.estimateReserveCapacityMinutes(state.config)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("battery_tools_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Parasitic Draw & Sleep Current Test
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth().testTag("battery_parasitic_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.BatteryAlert, null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                        Text(
                            text = "PARASITIC SLEEP DRAW TEST",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                            color = AmberWarning,
                        )
                    }
                    Text(
                        text = "Wait 20–45 min after key-off for ECUs to sleep. Most modern vehicles draw ≤ 50 mA.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = drawMaText,
                            onValueChange = { drawMaText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Draw (mA)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1f).testTag("battery_parasitic_ma_input"),
                        )
                        OutlinedTextField(
                            value = ahText,
                            onValueChange = { ahText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Capacity (Ah)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1f).testTag("battery_parasitic_ah_input"),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val ma = drawMaText.toDoubleOrNull() ?: return@Button
                                val ah = ahText.toDoubleOrNull() ?: 70.0
                                onEvaluateParasiticDraw(ma, ah)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = ObsidianBlack),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("battery_parasitic_eval_button"),
                        ) {
                            Text("Evaluate Draw", fontWeight = FontWeight.Bold)
                        }
                        if (state.liveReading?.currentA != null) {
                            OutlinedButton(
                                onClick = {
                                    val liveMa = abs(state.liveReading.currentA) * 1000.0
                                    drawMaText = "%.0f".format(Locale.US, liveMa)
                                    val ah = ahText.toDoubleOrNull() ?: 70.0
                                    onEvaluateParasiticDraw(liveMa, ah)
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                                modifier = Modifier.height(48.dp).testTag("battery_parasitic_live_button"),
                            ) {
                                Text("Use Live A", color = OfficialCyan, maxLines = 1)
                            }
                        }
                    }
                    state.parasiticDrawResult?.let { res ->
                        val accent = if (res.isHealthy) TelemetryEmerald else if (res.drawMa <= 100.0) AmberWarning else CrimsonRedline
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "${"%.0f".format(Locale.US, res.drawMa)} mA · ~${"%.1f".format(Locale.US, res.estDaysToFiftyPct)} days to 50% SOC",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                                        color = PureWhite,
                                    )
                                    StatusPill(res.verdictLabel, accent, dot = false)
                                }
                                Text(res.guidance, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                            }
                        }
                    }
                }
            }
        }

        // Cable & Ground Voltage Drop Test
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth().testTag("battery_cable_drop_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Cable, null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                        Text(
                            text = "CABLE & GROUND VOLTAGE DROP",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                            color = OfficialCyan,
                        )
                    }
                    Text(
                        text = "Measure meter V across B+ to starter or B- to engine block while cranking (SAE limit ≤ 0.15 V).",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dropVText,
                            onValueChange = { dropVText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Drop (V)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1f).testTag("battery_cable_drop_v_input"),
                        )
                        OutlinedTextField(
                            value = dropAmpsText,
                            onValueChange = { dropAmpsText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Load (A, opt)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1f).testTag("battery_cable_drop_a_input"),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val drop = dropVText.toDoubleOrNull() ?: return@Button
                                onEvaluateCableDrop(drop, dropAmpsText.toDoubleOrNull())
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("battery_cable_drop_eval_button"),
                        ) {
                            Text("Check Cable Integrity", fontWeight = FontWeight.Bold)
                        }
                        if (isObdConnected) {
                            OutlinedButton(
                                onClick = {
                                    val obdDrop = state.obdBatterySnapshot?.harnessDropV
                                    if (obdDrop != null) {
                                        dropVText = "%.2f".format(Locale.US, obdDrop)
                                        onEvaluateCableDrop(obdDrop, dropAmpsText.toDoubleOrNull())
                                    } else {
                                        onProbeObdBatteryBms()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)),
                                modifier = Modifier.height(48.dp).testTag("battery_cable_drop_obd_button"),
                            ) {
                                Text(
                                    if (state.obdBatterySnapshot?.harnessDropV != null) "Use OBD ΔV" else "Probe OBD",
                                    color = TelemetryEmerald,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    state.cableDropResult?.let { res ->
                        val accent = if (res.isHealthy) TelemetryEmerald else if (res.dropVoltageV <= 0.30) AmberWarning else CrimsonRedline
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val ohmStr = res.loadCurrentA?.takeIf { it > 1.0 }?.let { amps ->
                                        " · ${"%.2f".format(Locale.US, (res.dropVoltageV / amps) * 1000.0)} mΩ"
                                    }.orEmpty()
                                    Text(
                                        "${"%.2f".format(Locale.US, res.dropVoltageV)} V drop$ohmStr",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                                        color = PureWhite,
                                    )
                                    StatusPill(res.verdictLabel, accent, dot = false)
                                }
                                Text(res.guidance, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                            }
                        }
                    }
                }
            }
        }

        // Cold-Weather Derating, Reserve Capacity & Rating Standard Converter
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth().testTag("battery_converter_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Tune, null, tint = TelemetryEmerald, modifier = Modifier.size(18.dp))
                        Text(
                            text = "RATING CONVERTER & COLD DERATING",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                            color = TelemetryEmerald,
                        )
                    }
                    Text(
                        text = "Base spec: ${state.config.ratedValue} ${state.config.standard.label} · Est. Reserve Capacity: $reserveMin min",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = PureWhite,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BatteryRatingStandard.entries.forEach { target ->
                            val converted = BatteryTestAnalyzer.convertRatingStandard(
                                state.config.ratedValue,
                                state.config.standard,
                                target,
                            )
                            Surface(
                                color = if (target == state.config.standard) TelemetryEmerald.copy(alpha = 0.16f) else ElevatedPanel,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (target == state.config.standard) TelemetryEmerald.copy(alpha = 0.7f) else HairlineDivider),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(target.label, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                    Text(
                                        "$converted",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                        color = if (target == state.config.standard) TelemetryEmerald else PureWhite,
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Thermostat, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                        Text("Cold-Weather Cranking Capacity (${state.config.chemistry.displayName})", style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(-20.0, -5.0, 10.0, 25.0).forEach { tempC ->
                            val pct = BatteryTestAnalyzer.availableCapacityPercentAtTemp(tempC, state.config.chemistry).toInt()
                            val color = when {
                                pct >= 85 -> TelemetryEmerald
                                pct >= 60 -> AmberWarning
                                else -> CrimsonRedline
                            }
                            Surface(
                                color = ElevatedPanel,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text("${tempC.toInt()}°C", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                    Text(
                                        "$pct%",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                        color = color,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Interactive BMS Replacement & Registration Checklist
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth().testTag("battery_bms_checklist_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "BMS & REPLACEMENT CHECKLIST",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                            color = PureWhite,
                        )
                        StatusPill(
                            label = "$doneCount / ${checklist.size}",
                            color = if (doneCount == checklist.size) TelemetryEmerald else OfficialCyan,
                            dot = false,
                        )
                    }
                    checklist.forEach { item ->
                        val checked = item.id in state.bmsChecklistDoneIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleBmsItem(item.id) }
                                .padding(vertical = 4.dp)
                                .testTag("bms_check_${item.id}"),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleBmsItem(item.id) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = TelemetryEmerald,
                                    uncheckedColor = if (item.critical) AmberWarning else GunmetalMuted,
                                    checkmarkColor = ObsidianBlack,
                                ),
                                modifier = Modifier.size(48.dp),
                            )
                            Column(modifier = Modifier.weight(1f).padding(top = 10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (checked) TelemetryEmerald else PureWhite,
                                    )
                                    if (item.critical && !checked) {
                                        Text("OEM", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = AmberWarning)
                                    }
                                }
                                Text(item.detail, style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                            }
                        }
                    }
                }
            }
        }

        // Cross-link to TPMS & Tire Pressure Calculator
        item {
            Surface(
                onClick = onOpenTpmsScreen,
                color = ElevatedPanel,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("battery_open_tpms_button"),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Filled.TireRepair, null, tint = OfficialCyan, modifier = Modifier.size(26.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "TPMS & Load Tire Pressure",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        Text(
                            "Scan BLE/OBD tire sensors & compute ideal PSI from vehicle weight, fuel & passengers",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }
                    Icon(
                        if (doneCount == checklist.size) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                        null,
                        tint = OfficialCyan,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
