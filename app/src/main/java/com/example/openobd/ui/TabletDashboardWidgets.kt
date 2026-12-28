package com.example.openobd.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.RollingTrendPoint
import com.example.openobd.domain.anomaly.UnitFormatter
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.dashboard.FormattedTelemetryValue
import com.example.openobd.domain.dashboard.GaugeTileStyle
import com.example.openobd.domain.dashboard.TelemetryMetric
import com.example.openobd.domain.dyno.LivePowerPeakSummary
import com.example.openobd.domain.dyno.LivePowerSample
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import com.example.openobd.ui.components.GaugeSkinPalette
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Caps extreme system accessibility font scaling inside fixed-proportion single-screen
 * telemetry cards so text stays crisp and legible without ever overflowing or clipping.
 */
@Composable
internal fun cappedSp(baseSp: Float, maxFontScale: Float = 1.15f): TextUnit {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(0.8f)
    val effectiveScale = fontScale.coerceAtMost(maxFontScale)
    return (baseSp * (effectiveScale / fontScale)).sp
}

internal fun compactUnitLabel(unit: String, widthDp: Float): String = when {
    widthDp < 120f && unit == "L/100km" -> "L/100"
    widthDp < 110f && unit == "gal/h" -> "g/h"
    widthDp < 95f && unit == "rpm" -> "r"
    else -> unit
}

/**
 * Self-sizing hero gauge card that fits any tablet landscape, portrait, or short
 * head-unit cell cleanly without clipping ticks, peak badge, or secondary telemetry pills.
 */
@Composable
internal fun TabletHeroGaugeCard(
    hero: FormattedTelemetryValue,
    leftSecondary: FormattedTelemetryValue,
    rightSecondary: FormattedTelemetryValue,
    redlineFraction: Float?,
    palette: GaugeSkinPalette,
    onCustomizeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeAccent = when {
        hero.isAlert -> palette.redlineAccent
        hero.isWarning -> palette.warningAccent
        else -> palette.primaryAccent
    }
    Surface(
        color = palette.cardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (hero.isAlert) 1.5.dp else 1.dp,
            color = if (hero.isAlert) palette.redlineAccent.copy(alpha = 0.85f) else palette.border,
        ),
        modifier = modifier
            .clickable(onClick = onCustomizeClick)
            .testTag("tablet_hero_gauge_card"),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 7.dp),
        ) {
            val h = maxHeight.value
            val w = maxWidth.value
            val isTight = h < 190f
            val dialSize = (minOf(w * 0.9f, h - (if (isTight) 54f else 72f))).coerceAtLeast(64f)
            val heroValueSp = cappedSp((dialSize * 0.24f).coerceIn(20f, 46f), maxFontScale = 1.12f)
            val heroUnitSp = cappedSp((dialSize * 0.072f).coerceIn(8.5f, 12.5f), maxFontScale = 1.12f)
            val titleSp = cappedSp(if (isTight) 8.5f else 9.5f, maxFontScale = 1.12f)

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (w < 210f) {
                            "${hero.metric.shortLabel} · ${hero.pidHint}"
                        } else {
                            "${hero.metric.displayName.uppercase(Locale.US)} · ${hero.pidHint}"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = titleSp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        ),
                        color = palette.textMuted,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (hero.peakValueText != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "PK ${hero.peakValueText}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = cappedSp(if (isTight) 8.5f else 9.5f, maxFontScale = 1.12f),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.secondaryAccent,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val minD = size.minDimension
                        val stroke = (minD * 0.085f).coerceIn(5.dp.toPx(), 15.dp.toPx())
                        val d = (minD - stroke * 1.4f).coerceAtLeast(42f)
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r = d / 2f
                        val topLeft = Offset(cx - r, cy - r)
                        val arcSize = Size(d, d)

                        drawArc(
                            color = palette.trackColor,
                            startAngle = 135f,
                            sweepAngle = 270f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                        if (redlineFraction != null && redlineFraction < 0.99f) {
                            drawArc(
                                color = palette.redlineAccent.copy(alpha = 0.35f),
                                startAngle = 135f + 270f * redlineFraction,
                                sweepAngle = 270f * (1f - redlineFraction),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                        }
                        val tickCount = 16
                        val innerR = r - stroke * 0.95f
                        val outerR = r - stroke * 0.45f
                        for (i in 0..tickCount) {
                            val f = i.toFloat() / tickCount
                            val ang = Math.toRadians((135f + 270f * f).toDouble())
                            val major = i % 4 == 0
                            val tickCol = if (redlineFraction != null && f >= redlineFraction) {
                                palette.redlineAccent.copy(alpha = 0.7f)
                            } else {
                                palette.tickColor.copy(alpha = if (major) 0.85f else 0.35f)
                            }
                            drawLine(
                                color = tickCol,
                                start = Offset(
                                    cx + cos(ang).toFloat() * (if (major) innerR - 2.5.dp.toPx() else innerR),
                                    cy + sin(ang).toFloat() * (if (major) innerR - 2.5.dp.toPx() else innerR),
                                ),
                                end = Offset(
                                    cx + cos(ang).toFloat() * outerR,
                                    cy + sin(ang).toFloat() * outerR,
                                ),
                                strokeWidth = if (major) 1.8.dp.toPx() else 1.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                        if (hero.fraction > 0.005f) {
                            drawArc(
                                color = activeAccent,
                                startAngle = 135f,
                                sweepAngle = 270f * hero.fraction.coerceIn(0f, 1f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                        }
                        if (hero.peakFraction != null && hero.peakFraction > 0.02f) {
                            val ang = Math.toRadians((135f + 270f * hero.peakFraction.coerceIn(0f, 1f)).toDouble())
                            drawLine(
                                color = palette.secondaryAccent,
                                start = Offset(cx + cos(ang).toFloat() * (r - stroke * 0.9f), cy + sin(ang).toFloat() * (r - stroke * 0.9f)),
                                end = Offset(cx + cos(ang).toFloat() * (r + stroke * 0.45f), cy + sin(ang).toFloat() * (r + stroke * 0.45f)),
                                strokeWidth = 2.4.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = hero.valueText,
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                fontSize = heroValueSp,
                                lineHeight = heroValueSp,
                            ),
                            color = if (hero.isAlert) palette.redlineAccent else palette.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = hero.unitText.uppercase(Locale.US),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = heroUnitSp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                            ),
                            color = activeAccent,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                // Secondary Left & Right Telemetry Strip (stacks cleanly when narrow to prevent truncation)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HeroSecondaryPill(leftSecondary, palette, compact = isTight, modifier = Modifier.weight(1f))
                    HeroSecondaryPill(rightSecondary, palette, compact = isTight, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HeroSecondaryPill(
    item: FormattedTelemetryValue,
    palette: GaugeSkinPalette,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = when {
        item.isAlert -> palette.redlineAccent
        item.isWarning -> palette.warningAccent
        item.rawValue == null -> palette.textDim
        else -> palette.textPrimary
    }
    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.recessedSurface)
            .padding(horizontal = 7.dp, vertical = if (compact) 3.dp else 5.dp),
    ) {
        val w = maxWidth.value
        val stackVert = w < 155f
        val unitText = compactUnitLabel(item.unitText, w)
        val lblSp = cappedSp(if (compact) 8f else 9f, maxFontScale = 1.12f)
        val valSp = cappedSp(if (compact || w < 120f) 11.5f else 13.5f, maxFontScale = 1.12f)
        val uSp = cappedSp(8f, maxFontScale = 1.12f)

        if (stackVert) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = item.metric.shortLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = lblSp, fontWeight = FontWeight.Bold, lineHeight = lblSp),
                    color = palette.textMuted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.valueText,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = valSp,
                            lineHeight = valSp,
                        ),
                        color = accent,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = unitText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = uSp, lineHeight = uSp),
                        color = palette.textDim,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.metric.shortLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = lblSp, fontWeight = FontWeight.Bold),
                    color = palette.textMuted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.valueText,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = valSp,
                        ),
                        color = accent,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = unitText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = uSp),
                        color = palette.textDim,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * Self-sizing 60-second rolling telemetry chart with dedicated non-truncating legend row
 * and subtle min/max scale indicators.
 */
@Composable
internal fun TabletRollingTrendsCard(
    points: List<RollingTrendPoint>,
    unitSystem: UnitSystem,
    palette: GaugeSkinPalette,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latest = points.lastOrNull()
    val boostText = latest?.mapKpa?.let {
        val (v, u) = UnitFormatter.formatPressure(it, unitSystem)
        "$v$u"
    } ?: "--"
    val coolantText = latest?.coolantTempC?.let {
        val (v, u) = UnitFormatter.formatTemp(it, unitSystem)
        "$v$u"
    } ?: "--"
    val rpmText = latest?.rpm?.let { "${it.roundToInt()}" } ?: "--"
    val maxRpmLabel = points.mapNotNull { it.rpm }.maxOrNull()?.let { "${it.roundToInt()} rpm" }

    Surface(
        color = palette.cardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = modifier.testTag("tablet_trends_graph_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "60S ROLLING TRENDS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = cappedSp(9.5f, 1.12f),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    ),
                    color = palette.textMuted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (points.isNotEmpty()) {
                    Text(
                        text = "CLR",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = cappedSp(8.5f, 1.12f),
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.primaryAccent,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onClearHistory)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }

            // Dedicated evenly distributed legend strip so all 3 values stay 100% readable
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GraphLegendDot("RPM $rpmText", palette.seriesRpm, Modifier.weight(1f))
                GraphLegendDot("MAP $boostText", palette.seriesBoost, Modifier.weight(1f))
                GraphLegendDot("ECT $coolantText", palette.seriesCoolant, Modifier.weight(1f))
            }

            if (points.size < 2) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.recessedSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Waiting for live RPM / MAP / ECT…",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = cappedSp(10f, 1.12f)),
                        color = palette.textDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.recessedSurface),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                    ) {
                        val w = size.width
                        val h = size.height
                        for (i in 1..3) {
                            val y = h * (i / 4f)
                            drawLine(
                                color = palette.border.copy(alpha = 0.5f),
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 0.8.dp.toPx(),
                            )
                        }
                        val tail = points.takeLast(90)
                        fun drawSeries(values: List<Double?>, minFallback: Double, maxFallback: Double, color: Color) {
                            val valid = values.filterNotNull()
                            if (valid.size < 2) return
                            val minV = minOf(valid.min(), minFallback)
                            val maxV = maxOf(valid.max(), maxFallback).coerceAtLeast(minV + 1.0)
                            val path = Path()
                            var started = false
                            values.forEachIndexed { i, v ->
                                if (v == null) return@forEachIndexed
                                val x = if (values.size <= 1) 0f else (i.toFloat() / (values.size - 1)) * w
                                val frac = ((v - minV) / (maxV - minV)).toFloat().coerceIn(0f, 1f)
                                val y = h * (1f - frac)
                                if (!started) {
                                    path.moveTo(x, y)
                                    started = true
                                } else {
                                    path.lineTo(x, y)
                                }
                            }
                            drawPath(
                                path = path,
                                color = color,
                                style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                        drawSeries(tail.map { it.rpm }, 600.0, 6500.0, palette.seriesRpm)
                        drawSeries(tail.map { it.mapKpa }, 20.0, 180.0, palette.seriesBoost)
                        drawSeries(tail.map { it.coolantTempC }, 40.0, 110.0, palette.seriesCoolant)
                    }
                    if (maxRpmLabel != null) {
                        Text(
                            text = "Max $maxRpmLabel",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = cappedSp(8f, 1.1f),
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = palette.textDim.copy(alpha = 0.8f),
                            maxLines = 1,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Self-sizing live WHP & Torque estimation graph with dedicated non-truncating legend row.
 */
@Composable
internal fun TabletPowerTorqueCard(
    samples: List<LivePowerSample>,
    peakSummary: LivePowerPeakSummary,
    unitSystem: UnitSystem,
    palette: GaugeSkinPalette,
    onOpenDyno: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latest = samples.lastOrNull()
    val tqUnit = if (unitSystem == UnitSystem.METRIC) "Nm" else "lb-ft"
    val latestWhp = latest?.wheelHp?.roundToInt()?.toString() ?: "--"
    val latestTq = latest?.let {
        if (unitSystem == UnitSystem.METRIC) it.wheelTorqueNm else it.wheelTorqueFtLb
    }?.roundToInt()?.toString() ?: "--"
    val peakWhp = if (peakSummary.peakWheelHp > 0.0) peakSummary.peakWheelHp.roundToInt().toString() else "--"
    val peakTq = if (peakSummary.peakWheelTorqueNm > 0.0) {
        (if (unitSystem == UnitSystem.METRIC) peakSummary.peakWheelTorqueNm else peakSummary.peakWheelTorqueFtLb).roundToInt().toString()
    } else "--"

    Surface(
        color = palette.cardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = modifier
            .clickable(onClick = onOpenDyno)
            .testTag("tablet_power_graph_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "LIVE WHP & TORQUE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = cappedSp(9.5f, 1.12f),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    ),
                    color = palette.textMuted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "DYNO",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = cappedSp(8.5f, 1.12f),
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.redlineAccent,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GraphLegendDot("$latestWhp WHP · Pk $peakWhp", palette.redlineAccent, Modifier.weight(1f))
                GraphLegendDot("$latestTq $tqUnit · Pk $peakTq", palette.primaryAccent, Modifier.weight(1f))
            }

            if (samples.size < 2) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.recessedSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Tap for Virtual Dyno · Waiting for RPM + load…",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = cappedSp(10f, 1.12f)),
                        color = palette.textDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.recessedSurface),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                    ) {
                        val w = size.width
                        val h = size.height
                        for (i in 1..3) {
                            val y = h * (i / 4f)
                            drawLine(
                                color = palette.border.copy(alpha = 0.5f),
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 0.8.dp.toPx(),
                            )
                        }
                        val tail = samples.takeLast(48)
                        val maxHp = tail.maxOf { it.wheelHp }.coerceAtLeast(30.0) * 1.12
                        val maxTq = tail.maxOf {
                            if (unitSystem == UnitSystem.METRIC) it.wheelTorqueNm else it.wheelTorqueFtLb
                        }.coerceAtLeast(40.0) * 1.12

                        val hpPath = Path()
                        val hpFill = Path()
                        val tqPath = Path()
                        tail.forEachIndexed { i, pt ->
                            val x = (i.toFloat() / (tail.size - 1)) * w
                            val yHp = (h * (1.0 - (pt.wheelHp / maxHp).coerceIn(0.0, 1.0))).toFloat()
                            val tqVal = if (unitSystem == UnitSystem.METRIC) pt.wheelTorqueNm else pt.wheelTorqueFtLb
                            val yTq = (h * (1.0 - (tqVal / maxTq).coerceIn(0.0, 1.0))).toFloat()
                            if (i == 0) {
                                hpPath.moveTo(x, yHp)
                                hpFill.moveTo(x, h)
                                hpFill.lineTo(x, yHp)
                                tqPath.moveTo(x, yTq)
                            } else {
                                hpPath.lineTo(x, yHp)
                                hpFill.lineTo(x, yHp)
                                tqPath.lineTo(x, yTq)
                            }
                        }
                        hpFill.lineTo(w, h)
                        hpFill.close()

                        drawPath(
                            path = hpFill,
                            brush = Brush.verticalGradient(
                                colors = listOf(palette.redlineAccent.copy(alpha = 0.24f), Color.Transparent),
                            ),
                        )
                        drawPath(
                            path = hpPath,
                            color = palette.redlineAccent,
                            style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                        drawPath(
                            path = tqPath,
                            color = palette.primaryAccent,
                            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                    if (peakWhp != "--") {
                        Text(
                            text = "Peak $peakWhp WHP",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = cappedSp(8f, 1.1f),
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = palette.textDim.copy(alpha = 0.8f),
                            maxLines = 1,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact Fuel Economy & Live Status tile with zero-overflow readouts and live alert tags.
 */
@Composable
internal fun TabletFuelStatusCard(
    fuelEconomy: FuelEconomySnapshot,
    unitSystem: UnitSystem,
    alertCount: Int,
    dtcCount: Int,
    gForceBadge: String?,
    egtBadge: String?,
    acousticBadge: String?,
    palette: GaugeSkinPalette,
    onResetTrip: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenDtcs: () -> Unit = onOpenAlerts,
    modifier: Modifier = Modifier,
) {
    val (instVal, instUnit) = fuelEconomy.formatInstant(unitSystem)
    val (avgVal, avgUnit) = fuelEconomy.formatTripAvg(unitSystem)
    val flowVal = if (unitSystem == UnitSystem.METRIC) {
        fuelEconomy.fuelFlowLph?.let { String.format(Locale.US, "%.1f L/h", it) } ?: "-- L/h"
    } else {
        fuelEconomy.fuelFlowGph?.let { String.format(Locale.US, "%.2f g/h", it) } ?: "-- g/h"
    }
    val gradeColor = when {
        !fuelEconomy.hasValidSample -> palette.textDim
        fuelEconomy.efficiencyScore >= 75 -> palette.goodAccent
        fuelEconomy.efficiencyScore >= 50 -> palette.warningAccent
        else -> palette.redlineAccent
    }
    val gradeText = if (!fuelEconomy.hasValidSample) "ECO --" else "${fuelEconomy.grade.label} · ${fuelEconomy.efficiencyScore}"

    Surface(
        color = palette.cardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (alertCount > 0) 1.5.dp else 1.dp,
            color = if (alertCount > 0) palette.redlineAccent.copy(alpha = 0.8f) else palette.border,
        ),
        modifier = modifier.testTag("tablet_fuel_status_card"),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 9.dp, vertical = 6.dp),
        ) {
            val h = maxHeight.value
            val w = maxWidth.value
            val compact = h < 126f

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (w < 190f) "FUEL" else "FUEL & HEALTH",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = cappedSp(9.5f, 1.12f),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        ),
                        color = palette.textMuted,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = gradeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = cappedSp(9f, 1.12f),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = gradeColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    FuelMiniReadout("INSTANT", instVal, instUnit, palette.textPrimary, palette, Modifier.weight(1f))
                    FuelMiniReadout("TRIP AVG", avgVal, avgUnit, palette.secondaryAccent, palette, Modifier.weight(1f))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "FLOW $flowVal",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = cappedSp(8.5f, 1.1f),
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = palette.textDim,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (alertCount > 0 || dtcCount > 0) {
                        Text(
                            text = if (alertCount > 0) "$alertCount! · $dtcCount DTC" else "$dtcCount DTC",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = cappedSp(8.5f, 1.1f),
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.redlineAccent,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.alertSurface)
                                .clickable(onClick = if (dtcCount > 0) onOpenDtcs else onOpenAlerts)
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    } else if (fuelEconomy.hasValidSample) {
                        Text(
                            text = "RESET",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = cappedSp(8.5f, 1.1f),
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.primaryAccent,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onResetTrip)
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }

                if (!compact && (gForceBadge != null || egtBadge != null || acousticBadge != null)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        gForceBadge?.let { SmallSensorTag("G-G", it, palette.primaryAccent, palette, Modifier.weight(1f)) }
                        egtBadge?.let { SmallSensorTag("EGT", it, palette.warningAccent, palette, Modifier.weight(1f)) }
                        acousticBadge?.let { SmallSensorTag("MIC", it, palette.goodAccent, palette, Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FuelMiniReadout(
    label: String,
    value: String,
    unit: String,
    valueColor: Color,
    palette: GaugeSkinPalette,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.recessedSurface)
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        val w = maxWidth.value
        val unitShort = compactUnitLabel(unit, w)
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = cappedSp(8f, 1.1f),
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.textMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = cappedSp(if (w < 90f) 12.5f else 14.5f, 1.12f),
                    ),
                    color = valueColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = unitShort,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = cappedSp(8f, 1.1f)),
                    color = palette.textDim,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun SmallSensorTag(
    label: String,
    value: String,
    accent: Color,
    palette: GaugeSkinPalette,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(palette.recessedSurface)
            .padding(horizontal = 5.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = cappedSp(7.5f, 1.1f), fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = cappedSp(8f, 1.1f),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            ),
            color = palette.textPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Self-sizing pinned PID card supporting both DIGITAL_BAR and MINI_ARC tile styles
 * with capped font scaling and unit compaction so zero user-selected options truncate.
 */
@Composable
internal fun TabletPidTileCard(
    formatted: FormattedTelemetryValue,
    tileStyle: GaugeTileStyle,
    redlineFraction: Float?,
    palette: GaugeSkinPalette,
    onPromoteHero: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = when {
        formatted.isAlert -> palette.redlineAccent
        formatted.isWarning -> palette.warningAccent
        formatted.rawValue == null -> palette.textDim
        formatted.metric == TelemetryMetric.EFFICIENCY_SCORE && formatted.rawValue >= 75.0 -> palette.goodAccent
        else -> palette.primaryAccent
    }

    Surface(
        color = palette.cardSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (formatted.isAlert || formatted.isWarning) 1.3.dp else 1.dp,
            color = if (formatted.isAlert) {
                palette.redlineAccent.copy(alpha = 0.75f)
            } else if (formatted.isWarning) {
                palette.warningAccent.copy(alpha = 0.65f)
            } else {
                palette.border
            },
        ),
        modifier = modifier
            .clickable(onClick = onPromoteHero)
            .testTag("tablet_pid_tile_${formatted.metric.name.lowercase(Locale.US)}"),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val h = maxHeight.value
            val w = maxWidth.value
            val showMiniArc = tileStyle == GaugeTileStyle.MINI_ARC && h >= 66f && w >= 112f
            val showBar = !showMiniArc && h >= 44f
            val showPeak = formatted.peakValueText != null && h >= 64f && w >= 98f
            val unitText = compactUnitLabel(formatted.unitText, w)
            val longVal = formatted.valueText.length >= 5
            val labelSp = cappedSp(if (h < 54f || w < 96f) 8.2f else 9.2f, 1.12f)
            val valueBase = when {
                h < 44f || w < 78f -> 12f
                h < 62f || w < 104f || longVal -> 14.5f
                h >= 82f && w >= 128f -> 20f
                else -> 17.5f
            }
            val valueSp = cappedSp(valueBase, 1.12f)
            val unitSp = cappedSp(if (h < 54f || w < 96f) 8f else 9f, 1.12f)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (w < 100f) 6.dp else 8.dp, vertical = if (h < 50f) 2.5.dp else 5.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatted.metric.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = labelSp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = labelSp,
                        ),
                        color = palette.textMuted,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (showPeak) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "P:${formatted.peakValueText}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = cappedSp(7.8f, 1.1f),
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = palette.textDim,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                if (showMiniArc) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Canvas(
                            modifier = Modifier
                                .size((minOf(h - 24f, w * 0.36f)).coerceIn(28f, 48f).dp),
                        ) {
                            val stroke = 3.8.dp.toPx()
                            val d = size.minDimension - stroke
                            val tl = Offset(stroke / 2f, stroke / 2f)
                            drawArc(palette.trackColor, 135f, 270f, false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
                            if (redlineFraction != null && redlineFraction < 0.99f) {
                                drawArc(palette.redlineAccent.copy(alpha = 0.4f), 135f + 270f * redlineFraction, 270f * (1f - redlineFraction), false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
                            }
                            if (formatted.fraction > 0.01f) {
                                drawArc(accent, 135f, 270f * formatted.fraction, false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
                            }
                        }
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatted.valueText,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = valueSp,
                                    lineHeight = valueSp,
                                ),
                                color = if (formatted.rawValue == null) palette.textDim else palette.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Text(
                                text = unitText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = unitSp),
                                color = palette.textDim,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = formatted.valueText,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = valueSp,
                                lineHeight = valueSp,
                            ),
                            color = if (formatted.rawValue == null) palette.textDim else palette.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = unitText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = unitSp),
                            color = palette.textDim,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(bottom = 1.dp),
                        )
                    }
                }

                if (showBar) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(palette.trackColor),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(formatted.fraction.coerceIn(0f, 1f))
                                .clip(RoundedCornerShape(2.dp))
                                .background(accent),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TabletDockChip(
    label: String,
    icon: ImageVector,
    accent: Color,
    tight: Boolean,
    palette: GaugeSkinPalette,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = palette.cardSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (tight) 3.dp else 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "Open $label",
                tint = accent,
                modifier = Modifier.size(if (tight) 13.dp else 15.dp),
            )
            Spacer(modifier = Modifier.width(if (tight) 2.dp else 4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = cappedSp(if (tight) 9f else 10.5f, 1.12f),
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GraphLegendDot(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = cappedSp(8.5f, 1.12f),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            ),
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun TabletPidGrid(
    metrics: List<FormattedTelemetryValue>,
    columns: Int,
    tileStyle: GaugeTileStyle,
    maxRpm: Int,
    redlineRpm: Int,
    palette: GaugeSkinPalette,
    spacing: Dp,
    onPromoteHero: (TelemetryMetric) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeCols = columns.coerceAtLeast(1)
    val rows = metrics.chunked(safeCols)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(spacing),
            ) {
                rowItems.forEach { formatted ->
                    TabletPidTileCard(
                        formatted = formatted,
                        tileStyle = tileStyle,
                        redlineFraction = formatted.metric.redlineFraction(
                            maxRpmOverride = maxRpm,
                            redlineRpmOverride = redlineRpm,
                        ),
                        palette = palette,
                        onPromoteHero = { onPromoteHero(formatted.metric) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
                repeat(safeCols - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
