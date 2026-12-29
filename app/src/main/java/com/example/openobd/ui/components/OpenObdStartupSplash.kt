package com.example.openobd.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.openobd.domain.security.AppBrand
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

private val SaffronColor = Color(0xFFFF9933)
private val IndiaWhite = Color(0xFFFFFFFF)
private val IndiaGreen = Color(0xFF138808)
private val AshokaNavy = Color(0xFF000080)

/**
 * Vector Indian Tricolor Heart logo (Saffron / White / India Green + Ashoka Chakra center dot).
 */
@Composable
fun TricolorHeartLogo(
    size: Dp = 28.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val heart = Path().apply {
            moveTo(w * 0.50f, h * 0.90f)
            cubicTo(w * 0.12f, h * 0.65f, w * 0.02f, h * 0.34f, w * 0.21f, h * 0.16f)
            cubicTo(w * 0.35f, h * 0.03f, w * 0.47f, h * 0.15f, w * 0.50f, h * 0.27f)
            cubicTo(w * 0.53f, h * 0.15f, w * 0.65f, h * 0.03f, w * 0.79f, h * 0.16f)
            cubicTo(w * 0.98f, h * 0.34f, w * 0.88f, h * 0.65f, w * 0.50f, h * 0.90f)
            close()
        }
        clipPath(heart) {
            drawRect(SaffronColor, size = Size(w, h / 3f + 0.5f))
            drawRect(IndiaWhite, topLeft = Offset(0f, h / 3f), size = Size(w, h / 3f + 0.5f))
            drawRect(IndiaGreen, topLeft = Offset(0f, h * 2f / 3f), size = Size(w, h / 3f + 1f))
            drawCircle(
                color = AshokaNavy,
                radius = w * 0.095f,
                center = Offset(w * 0.50f, h * 0.50f),
            )
            drawCircle(
                color = AshokaNavy,
                radius = w * 0.055f,
                center = Offset(w * 0.50f, h * 0.50f),
                style = Stroke(width = w * 0.022f),
            )
        }
        drawPath(
            path = heart,
            color = Color(0x55FFFFFF),
            style = Stroke(width = w * 0.035f),
        )
    }
}

/**
 * Crisp vector Indian National Flag (Tiranga) in 3:2 proportion with a true 24-spoke Ashoka Chakra.
 */
@Composable
fun BharatFlagLogo(
    width: Dp = 48.dp,
    height: Dp = 32.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(4.dp)),
    ) {
        val w = size.width
        val h = size.height
        val stripeH = h / 3f
        drawRect(SaffronColor, topLeft = Offset.Zero, size = Size(w, stripeH + 0.5f))
        drawRect(IndiaWhite, topLeft = Offset(0f, stripeH), size = Size(w, stripeH + 0.5f))
        drawRect(IndiaGreen, topLeft = Offset(0f, stripeH * 2f), size = Size(w, stripeH + 1f))

        // True 24-spoke Ashoka Chakra centered in the white stripe
        val center = Offset(w / 2f, h / 2f)
        val radius = stripeH * 0.39f
        val ringStroke = (radius * 0.14f).coerceAtLeast(1f)
        drawCircle(
            color = AshokaNavy,
            radius = radius,
            center = center,
            style = Stroke(width = ringStroke),
        )
        drawCircle(
            color = AshokaNavy,
            radius = radius * 0.18f,
            center = center,
        )
        val spokeStroke = (radius * 0.065f).coerceAtLeast(0.75f)
        for (i in 0 until 24) {
            val angleRad = Math.toRadians(i * 15.0)
            val end = Offset(
                x = center.x + (cos(angleRad) * (radius - ringStroke * 0.35f)).toFloat(),
                y = center.y + (sin(angleRad) * (radius - ringStroke * 0.35f)).toFloat(),
            )
            drawLine(
                color = AshokaNavy,
                start = center,
                end = end,
                strokeWidth = spokeStroke,
                cap = StrokeCap.Round,
            )
        }

        // Subtle crisp outline so white stripe stays distinct on dark obsidian surfaces
        drawRoundRect(
            color = Color(0x44FFFFFF),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

/**
 * Prominent branded startup splash displayed on every cold app opening, showcasing the
 * **OpenOBD AI** emblem, tricolor **Made with love [heart logo] in [Bharat Flag] Bharat** hero
 * badge, animated tricolor loading bar, and developer signature. Tap anywhere to skip.
 */
@Composable
fun OpenObdStartupSplash(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val logoScale = remember { Animatable(0.84f) }
    val contentAlpha = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        logoScale.animateTo(1f, animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        contentAlpha.animateTo(1f, animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        progress.animateTo(1f, animationSpec = tween(durationMillis = 1950, easing = LinearEasing))
        delay(120L)
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = 360)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0xFF1F140A), // subtle warm saffron tint top
                            0.24f to ObsidianBlack,
                            0.74f to ObsidianBlack,
                            1.00f to Color(0xFF071A0B), // subtle India green tint bottom
                        ),
                    ),
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("startup_bharat_splash"),
        ) {
            // Subtle top & bottom tricolor accent ribbons
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .align(Alignment.TopCenter)
                    .background(Brush.horizontalGradient(listOf(SaffronColor, IndiaWhite, IndiaGreen))),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .graphicsLayer { alpha = contentAlpha.value },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // High-resolution OpenOBD AI Emblem
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(listOf(OfficialCyan, Color(0xFF10D88A))),
                    ),
                    color = ObsidianBlack,
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .size(112.dp)
                        .graphicsLayer {
                            scaleX = logoScale.value
                            scaleY = logoScale.value
                        },
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.openobd_logo_hd),
                        contentDescription = AppBrand.APP_NAME,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(28.dp)),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "OPENOBD AI",
                        style = MaterialTheme.typography.displaySmall,
                        color = PureWhite,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = AppBrand.APP_TAGLINE,
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                        textAlign = TextAlign.Center,
                    )
                }

                // Tricolor animated loading bar
                Box(
                    modifier = Modifier
                        .widthIn(max = 260.dp)
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF1B2433)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Brush.horizontalGradient(listOf(SaffronColor, IndiaWhite, IndiaGreen))),
                    )
                }

                Spacer(Modifier.height(6.dp))

                // Prominent "Made with [Love Logo] in [Bharat Flag Logo] Bharat" Hero Badge
                Surface(
                    color = Color(0xCC0D131D),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        width = 1.5.dp,
                        brush = Brush.horizontalGradient(listOf(SaffronColor, IndiaWhite.copy(alpha = 0.85f), IndiaGreen)),
                    ),
                    modifier = Modifier.testTag("startup_made_with_love_bharat_badge"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Made with",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = SaffronColor,
                            )
                            TricolorHeartLogo(size = 28.dp)
                            Text(
                                text = "in",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = IndiaWhite,
                            )
                            BharatFlagLogo(width = 48.dp, height = 32.dp)
                        }
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = SaffronColor, fontWeight = FontWeight.Black)) { append("BH") }
                                withStyle(SpanStyle(color = IndiaWhite, fontWeight = FontWeight.Black)) { append("AR") }
                                withStyle(SpanStyle(color = IndiaGreen, fontWeight = FontWeight.Black)) { append("AT") }
                            },
                            fontSize = 22.sp,
                            letterSpacing = 5.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            // Bottom developer signature & version + skip cue
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 26.dp, start = 24.dp, end = 24.dp)
                    .graphicsLayer { alpha = contentAlpha.value },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "By ${BuildConfig.APP_DEVELOPER_SIGNATURE}",
                    style = MaterialTheme.typography.labelMedium,
                    color = SteelSilver,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "v${BuildConfig.VERSION_NAME} · Initializing Diagnostics · Tap to skip",
                    style = MaterialTheme.typography.labelSmall,
                    color = GunmetalMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
