package com.example.openobd.ui.battery

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.battery.BatteryWaveformSample
import com.example.openobd.domain.battery.SavedBatteryTest
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

@Composable
fun BatteryVoltageWaveformChart(
    samples: List<BatteryWaveformSample>,
    accentColor: Color = OfficialCyan,
    modifier: Modifier = Modifier,
) {
    if (samples.size < 2) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp)
                .padding(8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "Waiting for live voltage samples… Connect a KONNWEI/open-HW tester, OBD Feed, or start Bench Simulation.",
                style = MaterialTheme.typography.bodySmall,
                color = GunmetalMuted,
            )
        }
        return
    }

    val rawMin = samples.minOf { it.voltageV }
    val rawMax = samples.maxOf { it.voltageV }
    val minV = minOf(rawMin - 0.35, 11.4).coerceAtLeast(6.0)
    val maxV = maxOf(rawMax + 0.35, 13.6).coerceAtMost(16.2)
    val rangeV = (maxV - minV).coerceAtLeast(0.5)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${"%.2f".format(Locale.US, maxV)} V",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = GunmetalMuted,
            )
            Text(
                text = "Min ${"%.2f".format(Locale.US, rawMin)} V · Max ${"%.2f".format(Locale.US, rawMax)} V",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = SteelSilver,
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .padding(vertical = 4.dp),
        ) {
            val w = size.width
            val h = size.height
            fun yFor(v: Double): Float = (h - ((v - minV) / rangeV * h)).toFloat().coerceIn(0f, h)

            // Reference guide lines
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            if (9.6 in minV..maxV) {
                val y = yFor(9.6)
                drawLine(CrimsonRedline.copy(alpha = 0.55f), Offset(0f, y), Offset(w, y), strokeWidth = 2f, pathEffect = dash)
            }
            if (12.6 in minV..maxV) {
                val y = yFor(12.6)
                drawLine(TelemetryEmerald.copy(alpha = 0.45f), Offset(0f, y), Offset(w, y), strokeWidth = 2f, pathEffect = dash)
            }
            if (14.4 in minV..maxV) {
                val y = yFor(14.4)
                drawLine(AmberWarning.copy(alpha = 0.45f), Offset(0f, y), Offset(w, y), strokeWidth = 2f, pathEffect = dash)
            }
            // Horizontal faint grid
            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(HairlineDivider.copy(alpha = 0.5f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }

            val linePath = Path()
            val fillPath = Path()
            val stepX = w / (samples.size - 1).coerceAtLeast(1)

            samples.forEachIndexed { idx, sample ->
                val x = idx * stepX
                val y = yFor(sample.voltageV)
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo((samples.size - 1) * stepX, h)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(accentColor.copy(alpha = 0.32f), accentColor.copy(alpha = 0.02f)),
                    startY = 0f,
                    endY = h,
                ),
            )
            drawPath(
                path = linePath,
                color = accentColor,
                style = Stroke(width = 4f, cap = StrokeCap.Round),
            )

            // Current latest point dot
            val lastX = (samples.size - 1) * stepX
            val lastY = yFor(samples.last().voltageV)
            drawCircle(color = accentColor, radius = 6f, center = Offset(lastX, lastY))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${"%.2f".format(Locale.US, minV)} V",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = GunmetalMuted,
            )
            Text(
                text = "9.6V Crank · 12.6V Rest · 14.4V Charge",
                style = MaterialTheme.typography.labelSmall,
                color = GunmetalMuted,
            )
        }
    }
}

@Composable
fun BatterySohTrendChart(
    tests: List<SavedBatteryTest>,
    modifier: Modifier = Modifier,
) {
    val chronological = tests.sortedBy { it.timestampMs }
    if (chronological.size < 2) {
        Text(
            text = "Save at least 2 battery tests to plot SOH & Voltage degradation trends over time.",
            style = MaterialTheme.typography.bodySmall,
            color = GunmetalMuted,
            modifier = modifier.padding(vertical = 10.dp),
        )
        return
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("SOH % Trend (Emerald)", style = MaterialTheme.typography.labelSmall, color = TelemetryEmerald)
            Text("Resting V (Cyan)", style = MaterialTheme.typography.labelSmall, color = OfficialCyan)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .padding(vertical = 6.dp),
        ) {
            val w = size.width
            val h = size.height
            val stepX = w / (chronological.size - 1).coerceAtLeast(1)

            for (i in 0..2) {
                val y = h * (i / 2f)
                drawLine(HairlineDivider.copy(alpha = 0.5f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }

            val sohPath = Path()
            val voltPath = Path()
            chronological.forEachIndexed { idx, t ->
                val x = idx * stepX
                val ySoh = (h - (t.sohPct.coerceIn(0.0, 100.0) / 100.0 * h)).toFloat()
                val vNorm = ((t.restingVoltageV - 10.5) / 3.0).coerceIn(0.0, 1.0)
                val yVolt = (h - vNorm * h).toFloat()
                if (idx == 0) {
                    sohPath.moveTo(x, ySoh)
                    voltPath.moveTo(x, yVolt)
                } else {
                    sohPath.lineTo(x, ySoh)
                    voltPath.lineTo(x, yVolt)
                }
                drawCircle(TelemetryEmerald, radius = 5f, center = Offset(x, ySoh))
                drawCircle(OfficialCyan, radius = 4f, center = Offset(x, yVolt))
            }

            drawPath(sohPath, TelemetryEmerald, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
            drawPath(voltPath, OfficialCyan, style = Stroke(width = 2.5f, cap = StrokeCap.Round))
        }
    }
}
