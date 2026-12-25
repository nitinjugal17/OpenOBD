package com.example.openobd.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.dyno.DynoAxisMode
import com.example.openobd.domain.dyno.DynoCurvePoint
import com.example.openobd.domain.dyno.DynoRunResult
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

@Composable
fun DynoCurveChart(
    result: DynoRunResult?,
    compareResult: DynoRunResult?,
    unitSystem: UnitSystem,
    axisMode: DynoAxisMode,
    showCrankHp: Boolean,
    onSelectAxis: (DynoAxisMode) -> Unit,
    onToggleCrankHp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val speedFactor = if (unitSystem == UnitSystem.METRIC) 1.0 else 0.621371192
    val speedUnit = if (unitSystem == UnitSystem.METRIC) "km/h" else "mph"
    val torqueUnit = if (unitSystem == UnitSystem.METRIC) "Nm" else "lb-ft"
    val powerUnit = "WHP"
    val useRpm = axisMode == DynoAxisMode.RPM && result?.hasRpmData == true

    val activePoints = remember(result, useRpm) {
        if (result == null) emptyList()
        else if (useRpm) result.rpmPoints
        else result.curvePoints
    }
    val comparePoints = remember(compareResult, useRpm) {
        if (compareResult == null) emptyList()
        else if (useRpm) compareResult.rpmPoints
        else compareResult.curvePoints
    }

    var scrubFraction by remember(result, axisMode) { mutableStateOf<Float?>(null) }

    val xOf: (DynoCurvePoint) -> Double = { p ->
        if (useRpm) p.rpm ?: 0.0 else p.speedKmh * speedFactor
    }
    val tqOf: (DynoCurvePoint) -> Double? = { p ->
        if (unitSystem == UnitSystem.METRIC) p.wheelTorqueNm else p.wheelTorqueFtLb
    }

    val allX = (activePoints + comparePoints).map(xOf)
    val minX = if (allX.isEmpty()) 0.0 else allX.min()
    val maxX = if (allX.isEmpty()) 100.0 else allX.max().coerceAtLeast(minX + 10.0)
    val xSpan = (maxX - minX).coerceAtLeast(1.0)

    val allHp = buildList {
        activePoints.forEach {
            add(it.wheelHp)
            if (showCrankHp) add(it.crankHp)
        }
        comparePoints.forEach { add(it.wheelHp) }
    }
    val allTq = buildList {
        activePoints.mapNotNull(tqOf).forEach { add(it) }
        comparePoints.mapNotNull(tqOf).forEach { add(it) }
    }

    val rawMaxHp = (allHp.maxOrNull() ?: 100.0).coerceAtLeast(50.0)
    val rawMaxTq = (allTq.maxOrNull() ?: 100.0).coerceAtLeast(50.0)

    // In Imperial HP / lb-ft mode, share one vertical scale so the iconic 5252 RPM crossover holds visually!
    val shareScale = unitSystem == UnitSystem.IMPERIAL && allTq.isNotEmpty()
    val maxPowerAxis = if (shareScale) {
        roundUpNice(maxOf(rawMaxHp, rawMaxTq) * 1.12)
    } else {
        roundUpNice(rawMaxHp * 1.15)
    }
    val maxTorqueAxis = if (shareScale) maxPowerAxis else roundUpNice(rawMaxTq * 1.15)

    val inspectedPoint = remember(scrubFraction, activePoints, minX, xSpan, useRpm, speedFactor) {
        val frac = scrubFraction ?: return@remember null
        if (activePoints.isEmpty()) return@remember null
        val targetX = minX + frac * xSpan
        activePoints.minByOrNull { abs(xOf(it) - targetX) }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dyno_curve_chart"),
        color = CarbonSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, HairlineDivider),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header + axis toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DYNO CURVE",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = if (useRpm) {
                            if (shareScale) "Wheel HP & lb-ft · 5252 RPM crossover" else "Wheel HP & Torque vs RPM"
                        } else {
                            "Wheel HP & Torque vs $speedUnit"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DynoAxisMode.entries.forEach { mode ->
                        val enabled = mode != DynoAxisMode.RPM || result?.hasRpmData == true
                        FilterChip(
                            selected = (mode == DynoAxisMode.RPM && useRpm) || (mode == DynoAxisMode.SPEED && !useRpm),
                            onClick = { if (enabled) onSelectAxis(mode) },
                            enabled = enabled,
                            label = { Text(mode.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonRedline.copy(alpha = 0.22f),
                                selectedLabelColor = PureWhite,
                                labelColor = GunmetalMuted,
                            ),
                            modifier = Modifier.testTag("dyno_axis_${mode.name}"),
                        )
                    }
                }
            }

            // Live Scrub Inspector Strip
            if (activePoints.size >= 2) {
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (inspectedPoint != null) OfficialCyan.copy(alpha = 0.5f) else HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val pt = inspectedPoint
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (pt != null) {
                            val xText = if (useRpm && pt.rpm != null) {
                                "${pt.rpm.toInt()} RPM"
                            } else {
                                String.format(Locale.US, "%.0f %s", pt.speedKmh * speedFactor, speedUnit)
                            }
                            val tqText = tqOf(pt)?.let { String.format(Locale.US, "%.0f %s", it, torqueUnit) } ?: "--"
                            Text(
                                text = xText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1f", pt.wheelHp)} whp",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = CrimsonRedline,
                            )
                            if (showCrankHp) {
                                Text(
                                    text = "${String.format(Locale.US, "%.0f", pt.crankHp)} bhp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberWarning,
                                )
                            }
                            Text(
                                text = tqText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = OfficialCyan,
                            )
                        } else {
                            Text(
                                text = "Drag across curve to inspect exact RPM, WHP & torque",
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalMuted,
                            )
                        }
                    }
                }
            }

            if (activePoints.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Select a drag run or perform a pull to plot horsepower & torque curves.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
            } else {
                val peakHpPt = activePoints.maxBy { it.wheelHp }
                val peakTqPt = activePoints.mapNotNull { p -> tqOf(p)?.let { p to it } }
                    .maxByOrNull { it.second }?.first

                // Top Y-axis labels row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${maxPowerAxis.toInt()} $powerUnit",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = CrimsonRedline,
                    )
                    if (allTq.isNotEmpty()) {
                        Text(
                            text = "${maxTorqueAxis.toInt()} $torqueUnit",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                            color = OfficialCyan,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(215.dp)
                        .pointerInput(result, axisMode) {
                            detectTapGestures { offset ->
                                scrubFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            }
                        }
                        .pointerInput(result, axisMode) {
                            detectHorizontalDragGestures(
                                onDragEnd = { },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    scrubFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                },
                            )
                        },
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(215.dp)) {
                        val w = size.width
                        val h = size.height
                        val padTop = 12.dp.toPx()
                        val padBottom = 10.dp.toPx()
                        val chartH = (h - padTop - padBottom).coerceAtLeast(10f)

                        fun toCanvasX(xVal: Double): Float = (((xVal - minX) / xSpan) * w).toFloat().coerceIn(0f, w)
                        fun toPowerY(hp: Double): Float = (padTop + chartH * (1f - (hp / maxPowerAxis).toFloat().coerceIn(0f, 1f)))
                        fun toTorqueY(tq: Double): Float = (padTop + chartH * (1f - (tq / maxTorqueAxis).toFloat().coerceIn(0f, 1f)))

                        // Gridlines
                        for (i in 0..4) {
                            val y = padTop + chartH * (i / 4f)
                            drawLine(
                                color = HairlineDivider,
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }

                        // 5252 RPM crossover guide when in Imperial HP/lb-ft RPM mode
                        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        if (useRpm && shareScale && 5252.0 in minX..maxX) {
                            val x5252 = toCanvasX(5252.0)
                            drawLine(
                                color = PureWhite.copy(alpha = 0.28f),
                                start = Offset(x5252, padTop),
                                end = Offset(x5252, padTop + chartH),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = dash,
                            )
                        }

                        // Comparison overlay (dashed muted curves)
                        if (comparePoints.size >= 2) {
                            val cmpHpPath = Path()
                            comparePoints.forEachIndexed { idx, p ->
                                val x = toCanvasX(xOf(p))
                                val y = toPowerY(p.wheelHp)
                                if (idx == 0) cmpHpPath.moveTo(x, y) else cmpHpPath.lineTo(x, y)
                            }
                            drawPath(
                                path = cmpHpPath,
                                color = CrimsonRedline.copy(alpha = 0.42f),
                                style = Stroke(width = 1.8.dp.toPx(), pathEffect = dash, cap = StrokeCap.Round),
                            )
                            val cmpTqPts = comparePoints.mapNotNull { p -> tqOf(p)?.let { p to it } }
                            if (cmpTqPts.size >= 2) {
                                val cmpTqPath = Path()
                                cmpTqPts.forEachIndexed { idx, (p, tqVal) ->
                                    val x = toCanvasX(xOf(p))
                                    val y = toTorqueY(tqVal)
                                    if (idx == 0) cmpTqPath.moveTo(x, y) else cmpTqPath.lineTo(x, y)
                                }
                                drawPath(
                                    path = cmpTqPath,
                                    color = OfficialCyan.copy(alpha = 0.42f),
                                    style = Stroke(width = 1.8.dp.toPx(), pathEffect = dash, cap = StrokeCap.Round),
                                )
                            }
                        }

                        // Crank HP (optional dashed Amber)
                        if (showCrankHp) {
                            val crankPath = Path()
                            activePoints.forEachIndexed { idx, p ->
                                val x = toCanvasX(xOf(p))
                                val y = toPowerY(p.crankHp)
                                if (idx == 0) crankPath.moveTo(x, y) else crankPath.lineTo(x, y)
                            }
                            drawPath(
                                path = crankPath,
                                color = AmberWarning.copy(alpha = 0.78f),
                                style = Stroke(width = 2.dp.toPx(), pathEffect = dash, cap = StrokeCap.Round),
                            )
                        }

                        // Primary WHP gradient fill
                        val fillPath = Path().apply {
                            val firstX = toCanvasX(xOf(activePoints.first()))
                            moveTo(firstX, padTop + chartH)
                            activePoints.forEach { p -> lineTo(toCanvasX(xOf(p)), toPowerY(p.wheelHp)) }
                            lineTo(toCanvasX(xOf(activePoints.last())), padTop + chartH)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(CrimsonRedline.copy(alpha = 0.25f), Color.Transparent),
                                startY = padTop,
                                endY = padTop + chartH,
                            ),
                        )

                        // Wheel Torque curve (Cyan)
                        val tqPoints = activePoints.mapNotNull { p -> tqOf(p)?.let { p to it } }
                        if (tqPoints.size >= 2) {
                            val tqPath = Path()
                            tqPoints.forEachIndexed { idx, (p, tqVal) ->
                                val x = toCanvasX(xOf(p))
                                val y = toTorqueY(tqVal)
                                if (idx == 0) tqPath.moveTo(x, y) else tqPath.lineTo(x, y)
                            }
                            drawPath(
                                path = tqPath,
                                color = OfficialCyan,
                                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }

                        // Primary WHP curve (Crimson Redline)
                        val hpPath = Path()
                        activePoints.forEachIndexed { idx, p ->
                            val x = toCanvasX(xOf(p))
                            val y = toPowerY(p.wheelHp)
                            if (idx == 0) hpPath.moveTo(x, y) else hpPath.lineTo(x, y)
                        }
                        drawPath(
                            path = hpPath,
                            color = CrimsonRedline,
                            style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )

                        // Peak markers
                        val peakHpOffset = Offset(toCanvasX(xOf(peakHpPt)), toPowerY(peakHpPt.wheelHp))
                        drawCircle(color = PureWhite, radius = 5.5.dp.toPx(), center = peakHpOffset)
                        drawCircle(color = CrimsonRedline, radius = 3.5.dp.toPx(), center = peakHpOffset)

                        peakTqPt?.let { tqPt ->
                            tqOf(tqPt)?.let { tqVal ->
                                val peakTqOffset = Offset(toCanvasX(xOf(tqPt)), toTorqueY(tqVal))
                                drawCircle(color = PureWhite, radius = 5.dp.toPx(), center = peakTqOffset)
                                drawCircle(color = OfficialCyan, radius = 3.dp.toPx(), center = peakTqOffset)
                            }
                        }

                        // Active scrub crosshair
                        inspectedPoint?.let { pt ->
                            val cx = toCanvasX(xOf(pt))
                            drawLine(
                                color = PureWhite.copy(alpha = 0.65f),
                                start = Offset(cx, padTop),
                                end = Offset(cx, padTop + chartH),
                                strokeWidth = 1.2.dp.toPx(),
                            )
                            drawCircle(color = CrimsonRedline, radius = 4.5.dp.toPx(), center = Offset(cx, toPowerY(pt.wheelHp)))
                            tqOf(pt)?.let { tq ->
                                drawCircle(color = OfficialCyan, radius = 4.5.dp.toPx(), center = Offset(cx, toTorqueY(tq)))
                            }
                        }
                    }
                }

                // X-axis tick row
                val midX = (minX + maxX) / 2.0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val xSuffix = if (useRpm) " RPM" else " $speedUnit"
                    Text("${minX.toInt()}$xSuffix", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalDim)
                    Text("${midX.toInt()}$xSuffix", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = SteelSilver)
                    Text("${maxX.toInt()}$xSuffix", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalDim)
                }

                // Legend & Crank HP toggle chip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        DynoLegendDot("WHP", CrimsonRedline)
                        if (allTq.isNotEmpty()) DynoLegendDot(torqueUnit, OfficialCyan)
                        if (showCrankHp) DynoLegendDot("BHP", AmberWarning)
                        if (comparePoints.isNotEmpty()) DynoLegendDot("Cmp (dashed)", GunmetalMuted)
                    }
                    FilterChip(
                        selected = showCrankHp,
                        onClick = onToggleCrankHp,
                        label = { Text("Crank BHP", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AmberWarning.copy(alpha = 0.2f),
                            selectedLabelColor = AmberWarning,
                            labelColor = GunmetalMuted,
                        ),
                        modifier = Modifier.testTag("dyno_toggle_crank_chip"),
                    )
                }
            }
        }
    }
}

@Composable
private fun DynoLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = GunmetalMuted,
        )
    }
}

private fun roundUpNice(value: Double): Double {
    val step = when {
        value <= 120 -> 20.0
        value <= 300 -> 50.0
        value <= 800 -> 100.0
        else -> 200.0
    }
    return ceil(value / step) * step
}
