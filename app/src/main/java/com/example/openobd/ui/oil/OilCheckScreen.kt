package com.example.openobd.ui.oil

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.OilBarrel
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.openobd.domain.oil.CarOilCapacityCatalog
import com.example.openobd.domain.oil.CarOilSpec
import com.example.openobd.domain.oil.OilCheckVerdict
import com.example.openobd.domain.oil.OilDrivingCondition
import com.example.openobd.domain.oil.OilFactorResult
import com.example.openobd.domain.oil.OilFactorStatus
import com.example.openobd.domain.oil.OilHealthAssessment
import com.example.openobd.domain.oil.OilHealthEngine
import com.example.openobd.domain.oil.OilSensorProbeResult
import com.example.openobd.domain.oil.OilServiceProfile
import com.example.openobd.domain.transport.ConnectionState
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OilCheckScreen(
    connectionState: ConnectionState,
    profile: OilServiceProfile,
    probe: OilSensorProbeResult,
    assessment: OilHealthAssessment?,
    isProbing: Boolean,
    onRunCheck: () -> Unit,
    onSelectCar: (String) -> Unit,
    onSaveCustomCar: (
        make: String,
        model: String,
        engine: String,
        capWithL: Double,
        capWithoutL: Double,
        viscosity: String,
        spec: String,
        intervalKm: Int,
        intervalMonths: Int,
    ) -> Unit,
    onChangeDrivingCondition: (OilDrivingCondition) -> Unit,
    onUpdateOdometers: (lastChangeKm: Int, currentKm: Int) -> Unit,
    onUpdateLastChangeDate: (Long) -> Unit,
    onMarkOilChangedToday: (odometerKm: Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val eval = assessment ?: remember(profile, probe) { OilHealthEngine.assess(profile, probe) }
    var showCarPicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var lastOdoInput by remember(profile.lastChangeOdometerKm) {
        mutableStateOf(if (profile.lastChangeOdometerKm > 0) profile.lastChangeOdometerKm.toString() else "")
    }
    var curOdoInput by remember(profile.currentOdometerKm) {
        mutableStateOf(if (profile.currentOdometerKm > 0) profile.currentOdometerKm.toString() else "")
    }

    val verdictColor = when (eval.verdict) {
        OilCheckVerdict.GOOD -> TelemetryEmerald
        OilCheckVerdict.SOON -> AmberWarning
        OilCheckVerdict.CHANGE_NEEDED -> CrimsonRedline
        OilCheckVerdict.CRITICAL_STOP -> CrimsonRedline
    }

    Surface(
        modifier = modifier.fillMaxSize().testTag("oil_check_screen"),
        color = ObsidianBlack,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Surface(color = CarbonSurface) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("oil_check_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Engine Oil Check",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (connectionState == ConnectionState.CONNECTED) {
                                "Live OBD-II sensors + car capacity guide"
                            } else {
                                "Offline estimate — connect adapter for live check"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = OfficialCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = onRunCheck,
                        enabled = !isProbing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OfficialCyan,
                            contentColor = ObsidianBlack,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("oil_run_check_button"),
                    ) {
                        if (isProbing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = ObsidianBlack,
                            )
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (isProbing) "Checking" else "Check", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. Verdict Hero Gauge Card
                item {
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, verdictColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("oil_verdict_card"),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(verdictColor.copy(alpha = 0.14f), Color.Transparent)
                                    )
                                )
                                .padding(16.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                OilLifeRadialGauge(
                                    remainingPercent = eval.remainingLifePercent,
                                    accentColor = verdictColor,
                                    modifier = Modifier.size(104.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Surface(
                                        color = verdictColor.copy(alpha = 0.18f),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, verdictColor.copy(alpha = 0.5f)),
                                    ) {
                                        Text(
                                            text = eval.verdict.shortLabel,
                                            color = verdictColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 0.6.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                    Text(
                                        text = eval.verdict.title,
                                        color = PureWhite,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                    )
                                    Text(
                                        text = "${probe.supportedSensorCount}/${probe.totalProbedCount} ECU sensors · ${eval.confidenceLabel} confidence",
                                        color = SteelSilver,
                                        fontSize = 11.sp,
                                    )
                                    val remainLine = buildString {
                                        eval.kmRemaining?.let {
                                            append(if (it >= 0) "${String.format(Locale.US, "%,d", it)} km left" else "Overdue by ${String.format(Locale.US, "%,d", -it)} km")
                                        }
                                        if (eval.kmRemaining != null && eval.daysRemaining != null) append(" · ")
                                        eval.daysRemaining?.let {
                                            append(if (it >= 0) "$it days left" else "Overdue by ${-it} d")
                                        }
                                    }.ifBlank { "Set odometer & date below for exact countdown" }
                                    Text(
                                        text = remainLine,
                                        color = if (eval.verdict == OilCheckVerdict.GOOD) TelemetryEmerald else verdictColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Car Model & Exact Oil Quantity Card
                item {
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        modifier = Modifier.fillMaxWidth().testTag("oil_capacity_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Filled.OilBarrel, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(22.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = eval.spec.displayTitle,
                                        color = PureWhite,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                    )
                                    Text(
                                        text = "${eval.spec.years} · ${eval.spec.fuelType.label}",
                                        color = GunmetalMuted,
                                        fontSize = 11.sp,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showCarPicker = true },
                                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("oil_change_car_button"),
                                ) {
                                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Change", color = OfficialCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            // 2x2 Quantity & Spec Grid
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SpecStatTile(
                                    label = "WITH FILTER",
                                    value = eval.refillWithFilterText,
                                    accent = TelemetryEmerald,
                                    modifier = Modifier.weight(1f),
                                )
                                SpecStatTile(
                                    label = "WITHOUT FILTER",
                                    value = eval.refillWithoutFilterText,
                                    accent = OfficialCyan,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SpecStatTile(
                                    label = "OIL GRADE",
                                    value = eval.spec.viscosity,
                                    accent = AmberWarning,
                                    modifier = Modifier.weight(1f),
                                )
                                SpecStatTile(
                                    label = "INTERVAL (ADJ.)",
                                    value = "${String.format(Locale.US, "%,d", eval.effectiveIntervalKm)} km / ${eval.spec.normalIntervalMonths} mo",
                                    accent = SteelSilver,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Text(
                                text = "Standard: ${eval.spec.specStandard}" +
                                    if (eval.spec.notes.isNotBlank()) " · ${eval.spec.notes}" else "",
                                color = SteelSilver,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }

                // 3. Warnings Banner (only when present)
                if (eval.warnings.isNotEmpty()) {
                    item {
                        Surface(
                            color = CrimsonRedline.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = CrimsonRedline, modifier = Modifier.size(18.dp))
                                    Text("Attention Needed", color = CrimsonRedline, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                }
                                eval.warnings.forEach { w ->
                                    Text("• $w", color = PureWhite, fontSize = 12.sp, lineHeight = 17.sp)
                                }
                            }
                        }
                    }
                }

                // 4. Service Tracker & Driving Condition Card
                item {
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Service Tracker", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(eval.odometerSource, color = GunmetalMuted, fontSize = 11.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = lastOdoInput,
                                    onValueChange = { raw ->
                                        val digits = raw.filter(Char::isDigit).take(7)
                                        lastOdoInput = digits
                                        onUpdateOdometers(digits.toIntOrNull() ?: 0, curOdoInput.toIntOrNull() ?: 0)
                                    },
                                    label = { Text("Last Change (km)", fontSize = 11.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = oilTextFieldColors(),
                                    modifier = Modifier.weight(1f).testTag("oil_last_odo_input"),
                                )
                                OutlinedTextField(
                                    value = curOdoInput,
                                    onValueChange = { raw ->
                                        val digits = raw.filter(Char::isDigit).take(7)
                                        curOdoInput = digits
                                        onUpdateOdometers(lastOdoInput.toIntOrNull() ?: 0, digits.toIntOrNull() ?: 0)
                                    },
                                    label = { Text("Current (km)", fontSize = 11.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = oilTextFieldColors(),
                                    modifier = Modifier.weight(1f).testTag("oil_current_odo_input"),
                                )
                            }

                            Text("Last Oil Change Age", color = SteelSilver, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val now = System.currentTimeMillis()
                                val presets = listOf(
                                    "Today" to 0L,
                                    "3 mo" to 91L,
                                    "6 mo" to 182L,
                                    "9 mo" to 274L,
                                    "12 mo" to 365L,
                                )
                                presets.forEach { (label, daysAgo) ->
                                    val targetMs = now - daysAgo * 86_400_000L
                                    val selected = profile.lastChangeDateMs > 0L &&
                                        kotlin.math.abs(eval.daysSinceChange?.minus(daysAgo.toInt()) ?: 999) <= 20
                                    Surface(
                                        color = if (selected) OfficialCyan.copy(alpha = 0.2f) else ElevatedPanel,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, if (selected) OfficialCyan else HairlineDivider),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable { onUpdateLastChangeDate(targetMs) },
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (selected) OfficialCyan else PureWhite,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }

                            Text("Driving Condition", color = SteelSilver, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OilDrivingCondition.entries.forEach { cond ->
                                    val selected = profile.drivingCondition == cond
                                    Surface(
                                        color = if (selected) AmberWarning.copy(alpha = 0.2f) else ElevatedPanel,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, if (selected) AmberWarning else HairlineDivider),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable { onChangeDrivingCondition(cond) }
                                            .testTag("oil_condition_${cond.name.lowercase(Locale.US)}"),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                        ) {
                                            Text(
                                                text = cond.label,
                                                color = if (selected) AmberWarning else PureWhite,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = { showResetConfirm = true },
                                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("oil_mark_changed_button"),
                            ) {
                                Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mark Oil Changed Today (Reset Timer)", color = TelemetryEmerald, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                // 5. Sensor Diagnostics Breakdown
                item {
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        modifier = Modifier.fillMaxWidth().testTag("oil_factors_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Sensor & Wear Checks", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(probe.sourceLabel, color = OfficialCyan, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            eval.factors.forEachIndexed { idx, factor ->
                                OilFactorRow(factor)
                                if (idx < eval.factors.lastIndex) {
                                    HorizontalDivider(color = HairlineDivider, thickness = 0.5.dp)
                                }
                            }
                        }
                    }
                }

                // 6. Guidance & Dipstick Honesty Notice
                item {
                    Surface(
                        color = ElevatedPanel,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Refill & Inspection Tips", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            eval.recommendations.forEach { rec ->
                                Text("• $rec", color = SteelSilver, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Note: Standard OBD-II cannot physically see oil color, viscosity, or dipstick level. Always confirm on the dipstick or vehicle oil menu after any refill or warning.",
                                color = GunmetalMuted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }

                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }

    if (showCarPicker) {
        CarOilModelPickerDialog(
            selectedId = if (profile.useCustomCar) "custom" else profile.selectedCarId,
            profile = profile,
            onSelect = { id ->
                onSelectCar(id)
                showCarPicker = false
            },
            onSaveCustom = { mk, md, eng, wL, woL, visc, std, intKm, intMo ->
                onSaveCustomCar(mk, md, eng, wL, woL, visc, std, intKm, intMo)
                showCarPicker = false
            },
            onDismiss = { showCarPicker = false },
        )
    }

    if (showResetConfirm) {
        val odoVal = curOdoInput.toIntOrNull() ?: profile.currentOdometerKm
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = CarbonSurface,
            title = { Text("Record New Oil Change?", color = PureWhite, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Sets last oil change date to today and odometer to ${String.format(Locale.US, "%,d", odoVal)} km.",
                    color = SteelSilver,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onMarkOilChangedToday(odoVal)
                        lastOdoInput = if (odoVal > 0) odoVal.toString() else ""
                        showResetConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                ) {
                    Text("Confirm", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel", color = SteelSilver)
                }
            },
        )
    }
}

@Composable
private fun OilLifeRadialGauge(
    remainingPercent: Int,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val strokeWidth = 10.dp.toPx()
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
            drawArc(
                color = HairlineDivider,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            val sweep = 270f * (remainingPercent.coerceIn(0, 100) / 100f)
            drawArc(
                color = accentColor,
                startAngle = 135f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$remainingPercent%",
                color = PureWhite,
                fontWeight = FontWeight.Black,
                fontSize = 22.sp,
            )
            Text(
                text = "LIFE LEFT",
                color = SteelSilver,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
            )
        }
    }
}

@Composable
private fun SpecStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(label, color = GunmetalMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            Spacer(Modifier.height(2.dp))
            Text(value, color = PureWhite, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun OilFactorRow(factor: OilFactorResult) {
    val (icon, tint) = when (factor.status) {
        OilFactorStatus.PASS -> Icons.Filled.CheckCircle to TelemetryEmerald
        OilFactorStatus.WARN -> Icons.Filled.Warning to AmberWarning
        OilFactorStatus.FAIL -> Icons.Filled.Error to CrimsonRedline
        OilFactorStatus.UNAVAILABLE -> Icons.AutoMirrored.Filled.HelpOutline to GunmetalMuted
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = factor.status.name, tint = tint, modifier = Modifier.size(19.dp).padding(top = 1.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(factor.title, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(factor.measuredValue, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Text(factor.detail, color = SteelSilver, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun CarOilModelPickerDialog(
    selectedId: String,
    profile: OilServiceProfile,
    onSelect: (String) -> Unit,
    onSaveCustom: (String, String, String, Double, Double, String, String, Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var makeFilter by remember { mutableStateOf<String?>(null) }
    var customMode by remember { mutableStateOf(false) }

    var cMake by remember { mutableStateOf(profile.customMake) }
    var cModel by remember { mutableStateOf(profile.customModel) }
    var cEngine by remember { mutableStateOf(profile.customEngine) }
    var cWithL by remember { mutableStateOf(String.format(Locale.US, "%.1f", profile.customCapacityWithFilterL)) }
    var cWithoutL by remember { mutableStateOf(String.format(Locale.US, "%.1f", profile.customCapacityWithoutFilterL)) }
    var cVisc by remember { mutableStateOf(profile.customViscosity) }
    var cSpec by remember { mutableStateOf(profile.customSpecStandard) }
    var cIntKm by remember { mutableStateOf(profile.customIntervalKm.toString()) }
    var cIntMo by remember { mutableStateOf(profile.customIntervalMonths.toString()) }

    val filtered = remember(query, makeFilter) {
        CarOilCapacityCatalog.search(query, makeFilter)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = ObsidianBlack,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 22.dp)
                .testTag("oil_car_picker_dialog"),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(CarbonSurface).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (customMode) "Custom Car Oil Spec" else "Select Car Model (${CarOilCapacityCatalog.allModels.size})",
                            color = PureWhite,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                        )
                        Text("Oil capacity, viscosity & interval database", color = OfficialCyan, fontSize = 11.sp)
                    }
                    TextButton(
                        onClick = { customMode = !customMode },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(if (customMode) "Browse List" else "Custom Car", color = AmberWarning, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = SteelSilver)
                    }
                }

                if (customMode) {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item {
                            OutlinedTextField(value = cMake, onValueChange = { cMake = it }, label = { Text("Make (e.g. Honda)") }, singleLine = true, colors = oilTextFieldColors(), modifier = Modifier.fillMaxWidth())
                        }
                        item {
                            OutlinedTextField(value = cModel, onValueChange = { cModel = it }, label = { Text("Model (e.g. Accord)") }, singleLine = true, colors = oilTextFieldColors(), modifier = Modifier.fillMaxWidth())
                        }
                        item {
                            OutlinedTextField(value = cEngine, onValueChange = { cEngine = it }, label = { Text("Engine (e.g. 2.0L Turbo)") }, singleLine = true, colors = oilTextFieldColors(), modifier = Modifier.fillMaxWidth())
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = cWithL, onValueChange = { cWithL = it }, label = { Text("With Filter (L)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = oilTextFieldColors(), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = cWithoutL, onValueChange = { cWithoutL = it }, label = { Text("No Filter (L)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = oilTextFieldColors(), modifier = Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = cVisc, onValueChange = { cVisc = it }, label = { Text("Grade (0W-20)") }, singleLine = true, colors = oilTextFieldColors(), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = cSpec, onValueChange = { cSpec = it }, label = { Text("Standard (API SP)") }, singleLine = true, colors = oilTextFieldColors(), modifier = Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = cIntKm, onValueChange = { cIntKm = it.filter(Char::isDigit) }, label = { Text("Interval (km)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = oilTextFieldColors(), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = cIntMo, onValueChange = { cIntMo = it.filter(Char::isDigit) }, label = { Text("Interval (mo)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = oilTextFieldColors(), modifier = Modifier.weight(1f))
                            }
                        }
                        item {
                            Button(
                                onClick = {
                                    onSaveCustom(
                                        cMake, cModel, cEngine,
                                        cWithL.toDoubleOrNull() ?: 4.0,
                                        cWithoutL.toDoubleOrNull() ?: 3.7,
                                        cVisc, cSpec,
                                        cIntKm.toIntOrNull() ?: 10_000,
                                        cIntMo.toIntOrNull() ?: 12,
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) {
                                Text("Save Custom Car Spec", fontWeight = FontWeight.Black)
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search car (Swift, Creta, City, Innova, Civic...)") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan) },
                        singleLine = true,
                        colors = oilTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).testTag("oil_car_search_input"),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MakeFilterChip("All", makeFilter == null) { makeFilter = null }
                        CarOilCapacityCatalog.makes.forEach { mk ->
                            MakeFilterChip(mk, makeFilter == mk) { makeFilter = if (makeFilter == mk) null else mk }
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(filtered, key = { it.id }) { spec ->
                            CarSpecRow(spec = spec, selected = spec.id == selectedId, onClick = { onSelect(spec.id) })
                        }
                        if (filtered.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text("No matching car found", color = PureWhite, fontWeight = FontWeight.Bold)
                                    Text("Tap 'Custom Car' above to enter any model's oil quantity.", color = SteelSilver, fontSize = 12.sp)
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
private fun MakeFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) OfficialCyan.copy(alpha = 0.22f) else CarbonSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) OfficialCyan else HairlineDivider),
        modifier = Modifier.heightIn(min = 48.dp).clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(label, color = if (selected) OfficialCyan else PureWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CarSpecRow(spec: CarOilSpec, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) TelemetryEmerald.copy(alpha = 0.14f) else CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) TelemetryEmerald else HairlineDivider),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier.size(10.dp).background(if (selected) TelemetryEmerald else OfficialCyan.copy(alpha = 0.6f), CircleShape)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(spec.displayTitle, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${spec.years} · ${spec.fuelType.label} · ${spec.viscosity}", color = SteelSilver, fontSize = 11.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(String.format(Locale.US, "%.1f L", spec.capacityWithFilterL), color = TelemetryEmerald, fontWeight = FontWeight.Black, fontSize = 14.sp)
                Text("${String.format(Locale.US, "%,d", spec.normalIntervalKm)} km", color = GunmetalMuted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun oilTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = OfficialCyan,
    unfocusedBorderColor = HairlineDivider,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedLabelColor = OfficialCyan,
    unfocusedLabelColor = SteelSilver,
    focusedContainerColor = ElevatedPanel,
    unfocusedContainerColor = ElevatedPanel,
)
