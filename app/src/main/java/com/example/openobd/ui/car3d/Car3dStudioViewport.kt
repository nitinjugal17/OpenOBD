package com.example.openobd.ui.car3d

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.openobd.domain.car3d.PartHealth
import com.example.openobd.domain.car3d.PinDisplayMode
import com.example.openobd.domain.car3d.ProjectedPin
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RedlineGlow
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale
import kotlin.math.min
import kotlin.math.sin

private data class StudioAnchor(
    val normX: Float,
    val normY: Float,
    val labelOffsetXNorm: Float,
    val labelOffsetYNorm: Float,
    val isStudioKey: Boolean = false,
)

// Exact normalized coordinates calibrated to drawable-nodpi/car_studio_3d_xray.jpg (1344x756)
private val STUDIO_ANCHORS: Map<Car3dPartId, StudioAnchor> = mapOf(
    Car3dPartId.ENGINE_BLOCK to StudioAnchor(0.745f, 0.440f, 0.08f, -0.26f, isStudioKey = true),
    Car3dPartId.INTAKE_TURBO to StudioAnchor(0.775f, 0.345f, -0.02f, -0.21f, isStudioKey = true),
    Car3dPartId.FUEL_INJECTION to StudioAnchor(0.715f, 0.380f, -0.09f, -0.21f, isStudioKey = false),
    Car3dPartId.COOLING_RADIATOR to StudioAnchor(0.840f, 0.545f, 0.07f, 0.25f, isStudioKey = true),
    Car3dPartId.BATTERY_12V_ALT to StudioAnchor(0.875f, 0.385f, 0.03f, -0.20f, isStudioKey = true),
    Car3dPartId.ECU_POWERTRAIN_ECM to StudioAnchor(0.555f, 0.460f, -0.06f, -0.29f, isStudioKey = true),
    Car3dPartId.TRANSMISSION_TCM to StudioAnchor(0.640f, 0.475f, -0.01f, 0.29f, isStudioKey = false),
    Car3dPartId.ABS_ESP_MODULE to StudioAnchor(0.695f, 0.495f, 0.05f, 0.30f, isStudioKey = false),
    Car3dPartId.EPS_STEERING to StudioAnchor(0.625f, 0.320f, -0.04f, -0.18f, isStudioKey = false),
    Car3dPartId.INSTRUMENT_CLUSTER_ADAS to StudioAnchor(0.585f, 0.295f, -0.06f, -0.17f, isStudioKey = false),
    Car3dPartId.CABIN_HVAC_BCM to StudioAnchor(0.475f, 0.390f, -0.10f, -0.26f, isStudioKey = false),
    Car3dPartId.AC_CLIMATE_UNIT to StudioAnchor(0.610f, 0.395f, 0.01f, -0.20f, isStudioKey = false),
    Car3dPartId.INTERIOR_LIGHTING to StudioAnchor(0.430f, 0.250f, -0.04f, -0.14f, isStudioKey = false),
    Car3dPartId.MULTIMEDIA_AUDIO to StudioAnchor(0.545f, 0.340f, 0.02f, -0.22f, isStudioKey = false),
    Car3dPartId.DOORS_AND_LOCKS to StudioAnchor(0.420f, 0.480f, -0.09f, 0.24f, isStudioKey = false),
    Car3dPartId.HV_BATTERY_BMS to StudioAnchor(0.480f, 0.560f, 0.02f, 0.24f, isStudioKey = true),
    Car3dPartId.EXHAUST_CAT_DPF to StudioAnchor(0.435f, 0.575f, -0.06f, 0.26f, isStudioKey = true),
    Car3dPartId.WHEEL_FR to StudioAnchor(0.625f, 0.720f, 0.01f, 0.14f, isStudioKey = true),
    Car3dPartId.WHEEL_RR to StudioAnchor(0.195f, 0.535f, -0.04f, 0.20f, isStudioKey = false),
    Car3dPartId.WHEEL_FL to StudioAnchor(0.855f, 0.655f, 0.06f, 0.16f, isStudioKey = false),
    Car3dPartId.WHEEL_RL to StudioAnchor(0.295f, 0.440f, -0.07f, -0.22f, isStudioKey = false),
    Car3dPartId.WHEEL_SPARE to StudioAnchor(0.220f, 0.415f, -0.08f, -0.20f, isStudioKey = false),
)

private val STUDIO_BG = Color(0xFF0B0E14)
private const val IMG_ASPECT = 1344f / 756f

@Composable
fun Car3dStudioViewport(
    scene: Car3dSceneSnapshot,
    selectedPartId: Car3dPartId?,
    showModulesAndPower: Boolean,
    showAcousticHeatmap: Boolean,
    pinMode: PinDisplayMode,
    onSelectPart: (Car3dPartId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 46.dp.toPx() }
    val minPinDx = with(density) { 108.dp.toPx() }
    val minPinDy = with(density) { 44.dp.toPx() }
    val edgePadX = with(density) { 58.dp.toPx() }
    val edgePadY = with(density) { 28.dp.toPx() }

    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var lastPins by remember { mutableStateOf<List<ProjectedPin>>(emptyList()) }

    val rpm = (scene.rpm ?: 0.0).toFloat()
    val isLiveActive = rpm > 100f || scene.powerBreakdown.hasLiveVehicle || scene.isNoiseMappingOn || scene.isSimulatingNoise
    var animPhase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isLiveActive, rpm) {
        if (!isLiveActive) return@LaunchedEffect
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
            }
        }
    }

    Box(
        modifier = modifier
            .background(STUDIO_BG)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    val nextZoom = (zoom * zoomChange).coerceIn(1f, 2.8f)
                    zoom = nextZoom
                    if (nextZoom <= 1.02f) {
                        panOffset = Offset.Zero
                    } else {
                        val maxX = size.width * (nextZoom - 1f) * 0.45f
                        val maxY = size.height * (nextZoom - 1f) * 0.45f
                        panOffset = Offset(
                            (panOffset.x + pan.x).coerceIn(-maxX, maxX),
                            (panOffset.y + pan.y).coerceIn(-maxY, maxY),
                        )
                    }
                }
            }
            .pointerInput(lastPins, hitRadiusPx) {
                detectTapGestures(
                    onDoubleTap = {
                        zoom = 1f
                        panOffset = Offset.Zero
                    },
                    onTap = { pos ->
                        val hit = Car3dProjectionMath.hitTestPin(pos.x, pos.y, lastPins, hitRadiusPx)
                        if (hit != null) onSelectPart(hit)
                    },
                )
            }
            .testTag("car3d_studio_viewport"),
    ) {
        // Photorealistic 3D studio render (zoom/pan via graphicsLayer for zero re-decode cost)
        Image(
            painter = painterResource(id = R.drawable.car_studio_3d_xray),
            contentDescription = "3D studio cutaway render of vehicle",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = panOffset.x
                    translationY = panOffset.y
                },
        )

        // Exact pixel-locked live thermal, electrical, acoustic & callout overlay layer
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 4f || h <= 4f) return@Canvas

            val viewAspect = w / h
            val imgW: Float
            val imgH: Float
            val imgLeft: Float
            val imgTop: Float
            if (viewAspect > IMG_ASPECT) {
                imgH = h
                imgW = h * IMG_ASPECT
                imgLeft = (w - imgW) * 0.5f
                imgTop = 0f
            } else {
                imgW = w
                imgH = w / IMG_ASPECT
                imgLeft = 0f
                imgTop = (h - imgH) * 0.5f
            }

            fun mapPt(nx: Float, ny: Float): Offset {
                val baseX = imgLeft + nx * imgW
                val baseY = imgTop + ny * imgH
                val cx = w * 0.5f
                val cy = h * 0.5f
                return Offset(
                    x = cx + (baseX - cx) * zoom + panOffset.x,
                    y = cy + (baseY - cy) * zoom + panOffset.y,
                )
            }

            // 1. Live engine breathing glow & exhaust thermal glow
            if (rpm > 100f) {
                val engPt = mapPt(0.745f, 0.440f)
                val pulse = 0.22f + 0.14f * sin(animPhase * (rpm / 220f).coerceIn(2f, 16f))
                val engR = min(imgW, imgH) * 0.11f * zoom
                drawCircle(
                    brush = Brush.radialGradient(listOf(AmberWarning.copy(alpha = pulse), Color.Transparent), engPt, engR),
                    radius = engR,
                    center = engPt,
                )
                val egtC = scene.egtTempC ?: 300.0
                val exhCol = if (egtC >= 700.0) RedlineGlow else AmberWarning
                val exhR = min(imgW, imgH) * 0.085f * zoom
                val catPt = mapPt(0.435f, 0.575f)
                val mufPt = mapPt(0.265f, 0.385f)
                val exhAlpha = ((egtC - 180.0) / 600.0).coerceIn(0.12, 0.42).toFloat()
                drawCircle(
                    brush = Brush.radialGradient(listOf(exhCol.copy(alpha = exhAlpha), Color.Transparent), catPt, exhR),
                    radius = exhR,
                    center = catPt,
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(exhCol.copy(alpha = exhAlpha * 0.85f), Color.Transparent), mufPt, exhR),
                    radius = exhR,
                    center = mufPt,
                )
            }

            // 1b. Live accessory, cooling, charging & dual-intake studio glow layers
            val pwr = scene.powerBreakdown
            if (pwr.hasLiveVehicle) {
                if (pwr.resolvedHeadlightsOn) {
                    val hlPt = mapPt(0.825f, 0.565f)
                    val hlR = min(imgW, imgH) * 0.09f * zoom
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0x88E0F7FF), OfficialCyan.copy(alpha = 0.22f), Color.Transparent), hlPt, hlR),
                        radius = hlR,
                        center = hlPt,
                    )
                }
                if (pwr.resolvedInteriorLightsOn) {
                    val domePt = mapPt(0.430f, 0.250f)
                    val domeR = min(imgW, imgH) * 0.11f * zoom
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xAAFFE5A3), AmberWarning.copy(alpha = 0.28f), Color.Transparent), domePt, domeR),
                        radius = domeR,
                        center = domePt,
                    )
                }
                if (pwr.resolvedAcOn) {
                    val acPt = mapPt(0.575f, 0.385f)
                    val acR = min(imgW, imgH) * 0.075f * zoom
                    val pulse = 0.20f + 0.10f * sin(animPhase * 3.5f)
                    drawCircle(
                        brush = Brush.radialGradient(listOf(OfficialCyan.copy(alpha = pulse + 0.18f), Color.Transparent), acPt, acR),
                        radius = acR,
                        center = acPt,
                    )
                }
                if (pwr.resolvedMultimediaOn) {
                    val mmPt = mapPt(0.545f, 0.340f)
                    val mmR = min(imgW, imgH) * 0.042f * zoom
                    drawCircle(
                        brush = Brush.radialGradient(listOf(OfficialCyan.copy(alpha = 0.45f), Color.Transparent), mmPt, mmR),
                        radius = mmR,
                        center = mmPt,
                    )
                }
                if (scene.isCoolingActive) {
                    val radPt = mapPt(0.840f, 0.545f)
                    val radCol = if (scene.isCoolingStatusLabel == "OVERHEAT") RedlineGlow else OfficialCyan
                    val radR = min(imgW, imgH) * 0.07f * zoom
                    val pulse = 0.22f + 0.16f * sin(animPhase * 6.0f)
                    drawCircle(
                        brush = Brush.radialGradient(listOf(radCol.copy(alpha = pulse), Color.Transparent), radPt, radR),
                        radius = radR,
                        center = radPt,
                    )
                }
                if (scene.isChargingActive) {
                    val batPt = mapPt(0.875f, 0.385f)
                    val batR = min(imgW, imgH) * 0.065f * zoom
                    val pulse = 0.18f + 0.12f * sin(animPhase * 4.0f)
                    drawCircle(
                        brush = Brush.radialGradient(listOf(TelemetryEmerald.copy(alpha = pulse + 0.12f), Color.Transparent), batPt, batR),
                        radius = batR,
                        center = batPt,
                    )
                }
                if (scene.hasDualIntake) {
                    val b1Pt = mapPt(0.775f, 0.345f)
                    val b2Pt = mapPt(0.735f, 0.320f)
                    val inR = min(imgW, imgH) * 0.05f * zoom
                    drawCircle(brush = Brush.radialGradient(listOf(OfficialCyan.copy(alpha = 0.32f), Color.Transparent), b1Pt, inR), radius = inR, center = b1Pt)
                    drawCircle(brush = Brush.radialGradient(listOf(OfficialCyan.copy(alpha = 0.32f), Color.Transparent), b2Pt, inR), radius = inR, center = b2Pt)
                }
            }

            // 2. Animated electrical harness pulse dots along Battery -> ECU -> Cabin -> Rear
            if (showModulesAndPower && scene.powerBreakdown.hasLiveVehicle) {
                val harnessPts = listOf(
                    mapPt(0.875f, 0.385f), // 12V battery
                    mapPt(0.770f, 0.310f), // cowl harness
                    mapPt(0.555f, 0.460f), // ECU box
                    mapPt(0.475f, 0.435f), // body bus
                    mapPt(0.280f, 0.375f), // rear bus
                )
                val totalA = (scene.powerBreakdown.totalCurrentA ?: 12.0).toFloat()
                val wireCol = if (totalA >= 60f) AmberWarning else TelemetryEmerald
                val wirePath = Path().apply {
                    moveTo(harnessPts[0].x, harnessPts[0].y)
                    for (i in 1 until harnessPts.size) lineTo(harnessPts[i].x, harnessPts[i].y)
                }
                drawPath(wirePath, color = wireCol.copy(alpha = 0.25f), style = Stroke(width = 2.5f * zoom.coerceAtMost(1.8f)))
                for (i in 0 until harnessPts.size - 1) {
                    val a = harnessPts[i]
                    val b = harnessPts[i + 1]
                    val t = ((animPhase * (0.45f + totalA / 65f) + i * 0.27f) % 1f)
                    val px = a.x + (b.x - a.x) * t
                    val py = a.y + (b.y - a.y) * t
                    drawCircle(wireCol.copy(alpha = 0.92f), radius = 4f, center = Offset(px, py))
                }
            }

            // 3. Acoustic heatmap sonar rings locked onto real car zones
            if (showAcousticHeatmap) {
                val zoneCoords = listOf(
                    AcousticZone.ENGINE_BAY to Pair(0.745f, 0.440f),
                    AcousticZone.FRONT_RIGHT_WHEEL to Pair(0.625f, 0.720f),
                    AcousticZone.FRONT_LEFT_WHEEL to Pair(0.855f, 0.655f),
                    AcousticZone.REAR_RIGHT_WHEEL to Pair(0.195f, 0.535f),
                    AcousticZone.REAR_LEFT_WHEEL to Pair(0.295f, 0.440f),
                    AcousticZone.CABIN_FRONT to Pair(0.490f, 0.380f),
                    AcousticZone.EXHAUST_EXTERIOR to Pair(0.265f, 0.385f),
                )
                for ((zone, pair) in zoneCoords) {
                    val zPart = scene.parts.firstOrNull { it.acousticZone == zone && it.noiseDb != null } ?: continue
                    val db = zPart.noiseDb ?: continue
                    val zCol = noiseSeverityColor(zPart.noiseSeverity ?: ZoneSeverity.NORMAL)
                    val pt = mapPt(pair.first, pair.second)
                    val intensity = ((db - 35.0) / 55.0).coerceIn(0.25, 1.0).toFloat()
                    val r = (min(imgW, imgH) * (0.045f + 0.075f * intensity)) * zoom
                    drawCircle(
                        brush = Brush.radialGradient(listOf(zCol.copy(alpha = 0.34f * intensity), Color.Transparent), pt, r),
                        radius = r,
                        center = pt,
                    )
                    val waveR = r * (0.55f + (animPhase * 0.75f + zone.ordinal * 0.17f) % 0.65f)
                    drawCircle(zCol.copy(alpha = 0.55f), radius = waveR, center = pt, style = Stroke(width = 1.6f))
                }
            }

            // 4. Crisp radially fanned interactive callout pins
            if (pinMode != PinDisplayMode.OFF) {
                val rawPins = scene.parts.mapNotNull { part ->
                    val anch = STUDIO_ANCHORS[part.id] ?: return@mapNotNull null
                    val include = selectedPartId == part.id || when (pinMode) {
                        PinDisplayMode.KEY -> anch.isStudioKey
                        PinDisplayMode.ALL -> true
                        PinDisplayMode.OFF -> false
                    }
                    if (!include) return@mapNotNull null
                    val aPt = mapPt(anch.normX, anch.normY)
                    ProjectedPin(
                        partId = part.id,
                        anchorX = aPt.x,
                        anchorY = aPt.y,
                        labelX = aPt.x + anch.labelOffsetXNorm * imgW * 0.85f,
                        labelY = aPt.y + anch.labelOffsetYNorm * imgH * 0.90f,
                        depth = 1f,
                        scale = 1f,
                    )
                }

                val decluttered = Car3dProjectionMath.declutterPins(
                    rawPins = rawPins,
                    viewportWidth = w,
                    viewportHeight = h,
                    minDx = minPinDx,
                    minDy = minPinDy,
                    edgePadX = edgePadX,
                    edgePadY = edgePadY,
                )
                lastPins = decluttered

                val labelStyle = TextStyle(color = Color(0xFFE2E8F0), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                val valStyleBase = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)

                for (pin in decluttered) {
                    val part = scene.partById(pin.partId) ?: continue
                    val isSel = selectedPartId == pin.partId
                    val accent = if (isSel) OfficialCyan else healthColor(part.health, GunmetalMuted)
                    val aPos = Offset(pin.anchorX, pin.anchorY)
                    val lPos = Offset(pin.labelX, pin.labelY)

                    drawLine(accent.copy(alpha = if (isSel) 0.95f else 0.62f), aPos, lPos, strokeWidth = if (isSel) 2.2f else 1.3f)
                    drawCircle(accent.copy(alpha = 0.28f), radius = if (isSel) 9.5f else 6.5f, center = aPos)
                    drawCircle(accent, radius = if (isSel) 4.5f else 3.2f, center = aPos)

                    val valText = if (part.badgeUnit.isNotBlank()) "${part.badgeValue} ${part.badgeUnit}" else part.badgeValue
                    val topLay = textMeasurer.measure(
                        part.shortLabel.uppercase(Locale.US),
                        labelStyle.copy(color = if (isSel) PureWhite else Color(0xFFDCE6F2)),
                    )
                    val botLay = textMeasurer.measure(valText, valStyleBase.copy(color = accent))
                    val padH = 11f
                    val padV = 6f
                    val pw = maxOf(topLay.size.width, botLay.size.width) + padH * 2f
                    val ph = topLay.size.height + botLay.size.height + padV * 2f - 2f
                    val left = lPos.x - pw * 0.5f
                    val top = lPos.y - ph * 0.5f

                    drawRoundRect(Color(0xE80A0E14), Offset(left, top), Size(pw, ph), CornerRadius(10f, 10f))
                    drawRoundRect(accent.copy(alpha = if (isSel) 1f else 0.78f), Offset(left, top), Size(pw, ph), CornerRadius(10f, 10f), style = Stroke(if (isSel) 2.2f else 1.2f))
                    drawText(topLay, topLeft = Offset(lPos.x - topLay.size.width * 0.5f, top + padV - 1f))
                    drawText(botLay, topLeft = Offset(lPos.x - botLay.size.width * 0.5f, top + padV + topLay.size.height - 3f))
                }
            } else {
                lastPins = emptyList()
            }
        }
    }
}
