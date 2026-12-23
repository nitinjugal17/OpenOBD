package com.example.openobd.ui.components

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.AnomalyAlert
import com.example.openobd.domain.anomaly.AnomalySeverity
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonOnContainer
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RedlineGlow
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Custom Canvas motorsport tachometer arc gauge with spring-smoothed sweep and crimson redline zone.
 */
@Composable
fun TachometerArcGauge(
    rpm: Double?,
    speedText: String,
    speedUnit: String,
    voltageText: String,
    maxRpm: Float = 8000f,
    redlineStart: Float = 6200f,
    modifier: Modifier = Modifier,
) {
    val targetFraction = ((rpm ?: 0.0).toFloat() / maxRpm).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.72f),
        label = "rpm_sweep",
    )
    val isInRedline = (rpm ?: 0.0) >= redlineStart

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CarbonSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, if (isInRedline) CrimsonRedline else HairlineDivider),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            if (isInRedline) CrimsonRedline.copy(alpha = 0.18f) else ElevatedPanel.copy(alpha = 0.55f),
                            ObsidianBlack.copy(alpha = 0.9f),
                        ),
                        radius = 480f,
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .aspectRatio(1.48f),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 18.dp.toPx()
                    val diameter = minOf(size.width, size.height * 1.4f) - strokePx * 1.4f
                    val topLeft = Offset((size.width - diameter) / 2f, size.height * 0.08f)
                    val arcSize = Size(diameter, diameter)
                    val startAngle = 145f
                    val sweepTotal = 250f
                    val redlineFraction = (redlineStart / maxRpm).coerceIn(0f, 1f)

                    // Base track
                    drawArc(
                        color = HairlineDivider,
                        startAngle = startAngle,
                        sweepAngle = sweepTotal,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )

                    // Redline warning arc zone (dim)
                    drawArc(
                        color = CrimsonRedline.copy(alpha = 0.35f),
                        startAngle = startAngle + sweepTotal * redlineFraction,
                        sweepAngle = sweepTotal * (1f - redlineFraction),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                    )

                    // Tick marks around the gauge perimeter
                    val center = Offset(topLeft.x + diameter / 2f, topLeft.y + diameter / 2f)
                    val outerTickR = diameter / 2f - strokePx * 0.95f
                    val innerTickR = outerTickR - 10.dp.toPx()
                    for (i in 0..8) {
                        val frac = i / 8f
                        val angleRad = (startAngle + sweepTotal * frac) * (PI / 180.0)
                        val cosA = cos(angleRad).toFloat()
                        val sinA = sin(angleRad).toFloat()
                        val tickColor = if (frac >= redlineFraction) CrimsonRedline else GunmetalDim
                        drawLine(
                            color = tickColor,
                            start = Offset(center.x + cosA * innerTickR, center.y + sinA * innerTickR),
                            end = Offset(center.x + cosA * outerTickR, center.y + sinA * outerTickR),
                            strokeWidth = if (i % 2 == 0) 3.dp.toPx() else 1.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Active RPM sweep
                    if (animatedFraction > 0.004f) {
                        val activeSweep = sweepTotal * animatedFraction
                        drawArc(
                            brush = Brush.sweepGradient(
                                0.0f to SteelSilver,
                                0.5f to AmberWarning,
                                0.78f to CrimsonRedline,
                                1.0f to RedlineGlow,
                                center = center,
                            ),
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )

                        // Glowing needle tip marker
                        val tipRad = (startAngle + activeSweep) * (PI / 180.0)
                        val tipR = diameter / 2f
                        drawCircle(
                            color = if (isInRedline) RedlineGlow else PureWhite,
                            radius = 7.dp.toPx(),
                            center = Offset(
                                center.x + cos(tipRad).toFloat() * tipR,
                                center.y + sin(tipRad).toFloat() * tipR,
                            ),
                        )
                    }
                }

                // Digital Center Readout
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 18.dp),
                ) {
                    Text(
                        text = rpm?.roundToInt()?.toString() ?: "----",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 54.sp,
                            letterSpacing = (-1).sp,
                        ),
                        color = if (isInRedline) RedlineGlow else PureWhite,
                    )
                    Text(
                        text = "ENGINE RPM",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isInRedline) CrimsonRedline else GunmetalMuted,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = speedText,
                                style = MaterialTheme.typography.headlineMedium,
                                color = SteelSilver,
                            )
                            Text(
                                text = speedUnit.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalMuted,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(HairlineDivider)
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = voltageText,
                                style = MaterialTheme.typography.headlineMedium,
                                color = SteelSilver,
                            )
                            Text(
                                text = "VOLTS",
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TelemetryTile(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    accentColor: Color = SteelSilver,
    isAlert: Boolean = false,
    pidHint: String? = null,
) {
    Surface(
        modifier = modifier,
        color = if (isAlert) CrimsonContainer.copy(alpha = 0.55f) else CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isAlert) CrimsonRedline else HairlineDivider),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (pidHint != null) {
                    Text(
                        text = pidHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalDim,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                    color = if (isAlert) RedlineGlow else accentColor,
                    maxLines = 1,
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelMedium,
                    color = GunmetalMuted,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
        }
    }
}

@Composable
fun AnomalyBannerCard(
    alert: AnomalyAlert,
    onDiagnoseClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isCritical = alert.severity == AnomalySeverity.CRITICAL
    val infiniteTransition = rememberInfiniteTransition(label = "alert_pulse")
    val borderColor by infiniteTransition.animateColor(
        initialValue = if (isCritical) CrimsonRedline else AmberWarning,
        targetValue = if (isCritical) RedlineGlow.copy(alpha = 0.45f) else AmberWarning.copy(alpha = 0.45f),
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "border_pulse",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = if (isCritical) CrimsonContainer else AmberContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (isCritical) Icons.Filled.Error else Icons.Filled.Warning,
                    contentDescription = alert.severity.name,
                    tint = if (isCritical) RedlineGlow else AmberWarning,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = alert.title.uppercase(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isCritical) CrimsonOnContainer else AmberOnContainer,
                    )
                    Text(
                        text = alert.evidenceReading,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isCritical) RedlineGlow else AmberWarning,
                    )
                }
            }
            Text(
                text = alert.summary,
                style = MaterialTheme.typography.bodySmall,
                color = SteelSilver,
            )
            Button(
                onClick = onDiagnoseClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isCritical) CrimsonRedline else AmberWarning,
                    contentColor = if (isCritical) PureWhite else ObsidianBlack,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diagnose_anomaly_${alert.ruleId}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Diagnose & Fix with AI",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    dot: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (dot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.titleLarge,
                color = PureWhite,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    accent: Color = TelemetryEmerald,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, HairlineDivider),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = PureWhite,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = GunmetalMuted,
            )
            if (actionLabel != null && onAction != null) {
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
