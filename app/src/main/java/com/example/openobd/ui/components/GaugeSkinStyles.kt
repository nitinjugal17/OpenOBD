package com.example.openobd.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.dashboard.GaugeSkinTheme
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RedlineGlow
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class GaugeTextureStyle {
    CLEAN_RADIAL,
    CARBON_WEAVE,
    RETRO_RINGS,
    CYBER_SCANLINES,
}

@Immutable
data class GaugeSkinPalette(
    val theme: GaugeSkinTheme,
    val screenBg: Color,
    val cardSurface: Color,
    val recessedSurface: Color,
    val alertSurface: Color,
    val border: Color,
    val bezelHighlight: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val goodAccent: Color,
    val warningAccent: Color,
    val redlineAccent: Color,
    val redlineGlow: Color,
    val trackColor: Color,
    val tickColor: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val textDim: Color,
    val needleColor: Color,
    val needleCapOuter: Color,
    val needleCapInner: Color,
    val sweepNormal: List<Color>,
    val sweepBipolar: List<Color>,
    val economySweep: List<Color>,
    val seriesRpm: Color,
    val seriesBoost: Color,
    val seriesCoolant: Color,
    val shiftLow: Color,
    val shiftMid: Color,
    val shiftHigh: Color,
    val textureStyle: GaugeTextureStyle,
    val showAnalogNeedle: Boolean,
    val showNeonGlow: Boolean,
    val swatchColors: List<Color>,
)

fun GaugeSkinTheme.toPalette(): GaugeSkinPalette = when (this) {
    GaugeSkinTheme.MOTORSPORT -> GaugeSkinPalette(
        theme = this,
        screenBg = ObsidianBlack,
        cardSurface = CarbonSurface,
        recessedSurface = ElevatedPanel,
        alertSurface = CrimsonContainer.copy(alpha = 0.50f),
        border = HairlineDivider,
        bezelHighlight = ElevatedPanel,
        primaryAccent = CrimsonRedline,
        secondaryAccent = OfficialCyan,
        goodAccent = TelemetryEmerald,
        warningAccent = AmberWarning,
        redlineAccent = CrimsonRedline,
        redlineGlow = RedlineGlow,
        trackColor = HairlineDivider,
        tickColor = GunmetalDim,
        textPrimary = PureWhite,
        textSecondary = SteelSilver,
        textMuted = GunmetalMuted,
        textDim = GunmetalDim,
        needleColor = CrimsonRedline,
        needleCapOuter = SteelSilver,
        needleCapInner = CarbonSurface,
        sweepNormal = listOf(SteelSilver, AmberWarning, CrimsonRedline, RedlineGlow),
        sweepBipolar = listOf(OfficialCyan, TelemetryEmerald, CrimsonRedline, RedlineGlow),
        economySweep = listOf(CrimsonRedline, AmberWarning, TelemetryEmerald, OfficialCyan),
        seriesRpm = CrimsonRedline,
        seriesBoost = OfficialCyan,
        seriesCoolant = AmberWarning,
        shiftLow = TelemetryEmerald,
        shiftMid = AmberWarning,
        shiftHigh = RedlineGlow,
        textureStyle = GaugeTextureStyle.CLEAN_RADIAL,
        showAnalogNeedle = false,
        showNeonGlow = false,
        swatchColors = listOf(ObsidianBlack, CarbonSurface, CrimsonRedline),
    )

    GaugeSkinTheme.CARBON_FIBER -> GaugeSkinPalette(
        theme = this,
        screenBg = Color(0xFF07080A),
        cardSurface = Color(0xFF101216),
        recessedSurface = Color(0xFF1A1E24),
        alertSurface = Color(0xFF3E0E17).copy(alpha = 0.65f),
        border = Color(0xFF3A414C),
        bezelHighlight = Color(0xFF566070),
        primaryAccent = Color(0xFFFF2A44),
        secondaryAccent = Color(0xFFD5DBE3),
        goodAccent = Color(0xFF2EE59D),
        warningAccent = Color(0xFFFFB020),
        redlineAccent = Color(0xFFFF2A44),
        redlineGlow = Color(0xFFFF5268),
        trackColor = Color(0xFF252A33),
        tickColor = Color(0xFF7D8796),
        textPrimary = Color(0xFFF3F5F8),
        textSecondary = Color(0xFFD0D6DE),
        textMuted = Color(0xFF8C96A5),
        textDim = Color(0xFF5A6473),
        needleColor = Color(0xFFFF2A44),
        needleCapOuter = Color(0xFF8F98A8),
        needleCapInner = Color(0xFF181C22),
        sweepNormal = listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFFFF2A44), Color(0xFFFF5268)),
        sweepBipolar = listOf(Color(0xFF38BDF8), Color(0xFFE2E8F0), Color(0xFFFF2A44), Color(0xFFFF5268)),
        economySweep = listOf(Color(0xFFFF2A44), Color(0xFFFFB020), Color(0xFF2EE59D), Color(0xFFE2E8F0)),
        seriesRpm = Color(0xFFFF2A44),
        seriesBoost = Color(0xFFE2E8F0),
        seriesCoolant = Color(0xFFFFB020),
        shiftLow = Color(0xFFE2E8F0),
        shiftMid = Color(0xFFFFB020),
        shiftHigh = Color(0xFFFF2A44),
        textureStyle = GaugeTextureStyle.CARBON_WEAVE,
        showAnalogNeedle = false,
        showNeonGlow = false,
        swatchColors = listOf(Color(0xFF101216), Color(0xFF475569), Color(0xFFFF2A44)),
    )

    GaugeSkinTheme.RETRO_ANALOG -> GaugeSkinPalette(
        theme = this,
        screenBg = Color(0xFF110E0B),
        cardSurface = Color(0xFF1B1611),
        recessedSurface = Color(0xFF261F18),
        alertSurface = Color(0xFF4A1B0E).copy(alpha = 0.65f),
        border = Color(0xFF5B4A34),
        bezelHighlight = Color(0xFFB39463),
        primaryAccent = Color(0xFFE85D04),
        secondaryAccent = Color(0xFFFFB703),
        goodAccent = Color(0xFF95B46A),
        warningAccent = Color(0xFFFFB703),
        redlineAccent = Color(0xFFDC2F02),
        redlineGlow = Color(0xFFF48C06),
        trackColor = Color(0xFF352B20),
        tickColor = Color(0xFFD9C5A0),
        textPrimary = Color(0xFFF8EED8),
        textSecondary = Color(0xFFE2CFA9),
        textMuted = Color(0xFFB5A17E),
        textDim = Color(0xFF7B6B51),
        needleColor = Color(0xFFFF5A0A),
        needleCapOuter = Color(0xFFD0B482),
        needleCapInner = Color(0xFF2E241A),
        sweepNormal = listOf(Color(0xFFD9C5A0), Color(0xFFFFB703), Color(0xFFE85D04), Color(0xFFDC2F02)),
        sweepBipolar = listOf(Color(0xFF95B46A), Color(0xFFFFD166), Color(0xFFE85D04), Color(0xFFDC2F02)),
        economySweep = listOf(Color(0xFFDC2F02), Color(0xFFE85D04), Color(0xFFFFB703), Color(0xFF95B46A)),
        seriesRpm = Color(0xFFFF6B1A),
        seriesBoost = Color(0xFFF5E6C8),
        seriesCoolant = Color(0xFFFFB703),
        shiftLow = Color(0xFF95B46A),
        shiftMid = Color(0xFFFFB703),
        shiftHigh = Color(0xFFDC2F02),
        textureStyle = GaugeTextureStyle.RETRO_RINGS,
        showAnalogNeedle = true,
        showNeonGlow = false,
        swatchColors = listOf(Color(0xFF1B1611), Color(0xFFB39463), Color(0xFFE85D04)),
    )

    GaugeSkinTheme.NEON_CYBERPUNK -> GaugeSkinPalette(
        theme = this,
        screenBg = Color(0xFF060410),
        cardSurface = Color(0xFF0D0920),
        recessedSurface = Color(0xFF181138),
        alertSurface = Color(0xFF420A2F).copy(alpha = 0.72f),
        border = Color(0xFF3E2B7A),
        bezelHighlight = Color(0xFF00F5FF),
        primaryAccent = Color(0xFF00F5FF),
        secondaryAccent = Color(0xFFFF2E97),
        goodAccent = Color(0xFF39FF14),
        warningAccent = Color(0xFFFFE600),
        redlineAccent = Color(0xFFFF2E97),
        redlineGlow = Color(0xFFFF5EB3),
        trackColor = Color(0xFF1F1642),
        tickColor = Color(0xFF6B59A6),
        textPrimary = Color(0xFFF2FAFF),
        textSecondary = Color(0xFFC2E9FF),
        textMuted = Color(0xFF8C7CC4),
        textDim = Color(0xFF564887),
        needleColor = Color(0xFFFF2E97),
        needleCapOuter = Color(0xFF00F5FF),
        needleCapInner = Color(0xFF0D0920),
        sweepNormal = listOf(Color(0xFF00F5FF), Color(0xFF39FF14), Color(0xFFFF2E97), Color(0xFFFF5EB3)),
        sweepBipolar = listOf(Color(0xFF00F5FF), Color(0xFF7B2FFF), Color(0xFFFF2E97), Color(0xFFFF5EB3)),
        economySweep = listOf(Color(0xFFFF2E97), Color(0xFFFFE600), Color(0xFF00F5FF), Color(0xFF39FF14)),
        seriesRpm = Color(0xFFFF2E97),
        seriesBoost = Color(0xFF00F5FF),
        seriesCoolant = Color(0xFF39FF14),
        shiftLow = Color(0xFF00F5FF),
        shiftMid = Color(0xFF39FF14),
        shiftHigh = Color(0xFFFF2E97),
        textureStyle = GaugeTextureStyle.CYBER_SCANLINES,
        showAnalogNeedle = false,
        showNeonGlow = true,
        swatchColors = listOf(Color(0xFF0D0920), Color(0xFF00F5FF), Color(0xFFFF2E97)),
    )
}

val LocalGaugeSkin = staticCompositionLocalOf { GaugeSkinTheme.MOTORSPORT.toPalette() }

/**
 * Draws the skin-specific surface backdrop texture inside a gauge or telemetry card Canvas.
 */
fun DrawScope.drawSkinBackdrop(
    skin: GaugeSkinPalette,
    isAlert: Boolean = false,
    isWarning: Boolean = false,
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    when (skin.textureStyle) {
        GaugeTextureStyle.CLEAN_RADIAL -> {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        when {
                            isAlert -> skin.redlineAccent.copy(alpha = 0.22f)
                            isWarning -> skin.warningAccent.copy(alpha = 0.11f)
                            else -> skin.recessedSurface.copy(alpha = 0.50f)
                        },
                        skin.screenBg.copy(alpha = 0.90f),
                    ),
                    center = Offset(w / 2f, h / 2f),
                    radius = maxOf(w, h) * 0.72f,
                ),
            )
        }

        GaugeTextureStyle.CARBON_WEAVE -> {
            // Base deep graphite
            drawRect(color = skin.cardSurface)
            // Procedural 2x2 diagonal twill carbon-fiber weave pattern
            val cell = 9.dp.toPx()
            val half = cell / 2f
            val cols = (w / cell).toInt() + 2
            val rows = (h / cell).toInt() + 2
            val lightFiber = Color(0xFF232832).copy(alpha = 0.62f)
            val darkFiber = Color(0xFF080A0D).copy(alpha = 0.55f)
            val sheen = Color(0xFF475061).copy(alpha = 0.24f)

            for (row in 0..rows) {
                val y = row * cell
                val offsetShift = (row % 2) * half
                for (col in -1..cols) {
                    val x = col * cell + offsetShift
                    drawRect(
                        color = if ((row + col) % 2 == 0) lightFiber else darkFiber,
                        topLeft = Offset(x, y),
                        size = Size(half * 0.95f, cell * 0.95f),
                    )
                    if ((row + col) % 2 == 0) {
                        drawRect(
                            color = sheen,
                            topLeft = Offset(x, y),
                            size = Size(half * 0.95f, 1.5.dp.toPx()),
                        )
                    }
                }
            }
            // Subtle racing vignette + alert tint
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        when {
                            isAlert -> skin.redlineAccent.copy(alpha = 0.22f)
                            isWarning -> skin.warningAccent.copy(alpha = 0.12f)
                            else -> Color.Transparent
                        },
                        skin.screenBg.copy(alpha = 0.68f),
                    ),
                    center = Offset(w / 2f, h / 2f),
                    radius = maxOf(w, h) * 0.68f,
                ),
            )
        }

        GaugeTextureStyle.RETRO_RINGS -> {
            // Warm backlit vintage dial gradient
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        when {
                            isAlert -> skin.redlineAccent.copy(alpha = 0.26f)
                            isWarning -> skin.warningAccent.copy(alpha = 0.16f)
                            else -> Color(0xFF332619).copy(alpha = 0.72f)
                        },
                        skin.screenBg.copy(alpha = 0.96f),
                    ),
                    center = Offset(w / 2f, h * 0.48f),
                    radius = maxOf(w, h) * 0.68f,
                ),
            )
            // Concentric spun-metal dial grooves
            val center = Offset(w / 2f, h / 2f)
            val maxR = minOf(w, h) * 0.62f
            val step = 6.dp.toPx()
            var r = step * 2f
            while (r < maxR) {
                drawCircle(
                    color = skin.bezelHighlight.copy(alpha = 0.06f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 0.8.dp.toPx()),
                )
                r += step
            }
        }

        GaugeTextureStyle.CYBER_SCANLINES -> {
            // Deep indigo-violet core glow
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        when {
                            isAlert -> skin.secondaryAccent.copy(alpha = 0.28f)
                            else -> Color(0xFF1F124D).copy(alpha = 0.68f)
                        },
                        skin.screenBg.copy(alpha = 0.96f),
                    ),
                    center = Offset(w / 2f, h * 0.45f),
                    radius = maxOf(w, h) * 0.72f,
                ),
            )
            // Subtle horizontal CRT scanlines
            val lineGap = 4.dp.toPx()
            var y = 0f
            while (y < h) {
                drawLine(
                    color = skin.primaryAccent.copy(alpha = 0.055f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 0.8.dp.toPx(),
                )
                y += lineGap
            }
            // Faint vertical synthwave grid ticks
            val colGap = 28.dp.toPx()
            var x = colGap
            while (x < w) {
                drawLine(
                    color = skin.secondaryAccent.copy(alpha = 0.045f),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 0.8.dp.toPx(),
                )
                x += colGap
            }
        }
    }
}

/**
 * Draws a tapered vintage analog pointer needle with counterweight tail and spun metallic cap.
 */
fun DrawScope.drawAnalogNeedle(
    center: Offset,
    angleDegrees: Float,
    length: Float,
    tailLength: Float,
    baseWidth: Float,
    skin: GaugeSkinPalette,
) {
    val rad = angleDegrees * (PI / 180.0)
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    val perpX = -sinA
    val perpY = cosA

    val tip = Offset(center.x + cosA * length, center.y + sinA * length)
    val tail = Offset(center.x - cosA * tailLength, center.y - sinA * tailLength)
    val leftBase = Offset(center.x + perpX * (baseWidth / 2f), center.y + perpY * (baseWidth / 2f))
    val rightBase = Offset(center.x - perpX * (baseWidth / 2f), center.y - perpY * (baseWidth / 2f))

    // Subtle soft shadow underneath needle
    val shadowShift = Offset(1.5.dp.toPx(), 2.dp.toPx())
    val shadowPath = Path().apply {
        moveTo(tip.x + shadowShift.x, tip.y + shadowShift.y)
        lineTo(leftBase.x + shadowShift.x, leftBase.y + shadowShift.y)
        lineTo(tail.x + shadowShift.x, tail.y + shadowShift.y)
        lineTo(rightBase.x + shadowShift.x, rightBase.y + shadowShift.y)
        close()
    }
    drawPath(path = shadowPath, color = Color.Black.copy(alpha = 0.45f))

    // Tapered needle body
    val needlePath = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(leftBase.x, leftBase.y)
        lineTo(tail.x, tail.y)
        lineTo(rightBase.x, rightBase.y)
        close()
    }
    drawPath(path = needlePath, color = skin.needleColor)
    drawLine(
        color = skin.warningAccent.copy(alpha = 0.65f),
        start = center,
        end = tip,
        strokeWidth = 1.dp.toPx(),
        cap = StrokeCap.Round,
    )

    // Metallic hub cap
    drawCircle(color = skin.needleCapOuter, radius = baseWidth * 1.1f, center = center)
    drawCircle(color = skin.needleCapInner, radius = baseWidth * 0.68f, center = center)
    drawCircle(color = skin.bezelHighlight.copy(alpha = 0.65f), radius = baseWidth * 0.25f, center = center)
}
