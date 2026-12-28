package com.example.openobd.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Recycling
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.obd.DpfAshStatus
import com.example.openobd.domain.obd.DpfHealthLevel
import com.example.openobd.domain.obd.DpfSnapshot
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
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 240° radial soot load gauge with color-coded threshold bands (Optimal / Moderate / High / Critical),
 * animated sweep indicator, tick marks, and pulsing active-regeneration state.
 */
@Composable
fun DpfSootArcGauge(
    sootLoadPct: Double?,
    healthLevel: DpfHealthLevel,
    accentColor: Color,
    regenActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val targetFraction = ((sootLoadPct ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "soot_arc_fraction",
    )
    val pulseAlpha = if (regenActive) {
        val infinite = rememberInfiniteTransition(label = "regen_pulse")
        val animated by infinite.animateFloat(
            initialValue = 0.45f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
            label = "regen_pulse_alpha",
        )
        animated
    } else {
        1.0f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dpf_soot_arc_gauge"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(216.dp)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val strokeWidth = size.minDimension * 0.085f
                val bandWidth = strokeWidth * 0.30f
                val inset = strokeWidth * 0.9f
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)
                val startAngle = 150f
                val totalSweep = 240f

                // Outer segmented threshold ring (0-35 Green, 35-65 Cyan, 65-85 Amber, 85-100 Red)
                val bandInset = strokeWidth * 0.25f
                val bandArcSize = Size(size.width - bandInset * 2f, size.height - bandInset * 2f)
                val bandTopLeft = Offset(bandInset, bandInset)
                val zones = listOf(
                    Triple(0f, 0.35f, TelemetryEmerald.copy(alpha = 0.45f)),
                    Triple(0.35f, 0.30f, OfficialCyan.copy(alpha = 0.45f)),
                    Triple(0.65f, 0.20f, AmberWarning.copy(alpha = 0.55f)),
                    Triple(0.85f, 0.15f, CrimsonRedline.copy(alpha = 0.65f)),
                )
                zones.forEach { (from, span, color) ->
                    drawArc(
                        color = color,
                        startAngle = startAngle + totalSweep * from,
                        sweepAngle = totalSweep * span,
                        useCenter = false,
                        topLeft = bandTopLeft,
                        size = bandArcSize,
                        style = Stroke(width = bandWidth, cap = StrokeCap.Butt),
                    )
                }

                // Background track
                drawArc(
                    color = HairlineDivider,
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )

                // Active soot arc
                if (sootLoadPct != null && animatedFraction > 0.005f) {
                    val activeColor = if (regenActive) {
                        AmberWarning.copy(alpha = pulseAlpha)
                    } else {
                        accentColor
                    }
                    drawArc(
                        color = activeColor,
                        startAngle = startAngle,
                        sweepAngle = totalSweep * animatedFraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }

                // Major tick marks every 20% + minor every 10%
                val cx = size.width / 2f
                val cy = size.height / 2f
                val innerR = min(arcSize.width, arcSize.height) / 2f - strokeWidth * 0.95f
                for (pct in 0..100 step 10) {
                    val angleRad = (startAngle + totalSweep * (pct / 100f)) * PI / 180.0
                    val isMajor = pct % 20 == 0
                    val tickLen = if (isMajor) 10.dp.toPx() else 5.dp.toPx()
                    val rStart = innerR - tickLen
                    val start = Offset(cx + (rStart * cos(angleRad)).toFloat(), cy + (rStart * sin(angleRad)).toFloat())
                    val end = Offset(cx + (innerR * cos(angleRad)).toFloat(), cy + (innerR * sin(angleRad)).toFloat())
                    drawLine(
                        color = if (pct >= 85) CrimsonRedline else if (isMajor) SteelSilver else GunmetalDim,
                        start = start,
                        end = end,
                        strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Indicator knob dot on arc head
                if (sootLoadPct != null) {
                    val headAngle = (startAngle + totalSweep * animatedFraction) * PI / 180.0
                    val r = min(arcSize.width, arcSize.height) / 2f
                    val dotCenter = Offset(cx + (r * cos(headAngle)).toFloat(), cy + (r * sin(headAngle)).toFloat())
                    drawCircle(color = PureWhite, radius = strokeWidth * 0.34f, center = dotCenter)
                    drawCircle(color = accentColor, radius = strokeWidth * 0.20f, center = dotCenter)
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (regenActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalFireDepartment,
                            contentDescription = "Active regeneration running",
                            tint = AmberWarning.copy(alpha = pulseAlpha),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "REGEN ON",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                            color = AmberWarning.copy(alpha = pulseAlpha),
                        )
                    }
                } else {
                    Text(
                        text = "SOOT LOAD",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = GunmetalMuted,
                    )
                }
                Text(
                    text = sootLoadPct?.let { String.format(Locale.US, "%.0f%%", it) } ?: "--",
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black, fontSize = 44.sp),
                    color = accentColor,
                )
                StatusPill(label = healthLevel.label, color = accentColor, dot = healthLevel == DpfHealthLevel.CRITICAL_BLOCKED || regenActive)
            }
        }

        // Threshold Legend Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            GaugeLegendDot("0–35% Clean", TelemetryEmerald)
            GaugeLegendDot("35–65% Mod", OfficialCyan)
            GaugeLegendDot("65–85% High", AmberWarning)
            GaugeLegendDot("85%+ Crit", CrimsonRedline)
        }
    }
}

@Composable
private fun GaugeLegendDot(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(text, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalMuted)
    }
}

/**
 * Dedicated Oil Ash Accumulation Monitoring card comparing actual ash grams against
 * typical DPF service capacity (70 g) with multi-zone capacity bar and remaining headroom.
 */
@Composable
fun DpfAshMonitorCard(
    dpfSnapshot: DpfSnapshot?,
    modifier: Modifier = Modifier,
) {
    val ashGrams = dpfSnapshot?.ashMassGrams
    val ashPct = dpfSnapshot?.computedAshLoadPct
    val remaining = dpfSnapshot?.remainingAshGrams
    val status = dpfSnapshot?.ashStatus ?: DpfAshStatus.UNKNOWN
    val statusColor = when (status) {
        DpfAshStatus.LOW -> TelemetryEmerald
        DpfAshStatus.MODERATE -> OfficialCyan
        DpfAshStatus.SERVICE_SOON -> AmberWarning
        DpfAshStatus.FULL_REPLACE -> CrimsonRedline
        DpfAshStatus.UNKNOWN -> GunmetalMuted
    }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("dpf_ash_monitor_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Recycling,
                        contentDescription = "Oil ash accumulation monitor",
                        tint = statusColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "ASH ACCUMULATION MONITOR",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        Text(
                            text = "Non-combustible oil ash vs. ${DpfSnapshot.DEFAULT_ASH_CAPACITY_G.toInt()} g service limit",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                }
                StatusPill(label = status.label, color = statusColor, dot = status == DpfAshStatus.FULL_REPLACE)
            }

            // Ash numeric trio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AshStatPill(
                    label = "ASH MASS",
                    value = ashGrams?.let { String.format(Locale.US, "%.1f g", it) } ?: "--",
                    color = statusColor,
                    modifier = Modifier.weight(1f),
                )
                AshStatPill(
                    label = "CAPACITY USED",
                    value = ashPct?.let { String.format(Locale.US, "%.0f%%", it) } ?: "--",
                    color = if (ashPct != null && ashPct >= 65.0) statusColor else PureWhite,
                    modifier = Modifier.weight(1f),
                )
                AshStatPill(
                    label = "HEADROOM",
                    value = remaining?.let { String.format(Locale.US, "%.1f g", it) } ?: "--",
                    color = TelemetryEmerald,
                    modifier = Modifier.weight(1f),
                )
            }

            // Multi-zone capacity bar with marker needle
            val fillFrac = ((ashPct ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
            val animatedAsh by animateFloatAsState(
                targetValue = fillFrac,
                animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
                label = "ash_fill_bar",
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp)),
                ) {
                    val h = size.height
                    // Subtle zone backgrounds
                    drawRect(TelemetryEmerald.copy(alpha = 0.22f), Offset.Zero, Size(size.width * 0.35f, h))
                    drawRect(OfficialCyan.copy(alpha = 0.22f), Offset(size.width * 0.35f, 0f), Size(size.width * 0.30f, h))
                    drawRect(AmberWarning.copy(alpha = 0.28f), Offset(size.width * 0.65f, 0f), Size(size.width * 0.20f, h))
                    drawRect(CrimsonRedline.copy(alpha = 0.32f), Offset(size.width * 0.85f, 0f), Size(size.width * 0.15f, h))

                    if (ashPct != null && animatedAsh > 0f) {
                        drawRoundRect(
                            color = statusColor,
                            topLeft = Offset.Zero,
                            size = Size(size.width * animatedAsh, h),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f, h / 2f),
                        )
                    }
                    // Service threshold ticks at 65% & 85%
                    listOf(0.65f, 0.85f).forEach { frac ->
                        val x = size.width * frac
                        drawLine(PureWhite.copy(alpha = 0.6f), Offset(x, 0f), Offset(x, h), strokeWidth = 1.5.dp.toPx())
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("0 g", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalDim)
                    Text("Plan Clean (45 g)", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = AmberWarning)
                    Text("Limit (70 g)", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = CrimsonRedline)
                }
            }

            Text(
                text = status.guidance,
                style = MaterialTheme.typography.bodySmall,
                color = if (status == DpfAshStatus.FULL_REPLACE) CrimsonRedline else SteelSilver,
            )
        }
    }
}

@Composable
private fun AshStatPill(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.5.sp), color = GunmetalMuted, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color, maxLines = 1)
        }
    }
}
