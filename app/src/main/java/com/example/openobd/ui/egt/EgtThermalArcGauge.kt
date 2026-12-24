package com.example.openobd.ui.egt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.egt.EgtAlertZone
import com.example.openobd.domain.egt.EgtDataSource
import com.example.openobd.domain.egt.EgtFuelType
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RedlineGlow
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Radial motorsport EGT pyrometer arc gauge with thermal warning zones,
 * glowing active arc, peak-hold tick marker, and centered digital readout.
 */
@Composable
fun EgtThermalArcGauge(
    egtC: Double?,
    peakEgtC: Double,
    fuelType: EgtFuelType,
    source: EgtDataSource,
    alertZone: EgtAlertZone,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
) {
    val isMetric = unitSystem == UnitSystem.METRIC
    val tempUnit = if (isMetric) "°C" else "°F"
    val displayTemp = egtC?.let { if (isMetric) it else it * 9.0 / 5.0 + 32.0 }
    val displayPeak = if (isMetric) peakEgtC else peakEgtC * 9.0 / 5.0 + 32.0

    val zoneColor = when (alertZone) {
        EgtAlertZone.COOL -> OfficialCyan
        EgtAlertZone.OPTIMAL -> TelemetryEmerald
        EgtAlertZone.WARM -> AmberWarning
        EgtAlertZone.CRITICAL -> RedlineGlow
    }

    val desc = displayTemp?.let {
        String.format(Locale.US, "Exhaust gas temperature %.0f %s, zone %s", it, tempUnit, alertZone.label)
    } ?: "Exhaust gas temperature waiting for signal"

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.22f)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.22f),
        ) {
            val w = size.width
            val h = size.height
            val diameter = min(w * 0.86f, h * 1.05f)
            val radius = diameter / 2f
            val cx = w / 2f
            val cy = h * 0.60f
            val arcTopLeft = Offset(cx - radius, cy - radius)
            val arcSize = Size(diameter, diameter)
            val startAngle = 140f
            val totalSweep = 260f
            val strokeW = (radius * 0.12f).coerceIn(18f, 34f)

            val maxC = fuelType.gaugeMaxC
            fun frac(c: Double): Float = (c / maxC).toFloat().coerceIn(0f, 1f)

            // Subtle radial dial backdrop
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(CarbonSurface, ObsidianBlack),
                    center = Offset(cx, cy),
                    radius = radius * 1.05f,
                ),
                radius = radius * 0.96f,
                center = Offset(cx, cy),
            )

            // Background groove arc
            drawArc(
                color = HairlineDivider.copy(alpha = 0.7f),
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round),
            )

            // Outer thin zone band (Cool / Optimal / Warn / Critical)
            val bandRadius = radius + strokeW * 0.72f
            val bandTopLeft = Offset(cx - bandRadius, cy - bandRadius)
            val bandSize = Size(bandRadius * 2f, bandRadius * 2f)
            val optFrac = frac(fuelType.optimalMinC)
            val warnFrac = frac(fuelType.warningTempC)
            val critFrac = frac(fuelType.criticalTempC)

            val zones = listOf(
                Triple(0f, optFrac, OfficialCyan.copy(alpha = 0.55f)),
                Triple(optFrac, warnFrac - optFrac, TelemetryEmerald.copy(alpha = 0.65f)),
                Triple(warnFrac, critFrac - warnFrac, AmberWarning.copy(alpha = 0.78f)),
                Triple(critFrac, 1f - critFrac, CrimsonRedline.copy(alpha = 0.92f)),
            )
            zones.forEach { (startF, spanF, col) ->
                if (spanF > 0f) {
                    drawArc(
                        color = col,
                        startAngle = startAngle + startF * totalSweep,
                        sweepAngle = spanF * totalSweep,
                        useCenter = false,
                        topLeft = bandTopLeft,
                        size = bandSize,
                        style = Stroke(width = 6f, cap = StrokeCap.Butt),
                    )
                }
            }

            // Major tick marks
            val ticks = 10
            for (i in 0..ticks) {
                val f = i.toFloat() / ticks.toFloat()
                val deg = startAngle + f * totalSweep
                val rad = Math.toRadians(deg.toDouble())
                val inner = radius - strokeW * 0.78f
                val outer = radius - strokeW * 0.52f
                drawLine(
                    color = if (i % 2 == 0) GunmetalMuted.copy(alpha = 0.7f) else GunmetalDim.copy(alpha = 0.45f),
                    start = Offset(cx + (inner * cos(rad)).toFloat(), cy + (inner * sin(rad)).toFloat()),
                    end = Offset(cx + (outer * cos(rad)).toFloat(), cy + (outer * sin(rad)).toFloat()),
                    strokeWidth = if (i % 2 == 0) 3f else 1.5f,
                )
            }

            // Active temperature sweep
            if (egtC != null && egtC > 0.0) {
                val activeFrac = frac(egtC)
                val sweep = activeFrac * totalSweep
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to OfficialCyan,
                        0.45f to TelemetryEmerald,
                        0.72f to AmberWarning,
                        1.0f to CrimsonRedline,
                        center = Offset(cx, cy),
                    ),
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )

                // Bright tip indicator
                val tipRad = Math.toRadians((startAngle + sweep).toDouble())
                val tip = Offset(
                    cx + (radius * cos(tipRad)).toFloat(),
                    cy + (radius * sin(tipRad)).toFloat(),
                )
                drawCircle(
                    color = zoneColor.copy(alpha = 0.45f),
                    radius = strokeW * 0.9f,
                    center = tip,
                )
                drawCircle(
                    color = PureWhite,
                    radius = strokeW * 0.30f,
                    center = tip,
                )
            }

            // Peak-hold tick marker
            if (peakEgtC > 50.0) {
                val peakRad = Math.toRadians((startAngle + frac(peakEgtC) * totalSweep).toDouble())
                val rIn = radius - strokeW * 0.65f
                val rOut = radius + strokeW * 0.62f
                drawLine(
                    color = AmberWarning,
                    start = Offset(cx + (rIn * cos(peakRad)).toFloat(), cy + (rIn * sin(peakRad)).toFloat()),
                    end = Offset(cx + (rOut * cos(peakRad)).toFloat(), cy + (rOut * sin(peakRad)).toFloat()),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Centered digital pyrometer readout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 28.dp),
        ) {
            StatusPill(
                label = source.badge,
                color = if (source == EgtDataSource.SIMULATION) AmberWarning else zoneColor,
                dot = true,
            )
            Text(
                text = displayTemp?.let { "${it.roundToInt()}" } ?: "--",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = if (displayTemp != null) PureWhite else GunmetalMuted,
            )
            Text(
                text = "$tempUnit · ${alertZone.label}",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                color = zoneColor,
            )
            if (peakEgtC > 50.0) {
                Text(
                    text = String.format(Locale.US, "PEAK %.0f %s", displayPeak, tempUnit),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = AmberWarning,
                )
            }
        }
    }
}
