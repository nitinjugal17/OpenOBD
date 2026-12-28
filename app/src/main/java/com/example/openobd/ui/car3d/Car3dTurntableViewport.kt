package com.example.openobd.ui.car3d

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.openobd.domain.acoustics.AcousticZone
import com.example.openobd.domain.acoustics.ZoneSeverity
import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.car3d.Car3dProjectionMath
import com.example.openobd.domain.car3d.Car3dSceneSnapshot
import com.example.openobd.domain.car3d.Car3dTurntableEngine
import com.example.openobd.domain.car3d.DetailLod
import com.example.openobd.domain.car3d.ElectricalTopologySnapshot
import com.example.openobd.domain.car3d.EngineGeometrySpec
import com.example.openobd.domain.car3d.PanZoomState
import com.example.openobd.domain.car3d.PinDisplayMode
import com.example.openobd.domain.car3d.ProjectedPin
import com.example.openobd.domain.car3d.TurntableAngleFrame
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RedlineGlow
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val TURNTABLE_BG = Color(0xFF0B0E14)
private const val IMG_ASPECT = 16f / 9f

private fun drawableForFrame(frame: TurntableAngleFrame): Int = when (frame) {
    TurntableAngleFrame.FRONT_0 -> R.drawable.car_tt_000
    TurntableAngleFrame.FRONT_RIGHT_45 -> R.drawable.car_studio_3d_xray
    TurntableAngleFrame.RIGHT_SIDE_90 -> R.drawable.car_tt_090
    TurntableAngleFrame.REAR_RIGHT_135 -> R.drawable.car_tt_135
    TurntableAngleFrame.REAR_180 -> R.drawable.car_tt_180
    TurntableAngleFrame.REAR_LEFT_225 -> R.drawable.car_tt_225
    TurntableAngleFrame.LEFT_SIDE_270 -> R.drawable.car_tt_270
    TurntableAngleFrame.FRONT_LEFT_315 -> R.drawable.car_tt_315
}

/**
 * Photorealistic 360° real-car turntable X-ray viewport combining:
 * - 8 seamless studio cutaway angles (Front/45°/Right/135°/Rear/225°/Left/315°) + Top-Down view
 * - Cosine-eased dual-frame blending & drag-to-orbit rotation
 * - Focal-point pinch zoom (`1.0×` → `4.0×`) + double-tap smart focus onto any car part
 * - 3-tier semantic LOD (`Overview` / `Subsystems` / `Micro-Detail` wire gauges, fuses, ECU IDs & PIDs)
 * - Pixel-locked live thermal, cooling, charging, headlight, dome-light, A/C, media, harness & sonar overlays
 */
@Composable
fun Car3dTurntableViewport(
    scene: Car3dSceneSnapshot,
    engineSpec: EngineGeometrySpec,
    topology: ElectricalTopologySnapshot,
    selectedPartId: Car3dPartId?,
    yawDeg: Float,
    isTopDown: Boolean,
    autoOrbit: Boolean,
    showCables: Boolean,
    showNoise: Boolean,
    pinMode: PinDisplayMode,
    focusRequestToken: Int,
    onYawChange: (Float) -> Unit,
    onSelectPart: (Car3dPartId) -> Unit,
    onExitTopDown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 46.dp.toPx() }
    val minPinDx = with(density) { 116.dp.toPx() }
    val minPinDy = with(density) { 50.dp.toPx() }
    val edgePadX = with(density) { 64.dp.toPx() }
    val edgePadY = with(density) { 38.dp.toPx() }

    var panZoom by remember { mutableStateOf(PanZoomState()) }
    val lastPinsRef = remember { java.util.concurrent.atomic.AtomicReference<List<ProjectedPin>>(emptyList()) }
    var animPhase by remember { mutableFloatStateOf(0f) }
    var viewportW by remember { mutableFloatStateOf(1f) }
    var viewportH by remember { mutableFloatStateOf(1f) }

    val rpm = (scene.rpm ?: 0.0).toFloat()
    val pwr = scene.powerBreakdown
    val shouldAnimate = autoOrbit || rpm > 100f || pwr.hasLiveVehicle || scene.isNoiseMappingOn || scene.isSimulatingNoise
    val latestYawDeg by rememberUpdatedState(yawDeg)
    val latestPanZoom by rememberUpdatedState(panZoom)
    val latestOnYawChange by rememberUpdatedState(onYawChange)
    val latestOnSelectPart by rememberUpdatedState(onSelectPart)
    val latestOnExitTopDown by rememberUpdatedState(onExitTopDown)

    LaunchedEffect(shouldAnimate, autoOrbit) {
        if (!shouldAnimate) return@LaunchedEffect
        var prevNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (prevNanos == 0L) {
                    prevNanos = nanos
                    return@withFrameNanos
                }
                val dt = ((nanos - prevNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                prevNanos = nanos
                animPhase += dt
                if (autoOrbit && !isTopDown) {
                    latestOnYawChange(Car3dTurntableEngine.normalizeYaw360(latestYawDeg + dt * 22f))
                }
            }
        }
    }

    // Smooth focus zoom when requested via Guide / Hub / double-tap
    LaunchedEffect(focusRequestToken) {
        if (focusRequestToken <= 0) return@LaunchedEffect
        val targetId = selectedPartId ?: return@LaunchedEffect
        val spec = Car3dTurntableEngine.optimalFocusFor(targetId)
        val anchor = Car3dTurntableEngine.projectAnchorForYaw(targetId, spec.yawDeg, isTopDown = spec.isTopDown)
        val viewAspect = if (viewportH > 1f) viewportW / viewportH else IMG_ASPECT
        val imgW = if (viewAspect > IMG_ASPECT) viewportH * IMG_ASPECT else viewportW
        val imgH = if (viewAspect > IMG_ASPECT) viewportH else viewportW / IMG_ASPECT
        val imgLeft = (viewportW - imgW) * 0.5f
        val imgTop = (viewportH - imgH) * 0.5f
        val destPan = Car3dTurntableEngine.panToCenterAnchor(anchor.normX, anchor.normY, spec.zoom, imgLeft, imgTop, imgW, imgH, viewportW, viewportH)
        val startPan = panZoom
        val startNs = System.nanoTime()
        while (true) {
            val t = (((System.nanoTime() - startNs) / 1_000_000.0) / 280.0).toFloat().coerceIn(0f, 1f)
            val eased = 1f - (1f - t) * (1f - t)
            panZoom = PanZoomState(
                zoom = startPan.zoom + (destPan.zoom - startPan.zoom) * eased,
                panX = startPan.panX + (destPan.panX - startPan.panX) * eased,
                panY = startPan.panY + (destPan.panY - startPan.panY) * eased,
            )
            if (t >= 1f) break
            withFrameNanos { }
        }
    }

    val lod = DetailLod.fromZoom(panZoom.zoom)
    val blend = remember(yawDeg) { Car3dTurntableEngine.resolveBlend(yawDeg) }

    Box(
        modifier = modifier
            .background(TURNTABLE_BG)
            .clipToBounds()
            .onSizeChanged { sz ->
                if (sz.width > 1 && sz.height > 1) {
                    viewportW = sz.width.toFloat()
                    viewportH = sz.height.toFloat()
                }
            }
            .pointerInput(isTopDown) {
                detectTransformGestures { centroid, pan, zoomChange, _ ->
                    val isPinch = abs(zoomChange - 1f) > 0.015f
                    val curPz = latestPanZoom
                    if (isPinch || curPz.zoom > 1.05f) {
                        // Zoom/pan smoothly around pinch centroid without restarting gesture handler
                        panZoom = Car3dTurntableEngine.applyFocalZoom(
                            current = curPz,
                            zoomFactor = zoomChange,
                            panDx = if (curPz.zoom > 1.05f || isPinch) pan.x else 0f,
                            panDy = if (curPz.zoom > 1.05f || isPinch) pan.y else 0f,
                            focalX = centroid.x,
                            focalY = centroid.y,
                            viewW = size.width.toFloat(),
                            viewH = size.height.toFloat(),
                        )
                    } else if (abs(pan.x) > 0.5f) {
                        // Horizontal drag at 1.0× spins the real 360° turntable!
                        if (isTopDown) {
                            latestOnExitTopDown()
                        } else {
                            latestOnYawChange(Car3dTurntableEngine.normalizeYaw360(latestYawDeg - pan.x * 0.28f))
                        }
                    }
                }
            }
            .pointerInput(hitRadiusPx, isTopDown) {
                detectTapGestures(
                    onTap = { pos ->
                        val hit = Car3dProjectionMath.hitTestPin(pos.x, pos.y, lastPinsRef.get(), hitRadiusPx)
                        if (hit != null) latestOnSelectPart(hit)
                    },
                    onDoubleTap = { pos ->
                        val curPz = latestPanZoom
                        val hit = Car3dProjectionMath.hitTestPin(pos.x, pos.y, lastPinsRef.get(), hitRadiusPx)
                        if (hit != null) {
                            latestOnSelectPart(hit)
                            val anchor = Car3dTurntableEngine.projectAnchorForYaw(hit, latestYawDeg, isTopDown = isTopDown)
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val va = if (h > 1f) w / h else IMG_ASPECT
                            val iw = if (va > IMG_ASPECT) h * IMG_ASPECT else w
                            val ih = if (va > IMG_ASPECT) h else w / IMG_ASPECT
                            panZoom = Car3dTurntableEngine.panToCenterAnchor(
                                anchor.normX, anchor.normY,
                                targetZoom = if (curPz.zoom < 1.9f) 2.25f else 1f,
                                imgLeft = (w - iw) * 0.5f, imgTop = (h - ih) * 0.5f,
                                imgW = iw, imgH = ih, viewW = w, viewH = h,
                            )
                        } else if (curPz.zoom > 1.1f) {
                            panZoom = PanZoomState()
                        } else {
                            panZoom = Car3dTurntableEngine.applyFocalZoom(
                                current = curPz, zoomFactor = 2.15f, panDx = 0f, panDy = 0f,
                                focalX = pos.x, focalY = pos.y,
                                viewW = size.width.toFloat(), viewH = size.height.toFloat(),
                            )
                        }
                    },
                )
            }
            .testTag("car3d_turntable_viewport"),
    ) {

        // Layer 1: Photorealistic studio cutaway render(s) with smooth cosine cross-fade
        if (isTopDown) {
            Image(
                painter = painterResource(id = R.drawable.car_tt_top),
                contentDescription = "Top-down photorealistic X-ray cutaway of vehicle",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = panZoom.zoom
                        scaleY = panZoom.zoom
                        translationX = panZoom.panX
                        translationY = panZoom.panY
                    },
            )
        } else {
            // Subtle micro-tilt gives continuous parallax feel between 45° keyframes
            val deltaDeg = (blend.normalizedYawDeg - blend.primary.yawDeg).let {
                when {
                    it > 180f -> it - 360f
                    it < -180f -> it + 360f
                    else -> it
                }
            }
            Image(
                painter = painterResource(id = drawableForFrame(blend.primary)),
                contentDescription = "360° photorealistic cutaway render of vehicle",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = panZoom.zoom
                        scaleY = panZoom.zoom
                        translationX = panZoom.panX
                        translationY = panZoom.panY
                        rotationY = (-deltaDeg * 0.09f).coerceIn(-2.5f, 2.5f)
                        cameraDistance = 18f * density.density
                        alpha = 1f
                    },
            )
            if (blend.secondaryWeight > 0.03f) {
                Image(
                    painter = painterResource(id = drawableForFrame(blend.secondary)),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = panZoom.zoom
                            scaleY = panZoom.zoom
                            translationX = panZoom.panX
                            translationY = panZoom.panY
                            rotationY = (deltaDeg * 0.06f).coerceIn(-2f, 2f)
                            cameraDistance = 18f * density.density
                            alpha = blend.secondaryWeight
                        },
                )
            }
        }

        // Layer 2: Live pixel-locked thermal, electrical, acoustic & semantic-LOD callout overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 4f || h <= 4f) return@Canvas

            val viewAspect = w / h
            val imgW = if (viewAspect > IMG_ASPECT) h * IMG_ASPECT else w
            val imgH = if (viewAspect > IMG_ASPECT) h else w / IMG_ASPECT
            val imgLeft = (w - imgW) * 0.5f
            val imgTop = (h - imgH) * 0.5f

            fun mapPartPt(partId: Car3dPartId): Pair<Offset, com.example.openobd.domain.car3d.TurntableAnchor2d> {
                val anch = Car3dTurntableEngine.projectAnchorForYaw(partId, yawDeg, isTopDown = isTopDown)
                val baseX = imgLeft + anch.normX * imgW
                val baseY = imgTop + anch.normY * imgH
                val cx = w * 0.5f
                val cy = h * 0.5f
                return Offset(
                    cx + (baseX - cx) * panZoom.zoom + panZoom.panX,
                    cy + (baseY - cy) * panZoom.zoom + panZoom.panY,
                ) to anch
            }

            // 1. Live thermal / accessory / charging / cooling glow overlays locked to current yaw
            if (pwr.hasLiveVehicle) {
                val (engPt, engAnch) = mapPartPt(Car3dPartId.ENGINE_BLOCK)
                if (rpm > 100f && engAnch.isVisible) {
                    val pulse = 0.20f + 0.12f * sin(animPhase * (rpm / 220f).coerceIn(2f, 16f))
                    val r = min(imgW, imgH) * 0.095f * panZoom.zoom
                    drawCircle(Brush.radialGradient(listOf(AmberWarning.copy(alpha = pulse), Color.Transparent), engPt, r), r, engPt)
                }
                val (exhPt, exhAnch) = mapPartPt(Car3dPartId.EXHAUST_CAT_DPF)
                if (rpm > 150f && exhAnch.isVisible) {
                    val egtC = scene.egtTempC ?: 300.0
                    val exhCol = if (egtC >= 700.0) RedlineGlow else AmberWarning
                    val r = min(imgW, imgH) * 0.075f * panZoom.zoom
                    val alpha = ((egtC - 180.0) / 600.0).coerceIn(0.10, 0.36).toFloat()
                    drawCircle(Brush.radialGradient(listOf(exhCol.copy(alpha = alpha), Color.Transparent), exhPt, r), r, exhPt)
                }
                if (pwr.resolvedInteriorLightsOn) {
                    val (dPt, _) = mapPartPt(Car3dPartId.INTERIOR_LIGHTING)
                    val r = min(imgW, imgH) * 0.10f * panZoom.zoom
                    drawCircle(Brush.radialGradient(listOf(Color(0xAAFFE9A8), AmberWarning.copy(alpha = 0.25f), Color.Transparent), dPt, r), r, dPt)
                }
                if (pwr.resolvedAcOn) {
                    val (aPt, aAnch) = mapPartPt(Car3dPartId.AC_CLIMATE_UNIT)
                    if (aAnch.isVisible) {
                        val r = min(imgW, imgH) * 0.068f * panZoom.zoom
                        val pulse = 0.18f + 0.10f * sin(animPhase * 3.8f)
                        drawCircle(Brush.radialGradient(listOf(OfficialCyan.copy(alpha = pulse + 0.15f), Color.Transparent), aPt, r), r, aPt)
                    }
                }
                if (pwr.resolvedMultimediaOn) {
                    val (mPt, mAnch) = mapPartPt(Car3dPartId.MULTIMEDIA_AUDIO)
                    if (mAnch.isVisible) {
                        val r = min(imgW, imgH) * 0.042f * panZoom.zoom
                        drawCircle(Brush.radialGradient(listOf(OfficialCyan.copy(alpha = 0.38f), Color.Transparent), mPt, r), r, mPt)
                    }
                }
                if (scene.isCoolingActive) {
                    val (radPt, radAnch) = mapPartPt(Car3dPartId.COOLING_RADIATOR)
                    if (radAnch.isVisible) {
                        val radCol = if (scene.isCoolingStatusLabel == "OVERHEAT") RedlineGlow else OfficialCyan
                        val r = min(imgW, imgH) * 0.07f * panZoom.zoom
                        val pulse = 0.20f + 0.14f * sin(animPhase * 6.5f)
                        drawCircle(Brush.radialGradient(listOf(radCol.copy(alpha = pulse), Color.Transparent), radPt, r), r, radPt)
                    }
                }
                if (scene.isChargingActive) {
                    val (batPt, batAnch) = mapPartPt(Car3dPartId.BATTERY_12V_ALT)
                    if (batAnch.isVisible) {
                        val r = min(imgW, imgH) * 0.06f * panZoom.zoom
                        drawCircle(Brush.radialGradient(listOf(TelemetryEmerald.copy(alpha = 0.28f), Color.Transparent), batPt, r), r, batPt)
                    }
                }
            }

            // 2. Animated wiring harness paths (shown cleanly in Subsystem/Component LOD or when Cables toggled ON)
            if (showCables && pwr.hasLiveVehicle) {
                val (batPt, batA) = mapPartPt(Car3dPartId.BATTERY_12V_ALT)
                if (batA.isVisible) {
                    val busTargets = listOf(
                        Car3dPartId.ECU_POWERTRAIN_ECM,
                        Car3dPartId.COOLING_RADIATOR,
                        Car3dPartId.AC_CLIMATE_UNIT,
                        Car3dPartId.DOORS_AND_LOCKS,
                        Car3dPartId.EXHAUST_CAT_DPF,
                    )
                    busTargets.forEachIndexed { idx, target ->
                        val (tPt, tAnch) = mapPartPt(target)
                        if (!tAnch.isVisible) return@forEachIndexed
                        val amps = (scene.partById(target)?.powerDrawAmps ?: 0.0).toFloat()
                        val wireCol = if (amps >= 12f) AmberWarning else TelemetryEmerald
                        drawLine(wireCol.copy(alpha = if (lod.tier >= 1) 0.42f else 0.22f), batPt, tPt, strokeWidth = if (lod.tier >= 1) 2.2f else 1.4f)
                        val t = ((animPhase * (0.42f + amps / 35f) + idx * 0.21f) % 1f)
                        drawCircle(wireCol.copy(alpha = 0.92f), radius = if (lod.tier >= 1) 3.8f else 2.8f, center = Offset(batPt.x + (tPt.x - batPt.x) * t, batPt.y + (tPt.y - batPt.y) * t))
                    }
                }
            }

            // 3. Acoustic heatmap sonar rings
            if (showNoise) {
                val zonePartPairs = listOf(
                    AcousticZone.ENGINE_BAY to Car3dPartId.ENGINE_BLOCK,
                    AcousticZone.FRONT_LEFT_WHEEL to Car3dPartId.WHEEL_FL,
                    AcousticZone.FRONT_RIGHT_WHEEL to Car3dPartId.WHEEL_FR,
                    AcousticZone.REAR_LEFT_WHEEL to Car3dPartId.WHEEL_RL,
                    AcousticZone.REAR_RIGHT_WHEEL to Car3dPartId.WHEEL_RR,
                    AcousticZone.CABIN_FRONT to Car3dPartId.CABIN_HVAC_BCM,
                    AcousticZone.EXHAUST_EXTERIOR to Car3dPartId.EXHAUST_CAT_DPF,
                )
                for ((zone, pId) in zonePartPairs) {
                    val samplePart = scene.parts.firstOrNull { it.acousticZone == zone && it.noiseDb != null } ?: continue
                    val db = samplePart.noiseDb ?: continue
                    val (pt, anch) = mapPartPt(pId)
                    if (!anch.isVisible) continue
                    val zCol = noiseSeverityColor(samplePart.noiseSeverity ?: ZoneSeverity.NORMAL)
                    val intensity = ((db - 35.0) / 55.0).coerceIn(0.25, 1.0).toFloat()
                    val r = min(imgW, imgH) * (0.045f + 0.065f * intensity) * panZoom.zoom
                    drawCircle(Brush.radialGradient(listOf(zCol.copy(alpha = 0.34f * intensity), Color.Transparent), pt, r), r, pt)
                    val waveR = r * (0.55f + (animPhase * 0.72f + zone.ordinal * 0.19f) % 0.65f)
                    drawCircle(zCol.copy(alpha = 0.55f), waveR, pt, style = Stroke(1.6f))
                }
            }

            // 4. Live 3D yaw compass (bottom-right, density-scaled)
            run {
                val r = 14.dp.toPx()
                val pad = 26.dp.toPx()
                val cx = w - pad
                val cy = h - pad - 2.dp.toPx()
                drawCircle(Color(0xD00B0E14), r + 5.dp.toPx(), Offset(cx, cy))
                drawCircle(HairlineDivider, r + 5.dp.toPx(), Offset(cx, cy), style = Stroke(1.dp.toPx()))
                val rad = Math.toRadians(yawDeg.toDouble())
                val fx = sin(rad).toFloat() * r
                val fy = -cos(rad).toFloat() * r * 0.65f
                drawLine(OfficialCyan, Offset(cx, cy), Offset(cx + fx, cy + fy), 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(TelemetryEmerald, Offset(cx, cy), Offset(cx + cos(rad).toFloat() * r * 0.85f, cy + sin(rad).toFloat() * r * 0.55f), 1.5.dp.toPx(), cap = StrokeCap.Round)
                val cLay = textMeasurer.measure(
                    if (isTopDown) "TOP" else String.format(Locale.US, "%d°", blend.normalizedYawDeg.toInt()),
                    TextStyle(color = GunmetalMuted, fontSize = 7.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                )
                drawText(cLay, topLeft = Offset(cx - cLay.size.width * 0.5f, cy + r + 6.dp.toPx() - cLay.size.height))
            }

            // 5. Semantic LOD Interactive Callout Pins (auto-expands at 1.35× and adds engineering micro-details at 2.0×!)
            if (pinMode != PinDisplayMode.OFF) {
                val rawPins = scene.parts.mapNotNull { part ->
                    if (!Car3dTurntableEngine.shouldShowPartAtLod(part.id, lod, pinMode, selectedPartId)) return@mapNotNull null
                    val (aPt, anch) = mapPartPt(part.id)
                    if (!anch.isVisible && part.id != selectedPartId) return@mapNotNull null
                    // Ignore pins far outside zoomed viewport for ultra-clean readability
                    if (aPt.x < -80f || aPt.x > w + 80f || aPt.y < -80f || aPt.y > h + 80f) return@mapNotNull null
                    ProjectedPin(
                        partId = part.id,
                        anchorX = aPt.x,
                        anchorY = aPt.y,
                        labelX = aPt.x + anch.labelOffsetX * imgW * (0.85f + (panZoom.zoom - 1f) * 0.12f),
                        labelY = aPt.y + anch.labelOffsetY * imgH * (0.85f + (panZoom.zoom - 1f) * 0.12f),
                        depth = if (part.id == selectedPartId) 0.1f else 1f,
                        scale = 1f,
                    )
                }

                val decluttered = Car3dProjectionMath.declutterPins(
                    rawPins = rawPins,
                    viewportWidth = w,
                    viewportHeight = h,
                    minDx = if (lod == DetailLod.COMPONENT) minPinDx * 1.24f else minPinDx,
                    minDy = if (lod == DetailLod.COMPONENT) minPinDy * 1.28f else minPinDy,
                    edgePadX = edgePadX,
                    edgePadY = edgePadY,
                )
                lastPinsRef.set(decluttered)

                val labelStyle = TextStyle(color = Color(0xFFE2E8F0), fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                val valStyleBase = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                val microStyle = TextStyle(color = Color(0xFF94A3B8), fontSize = 7.5.sp, fontFamily = FontFamily.Monospace)

                for (pin in decluttered) {
                    val part = scene.partById(pin.partId) ?: continue
                    val isSel = selectedPartId == pin.partId
                    val accent = if (isSel) OfficialCyan else healthColor(part.health, GunmetalMuted)
                    val aPos = Offset(pin.anchorX, pin.anchorY)
                    val lPos = Offset(pin.labelX, pin.labelY)

                    drawLine(accent.copy(alpha = if (isSel) 0.95f else 0.58f), aPos, lPos, strokeWidth = if (isSel) 2.2f else 1.25f)
                    drawCircle(accent.copy(alpha = 0.28f), if (isSel) 9.5f else 6.2f, aPos)
                    drawCircle(accent, if (isSel) 4.4f else 3.1f, aPos)

                    val valText = if (part.badgeUnit.isNotBlank()) "${part.badgeValue} ${part.badgeUnit}" else part.badgeValue
                    val topLay = textMeasurer.measure(part.shortLabel.uppercase(Locale.US), labelStyle.copy(color = if (isSel) PureWhite else Color(0xFFDCE6F2)))
                    val botLay = textMeasurer.measure(valText, valStyleBase.copy(color = accent))

                    val showMicro = lod == DetailLod.COMPONENT
                    val microTag = if (showMicro) Car3dTurntableEngine.buildMicroDetail(part, engineSpec, topology) else null
                    val m1Lay = microTag?.let { textMeasurer.measure(it.line1, microStyle.copy(color = OfficialCyan.copy(alpha = 0.92f))) }
                    val m2Lay = microTag?.let { textMeasurer.measure(it.line2, microStyle) }

                    val padH = 10f
                    val padV = 5f
                    val textW = maxOf(topLay.size.width, botLay.size.width, m1Lay?.size?.width ?: 0, m2Lay?.size?.width ?: 0)
                    val extraH = (m1Lay?.size?.height ?: 0) + (m2Lay?.size?.height ?: 0)
                    val pw = textW + padH * 2f
                    val ph = topLay.size.height + botLay.size.height + extraH + padV * 2f - 2f
                    val left = lPos.x - pw * 0.5f
                    val top = lPos.y - ph * 0.5f

                    drawRoundRect(Color(0xEB090D14), Offset(left, top), Size(pw, ph), CornerRadius(10f, 10f))
                    drawRoundRect(accent.copy(alpha = if (isSel) 1f else 0.78f), Offset(left, top), Size(pw, ph), CornerRadius(10f, 10f), style = Stroke(if (isSel) 2.2f else 1.2f))
                    drawText(topLay, topLeft = Offset(lPos.x - topLay.size.width * 0.5f, top + padV - 1f))
                    drawText(botLay, topLeft = Offset(lPos.x - botLay.size.width * 0.5f, top + padV + topLay.size.height - 3f))
                    if (m1Lay != null) {
                        val y1 = top + padV + topLay.size.height + botLay.size.height - 2f
                        drawText(m1Lay, topLeft = Offset(lPos.x - m1Lay.size.width * 0.5f, y1))
                        if (m2Lay != null) {
                            drawText(m2Lay, topLeft = Offset(lPos.x - m2Lay.size.width * 0.5f, y1 + m1Lay.size.height - 1f))
                        }
                    }
                }
            } else {
                lastPinsRef.set(emptyList())
            }
        }

        // Top-left live angle + LOD status pill
        Surface(
            color = Color(0xCC0D1117),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, (if (lod == DetailLod.COMPONENT) OfficialCyan else HairlineDivider).copy(alpha = 0.75f)),
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
        ) {
            Text(
                text = buildString {
                    append(if (isTopDown) "TOP-DOWN" else "${blend.primary.shortLabel.uppercase(Locale.US)} ${blend.normalizedYawDeg.toInt()}°")
                    append(String.format(Locale.US, " · %.1f× · %s", panZoom.zoom, lod.label.uppercase(Locale.US)))
                    if (lod == DetailLod.OVERVIEW) append(" · Drag 360° / Pinch zoom")
                },
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = if (lod == DetailLod.COMPONENT) OfficialCyan else GunmetalMuted,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        // Top-right Zoom, Focus Selected & Reset controls
        Surface(
            color = Color(0xCC0D1117),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = {
                        panZoom = Car3dTurntableEngine.applyFocalZoom(
                            panZoom, 1.35f, 0f, 0f, viewportW * 0.5f, viewportH * 0.5f, viewportW, viewportH,
                        )
                    },
                    modifier = Modifier.size(40.dp).testTag("tt_zoom_in"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Zoom in", tint = PureWhite, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        panZoom = Car3dTurntableEngine.applyFocalZoom(
                            panZoom, 0.72f, 0f, 0f, viewportW * 0.5f, viewportH * 0.5f, viewportW, viewportH,
                        )
                    },
                    modifier = Modifier.size(40.dp).testTag("tt_zoom_out"),
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "Zoom out", tint = PureWhite, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        val id = selectedPartId ?: Car3dPartId.ENGINE_BLOCK
                        onSelectPart(id)
                        val spec = Car3dTurntableEngine.optimalFocusFor(id)
                        if (!spec.isTopDown) onYawChange(spec.yawDeg)
                        val anch = Car3dTurntableEngine.projectAnchorForYaw(id, spec.yawDeg, isTopDown = spec.isTopDown)
                        val va = if (viewportH > 1f) viewportW / viewportH else IMG_ASPECT
                        val iw = if (va > IMG_ASPECT) viewportH * IMG_ASPECT else viewportW
                        val ih = if (va > IMG_ASPECT) viewportH else viewportW / IMG_ASPECT
                        panZoom = Car3dTurntableEngine.panToCenterAnchor(
                            anch.normX, anch.normY, spec.zoom, (viewportW - iw) * 0.5f, (viewportH - ih) * 0.5f, iw, ih, viewportW, viewportH,
                        )
                    },
                    modifier = Modifier.size(40.dp).testTag("tt_focus_selected"),
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = "Focus selected part", tint = AmberWarning, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        panZoom = PanZoomState()
                        onYawChange(45f)
                        onExitTopDown()
                    },
                    modifier = Modifier.size(40.dp).testTag("tt_reset_view"),
                ) {
                    Icon(Icons.Filled.CenterFocusStrong, contentDescription = "Reset 360° view", tint = OfficialCyan, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
