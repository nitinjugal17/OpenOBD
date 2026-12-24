package com.example.openobd.ui.gforce

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.gforce.GForceRange
import com.example.openobd.domain.gforce.GForceSample
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import java.util.Locale

/**
 * Dual-trace scrolling oscilloscope showing Lateral G vs Longitudinal G over time.
 */
@Composable
fun GForceTimeSeriesChart(
    samples: List<GForceSample>,
    range: GForceRange,
    modifier: Modifier = Modifier,
) {
    val maxG = range.maxG
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = modifier.fillMaxWidth(),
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
                Text(
                    text = "LIVE AXIS TRACE",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TraceLegendDot(label = "Lateral", color = OfficialCyan)
                    TraceLegendDot(label = "Longitudinal", color = CrimsonRedline)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .semantics {
                            contentDescription = "Dual trace chart showing lateral and longitudinal acceleration in G over time."
                        },
                ) {
                    val w = size.width
                    val h = size.height
                    val midY = h / 2f
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                    // +maxG, +0.5*maxG, 0, -0.5*maxG, -maxG gridlines
                    listOf(-1f, -0.5f, 0f, 0.5f, 1f).forEach { frac ->
                        val y = midY - frac * (h * 0.44f)
                        drawLine(
                            color = if (frac == 0f) GunmetalDim.copy(alpha = 0.7f) else HairlineDivider,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = if (frac == 0f) 2f else 1f,
                            pathEffect = if (frac == 0f) null else dash,
                        )
                    }

                    if (samples.size < 2) return@Canvas

                    val latPath = Path()
                    val lonPath = Path()
                    val denom = (samples.size - 1).coerceAtLeast(1).toFloat()

                    samples.forEachIndexed { idx, s ->
                        val x = (idx / denom) * w
                        val latY = midY - (s.lateralG / maxG).coerceIn(-1f, 1f) * (h * 0.44f)
                        val lonY = midY - (s.longitudinalG / maxG).coerceIn(-1f, 1f) * (h * 0.44f)
                        if (idx == 0) {
                            latPath.moveTo(x, latY)
                            lonPath.moveTo(x, lonY)
                        } else {
                            latPath.lineTo(x, latY)
                            lonPath.lineTo(x, lonY)
                        }
                    }

                    drawPath(
                        path = latPath,
                        color = OfficialCyan,
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path = lonPath,
                        color = CrimsonRedline,
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                if (samples.size < 2) {
                    Text(
                        text = "Waiting for acceleration samples…",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = String.format(Locale.US, "+%.1f G (Right / Accel)", maxG),
                    style = MaterialTheme.typography.labelSmall,
                    color = GunmetalDim,
                )
                Text(
                    text = String.format(Locale.US, "-%.1f G (Left / Brake)", maxG),
                    style = MaterialTheme.typography.labelSmall,
                    color = GunmetalDim,
                )
            }
        }
    }
}

@Composable
private fun TraceLegendDot(
    label: String,
    color: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = GunmetalMuted,
        )
    }
}
