package com.example.openobd.ui.gforce

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.openobd.domain.gforce.GForcePeakEnvelope
import com.example.openobd.domain.gforce.GForceRange
import com.example.openobd.domain.gforce.GForceSample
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
import kotlin.math.sin

/**
 * Motorsport G-G Friction Circle accelerometer gauge.
 * - Horizontal axis: Lateral G (left negative, right positive)
 * - Vertical axis: Longitudinal G (accel up positive, brake down negative)
 */
@Composable
fun GForceFrictionCircleCanvas(
    lateralG: Float,
    longitudinalG: Float,
    combinedG: Float,
    range: GForceRange,
    peaks: GForcePeakEnvelope,
    trail: List<GForceSample>,
    showPeakPolygon: Boolean,
    modifier: Modifier = Modifier,
) {
    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            color = GunmetalMuted.toArgb()
        }
    }
    val ringPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            color = GunmetalDim.toArgb()
        }
    }

    val desc = String.format(
        Locale.US,
        "G-force friction circle gauge. Lateral %.2f G, longitudinal %.2f G, combined %.2f G.",
        lateralG,
        longitudinalG,
        combinedG,
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics { contentDescription = desc },
    ) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val outerPadding = min(w, h) * 0.085f
        val maxRadius = (min(w, h) / 2f) - outerPadding
        val maxG = range.maxG

        fun gToOffset(lat: Float, lon: Float): Offset {
            val scale = maxRadius / maxG
            val dx = (lat.coerceIn(-maxG, maxG)) * scale
            // +longitudinalG (acceleration) plots UP; -longitudinalG (braking) plots DOWN
            val dy = -(lon.coerceIn(-maxG, maxG)) * scale
            return Offset(cx + dx, cy + dy)
        }

        // Carbon bezel outer ring & radial depth background
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    CarbonSurface,
                    ObsidianBlack,
                ),
                center = Offset(cx, cy),
                radius = maxRadius * 1.12f,
            ),
            radius = maxRadius * 1.04f,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = HairlineDivider,
            radius = maxRadius * 1.04f,
            center = Offset(cx, cy),
            style = Stroke(width = 3f),
        )

        // Outer quadrant danger halo when combined G exceeds 75% of selected range
        val intensity = (combinedG / maxG).coerceIn(0f, 1.2f)
        val puckColor = intensityColor(combinedG, maxG)
        if (intensity > 0.4f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        puckColor.copy(alpha = 0.09f * intensity.coerceAtMost(1f)),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = maxRadius * 1.02f,
                ),
                radius = maxRadius * 1.02f,
                center = Offset(cx, cy),
            )
        }

        // Concentric G-force scale rings
        val ringSteps = when (range) {
            GForceRange.STREET -> listOf(0.25f, 0.5f, 0.75f, 1.0f)
            GForceRange.SPORT -> listOf(0.5f, 1.0f, 1.5f)
            GForceRange.TRACK -> listOf(0.5f, 1.0f, 1.5f, 2.0f)
            GForceRange.EXTREME -> listOf(1.0f, 2.0f, 3.0f)
        }
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        ringPaint.textSize = (maxRadius * 0.088f).coerceIn(22f, 34f)
        ringSteps.forEachIndexed { idx, gVal ->
            val r = maxRadius * (gVal / maxG)
            val isOuter = idx == ringSteps.lastIndex
            drawCircle(
                color = if (isOuter) GunmetalDim.copy(alpha = 0.65f) else HairlineDivider.copy(alpha = 0.85f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(
                    width = if (isOuter) 2.5f else 1.5f,
                    pathEffect = if (isOuter) null else dashEffect,
                ),
            )
            // Subtle numeric ring label along upper-right 45° diagonal
            val angleRad = Math.toRadians(-45.0)
            val lx = cx + (r * cos(angleRad)).toFloat() + 6f
            val ly = cy + (r * sin(angleRad)).toFloat() - 6f
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, if (gVal % 1f == 0f) "%.0fG" else "%.2gG", gVal),
                lx,
                ly,
                ringPaint,
            )
        }

        // 45° diagonal guide rays (trail braking / power exit sectors)
        val diagStroke = 1f
        for (deg in listOf(45.0, 135.0, 225.0, 315.0)) {
            val rad = Math.toRadians(deg)
            val end = Offset(
                cx + (maxRadius * cos(rad)).toFloat(),
                cy + (maxRadius * sin(rad)).toFloat(),
            )
            drawLine(
                color = HairlineDivider.copy(alpha = 0.45f),
                start = Offset(cx, cy),
                end = end,
                strokeWidth = diagStroke,
            )
        }

        // Main cardinal crosshairs
        drawLine(
            color = GunmetalDim.copy(alpha = 0.55f),
            start = Offset(cx - maxRadius, cy),
            end = Offset(cx + maxRadius, cy),
            strokeWidth = 2f,
        )
        drawLine(
            color = GunmetalDim.copy(alpha = 0.55f),
            start = Offset(cx, cy - maxRadius),
            end = Offset(cx, cy + maxRadius),
            strokeWidth = 2f,
        )

        // Outer compass ticks every 15°
        for (deg in 0 until 360 step 15) {
            val rad = Math.toRadians(deg.toDouble())
            val major = deg % 45 == 0
            val rInner = maxRadius * (if (major) 0.94f else 0.97f)
            drawLine(
                color = if (major) GunmetalMuted.copy(alpha = 0.7f) else HairlineDivider,
                start = Offset(cx + (rInner * cos(rad)).toFloat(), cy + (rInner * sin(rad)).toFloat()),
                end = Offset(cx + (maxRadius * cos(rad)).toFloat(), cy + (maxRadius * sin(rad)).toFloat()),
                strokeWidth = if (major) 2.5f else 1.5f,
            )
        }

        // 4-quadrant Peak Envelope Polygon (shows traction circle explored so far)
        val hasPeak = peaks.maxCombinedG > 0.05f
        if (showPeakPolygon && hasPeak) {
            val top = gToOffset(0f, peaks.maxAccelG)
            val right = gToOffset(peaks.maxRightG, 0f)
            val bottom = gToOffset(0f, -peaks.maxBrakeG)
            val left = gToOffset(-peaks.maxLeftG, 0f)

            val envelopePath = Path().apply {
                moveTo(top.x, top.y)
                lineTo(right.x, right.y)
                lineTo(bottom.x, bottom.y)
                lineTo(left.x, left.y)
                close()
            }
            drawPath(
                path = envelopePath,
                color = OfficialCyan.copy(alpha = 0.11f),
            )
            drawPath(
                path = envelopePath,
                color = OfficialCyan.copy(alpha = 0.55f),
                style = Stroke(width = 2.5f),
            )

            // Peak hold ticks on each axis
            listOf(top to TelemetryEmerald, bottom to CrimsonRedline, left to OfficialCyan, right to OfficialCyan).forEach { (pt, col) ->
                drawCircle(color = col.copy(alpha = 0.9f), radius = 5f, center = pt)
            }

            // Peak combined G ghost marker
            val peakComboPt = gToOffset(peaks.peakLatAtMaxCombined, peaks.peakLongAtMaxCombined)
            drawCircle(
                color = AmberWarning.copy(alpha = 0.85f),
                radius = 9f,
                center = peakComboPt,
                style = Stroke(width = 2.5f),
            )
        }

        // Breadcrumb motion trail (fading color-coded segments)
        if (trail.size >= 2) {
            val count = trail.size
            for (i in 1 until count) {
                val p0 = trail[i - 1]
                val p1 = trail[i]
                val ageFraction = i.toFloat() / (count - 1).toFloat()
                val segColor = intensityColor(p1.combinedG, maxG).copy(
                    alpha = (0.08f + ageFraction * 0.72f).coerceIn(0f, 0.85f),
                )
                drawLine(
                    color = segColor,
                    start = gToOffset(p0.lateralG, p0.longitudinalG),
                    end = gToOffset(p1.lateralG, p1.longitudinalG),
                    strokeWidth = 2.5f + ageFraction * 5f,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Vector tether from center origin to live puck
        val puckPt = gToOffset(lateralG, longitudinalG)
        drawLine(
            color = puckColor.copy(alpha = 0.75f),
            start = Offset(cx, cy),
            end = puckPt,
            strokeWidth = 4f,
            cap = StrokeCap.Round,
        )

        // Subtle origin crosshair dot
        drawCircle(color = GunmetalMuted, radius = 4f, center = Offset(cx, cy))

        // Live glowing G-force puck
        val puckRadius = (maxRadius * 0.075f).coerceIn(14f, 24f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(puckColor.copy(alpha = 0.55f), Color.Transparent),
                center = puckPt,
                radius = puckRadius * 2.5f,
            ),
            radius = puckRadius * 2.5f,
            center = puckPt,
        )
        drawCircle(
            color = puckColor,
            radius = puckRadius,
            center = puckPt,
        )
        drawCircle(
            color = PureWhite,
            radius = puckRadius * 0.42f,
            center = puckPt,
        )

        // Cardinal directional labels positioned cleanly on outer bezel
        labelPaint.textSize = (min(w, h) * 0.036f).coerceIn(24f, 38f)
        val topLabelY = (cy - maxRadius - outerPadding * 0.25f).coerceAtLeast(labelPaint.textSize + 4f)
        val bottomLabelY = (cy + maxRadius + outerPadding * 0.62f).coerceAtMost(h - 6f)
        val sideOffset = outerPadding * 0.45f

        labelPaint.color = TelemetryEmerald.toArgb()
        drawContext.canvas.nativeCanvas.drawText("ACCEL", cx, topLabelY, labelPaint)

        labelPaint.color = RedlineGlow.toArgb()
        drawContext.canvas.nativeCanvas.drawText("BRAKE", cx, bottomLabelY, labelPaint)

        labelPaint.color = OfficialCyan.toArgb()
        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(-90f, (cx - maxRadius - sideOffset).coerceAtLeast(labelPaint.textSize), cy)
        drawContext.canvas.nativeCanvas.drawText(
            "LEFT",
            (cx - maxRadius - sideOffset).coerceAtLeast(labelPaint.textSize),
            cy + labelPaint.textSize * 0.35f,
            labelPaint,
        )
        drawContext.canvas.nativeCanvas.restore()

        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(90f, (cx + maxRadius + sideOffset).coerceAtMost(w - labelPaint.textSize), cy)
        drawContext.canvas.nativeCanvas.drawText(
            "RIGHT",
            (cx + maxRadius + sideOffset).coerceAtMost(w - labelPaint.textSize),
            cy + labelPaint.textSize * 0.35f,
            labelPaint,
        )
        drawContext.canvas.nativeCanvas.restore()
    }
}

internal fun intensityColor(g: Float, maxG: Float): Color {
    val ratio = (g / maxG.coerceAtLeast(0.5f)).coerceIn(0f, 1f)
    return when {
        ratio < 0.35f -> lerp(OfficialCyan, TelemetryEmerald, ratio / 0.35f)
        ratio < 0.70f -> lerp(TelemetryEmerald, AmberWarning, (ratio - 0.35f) / 0.35f)
        else -> lerp(AmberWarning, CrimsonRedline, (ratio - 0.70f) / 0.30f)
    }
}
