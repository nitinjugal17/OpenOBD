package com.example.openobd.ui.oil

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.OilBarrel
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VisibilityOff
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
import com.example.openobd.domain.oil.OilDecisionPoint
import com.example.openobd.domain.oil.OilDecisionSeverity
import com.example.openobd.domain.oil.OilDrivingCondition
import com.example.openobd.domain.oil.OilFactorResult
import com.example.openobd.domain.oil.OilFactorStatus
import com.example.openobd.domain.oil.OilFuelType
import com.example.openobd.domain.oil.OilHealthAssessment
import com.example.openobd.domain.oil.OilHealthEngine
import com.example.openobd.domain.oil.OilSensorProbeResult
import com.example.openobd.domain.oil.OilServiceProfile
import com.example.openobd.domain.oil.OilSpecMatchSource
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
    onAutoFetchCar: () -> Unit,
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
        fuelType: OilFuelType,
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
    var showResetGuideSteps by remember { mutableStateOf(false) }
    var lastOdoInput by remember(profile.lastChangeOdometerKm) {
        mutableStateOf(if (profile.lastChangeOdometerKm > 0) profile.lastChangeOdometerKm.toString() else "")
    }
    var curOdoInput by remember(profile.currentOdometerKm) {
        mutableStateOf(if (profile.currentOdometerKm > 0) profile.currentOdometerKm.toString() else "")
    }

    val verdictColor = when (eval.verdict) {
        OilCheckVerdict.GOOD -> TelemetryEmerald
        OilCheckVerdict.EV_NOT_APPLICABLE -> OfficialCyan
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
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("oil_check_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Engine Oil Check (Mobil)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (connectionState == ConnectionState.CONNECTED) {
                                "Live OBD-II + VIN/Caruspex + ${eval.spec.fuelType.shortLabel} rules"
                            } else {
                                "Offline ${eval.spec.fuelType.shortLabel} estimate — connect OBD for live check"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = OfficialCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onAutoFetchCar,
                        enabled = !isProbing,
                        border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 44.dp).padding(end = 6.dp).testTag("oil_autofetch_button"),
                    ) {
                        Icon(Icons.Filled.Sync, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sync", color = TelemetryEmerald, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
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
                        modifier = Modifier.heightIn(min = 44.dp).testTag("oil_run_check_button"),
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
                        Spacer(Modifier.width(5.dp))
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
                        border = BorderStroke(1.dp, verdictColor.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().testTag("oil_verdict_card"),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(verdictColor.copy(alpha = 0.16f), Color.Transparent),
                                    ),
                                )
                                .padding(16.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                if (eval.isEvNoEngineOil) {
                                    Box(
                                        modifier = Modifier
                                            .size(100.dp)
                                            .background(OfficialCyan.copy(alpha = 0.14f), CircleShape)
                                            .padding(8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(Icons.Filled.ElectricBolt, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(34.dp))
                                            Text("NO OIL", color = OfficialCyan, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                        }
                                    }
                                } else {
                                    OilLifeRadialGauge(
                                        remainingPercent = eval.remainingLifePercent,
                                        accentColor = verdictColor,
                                        modifier = Modifier.size(104.dp),
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        MiniBadge(eval.verdict.shortLabel, verdictColor)
                                        MiniBadge(eval.spec.fuelType.shortLabel, AmberWarning)
                                        MiniBadge(eval.matchSource.badge, if (eval.matchSource == OilSpecMatchSource.LIVE_VIN_CARUSPEX || eval.matchSource == OilSpecMatchSource.CONNECTED_PROFILE) TelemetryEmerald else SteelSilver)
                                    }
                                    Text(
                                        text = eval.decisionHeadline,
                                        color = PureWhite,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 17.sp,
                                        lineHeight = 22.sp,
                                    )
                                    Text(
                                        text = eval.decisionSummary,
                                        color = SteelSilver,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                    )
                                    Text(
                                        text = "${probe.supportedSensorCount}/${probe.totalProbedCount} ECU signals · ${eval.confidenceLabel} confidence",
                                        color = GunmetalMuted,
                                        fontSize = 11.sp,
                                    )
                                    if (!eval.isEvNoEngineOil) {
                                        val remainLine = buildString {
                                            eval.kmRemaining?.let {
                                                append(if (it >= 0) "${String.format(Locale.US, "%,d", it)} km left" else "Overdue by ${String.format(Locale.US, "%,d", -it)} km")
                                            }
                                            if (eval.kmRemaining != null && eval.daysRemaining != null) append(" · ")
                                            eval.daysRemaining?.let {
                                                append(if (it >= 0) "$it days left" else "Overdue by ${-it} d")
                                            }
                                        }.ifBlank { "Set odometer & last change date for exact countdown" }
                                        Text(
                                            text = remainLine,
                                            color = if (eval.verdict == OilCheckVerdict.GOOD) TelemetryEmerald else verdictColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Explicit WHY TO CHANGE vs WHY NOT TO CHANGE Decision Matrix
                item {
                    WhyChangeMatrixCard(
                        reasonsToChange = eval.reasonsToChange,
                        reasonsToKeep = eval.reasonsToKeep,
                    )
                }

                // 3. Car Model, Match Provenance & Exact Oil Quantity Card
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
                                Icon(
                                    imageVector = if (eval.isEvNoEngineOil) Icons.Filled.ElectricBolt else Icons.Filled.OilBarrel,
                                    contentDescription = null,
                                    tint = if (eval.isEvNoEngineOil) OfficialCyan else AmberWarning,
                                    modifier = Modifier.size(22.dp),
                                )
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
                                    Text(
                                        text = eval.matchDetail,
                                        color = if (eval.spec.isEstimated) AmberWarning else TelemetryEmerald,
                                        fontSize = 10.sp,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showCarPicker = true },
                                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 44.dp).testTag("oil_change_car_button"),
                                ) {
                                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Change", color = OfficialCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SpecStatTile(
                                    label = if (eval.isEvNoEngineOil) "ENGINE OIL" else "WITH FILTER",
                                    value = eval.refillWithFilterText,
                                    accent = if (eval.isEvNoEngineOil) OfficialCyan else TelemetryEmerald,
                                    modifier = Modifier.weight(1f),
                                )
                                SpecStatTile(
                                    label = if (eval.isEvNoEngineOil) "DRIVETRAIN FLUID" else "WITHOUT FILTER",
                                    value = eval.refillWithoutFilterText,
                                    accent = OfficialCyan,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SpecStatTile(
                                    label = if (eval.isEvNoEngineOil) "GEAR FLUID" else "OIL GRADE",
                                    value = eval.spec.viscosity,
                                    accent = AmberWarning,
                                    modifier = Modifier.weight(1f),
                                )
                                SpecStatTile(
                                    label = "INTERVAL (ADJ.)",
                                    value = "${String.format(Locale.US, "%,d", eval.effectiveIntervalKm)} km / ${eval.effectiveIntervalMonths} mo",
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

                // 4. Fuel-Type Oil Science Card
                item {
                    FuelScienceCard(eval)
                }

                // 5. Warnings Banner (only when present)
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

                // 6. Service Tracker & Driving Condition Card (for ICE / Hybrid)
                if (!eval.isEvNoEngineOil) {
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
                                                .heightIn(min = 44.dp)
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
                                                .heightIn(min = 44.dp)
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
                                        .heightIn(min = 46.dp)
                                        .testTag("oil_mark_changed_button"),
                                ) {
                                    Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Mark Oil Changed Today (Reset Timer)", color = TelemetryEmerald, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // 7. Sensor Diagnostics Breakdown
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
                                Text("All Sensor & Wear Checks", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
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

                // 8. Caruspex Offline OEM Service / Oil-Reset Guide (when matched)
                eval.caruspexResetGuide?.let { guide ->
                    item {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth().testTag("oil_reset_guide_card"),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showResetGuideSteps = !showResetGuideSteps },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Filled.Build, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "OEM Oil Light Reset Guide (Caruspex)",
                                            color = PureWhite,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                        )
                                        Text(
                                            text = "${guide.brand} ${guide.model} ${guide.generation} · ${guide.yearSummary}",
                                            color = OfficialCyan,
                                            fontSize = 11.sp,
                                        )
                                    }
                                    Icon(
                                        if (showResetGuideSteps) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = null,
                                        tint = SteelSilver,
                                    )
                                }
                                AnimatedVisibility(visible = showResetGuideSteps) {
                                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        if (guide.workshopOnly) {
                                            Text("Workshop scan tool required on this model.", color = AmberWarning, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        if (guide.look.isNotBlank()) {
                                            Text("Menu path: ${guide.look}", color = SteelSilver, fontSize = 11.sp)
                                        }
                                        guide.steps.forEachIndexed { idx, step ->
                                            Text("${idx + 1}. $step", color = PureWhite, fontSize = 12.sp, lineHeight = 17.sp)
                                        }
                                        guide.notes.forEach { n ->
                                            Text("Note: $n", color = GunmetalMuted, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 9. Data Sources Checked + Honest OBD Blind Spots + Refill Tips
                item {
                    Surface(
                        color = ElevatedPanel,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Resources Checked", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                eval.dataSources.forEach { src ->
                                    MiniBadge(src, OfficialCyan)
                                }
                            }
                            HorizontalDivider(color = HairlineDivider, thickness = 0.5.dp)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.VisibilityOff, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                                Text("What OBD-II Cannot Physically See", color = AmberWarning, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            eval.unknownChecks.forEach { u ->
                                Text("• $u", color = SteelSilver, fontSize = 11.sp, lineHeight = 16.sp)
                            }
                            HorizontalDivider(color = HairlineDivider, thickness = 0.5.dp)
                            Text("Actionable Tips", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            eval.recommendations.forEach { rec ->
                                Text("• $rec", color = SteelSilver, fontSize = 11.sp, lineHeight = 16.sp)
                            }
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
            onSaveCustom = { mk, md, eng, wL, woL, visc, std, intKm, intMo, fuelType ->
                onSaveCustomCar(mk, md, eng, wL, woL, visc, std, intKm, intMo, fuelType)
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
private fun WhyChangeMatrixCard(
    reasonsToChange: List<OilDecisionPoint>,
    reasonsToKeep: List<OilDecisionPoint>,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().testTag("oil_why_matrix_card")) {
        val sideBySide = maxWidth >= 680.dp
        if (sideBySide) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DecisionColumn(
                    title = "WHY TO CHANGE (${reasonsToChange.size})",
                    emptyText = "No active oil-change triggers detected right now.",
                    accent = CrimsonRedline,
                    items = reasonsToChange,
                    isChangeColumn = true,
                    modifier = Modifier.weight(1f),
                )
                DecisionColumn(
                    title = "WHY NOT TO CHANGE (${reasonsToKeep.size})",
                    emptyText = "Insufficient healthy checks — verify odometer, date & dipstick.",
                    accent = TelemetryEmerald,
                    items = reasonsToKeep,
                    isChangeColumn = false,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DecisionColumn(
                    title = "WHY TO CHANGE (${reasonsToChange.size})",
                    emptyText = "No active oil-change triggers detected right now.",
                    accent = CrimsonRedline,
                    items = reasonsToChange,
                    isChangeColumn = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                DecisionColumn(
                    title = "WHY NOT TO CHANGE (${reasonsToKeep.size})",
                    emptyText = "Insufficient healthy checks — verify odometer, date & dipstick.",
                    accent = TelemetryEmerald,
                    items = reasonsToKeep,
                    isChangeColumn = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DecisionColumn(
    title: String,
    emptyText: String,
    accent: Color,
    items: List<OilDecisionPoint>,
    isChangeColumn: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = if (isChangeColumn) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(title, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
            }
            if (items.isEmpty()) {
                Text(emptyText, color = GunmetalMuted, fontSize = 11.sp, lineHeight = 15.sp)
            } else {
                items.forEach { pt ->
                    val dotColor = when (pt.severity) {
                        OilDecisionSeverity.CRITICAL -> CrimsonRedline
                        OilDecisionSeverity.HIGH -> CrimsonRedline
                        OilDecisionSeverity.MEDIUM -> AmberWarning
                        OilDecisionSeverity.INFO -> if (isChangeColumn) AmberWarning else TelemetryEmerald
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(7.dp)
                                .background(dotColor, CircleShape),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(pt.title, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 15.sp)
                            Text(pt.evidence, color = SteelSilver, fontSize = 11.sp, lineHeight = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FuelScienceCard(eval: OilHealthAssessment) {
    val fp = eval.fuelProfile
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("oil_fuel_science_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (eval.isEvNoEngineOil) Icons.Filled.ElectricBolt else Icons.Filled.LocalGasStation,
                    contentDescription = null,
                    tint = AmberWarning,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Fuel-Type Oil Science · ${fp.fuelType.label}",
                    color = AmberWarning,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                )
            }
            Text(
                text = "Primary risk: ${fp.primaryDegradationRisk}",
                color = PureWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Target spec: ${fp.recommendedSpecSummary}",
                color = OfficialCyan,
                fontSize = 11.sp,
            )
            fp.keyCareRules.forEach { rule ->
                Text("• $rule", color = SteelSilver, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
    }
}

@Composable
private fun MiniBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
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
            Text(value, color = PureWhite, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarOilModelPickerDialog(
    selectedId: String,
    profile: OilServiceProfile,
    onSelect: (String) -> Unit,
    onSaveCustom: (String, String, String, Double, Double, String, String, Int, Int, OilFuelType) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var makeFilter by remember { mutableStateOf<String?>(null) }
    var fuelFilter by remember { mutableStateOf<OilFuelType?>(null) }
    var customMode by remember { mutableStateOf(false) }

    var cMake by remember { mutableStateOf(profile.customMake) }
    var cModel by remember { mutableStateOf(profile.customModel) }
    var cEngine by remember { mutableStateOf(profile.customEngine) }
    var cFuel by remember { mutableStateOf(profile.customFuelType) }
    var cWithL by remember { mutableStateOf(String.format(Locale.US, "%.1f", profile.customCapacityWithFilterL)) }
    var cWithoutL by remember { mutableStateOf(String.format(Locale.US, "%.1f", profile.customCapacityWithoutFilterL)) }
    var cVisc by remember { mutableStateOf(profile.customViscosity) }
    var cSpec by remember { mutableStateOf(profile.customSpecStandard) }
    var cIntKm by remember { mutableStateOf(profile.customIntervalKm.toString()) }
    var cIntMo by remember { mutableStateOf(profile.customIntervalMonths.toString()) }

    val filtered = remember(query, makeFilter, fuelFilter) {
        CarOilCapacityCatalog.search(query, makeFilter, fuelFilter)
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
                        Text("All fuel types: Petrol, Turbo, Diesel, CNG, E20/E85, HEV, PHEV & EV", color = OfficialCyan, fontSize = 10.5.sp)
                    }
                    TextButton(
                        onClick = { customMode = !customMode },
                        modifier = Modifier.heightIn(min = 44.dp),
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
                            OutlinedTextField(value = cEngine, onValueChange = { cEngine = it }, label = { Text("Engine (e.g. 3.0L V6)") }, singleLine = true, colors = oilTextFieldColors(), modifier = Modifier.fillMaxWidth())
                        }
                        item {
                            Text("Fuel / Powertrain Type", color = SteelSilver, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OilFuelType.entries.forEach { ft ->
                                    MakeFilterChip(ft.shortLabel, cFuel == ft) { cFuel = ft }
                                }
                            }
                        }
                        if (cFuel.hasEngineOil) {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = cWithL, onValueChange = { cWithL = it }, label = { Text("With Filter (L)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = oilTextFieldColors(), modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = cWithoutL, onValueChange = { cWithoutL = it }, label = { Text("No Filter (L)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = oilTextFieldColors(), modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = cVisc, onValueChange = { cVisc = it }, label = { Text("Grade / Fluid") }, singleLine = true, colors = oilTextFieldColors(), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = cSpec, onValueChange = { cSpec = it }, label = { Text("Standard (API SP / C3)") }, singleLine = true, colors = oilTextFieldColors(), modifier = Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = cIntKm, onValueChange = { cIntKm = it.filter(Char::isDigit) }, label = { Text("Interval (km)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = oilTextFieldColors(), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = cIntMo, onValueChange = { cIntMo = it.filter(Char::isDigit) }, label = { Text("Interval (mo)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = oilTextFieldColors(), modifier = Modifier.weight(1f))
                            }
                        }
                        item {
                            val withFilterVal = cWithL.toDoubleOrNull()
                            val noFilterVal = cWithoutL.toDoubleOrNull()
                            val intervalKmVal = cIntKm.toIntOrNull()
                            val intervalMoVal = cIntMo.toIntOrNull()
                            val isValid = cMake.isNotBlank() && cModel.isNotBlank() &&
                                (cFuel == OilFuelType.EV || (withFilterVal != null && withFilterVal > 0.0 && noFilterVal != null && noFilterVal > 0.0)) &&
                                (intervalKmVal != null && intervalKmVal >= 1_000) &&
                                (intervalMoVal != null && intervalMoVal in 1..60)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (!isValid) {
                                    Text(
                                        text = "Enter Make, Model, valid liters (>0), interval km (≥1000) & months (1–60).",
                                        color = AmberWarning,
                                        fontSize = 10.sp,
                                    )
                                }
                                Button(
                                    onClick = {
                                        onSaveCustom(
                                            cMake.trim(), cModel.trim(), cEngine.trim(),
                                            withFilterVal ?: 0.0,
                                            noFilterVal ?: 0.0,
                                            cVisc.trim(), cSpec.trim(),
                                            intervalKmVal ?: 10_000,
                                            intervalMoVal ?: 12,
                                            cFuel,
                                        )
                                    },
                                    enabled = isValid,
                                    colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                ) {
                                    Text("Save Custom Car Spec", fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search car (Accord, Swift, Creta, Nexon EV, Innova...)") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan) },
                        singleLine = true,
                        colors = oilTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).testTag("oil_car_search_input"),
                    )
                    // Fuel Filter Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MakeFilterChip("All Fuels", fuelFilter == null) { fuelFilter = null }
                        OilFuelType.entries.forEach { ft ->
                            MakeFilterChip(ft.shortLabel, fuelFilter == ft) { fuelFilter = if (fuelFilter == ft) null else ft }
                        }
                    }
                    // Make Filter Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MakeFilterChip("All Makes", makeFilter == null) { makeFilter = null }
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
                                    Text("Tap 'Custom Car' above to enter any model's oil & fuel spec.", color = SteelSilver, fontSize = 12.sp)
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
        modifier = Modifier.heightIn(min = 38.dp).clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(label, color = if (selected) OfficialCyan else PureWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                modifier = Modifier.size(10.dp).background(
                    if (selected) TelemetryEmerald else if (!spec.fuelType.hasEngineOil) OfficialCyan else AmberWarning.copy(alpha = 0.7f),
                    CircleShape,
                ),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(spec.displayTitle, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${spec.years} · ${spec.fuelType.shortLabel} · ${spec.viscosity}", color = SteelSilver, fontSize = 11.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (!spec.fuelType.hasEngineOil) "EV (No Oil)" else String.format(Locale.US, "%.1f L", spec.capacityWithFilterL),
                    color = if (!spec.fuelType.hasEngineOil) OfficialCyan else TelemetryEmerald,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                )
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
