package com.example.openobd.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.drag.TelemetryLogSample
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

/**
 * Multi-channel motorsport telemetry trace plotting Speed, Longitudinal G, and Throttle %
 * against elapsed time, with dashed milestone lines for 100 km/h and 1/8 / 1/4 mile splits.
 */
@Composable
fun DragTelemetryChart(
    samples: List<TelemetryLogSample>,
    unitSystem: UnitSystem,
    zeroTo100Sec: Double?,
    eighthMileSec: Double?,
    quarterMileSec: Double?,
    title: String = "Telemetry Trace",
    modifier: Modifier = Modifier,
) {
    val speedFactor = if (unitSystem == UnitSystem.METRIC) 1.0 else 0.621371
    val speedUnit = if (unitSystem == UnitSystem.METRIC) "km/h" else "mph"

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("drag_telemetry_chart"),
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, HairlineDivider),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                )
                Text(
                    text = "${samples.size} samples",
                    style = MaterialTheme.typography.labelSmall,
                    color = GunmetalMuted,
                )
            }

            if (samples.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Complete a pull or run a Safety Simulation to view speed, G-force & throttle traces.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
            } else {
                val maxTime = samples.maxOf { it.timeSec }.coerceAtLeast(1.0)
                val maxSpeed = (samples.maxOf { it.speedKmh * speedFactor } * 1.1).coerceAtLeast(60.0)
                val maxG = (samples.maxOf { it.accelG }.coerceAtLeast(0.6) * 1.2)
                val minG = samples.minOf { it.accelG }.coerceAtMost(0.0)
                val gRange = (maxG - minG).coerceAtLeast(0.6)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp),
                ) {
                    val w = size.width
                    val h = size.height
                    val padTop = 8.dp.toPx()
                    val padBottom = 14.dp.toPx()
                    val chartH = (h - padTop - padBottom).coerceAtLeast(10f)

                    // Horizontal grid lines
                    for (i in 0..4) {
                        val y = padTop + chartH * (i / 4f)
                        drawLine(
                            color = HairlineDivider,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    fun drawMarker(sec: Double?, color: Color) {
                        if (sec == null || sec <= 0.0 || sec > maxTime) return
                        val x = ((sec / maxTime) * w).toFloat().coerceIn(0f, w)
                        drawLine(
                            color = color.copy(alpha = 0.7f),
                            start = Offset(x, padTop),
                            end = Offset(x, padTop + chartH),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = dashEffect,
                        )
                    }
                    drawMarker(zeroTo100Sec, AmberWarning)
                    drawMarker(eighthMileSec, TelemetryEmerald)
                    drawMarker(quarterMileSec, CrimsonRedline)

                    // Throttle % trace (subtle Amber)
                    val hasThrottle = samples.any { it.throttlePct != null }
                    if (hasThrottle) {
                        val throttlePath = Path()
                        var started = false
                        samples.forEach { s ->
                            val th = s.throttlePct ?: return@forEach
                            val x = ((s.timeSec / maxTime) * w).toFloat()
                            val y = (padTop + chartH * (1f - (th / 100.0).toFloat().coerceIn(0f, 1f)))
                            if (!started) {
                                throttlePath.moveTo(x, y)
                                started = true
                            } else {
                                throttlePath.lineTo(x, y)
                            }
                        }
                        if (started) {
                            drawPath(
                                path = throttlePath,
                                color = AmberWarning.copy(alpha = 0.65f),
                                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                    }

                    // Acceleration G trace (Emerald)
                    val gPath = Path()
                    samples.forEachIndexed { idx, s ->
                        val x = ((s.timeSec / maxTime) * w).toFloat()
                        val frac = ((s.accelG - minG) / gRange).toFloat().coerceIn(0f, 1f)
                        val y = padTop + chartH * (1f - frac)
                        if (idx == 0) gPath.moveTo(x, y) else gPath.lineTo(x, y)
                    }
                    drawPath(
                        path = gPath,
                        color = TelemetryEmerald.copy(alpha = 0.85f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )

                    // Speed trace (Cyan — primary focal curve)
                    val speedPath = Path()
                    samples.forEachIndexed { idx, s ->
                        val x = ((s.timeSec / maxTime) * w).toFloat()
                        val frac = ((s.speedKmh * speedFactor) / maxSpeed).toFloat().coerceIn(0f, 1f)
                        val y = padTop + chartH * (1f - frac)
                        if (idx == 0) speedPath.moveTo(x, y) else speedPath.lineTo(x, y)
                    }
                    drawPath(
                        path = speedPath,
                        color = OfficialCyan,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                // Axis summary & legend
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("0.0 s", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalDim)
                    Text(
                        text = "Peak ${String.format(Locale.US, "%.1f", samples.maxOf { it.speedKmh * speedFactor })} $speedUnit",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = SteelSilver,
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f s", maxTime),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = GunmetalDim,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LegendDot("Speed", OfficialCyan)
                    LegendDot("Accel G", TelemetryEmerald)
                    LegendDot("Throttle", AmberWarning)
                    if (quarterMileSec != null) LegendDot("1/4 mi", CrimsonRedline)
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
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
