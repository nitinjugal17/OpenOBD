package com.example.openobd.ui.car3d

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.car3d.CableBusType
import com.example.openobd.domain.car3d.CableHealthState
import com.example.openobd.domain.car3d.Car3dDetailTarget
import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.car3d.ElectricalCableEdge
import com.example.openobd.domain.car3d.ElectricalTopologySnapshot
import com.example.openobd.domain.car3d.NodeConnectivityState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RedlineGlow
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale
import kotlin.math.hypot

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ElectricalCableMapPanel(
    topology: ElectricalTopologySnapshot,
    onSelectPart: (Car3dPartId) -> Unit,
    onOpenTarget: (Car3dDetailTarget) -> Unit,
    onToggleHeadlights: () -> Unit = {},
    onToggleInteriorLights: () -> Unit = {},
    onToggleAc: () -> Unit = {},
    onCycleAcFan: () -> Unit = {},
    onToggleMultimedia: () -> Unit = {},
    onToggleRearDefog: () -> Unit = {},
    onInspectPart: (Car3dPartId) -> Unit = onSelectPart,
    modifier: Modifier = Modifier,
) {
    var selectedCableId by remember { mutableStateOf(topology.cables.firstOrNull()?.id) }
    var animPhase by remember { mutableFloatStateOf(0f) }
    val textMeasurer = rememberTextMeasurer()
    val hitRadiusPx = with(LocalDensity.current) { 38.dp.toPx() }

    LaunchedEffect(topology.hasLiveVehicle) {
        if (!topology.hasLiveVehicle) return@LaunchedEffect
        var prevNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (prevNanos == 0L) {
                    prevNanos = nanos
                    return@withFrameNanos
                }
                val dt = ((nanos - prevNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                prevNanos = nanos
                animPhase += dt
            }
        }
    }

    val selectedCable = topology.cables.firstOrNull { it.id == selectedCableId } ?: topology.cables.firstOrNull()
    val chargeColor = when {
        !topology.hasLiveVehicle -> GunmetalDim
        topology.chargingStatusLabel in setOf("LOW BATTERY", "OVER-VOLTAGE", "DISCHARGING") -> CrimsonRedline
        topology.chargingStatusLabel == "HEAVY LOAD" -> AmberWarning
        else -> TelemetryEmerald
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // All-in-One Bus Voltage, Total Amps, Watts & Connectivity Hero
        Surface(
            color = ElevatedPanel,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, chargeColor.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth().testTag("car3d_cables_summary"),
        ) {
            Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Filled.Bolt, null, tint = chargeColor, modifier = Modifier.size(15.dp))
                        Text("TOTAL AMPS & CONNECTIVITY", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = chargeColor)
                    }
                    Text(
                        text = topology.chargingStatusLabel,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = chargeColor,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TopStat("VOLTAGE", topology.busVoltageV?.let { String.format(Locale.US, "%.2f", it) } ?: "--", "V", chargeColor)
                    TopStat("TOTAL AMPS", topology.totalCurrentA?.let { String.format(Locale.US, "%.1f", it) } ?: "--", "A", PureWhite)
                    TopStat("WATTS", topology.totalPowerW?.let { String.format(Locale.US, "%.0f", it) } ?: "--", "W", AmberWarning)
                    TopStat("ECUS ON", "${topology.onlineModuleCount}", "/${topology.nodes.size}", OfficialCyan)
                }
                topology.headroomPct?.let { pct ->
                    LinearProgressIndicator(
                        progress = { ((100.0 - pct) / 100.0).coerceIn(0.0, 1.0).toFloat() },
                        color = if (pct < 20.0) CrimsonRedline else if (pct < 40.0) AmberWarning else TelemetryEmerald,
                        trackColor = ObsidianBlack,
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    )
                }
                Text(
                    text = buildString {
                        append("${topology.adapterLinkLabel} · ${topology.protocolLabel}")
                        topology.harnessDropV?.let { append(String.format(Locale.US, " · ΔV %.2fV", it)) }
                        topology.headroomPct?.let { append(String.format(Locale.US, " · Alt %.0fA (%.0f%% free)", topology.alternatorCapacityA, it)) }
                    },
                    fontSize = 9.sp,
                    color = GunmetalMuted,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        // Interactive Actual Accessory Usage Toggles (recalculates Total A / W / Cable Loads live)
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier.fillMaxWidth().testTag("car3d_accessory_toggles"),
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "LIVE LOAD SWITCHES (ACTUAL USAGE)",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = OfficialCyan,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LoadToggleChip("Headlights", topology.resolvedHeadlightsOn, AmberWarning, "car3d_toggle_headlights", onToggleHeadlights)
                    LoadToggleChip("Int. Lights", topology.resolvedInteriorLightsOn, AmberWarning, "car3d_toggle_int_lights", onToggleInteriorLights)
                    LoadToggleChip("A/C ${if (topology.resolvedAcOn) "ON" else "OFF"}", topology.resolvedAcOn, OfficialCyan, "car3d_toggle_ac", onToggleAc)
                    LoadToggleChip("Fan L${topology.resolvedAcFanLevel}", topology.resolvedAcFanLevel > 0, OfficialCyan, "car3d_cycle_ac_fan", onCycleAcFan)
                    LoadToggleChip("Media", topology.resolvedMultimediaOn, TelemetryEmerald, "car3d_toggle_media", onToggleMultimedia)
                    LoadToggleChip("Defog", topology.resolvedRearDefogOn, CrimsonRedline, "car3d_toggle_defog", onToggleRearDefog)
                }
                Text(
                    text = "Tap to match actual accessories switched ON in the car — updates total amps, watts & wire loads live.",
                    fontSize = 8.5.sp,
                    color = GunmetalMuted,
                )
            }
        }

        // Interactive Wiring Harness & CAN-Bus Schematic Canvas
        Surface(
            color = Color(0xFF0E131B),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("WIRING HARNESS & CAN BUS (TAP NODE)", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = OfficialCyan)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(292.dp)
                        .pointerInput(topology.nodes, topology.cables) {
                            detectTapGestures { pos ->
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                val hitNode = topology.nodes.minByOrNull { hypot(pos.x - it.normX * w, pos.y - it.normY * h) }
                                if (hitNode != null && hypot(pos.x - hitNode.normX * w, pos.y - hitNode.normY * h) <= hitRadiusPx) {
                                    hitNode.partId?.let(onSelectPart)
                                    topology.cables.firstOrNull { it.toNodeId == hitNode.id || it.fromNodeId == hitNode.id }?.let {
                                        selectedCableId = it.id
                                    }
                                }
                            }
                        }
                        .testTag("car3d_cable_canvas"),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val nodeById = topology.nodes.associateBy { it.id }

                        // Draw cables + animated current dots
                        val ampStyle = TextStyle(fontSize = 7.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = PureWhite)
                        topology.cables.forEachIndexed { idx, edge ->
                            val a = nodeById[edge.fromNodeId] ?: return@forEachIndexed
                            val b = nodeById[edge.toNodeId] ?: return@forEachIndexed
                            val p0 = Offset(a.normX * w, a.normY * h)
                            val p1 = Offset(b.normX * w, b.normY * h)
                            val col = cableColor(edge.health, edge.busType)
                            val isSel = edge.id == selectedCableId
                            val strokeW = if (isSel) 4.2f else if (edge.busType == CableBusType.POWER_12V) 2.8f else 2f
                            drawLine(col.copy(alpha = if (isSel) 1f else 0.72f), p0, p1, strokeWidth = strokeW)

                            if (topology.hasLiveVehicle) {
                                val speed = 0.35f + ((edge.currentA ?: 1.0).toFloat() / 35f).coerceAtMost(1.4f)
                                val t = (animPhase * speed + idx * 0.19f) % 1f
                                drawCircle(PureWhite, radius = if (isSel) 4.2f else 2.8f, center = Offset(p0.x + (p1.x - p0.x) * t, p0.y + (p1.y - p0.y) * t))
                            }
                            if (edge.currentA != null && edge.currentA >= 1.0) {
                                val frac = when (edge.id) {
                                    "c_fuel" -> 0.58f
                                    "c_eps" -> 0.72f
                                    "c_fan" -> 0.60f
                                    else -> 0.50f
                                }
                                val mid = Offset(p0.x + (p1.x - p0.x) * frac, p0.y + (p1.y - p0.y) * frac)
                                val lay = textMeasurer.measure(String.format(Locale.US, "%.0fA", edge.currentA), ampStyle.copy(color = col))
                                drawRoundRect(Color(0xEE0B0E14), Offset(mid.x - lay.size.width * 0.5f - 3f, mid.y - lay.size.height * 0.5f - 1.5f), Size(lay.size.width + 6f, lay.size.height + 3f), CornerRadius(4f, 4f))
                                drawText(lay, topLeft = Offset(mid.x - lay.size.width * 0.5f, mid.y - lay.size.height * 0.5f))
                            }
                        }

                        // Draw module nodes (17-18 nodes across 5 rows)
                        val nodeStyle = TextStyle(fontSize = 7.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, color = PureWhite)
                        for (n in topology.nodes) {
                            val pt = Offset(n.normX * w, n.normY * h)
                            val nc = nodeColor(n.connectivity)
                            val lay = textMeasurer.measure(n.shortName, nodeStyle)
                            val nw = lay.size.width + 20f
                            val nh = lay.size.height + 12f
                            drawRoundRect(Color(0xF51A2230), Offset(pt.x - nw * 0.5f, pt.y - nh * 0.5f), Size(nw, nh), CornerRadius(7f, 7f))
                            drawRoundRect(nc.copy(alpha = 0.92f), Offset(pt.x - nw * 0.5f, pt.y - nh * 0.5f), Size(nw, nh), CornerRadius(7f, 7f), style = Stroke(2f))
                            drawCircle(nc, radius = 3.2f, center = Offset(pt.x - nw * 0.5f + 7f, pt.y))
                            drawText(lay, topLeft = Offset(pt.x - lay.size.width * 0.5f + 4f, pt.y - lay.size.height * 0.5f))
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("● +12V (Green/Amber)", fontSize = 8.5.sp, color = TelemetryEmerald, fontFamily = FontFamily.Monospace)
                    Text("● CAN-HS (Cyan)", fontSize = 8.5.sp, color = OfficialCyan, fontFamily = FontFamily.Monospace)
                    Text("● Fault/Drop (Red)", fontSize = 8.5.sp, color = CrimsonRedline, fontFamily = FontFamily.Monospace)
                }
            }
        }

        // Selected Cable Inspector Card
        if (selectedCable != null) {
            val cc = cableColor(selectedCable.health, selectedCable.busType)
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, cc.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Cable, null, tint = cc, modifier = Modifier.size(15.dp))
                        Text(selectedCable.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PureWhite, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(selectedCable.health.label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = cc, fontFamily = FontFamily.Monospace)
                    }
                    Text(
                        text = buildString {
                            append("${selectedCable.busType.label} · ${selectedCable.wireGaugeLabel}")
                            selectedCable.fuseRatingA?.let { append(" · Fuse ${it}A") }
                            selectedCable.currentA?.let { append(String.format(Locale.US, " · %.1fA", it)) }
                            selectedCable.powerW?.let { append(String.format(Locale.US, " (%.0fW)", it)) }
                            append(" · ${selectedCable.basis.badge}")
                        },
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = OfficialCyan,
                    )
                    Text(selectedCable.issueHint, fontSize = 9.5.sp, color = Color(0xFFC8D2E1))
                    val linkedPartId = topology.nodes.firstOrNull { it.id == selectedCable.toNodeId }?.partId
                        ?: topology.nodes.firstOrNull { it.id == selectedCable.fromNodeId }?.partId
                    if (linkedPartId != null) {
                        OutlinedButton(
                            onClick = { onInspectPart(linkedPartId) },
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = OfficialCyan, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Inspect ${linkedPartId.shortLabel}", fontSize = 10.sp, color = OfficialCyan, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Active Electrical Issues
        if (topology.summaryIssues.isNotEmpty()) {
            Surface(
                color = AmberWarning.copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Filled.Warning, null, tint = AmberWarning, modifier = Modifier.size(14.dp))
                        Text("ELECTRICAL DIAGNOSTICS", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = AmberWarning)
                    }
                    topology.summaryIssues.forEach { issue ->
                        Text("• $issue", fontSize = 9.5.sp, color = PureWhite)
                    }
                }
            }
        }

        // Full Cable & Current Breakdown List
        Text("ALL CABLES & MODULE BREAKDOWN", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = OfficialCyan)
        topology.cables.forEach { edge ->
            val cc = cableColor(edge.health, edge.busType)
            val isSel = edge.id == selectedCableId
            Surface(
                color = if (isSel) ElevatedPanel else CarbonSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (isSel) cc else HairlineDivider),
                modifier = Modifier.fillMaxWidth().clickable { selectedCableId = edge.id },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(cc))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(edge.label, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${edge.wireGaugeLabel} · Fuse ${edge.fuseRatingA ?: "--"}A · ${edge.busType.label}", fontSize = 9.sp, color = GunmetalMuted, fontFamily = FontFamily.Monospace)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(edge.powerW?.let { String.format(Locale.US, "%.0f W", it) } ?: "-- W", fontSize = 11.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, color = if (edge.powerW != null) cc else GunmetalDim)
                        Text(edge.currentA?.let { String.format(Locale.US, "%.1f A", it) } ?: "-- A", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = GunmetalMuted)
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onOpenTarget(Car3dDetailTarget.BATTERY) },
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = OfficialCyan, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Battery", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { onOpenTarget(Car3dDetailTarget.FULL_SCAN) },
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = TelemetryEmerald, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("ECU Scan", color = TelemetryEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LoadToggleChip(
    label: String,
    active: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = active,
        onClick = onClick,
        label = { Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.Bold) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accent.copy(alpha = 0.24f),
            selectedLabelColor = accent,
            containerColor = ElevatedPanel,
            labelColor = GunmetalMuted,
        ),
        modifier = Modifier.height(28.dp).testTag(tag),
    )
}

@Composable
private fun TopStat(label: String, value: String, unit: String, color: Color) {
    Column {
        Text(label, fontSize = 8.sp, color = GunmetalMuted)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = 15.sp, color = color)
            Text(unit, fontSize = 9.sp, color = GunmetalMuted, modifier = Modifier.padding(bottom = 2.dp))
        }
    }
}

private fun cableColor(health: CableHealthState, bus: CableBusType): Color = when (health) {
    CableHealthState.FAULT -> RedlineGlow
    CableHealthState.DROP_WARN -> AmberWarning
    CableHealthState.HIGH_LOAD -> AmberWarning
    CableHealthState.OFFLINE -> GunmetalDim
    CableHealthState.OK -> when (bus) {
        CableBusType.CAN_HS, CableBusType.OBD_DIAG -> OfficialCyan
        CableBusType.CAN_BODY -> Color(0xFF60A5FA)
        CableBusType.HV_DC -> AmberWarning
        else -> TelemetryEmerald
    }
}

private fun nodeColor(state: NodeConnectivityState): Color = when (state) {
    NodeConnectivityState.ONLINE -> TelemetryEmerald
    NodeConnectivityState.FAULT -> RedlineGlow
    NodeConnectivityState.NO_RESPONSE -> AmberWarning
    NodeConnectivityState.BUS_ONLY -> OfficialCyan.copy(alpha = 0.7f)
    NodeConnectivityState.OFFLINE -> GunmetalDim
}
