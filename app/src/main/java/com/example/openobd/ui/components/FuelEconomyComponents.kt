package com.example.openobd.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.fuel.EfficiencyGrade
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import java.util.Locale

/**
 * Motorsport Fuel Economy (MPG / L/100km) & Trip Efficiency Scoring Gauge Card.
 * Combines a radial 0-100 efficiency score dial with live fuel burn rate, trip average,
 * distance/fuel totals, a 4-factor breakdown bar strip, and live coaching tip.
 */
@Composable
fun FuelEconomyTripCard(
    economy: FuelEconomySnapshot,
    unitSystem: UnitSystem,
    onResetTrip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalGaugeSkin.current
    val gradeAccent = when (economy.grade) {
        EfficiencyGrade.S -> skin.secondaryAccent
        EfficiencyGrade.A -> skin.goodAccent
        EfficiencyGrade.B -> skin.goodAccent.copy(alpha = 0.85f)
        EfficiencyGrade.C -> skin.warningAccent
        EfficiencyGrade.D -> skin.redlineGlow
        EfficiencyGrade.WAIT -> skin.textDim
    }

    val (instantVal, instantUnit) = economy.formatInstant(unitSystem)
    val (avgVal, avgUnit) = economy.formatTripAvg(unitSystem)
    val (distVal, distUnit) = economy.formatDistance(unitSystem)
    val (fuelVal, fuelUnit) = economy.formatFuelUsed(unitSystem)
    val burnRatePair = if (unitSystem == UnitSystem.METRIC) {
        (economy.fuelFlowLph?.let { String.format(Locale.US, "%.2f", it) } ?: "--") to "L/h"
    } else {
        (economy.fuelFlowGph?.let { String.format(Locale.US, "%.2f", it) } ?: "--") to "gal/h"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("fuel_economy_trip_card"),
        color = skin.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (economy.hasValidSample) gradeAccent.copy(alpha = 0.5f) else skin.border,
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawSkinBackdrop(skin = skin)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Card Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalGasStation,
                            contentDescription = null,
                            tint = gradeAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "FUEL ECONOMY & ECO SCORE",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = skin.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (economy.isEstimatedFromMap) {
                            StatusPill(label = "MAP EST", color = skin.warningAccent, dot = false)
                        }
                    }
                    IconButton(
                        onClick = onResetTrip,
                        modifier = Modifier.testTag("reset_trip_economy_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Reset trip fuel economy",
                            tint = skin.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Main Row: Efficiency Ring Gauge + Instant / Trip Metrics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    EfficiencyScoreRing(
                        score = if (economy.hasValidSample) economy.efficiencyScore else 0,
                        grade = economy.grade,
                        accent = gradeAccent,
                        hasSample = economy.hasValidSample,
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Big Live MPG / L/100km (or Burn Rate when stationary)
                        Column {
                            Text(
                                text = if (economy.isStationary && economy.hasValidSample) "IDLE BURN RATE" else "INSTANTANEOUS",
                                style = MaterialTheme.typography.labelSmall,
                                color = skin.textMuted,
                            )
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = instantVal,
                                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp),
                                    color = if (economy.hasValidSample) skin.textPrimary else skin.textDim,
                                    maxLines = 1,
                                )
                                Text(
                                    text = instantUnit,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = gradeAccent,
                                    modifier = Modifier.padding(bottom = 5.dp),
                                )
                            }
                        }

                        // Compact Trip Stats Grid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MiniTripStat(
                                label = "TRIP AVG",
                                value = avgVal,
                                unit = avgUnit,
                                modifier = Modifier.weight(1f),
                            )
                            MiniTripStat(
                                label = "BURN",
                                value = burnRatePair.first,
                                unit = burnRatePair.second,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MiniTripStat(
                                label = "DIST",
                                value = distVal,
                                unit = distUnit,
                                modifier = Modifier.weight(1f),
                            )
                            MiniTripStat(
                                label = "USED",
                                value = fuelVal,
                                unit = fuelUnit,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                HorizontalDivider(color = skin.border)

                // 4-Factor Efficiency Breakdown
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FactorBar("Economy", economy.economyFactor, Modifier.weight(1f))
                    FactorBar("Throttle", economy.smoothnessFactor, Modifier.weight(1f))
                    FactorBar("RPM Band", economy.rpmFactor, Modifier.weight(1f))
                    FactorBar("Idle (${economy.formatIdlePercent()})", economy.idleFactor, Modifier.weight(1f))
                }

                // Coaching Tip
                Text(
                    text = economy.coachingTip,
                    style = MaterialTheme.typography.bodySmall,
                    color = skin.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EfficiencyScoreRing(
    score: Int,
    grade: EfficiencyGrade,
    accent: Color,
    hasSample: Boolean,
) {
    val skin = LocalGaugeSkin.current
    val animatedFraction by animateFloatAsState(
        targetValue = (score / 100f).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.78f),
        label = "efficiency_ring",
    )

    Box(
        modifier = Modifier
            .size(118.dp)
            .testTag("efficiency_score_gauge"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 11.dp.toPx()
            val inset = strokePx / 2f + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val startAngle = 135f
            val sweepTotal = 270f

            drawArc(
                color = skin.trackColor,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            if (hasSample && animatedFraction > 0.01f) {
                val brush = Brush.sweepGradient(
                    0.0f to skin.economySweep[0],
                    0.45f to skin.economySweep[1],
                    0.75f to skin.economySweep[2],
                    1.0f to skin.economySweep[3],
                )
                if (skin.showNeonGlow) {
                    drawArc(
                        brush = brush,
                        startAngle = startAngle,
                        sweepAngle = sweepTotal * animatedFraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        alpha = 0.28f,
                        style = Stroke(width = strokePx * 1.8f, cap = StrokeCap.Round),
                    )
                }
                drawArc(
                    brush = brush,
                    startAngle = startAngle,
                    sweepAngle = sweepTotal * animatedFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = grade.label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
            Text(
                text = if (hasSample) "$score" else "--",
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp),
                color = if (hasSample) skin.textPrimary else skin.textDim,
            )
            Text(
                text = "SCORE",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = skin.textMuted,
            )
        }
    }
}

@Composable
private fun MiniTripStat(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
) {
    val skin = LocalGaugeSkin.current
    Surface(
        modifier = modifier,
        color = skin.recessedSurface.copy(alpha = 0.72f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, skin.border),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = skin.textDim,
                maxLines = 1,
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = skin.textSecondary,
                    maxLines = 1,
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = skin.textMuted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun FactorBar(
    label: String,
    fraction: Float,
    modifier: Modifier = Modifier,
) {
    val skin = LocalGaugeSkin.current
    val clamped = fraction.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
        label = "factor_$label",
    )
    val barColor = when {
        clamped >= 0.78f -> skin.goodAccent
        clamped >= 0.52f -> skin.warningAccent
        else -> skin.redlineAccent
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = skin.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp),
        ) {
            val radius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
            drawRoundRect(color = skin.trackColor, cornerRadius = radius)
            if (animated > 0.01f) {
                drawRoundRect(
                    color = barColor,
                    size = Size(size.width * animated, size.height),
                    cornerRadius = radius,
                )
            }
        }
    }
}
