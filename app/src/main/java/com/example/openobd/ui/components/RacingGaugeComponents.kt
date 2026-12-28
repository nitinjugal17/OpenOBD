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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.openobd.domain.dashboard.FormattedTelemetryValue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Motorsport 12-LED RPM shift-light strip. Activates progressively from 45% to redline,
 * pulsing redline accent when RPM reaches the configured shift/redline threshold.
 */
@Composable
fun ShiftLightStrip(
    rpm: Double?,
    maxRpm: Int,
    redlineRpm: Int,
    modifier: Modifier = Modifier,
) {
    val skin = LocalGaugeSkin.current
    val startRpm = (redlineRpm * 0.58).coerceAtLeast(1800.0)
    val span = (redlineRpm.toDouble() - startRpm).coerceAtLeast(800.0)
    val fraction = (((rpm ?: 0.0) - startRpm) / span).toFloat().coerceIn(0f, 1.15f)
    val isShiftFlash = (rpm ?: 0.0) >= redlineRpm

    val flashAlpha = if (isShiftFlash) {
        val flashTransition = rememberInfiniteTransition(label = "shift_flash")
        val animColor by flashTransition.animateColor(
            initialValue = skin.shiftHigh,
            targetValue = skin.redlineAccent.copy(alpha = 0.25f),
            animationSpec = infiniteRepeatable(
                animation = tween(110, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "shift_color",
        )
        animColor
    } else {
        skin.shiftHigh
    }

    val ledCount = 12
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("shift_light_strip"),
        color = skin.cardSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (isShiftFlash || skin.showNeonGlow) 1.2.dp else 1.dp,
            color = if (isShiftFlash) skin.redlineAccent else skin.border,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until ledCount) {
                val threshold = (i + 1) / ledCount.toFloat()
                val lit = fraction >= threshold * 0.92f
                val baseColor = when {
                    i < 4 -> skin.shiftLow
                    i < 8 -> skin.shiftMid
                    else -> skin.shiftHigh
                }
                val color = when {
                    isShiftFlash -> flashAlpha
                    lit -> baseColor
                    else -> baseColor.copy(alpha = if (skin.showNeonGlow) 0.18f else 0.14f)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(if (skin.showAnalogNeedle) 4.dp else 3.dp))
                        .background(color),
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (isShiftFlash) "SHIFT" else "${redlineRpm / 1000}.${(redlineRpm % 1000) / 100}K",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                ),
                color = if (isShiftFlash) skin.redlineGlow else skin.textMuted,
                maxLines = 1,
            )
        }
    }
}

/**
 * Dynamic primary hero radial arc gauge capable of displaying any selectable OBD-II PID,
 * with configurable secondary center readouts, peak hold marker, and redline warning zone.
 */
@Composable
fun PrimaryTelemetryHeroGauge(
    hero: FormattedTelemetryValue,
    leftSecondary: FormattedTelemetryValue,
    rightSecondary: FormattedTelemetryValue,
    redlineFraction: Float?,
    modifier: Modifier = Modifier,
) {
    val skin = LocalGaugeSkin.current
    val animatedFraction by animateFloatAsState(
        targetValue = hero.fraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.72f),
        label = "hero_sweep",
    )
    val isAlert = hero.isAlert
    val isWarning = hero.isWarning
    val sweepPalette = if (hero.metric.isBipolar) skin.sweepBipolar else skin.sweepNormal

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("hero_gauge_${hero.metric.name.lowercase()}"),
        color = skin.cardSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            width = if (isAlert || skin.showNeonGlow) 1.5.dp else 1.dp,
            color = when {
                isAlert -> skin.redlineAccent
                isWarning -> skin.warningAccent.copy(alpha = 0.65f)
                skin.showNeonGlow -> skin.primaryAccent.copy(alpha = 0.55f)
                else -> skin.border
            },
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            // Full-bleed skin backdrop texture (carbon weave / retro rings / cyber scanlines)
            Canvas(modifier = Modifier.matchParentSize()) {
                drawSkinBackdrop(skin = skin, isAlert = isAlert, isWarning = isWarning)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(horizontal = 6.dp, vertical = 12.dp)
                    .aspectRatio(if (skin.showAnalogNeedle) 1.28f else 1.46f),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = if (skin.showAnalogNeedle) 11.dp.toPx() else 18.dp.toPx()
                    val diameter = minOf(size.width, size.height * 1.38f) - strokePx * 1.5f
                    val topLeft = Offset((size.width - diameter) / 2f, size.height * 0.08f)
                    val arcSize = Size(diameter, diameter)
                    val startAngle = 145f
                    val sweepTotal = 250f
                    val center = Offset(topLeft.x + diameter / 2f, topLeft.y + diameter / 2f)

                    // Outer machined bezel ring for Carbon Fiber & Retro Analog
                    if (skin.textureStyle == GaugeTextureStyle.CARBON_WEAVE || skin.showAnalogNeedle) {
                        drawArc(
                            color = skin.bezelHighlight.copy(alpha = if (skin.showAnalogNeedle) 0.60f else 0.35f),
                            startAngle = startAngle - 4f,
                            sweepAngle = sweepTotal + 8f,
                            useCenter = false,
                            topLeft = Offset(topLeft.x - 10.dp.toPx(), topLeft.y - 10.dp.toPx()),
                            size = Size(diameter + 20.dp.toPx(), diameter + 20.dp.toPx()),
                            style = Stroke(width = if (skin.showAnalogNeedle) 2.5.dp.toPx() else 2.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }

                    // Base track
                    drawArc(
                        color = skin.trackColor,
                        startAngle = startAngle,
                        sweepAngle = sweepTotal,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )

                    // Redline / critical warning band
                    if (redlineFraction != null) {
                        drawArc(
                            color = skin.redlineAccent.copy(alpha = if (skin.showAnalogNeedle) 0.65f else 0.38f),
                            startAngle = startAngle + sweepTotal * redlineFraction,
                            sweepAngle = sweepTotal * (1f - redlineFraction),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                        )
                    }

                    // Tick marks (finer 16-tick dial on Retro Analog)
                    val tickCount = if (skin.showAnalogNeedle) 16 else 8
                    val outerTickR = diameter / 2f - strokePx * 0.92f
                    for (i in 0..tickCount) {
                        val frac = i / tickCount.toFloat()
                        val isMajor = if (skin.showAnalogNeedle) i % 2 == 0 else i % 2 == 0
                        val tickLen = when {
                            skin.showAnalogNeedle && isMajor -> 13.dp.toPx()
                            skin.showAnalogNeedle -> 7.dp.toPx()
                            else -> 10.dp.toPx()
                        }
                        val innerTickR = outerTickR - tickLen
                        val angleRad = (startAngle + sweepTotal * frac) * (PI / 180.0)
                        val cosA = cos(angleRad).toFloat()
                        val sinA = sin(angleRad).toFloat()
                        val tickColor = if (redlineFraction != null && frac >= redlineFraction) {
                            skin.redlineAccent
                        } else {
                            skin.tickColor
                        }
                        drawLine(
                            color = tickColor,
                            start = Offset(center.x + cosA * innerTickR, center.y + sinA * innerTickR),
                            end = Offset(center.x + cosA * outerTickR, center.y + sinA * outerTickR),
                            strokeWidth = if (isMajor) 2.8.dp.toPx() else 1.4.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Active value sweep (+ outer halo glow on Neon Cyberpunk)
                    if (animatedFraction > 0.004f) {
                        val activeSweep = sweepTotal * animatedFraction
                        val sweepBrush = Brush.sweepGradient(
                            0.0f to sweepPalette[0],
                            0.48f to sweepPalette[1],
                            0.78f to sweepPalette[2],
                            1.0f to sweepPalette[3],
                            center = center,
                        )
                        if (skin.showNeonGlow) {
                            drawArc(
                                brush = sweepBrush,
                                startAngle = startAngle,
                                sweepAngle = activeSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                alpha = 0.28f,
                                style = Stroke(width = strokePx * 1.95f, cap = StrokeCap.Round),
                            )
                        }
                        drawArc(
                            brush = sweepBrush,
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            alpha = if (skin.showAnalogNeedle) 0.55f else 1f,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )

                        val tipAngle = startAngle + activeSweep
                        val tipRad = tipAngle * (PI / 180.0)
                        val tipR = diameter / 2f
                        val tipOffset = Offset(
                            center.x + cos(tipRad).toFloat() * tipR,
                            center.y + sin(tipRad).toFloat() * tipR,
                        )
                        if (skin.showNeonGlow) {
                            drawCircle(
                                color = if (isAlert) skin.redlineGlow.copy(alpha = 0.45f) else skin.primaryAccent.copy(alpha = 0.45f),
                                radius = 14.dp.toPx(),
                                center = tipOffset,
                            )
                        }
                        if (!skin.showAnalogNeedle) {
                            drawCircle(
                                color = if (isAlert) skin.redlineGlow else skin.textPrimary,
                                radius = 7.dp.toPx(),
                                center = tipOffset,
                            )
                        } else {
                            // Classic sweeping orange-red analog pointer needle
                            drawAnalogNeedle(
                                center = center,
                                angleDegrees = tipAngle,
                                length = diameter / 2f - strokePx * 0.4f,
                                tailLength = 22.dp.toPx(),
                                baseWidth = 6.dp.toPx(),
                                skin = skin,
                            )
                        }
                    }

                    // Session peak hold marker tick
                    val peakFrac = hero.peakFraction
                    if (peakFrac != null && peakFrac > 0.02f) {
                        val peakRad = (startAngle + sweepTotal * peakFrac.coerceIn(0f, 1f)) * (PI / 180.0)
                        val peakOuterR = diameter / 2f + strokePx * 0.58f
                        val peakInnerR = diameter / 2f - strokePx * 0.58f
                        drawLine(
                            color = skin.warningAccent,
                            start = Offset(center.x + cos(peakRad).toFloat() * peakInnerR, center.y + sin(peakRad).toFloat() * peakInnerR),
                            end = Offset(center.x + cos(peakRad).toFloat() * peakOuterR, center.y + sin(peakRad).toFloat() * peakOuterR),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }

                // Center digital readout (tucked cleanly beneath the center hub on Retro Analog)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = if (skin.showAnalogNeedle) 96.dp else 18.dp),
                ) {
                    Text(
                        text = hero.valueText,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = if (skin.showAnalogNeedle) 40.sp else 52.sp,
                            letterSpacing = (-1).sp,
                        ),
                        color = when {
                            isAlert -> skin.redlineGlow
                            isWarning -> skin.warningAccent
                            else -> skin.textPrimary
                        },
                        maxLines = 1,
                    )
                    Text(
                        text = "${hero.metric.displayName.uppercase()} · ${hero.unitText.uppercase()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isAlert) skin.redlineAccent else skin.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(if (skin.showAnalogNeedle) 6.dp else 8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SecondaryHeroReadout(leftSecondary)
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(skin.border),
                        )
                        SecondaryHeroReadout(rightSecondary)
                    }
                }

                // Top-left PID badge & Top-right Peak badge
                Text(
                    text = hero.pidHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = skin.textDim,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp),
                )
                if (hero.peakValueText != null) {
                    Surface(
                        color = skin.recessedSurface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, skin.warningAccent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp),
                    ) {
                        Text(
                            text = "PK ${hero.peakValueText}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = skin.warningAccent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SecondaryHeroReadout(formatted: FormattedTelemetryValue) {
    val skin = LocalGaugeSkin.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = formatted.valueText,
            style = MaterialTheme.typography.headlineMedium,
            color = when {
                formatted.isAlert -> skin.redlineGlow
                formatted.isWarning -> skin.warningAccent
                else -> skin.textSecondary
            },
            maxLines = 1,
        )
        Text(
            text = "${formatted.metric.shortLabel} (${formatted.unitText})",
            style = MaterialTheme.typography.labelSmall,
            color = skin.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Compact racing mini radial arc gauge tile with peak tick marker and inline edit controls.
 */
@Composable
fun MiniArcGaugeTile(
    formatted: FormattedTelemetryValue,
    redlineFraction: Float?,
    isEditing: Boolean,
    canMoveBack: Boolean,
    canMoveForward: Boolean,
    canRemove: Boolean,
    onMoveBack: () -> Unit,
    onMoveForward: () -> Unit,
    onPromoteHero: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalGaugeSkin.current
    val animatedFraction by animateFloatAsState(
        targetValue = formatted.fraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.8f),
        label = "mini_arc_${formatted.metric.name}",
    )
    val accent = when {
        formatted.isAlert -> skin.redlineGlow
        formatted.isWarning -> skin.warningAccent
        formatted.metric.isBipolar -> skin.secondaryAccent
        skin.showNeonGlow -> skin.primaryAccent
        else -> skin.goodAccent
    }

    Surface(
        modifier = modifier.testTag("gauge_tile_${formatted.metric.name.lowercase()}"),
        color = if (formatted.isAlert) skin.alertSurface else skin.cardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isEditing) 1.5.dp else 1.dp,
            color = when {
                formatted.isAlert -> skin.redlineAccent
                isEditing -> skin.secondaryAccent.copy(alpha = 0.75f)
                formatted.isWarning -> skin.warningAccent.copy(alpha = 0.55f)
                skin.showNeonGlow -> skin.border.copy(alpha = 0.9f)
                else -> skin.border
            },
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawSkinBackdrop(skin = skin, isAlert = formatted.isAlert, isWarning = formatted.isWarning)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatted.metric.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = skin.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatted.pidHint,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = skin.textDim,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
                        val strokePx = if (skin.showAnalogNeedle) 6.dp.toPx() else 9.dp.toPx()
                        val diameter = minOf(size.width, size.height * 1.45f) - strokePx
                        val topLeft = Offset((size.width - diameter) / 2f, size.height * 0.1f)
                        val arcSize = Size(diameter, diameter)
                        val startAngle = 145f
                        val sweepTotal = 250f
                        val center = Offset(topLeft.x + diameter / 2f, topLeft.y + diameter / 2f)

                        drawArc(
                            color = skin.trackColor,
                            startAngle = startAngle,
                            sweepAngle = sweepTotal,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )

                        if (redlineFraction != null) {
                            drawArc(
                                color = skin.redlineAccent.copy(alpha = 0.45f),
                                startAngle = startAngle + sweepTotal * redlineFraction,
                                sweepAngle = sweepTotal * (1f - redlineFraction),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                            )
                        }

                        if (animatedFraction > 0.01f) {
                            val activeSweep = sweepTotal * animatedFraction
                            if (skin.showNeonGlow) {
                                drawArc(
                                    color = accent.copy(alpha = 0.28f),
                                    startAngle = startAngle,
                                    sweepAngle = activeSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx * 1.85f, cap = StrokeCap.Round),
                                )
                            }
                            drawArc(
                                color = accent,
                                startAngle = startAngle,
                                sweepAngle = activeSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round),
                            )
                            if (skin.showAnalogNeedle) {
                                drawAnalogNeedle(
                                    center = center,
                                    angleDegrees = startAngle + activeSweep,
                                    length = diameter / 2f - strokePx * 0.3f,
                                    tailLength = 7.dp.toPx(),
                                    baseWidth = 3.2.dp.toPx(),
                                    skin = skin,
                                )
                            }
                        }

                        val peakFrac = formatted.peakFraction
                        if (peakFrac != null && peakFrac > 0.02f) {
                            val peakRad = (startAngle + sweepTotal * peakFrac.coerceIn(0f, 1f)) * (PI / 180.0)
                            val inner = diameter / 2f - strokePx * 0.55f
                            val outer = diameter / 2f + strokePx * 0.55f
                            drawLine(
                                color = skin.warningAccent,
                                start = Offset(center.x + cos(peakRad).toFloat() * inner, center.y + sin(peakRad).toFloat() * inner),
                                end = Offset(center.x + cos(peakRad).toFloat() * outer, center.y + sin(peakRad).toFloat() * outer),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(top = if (skin.showAnalogNeedle) 40.dp else 12.dp),
                    ) {
                        Text(
                            text = formatted.valueText,
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = if (skin.showAnalogNeedle) 17.sp else 22.sp),
                            color = if (formatted.isAlert) skin.redlineGlow else skin.textPrimary,
                            maxLines = 1,
                        )
                        Text(
                            text = formatted.unitText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = skin.textMuted,
                            maxLines = 1,
                        )
                    }
                }

                if (formatted.peakValueText != null && !isEditing) {
                    Text(
                        text = "PK ${formatted.peakValueText} ${formatted.unitText}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = skin.warningAccent.copy(alpha = 0.85f),
                        maxLines = 1,
                    )
                }

                if (isEditing) {
                    InlineTileEditBar(
                        label = formatted.metric.shortLabel,
                        canMoveBack = canMoveBack,
                        canMoveForward = canMoveForward,
                        canRemove = canRemove,
                        onMoveBack = onMoveBack,
                        onMoveForward = onMoveForward,
                        onPromoteHero = onPromoteHero,
                        onRemove = onRemove,
                    )
                }
            }
        }
    }
}

/**
 * Motorsport digital telemetry tile with linear/bipolar bar graph, session peak marker,
 * and optional inline edit-mode reorder toolbar.
 */
@Composable
fun TelemetryBarTile(
    formatted: FormattedTelemetryValue,
    isEditing: Boolean,
    canMoveBack: Boolean,
    canMoveForward: Boolean,
    canRemove: Boolean,
    onMoveBack: () -> Unit,
    onMoveForward: () -> Unit,
    onPromoteHero: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalGaugeSkin.current
    val animatedFraction by animateFloatAsState(
        targetValue = formatted.fraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.8f),
        label = "bar_${formatted.metric.name}",
    )
    val accent = when {
        formatted.isAlert -> skin.redlineGlow
        formatted.isWarning -> skin.warningAccent
        formatted.metric.isBipolar -> skin.secondaryAccent
        skin.showNeonGlow -> skin.primaryAccent
        else -> skin.goodAccent
    }

    Surface(
        modifier = modifier.testTag("gauge_tile_${formatted.metric.name.lowercase()}"),
        color = if (formatted.isAlert) skin.alertSurface else skin.cardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isEditing) 1.5.dp else 1.dp,
            color = when {
                formatted.isAlert -> skin.redlineAccent
                isEditing -> skin.secondaryAccent.copy(alpha = 0.75f)
                formatted.isWarning -> skin.warningAccent.copy(alpha = 0.55f)
                else -> skin.border
            },
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawSkinBackdrop(skin = skin, isAlert = formatted.isAlert, isWarning = formatted.isWarning)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatted.metric.displayName.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = skin.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatted.pidHint,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = skin.textDim,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = formatted.valueText,
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                            color = if (formatted.isAlert) skin.redlineGlow else skin.textSecondary,
                            maxLines = 1,
                        )
                        Text(
                            text = formatted.unitText,
                            style = MaterialTheme.typography.labelMedium,
                            color = skin.textMuted,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                    if (formatted.peakValueText != null && !isEditing) {
                        Text(
                            text = "PK ${formatted.peakValueText}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = skin.warningAccent.copy(alpha = 0.85f),
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }

                // Progress bar with optional bipolar center origin & peak tick
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (skin.showNeonGlow) 8.dp else 6.dp),
                ) {
                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        color = skin.trackColor,
                        cornerRadius = radius,
                    )
                    if (formatted.metric.isBipolar) {
                        val midX = size.width / 2f
                        val targetX = size.width * animatedFraction
                        val leftX = minOf(midX, targetX)
                        val width = kotlin.math.abs(targetX - midX).coerceAtLeast(2.dp.toPx())
                        if (skin.showNeonGlow) {
                            drawRoundRect(
                                color = accent.copy(alpha = 0.30f),
                                topLeft = Offset(leftX, -1.dp.toPx()),
                                size = Size(width, size.height + 2.dp.toPx()),
                                cornerRadius = radius,
                            )
                        }
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(leftX, 0f),
                            size = Size(width, size.height),
                            cornerRadius = radius,
                        )
                        drawRect(
                            color = skin.textPrimary.copy(alpha = 0.6f),
                            topLeft = Offset(midX - 0.75.dp.toPx(), 0f),
                            size = Size(1.5.dp.toPx(), size.height),
                        )
                    } else if (animatedFraction > 0.005f) {
                        if (skin.showNeonGlow) {
                            drawRoundRect(
                                color = accent.copy(alpha = 0.30f),
                                topLeft = Offset(0f, -1.dp.toPx()),
                                size = Size(size.width * animatedFraction, size.height + 2.dp.toPx()),
                                cornerRadius = radius,
                            )
                        }
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset.Zero,
                            size = Size(size.width * animatedFraction, size.height),
                            cornerRadius = radius,
                        )
                    }
                    val peakFrac = formatted.peakFraction
                    if (peakFrac != null) {
                        val px = (size.width * peakFrac.coerceIn(0f, 1f) - 1.dp.toPx())
                            .coerceIn(0f, (size.width - 2.dp.toPx()).coerceAtLeast(0f))
                        drawRect(
                            color = skin.warningAccent,
                            topLeft = Offset(px, 0f),
                            size = Size(2.dp.toPx(), size.height),
                        )
                    }
                }

                if (isEditing) {
                    InlineTileEditBar(
                        label = formatted.metric.shortLabel,
                        canMoveBack = canMoveBack,
                        canMoveForward = canMoveForward,
                        canRemove = canRemove,
                        onMoveBack = onMoveBack,
                        onMoveForward = onMoveForward,
                        onPromoteHero = onPromoteHero,
                        onRemove = onRemove,
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineTileEditBar(
    label: String,
    canMoveBack: Boolean,
    canMoveForward: Boolean,
    canRemove: Boolean,
    onMoveBack: () -> Unit,
    onMoveForward: () -> Unit,
    onPromoteHero: () -> Unit,
    onRemove: () -> Unit,
) {
    val skin = LocalGaugeSkin.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onMoveBack,
                enabled = canMoveBack,
                modifier = Modifier.testTag("tile_move_prev_${label.lowercase()}"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Move $label earlier",
                    tint = if (canMoveBack) skin.textPrimary else skin.textDim,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onMoveForward,
                enabled = canMoveForward,
                modifier = Modifier.testTag("tile_move_next_${label.lowercase()}"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Move $label later",
                    tint = if (canMoveForward) skin.textPrimary else skin.textDim,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onPromoteHero,
                modifier = Modifier.testTag("tile_promote_hero_${label.lowercase()}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = "Make $label primary hero gauge",
                    tint = skin.warningAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onRemove,
                enabled = canRemove,
                modifier = Modifier.testTag("tile_remove_${label.lowercase()}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Hide $label gauge",
                    tint = if (canRemove) skin.redlineAccent else skin.textDim,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
