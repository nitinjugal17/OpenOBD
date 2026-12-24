package com.example.openobd.ui.egt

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
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.egt.EgtFuelType
import com.example.openobd.domain.egt.EgtTelemetrySample
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import java.util.Locale

/**
 * Dual-trace scrolling oscilloscope comparing EGT (°C/°F) and Exhaust Mass Flow (g/s)
 * with dashed thermal warning reference threshold.
 */
@Composable
fun EgtTrendOscilloscope(
    samples: List<EgtTelemetrySample>,
    fuelType: EgtFuelType,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
) {
    val isMetric = unitSystem == UnitSystem.METRIC
    val tempUnit = if (isMetric) "°C" else "°F"
    val maxEgtC = fuelType.gaugeMaxC
    val warnEgtC = fuelType.warningTempC
    val peakFlow = (samples.maxOfOrNull { it.exhaustMassFlowGps } ?: 120.0).coerceAtLeast(100.0) * 1.15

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
                    text = "EGT & EXHAUST FLOW TRACE",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendDot("EGT", CrimsonRedline)
                    LegendDot("Flow g/s", OfficialCyan)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(145.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .semantics {
                            contentDescription = "Dual trace chart showing exhaust gas temperature and exhaust mass flow over time."
                        },
                ) {
                    val w = size.width
                    val h = size.height
                    val padY = 10f
                    val drawH = h - padY * 2f
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                    // Horizontal background grid
                    listOf(0.0, 0.33, 0.66, 1.0).forEach { frac ->
                        val y = padY + (1.0 - frac).toFloat() * drawH
                        drawLine(
                            color = HairlineDivider,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f,
                            pathEffect = dash,
                        )
                    }

                    // Thermal warning threshold line
                    val warnFrac = (warnEgtC / maxEgtC).coerceIn(0.0, 1.0)
                    val warnY = padY + (1.0 - warnFrac).toFloat() * drawH
                    drawLine(
                        color = AmberWarning.copy(alpha = 0.75f),
                        start = Offset(0f, warnY),
                        end = Offset(w, warnY),
                        strokeWidth = 2f,
                        pathEffect = dash,
                    )

                    if (samples.size < 2) return@Canvas

                    val egtPath = Path()
                    val flowPath = Path()
                    val denom = (samples.size - 1).coerceAtLeast(1).toFloat()

                    samples.forEachIndexed { idx, s ->
                        val x = (idx / denom) * w
                        val egtY = padY + (1.0 - (s.egtC / maxEgtC).coerceIn(0.0, 1.0)).toFloat() * drawH
                        val flowY = padY + (1.0 - (s.exhaustMassFlowGps / peakFlow).coerceIn(0.0, 1.0)).toFloat() * drawH
                        if (idx == 0) {
                            egtPath.moveTo(x, egtY)
                            flowPath.moveTo(x, flowY)
                        } else {
                            egtPath.lineTo(x, egtY)
                            flowPath.lineTo(x, flowY)
                        }
                    }

                    drawPath(
                        path = flowPath,
                        color = OfficialCyan,
                        style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path = egtPath,
                        color = CrimsonRedline,
                        style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                if (samples.size < 2) {
                    Text(
                        text = "Waiting for EGT telemetry samples…",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val warnDisp = if (isMetric) warnEgtC else warnEgtC * 9.0 / 5.0 + 32.0
                Text(
                    text = String.format(Locale.US, "Warn limit: %.0f %s", warnDisp, tempUnit),
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberWarning,
                )
                Text(
                    text = String.format(Locale.US, "Flow scale: 0–%.0f g/s", peakFlow),
                    style = MaterialTheme.typography.labelSmall,
                    color = GunmetalDim,
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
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
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
    }
}
