package com.example.openobd.ui.components

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.openobd.domain.display.TouchLockHoldState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Applies Android system-bar immersive full-screen mode, keep-screen-on flag,
 * and optional read-only show-over-lock-screen visibility (`setShowWhenLocked` API 27+).
 *
 * Security guarantee: NEVER calls `requestDismissKeyguard()` — device lock security
 * remains intact when showing telemetry over the lock screen.
 */
@Composable
fun DisplayWindowEffect(
    immersiveFullScreen: Boolean,
    keepScreenAwake: Boolean,
    showOverLockScreen: Boolean,
) {
    val context = LocalContext.current
    val activity = context as? Activity ?: return

    LaunchedEffect(immersiveFullScreen, keepScreenAwake, showOverLockScreen) {
        applyActivityDisplayFlags(activity, immersiveFullScreen, keepScreenAwake, showOverLockScreen)
    }

    DisposableEffect(activity) {
        onDispose {
            // Leave normal system bars visible when Activity composable tears down
            val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

fun applyActivityDisplayFlags(
    activity: Activity,
    immersiveFullScreen: Boolean,
    keepScreenAwake: Boolean,
    showOverLockScreen: Boolean,
) {
    val window = activity.window
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (immersiveFullScreen) {
        controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
    }

    if (keepScreenAwake) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        activity.setShowWhenLocked(showOverLockScreen)
    } else {
        @Suppress("DEPRECATION")
        if (showOverLockScreen) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
    }
}

/**
 * Full-screen touch guard preventing accidental taps, palm touches, or back-swipe exits
 * while driving, logging on track, or running dyno pulls. Uses a radial Hold-to-Unlock pill.
 */
@Composable
fun ScreenLockOverlay(
    holdDurationMs: Int,
    onUnlock: () -> Unit,
    onBlockedActionHint: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = true) { onBlockedActionHint() }

    val scope = rememberCoroutineScope()
    var holdState by remember(holdDurationMs) {
        mutableStateOf(TouchLockHoldState(requiredHoldMs = holdDurationMs.toLong()))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .border(2.5.dp, CrimsonRedline.copy(alpha = 0.65f))
            // Swallow every touch on the screen outside the Hold-to-Unlock pill
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val up = waitForUpOrCancellation()
                    if (up != null) onBlockedActionHint()
                }
            }
            .testTag("screen_lock_overlay"),
    ) {
        // Corner Hold-to-Unlock pill
        Surface(
            color = CarbonSurface.copy(alpha = 0.90f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(
                1.5.dp,
                if (holdState.isHolding) TelemetryEmerald else CrimsonRedline.copy(alpha = 0.85f),
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp)
                .pointerInput(holdDurationMs) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        holdState = TouchLockHoldState(requiredHoldMs = holdDurationMs.toLong()).onPressStart()
                        val ticker = scope.launch {
                            val stepMs = 30L
                            while (holdState.isHolding && !holdState.isUnlockedTriggered) {
                                delay(stepMs)
                                holdState = holdState.onTick(stepMs)
                                if (holdState.isUnlockedTriggered) {
                                    onUnlock()
                                    break
                                }
                            }
                        }
                        waitForUpOrCancellation()
                        ticker.cancel()
                        holdState = holdState.onPressEnd()
                    }
                }
                .testTag("screen_lock_hold_pill"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(color = Color.White.copy(alpha = 0.16f), style = Stroke(width = 3.dp.toPx()))
                        drawArc(
                            color = if (holdState.isHolding) TelemetryEmerald else AmberWarning,
                            startAngle = -90f,
                            sweepAngle = 360f * holdState.progress,
                            useCenter = false,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                    Icon(
                        imageVector = if (holdState.progress > 0.85f) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        contentDescription = "Screen locked — hold to unlock",
                        tint = if (holdState.isHolding) TelemetryEmerald else CrimsonRedline,
                        modifier = Modifier.size(14.dp),
                    )
                }
                val secLabel = String.format(java.util.Locale.US, "%.1fs", holdDurationMs / 1000f)
                Text(
                    text = if (holdState.isHolding) "HOLD… ${(holdState.progress * 100).toInt()}%" else "LOCKED · HOLD $secLabel TO UNLOCK",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                    ),
                    color = PureWhite,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * Compact floating corner controls visible ONLY while global Immersive Full-Screen mode
 * is active (and not touch-locked), so users can always exit full-screen or lock touches.
 */
@Composable
fun FloatingFullScreenExitPill(
    onLockTouch: () -> Unit,
    onExitFullScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = CarbonSurface.copy(alpha = 0.78f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
        modifier = modifier.testTag("floating_fullscreen_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                onClick = onLockTouch,
                color = CrimsonRedline.copy(alpha = 0.16f),
                shape = CircleShape,
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Lock touch screen",
                    tint = CrimsonRedline,
                    modifier = Modifier.padding(6.dp).size(15.dp),
                )
            }
            Spacer(Modifier.width(2.dp))
            Surface(
                onClick = onExitFullScreen,
                color = OfficialCyan.copy(alpha = 0.16f),
                shape = CircleShape,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FullscreenExit,
                        contentDescription = "Exit full-screen",
                        tint = OfficialCyan,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "EXIT FS",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        color = OfficialCyan,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
