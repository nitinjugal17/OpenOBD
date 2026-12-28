package com.example.openobd.ui.car3d

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.acoustics.AcousticZone
import com.example.openobd.domain.acoustics.ZoneSeverity
import com.example.openobd.domain.car3d.Car3dCamera
import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.car3d.Car3dPartState
import com.example.openobd.domain.car3d.Car3dProjectionMath
import com.example.openobd.domain.car3d.Car3dSceneSnapshot
import com.example.openobd.domain.car3d.Car3dTurntableEngine
import com.example.openobd.domain.car3d.CarShellMode
import com.example.openobd.domain.car3d.DetailLod
import com.example.openobd.domain.car3d.ElectricalTopologySnapshot
import com.example.openobd.domain.car3d.EngineGeometrySpec
import com.example.openobd.domain.car3d.PartHealth
import com.example.openobd.domain.car3d.PinDisplayMode
import com.example.openobd.domain.car3d.ProjectedPin
import com.example.openobd.domain.car3d.Vec3
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.GunmetalDim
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
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private val CAD_BG = Color(0xFF06080D)

private data class DrawableFace(
    val pts: List<Offset>,
    val depth: Float,
    val fill: Color,
    val stroke: Color?,
    val strokeWidth: Float = 0.75f,
)

private data class BodyStation(
    val z: Float,
    val hwLow: Float,
    val hwMid: Float,
    val hwBelt: Float,
    val hwRoof: Float,
    val yFloor: Float,
    val yMid: Float,
    val yBelt: Float,
    val yRoof: Float,
    val yCrown: Float,
    val isGlass: Boolean = false,
)

// Sleek sculpted fastback sedan profile (Honda Accord-inspired proportions, crowned center ridge)
// Subdivided via Catmull-Rom spline into 21 silky-smooth stations!
private val SEDAN_CONTROL_STATIONS = listOf(
    BodyStation(z = -2.10f, hwLow = 0.60f, hwMid = 0.68f, hwBelt = 0.67f, hwRoof = 0.54f, yFloor = -0.14f, yMid = 0.14f, yBelt = 0.34f, yRoof = 0.37f, yCrown = 0.39f),
    BodyStation(z = -1.94f, hwLow = 0.80f, hwMid = 0.86f, hwBelt = 0.83f, hwRoof = 0.67f, yFloor = -0.20f, yMid = 0.16f, yBelt = 0.44f, yRoof = 0.48f, yCrown = 0.50f),
    BodyStation(z = -1.56f, hwLow = 0.88f, hwMid = 0.93f, hwBelt = 0.89f, hwRoof = 0.70f, yFloor = -0.21f, yMid = 0.17f, yBelt = 0.49f, yRoof = 0.53f, yCrown = 0.55f),
    BodyStation(z = -1.04f, hwLow = 0.90f, hwMid = 0.94f, hwBelt = 0.89f, hwRoof = 0.66f, yFloor = -0.21f, yMid = 0.17f, yBelt = 0.49f, yRoof = 0.82f, yCrown = 0.86f, isGlass = true),
    BodyStation(z = -0.46f, hwLow = 0.89f, hwMid = 0.93f, hwBelt = 0.88f, hwRoof = 0.63f, yFloor = -0.21f, yMid = 0.16f, yBelt = 0.48f, yRoof = 0.94f, yCrown = 0.99f),
    BodyStation(z = 0.18f, hwLow = 0.89f, hwMid = 0.93f, hwBelt = 0.88f, hwRoof = 0.63f, yFloor = -0.21f, yMid = 0.15f, yBelt = 0.46f, yRoof = 0.92f, yCrown = 0.97f),
    BodyStation(z = 0.84f, hwLow = 0.90f, hwMid = 0.94f, hwBelt = 0.89f, hwRoof = 0.74f, yFloor = -0.21f, yMid = 0.14f, yBelt = 0.43f, yRoof = 0.46f, yCrown = 0.49f, isGlass = true),
    BodyStation(z = 1.48f, hwLow = 0.89f, hwMid = 0.93f, hwBelt = 0.86f, hwRoof = 0.71f, yFloor = -0.21f, yMid = 0.11f, yBelt = 0.36f, yRoof = 0.39f, yCrown = 0.42f),
    BodyStation(z = 1.92f, hwLow = 0.79f, hwMid = 0.84f, hwBelt = 0.78f, hwRoof = 0.63f, yFloor = -0.19f, yMid = 0.06f, yBelt = 0.25f, yRoof = 0.28f, yCrown = 0.31f),
    BodyStation(z = 2.13f, hwLow = 0.60f, hwMid = 0.66f, hwBelt = 0.62f, hwRoof = 0.49f, yFloor = -0.16f, yMid = 0.01f, yBelt = 0.14f, yRoof = 0.17f, yCrown = 0.19f),
)

private val SMOOTH_STATIONS: List<BodyStation> by lazy { subdivideStations(SEDAN_CONTROL_STATIONS, stepsPerSeg = 2) }

private val KEY_LIGHT = normalizeVec(Vec3(0.45f, 0.86f, 0.36f))
private val RIM_LIGHT = normalizeVec(Vec3(-0.62f, 0.38f, -0.68f))
private val HALF_VEC = normalizeVec(Vec3(0.32f, 0.90f, 0.56f))

private fun catmull(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
    val t2 = t * t
    val t3 = t2 * t
    return 0.5f * ((2f * p1) + (-p0 + p2) * t + (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 + (-p0 + 3f * p1 - 3f * p2 + p3) * t3)
}

private fun subdivideStations(ctrl: List<BodyStation>, stepsPerSeg: Int): List<BodyStation> {
    val out = ArrayList<BodyStation>(ctrl.size * stepsPerSeg)
    for (i in 0 until ctrl.size - 1) {
        val p0 = ctrl[(i - 1).coerceAtLeast(0)]
        val p1 = ctrl[i]
        val p2 = ctrl[i + 1]
        val p3 = ctrl[(i + 2).coerceAtMost(ctrl.lastIndex)]
        for (s in 0 until stepsPerSeg) {
            val t = s.toFloat() / stepsPerSeg.toFloat()
            out += BodyStation(
                z = catmull(p0.z, p1.z, p2.z, p3.z, t),
                hwLow = catmull(p0.hwLow, p1.hwLow, p2.hwLow, p3.hwLow, t),
                hwMid = catmull(p0.hwMid, p1.hwMid, p2.hwMid, p3.hwMid, t),
                hwBelt = catmull(p0.hwBelt, p1.hwBelt, p2.hwBelt, p3.hwBelt, t),
                hwRoof = catmull(p0.hwRoof, p1.hwRoof, p2.hwRoof, p3.hwRoof, t),
                yFloor = catmull(p0.yFloor, p1.yFloor, p2.yFloor, p3.yFloor, t),
                yMid = catmull(p0.yMid, p1.yMid, p2.yMid, p3.yMid, t),
                yBelt = catmull(p0.yBelt, p1.yBelt, p2.yBelt, p3.yBelt, t),
                yRoof = catmull(p0.yRoof, p1.yRoof, p2.yRoof, p3.yRoof, t),
                yCrown = catmull(p0.yCrown, p1.yCrown, p2.yCrown, p3.yCrown, t),
                isGlass = p1.isGlass || (p2.isGlass && t >= 0.45f),
            )
        }
    }
    out += ctrl.last()
    return out
}

private fun normalizeVec(v: Vec3): Vec3 {
    val l = sqrt(v.x * v.x + v.y * v.y + v.z * v.z).coerceAtLeast(1e-4f)
    return Vec3(v.x / l, v.y / l, v.z / l)
}

/**
 * Clean, studio-grade interactive 3D CAD Mesh viewport matching Orbit 3D's dark obsidian
 * aesthetic, controls, and 3-tier semantic LOD (`Overview` / `Subsystems` / `Micro-Detail`).
 *
 * Uses a 4-stage depth-sorted painter's pipeline so far-side wheels sit cleanly behind the
 * car body (hidden in `Solid`, softly recessed in `X-Ray`), while near-side wheels render
 * razor-sharp inside dark wheel-well arch liners.
 */
@Composable
fun Car3dModelCanvas(
    scene: Car3dSceneSnapshot,
    camera: Car3dCamera,
    selectedPartId: Car3dPartId?,
    shellMode: CarShellMode,
    showEngineInterior: Boolean,
    showModulesAndPower: Boolean,
    showAcousticHeatmap: Boolean,
    pinMode: PinDisplayMode,
    autoOrbit: Boolean,
    onCameraDrag: (dxYawDeg: Float, dyPitchDeg: Float, zoomScale: Float) -> Unit,
    onResetCamera: () -> Unit,
    onSelectPart: (Car3dPartId) -> Unit,
    modifier: Modifier = Modifier,
    engineSpec: EngineGeometrySpec? = null,
    topology: ElectricalTopologySnapshot? = null,
    onFocusPart: (Car3dPartId) -> Unit = {},
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 46.dp.toPx() }
    val minPinDx = with(density) { 128.dp.toPx() }
    val minPinDy = with(density) { 60.dp.toPx() }
    val edgePadX = with(density) { 68.dp.toPx() }
    val edgePadY = with(density) { 40.dp.toPx() }

    val rpm = (scene.rpm ?: 0.0).toFloat()
    val speedKmh = (scene.speedKmh ?: 0.0).toFloat()
    val pwr = scene.powerBreakdown
    val shouldAnimate = rpm > 100f || speedKmh > 1f || scene.isNoiseMappingOn || scene.isSimulatingNoise ||
        autoOrbit || pwr.resolvedAcOn || scene.isCoolingActive || scene.isChargingActive

    val lod = DetailLod.fromZoom(camera.zoom)
    var animPhase by remember { mutableFloatStateOf(0f) }
    val lastPinsRef = remember { java.util.concurrent.atomic.AtomicReference<List<ProjectedPin>>(emptyList()) }
    val latestOnCameraDrag by rememberUpdatedState(onCameraDrag)
    val latestOnSelectPart by rememberUpdatedState(onSelectPart)
    val latestOnFocusPart by rememberUpdatedState(onFocusPart)
    val latestOnResetCamera by rememberUpdatedState(onResetCamera)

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
                if (autoOrbit) {
                    latestOnCameraDrag(dt * 18f, 0f, 1f)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .background(CAD_BG)
            .border(0.5.dp, HairlineDivider.copy(alpha = 0.65f))
            .clipToBounds()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    latestOnCameraDrag(-pan.x * 0.30f, pan.y * 0.22f, zoom)
                }
            }
            .pointerInput(hitRadiusPx) {
                detectTapGestures(
                    onDoubleTap = { pos ->
                        val hit = Car3dProjectionMath.hitTestPin(pos.x, pos.y, lastPinsRef.get(), hitRadiusPx)
                        if (hit != null) {
                            latestOnSelectPart(hit)
                            latestOnFocusPart(hit)
                        } else {
                            latestOnResetCamera()
                        }
                    },
                    onTap = { pos ->
                        val hit = Car3dProjectionMath.hitTestPin(pos.x, pos.y, lastPinsRef.get(), hitRadiusPx)
                        if (hit != null) latestOnSelectPart(hit)
                    },
                )
            }
            .testTag("car3d_canvas"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 4f || h <= 4f) return@Canvas

            val isSolid = shellMode == CarShellMode.SOLID
            val isHidden = shellMode == CarShellMode.HIDDEN
            val hlActive = pwr.resolvedHeadlightsOn && pwr.hasLiveVehicle

            // 1. Studio obsidian radial backdrop + calibrated turntable rings matching Orbit 3D
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF131D2B), Color(0xFF0A0F18), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.54f),
                    radius = maxOf(w, h) * 0.56f,
                ),
                radius = maxOf(w, h) * 0.56f,
                center = Offset(w * 0.5f, h * 0.54f),
            )
            drawCleanStudioStage(camera, w, h, hlActive)

            val yawRad = Math.toRadians(camera.yawDeg.toDouble())
            val camDirX = -sin(yawRad).toFloat()
            val camDirZ = cos(yawRad).toFloat()
            val isTopView = camera.pitchDeg >= 55f
            val wheelSpin = animPhase * (speedKmh / 14f)
            val wheels = listOf(
                Car3dPartId.WHEEL_FL to Vec3(-0.92f, -0.18f, 1.28f),
                Car3dPartId.WHEEL_FR to Vec3(0.92f, -0.18f, 1.28f),
                Car3dPartId.WHEEL_RL to Vec3(-0.92f, -0.18f, -1.22f),
                Car3dPartId.WHEEL_RR to Vec3(0.92f, -0.18f, -1.22f),
            )
            val wheelsWithDepth = wheels.map { (id, pos) ->
                val d = Car3dProjectionMath.project(pos, camera, w, h).depth
                Triple(id, pos, d)
            }.sortedByDescending { it.third }
            // Split far vs near wheels by camera-space side normal (`camDirX`), NOT car center depth,
            // so front-far wheels (e.g. FR at yaw +38°) NEVER paint on top of the hood or cabin!
            fun isWheelNearSide(pos: Vec3): Boolean = when {
                isTopView -> true
                abs(camDirX) >= 0.14f -> (pos.x * camDirX) > 0f
                else -> (pos.z * camDirZ) >= 0f
            }
            val farWheels = wheelsWithDepth.filter { !isWheelNearSide(it.second) }
            val nearWheels = wheelsWithDepth.filter { isWheelNearSide(it.second) }

            fun shadeColor(
                base: Color,
                v0: Vec3,
                v1: Vec3,
                v2: Vec3,
                alphaOverride: Float? = null,
                shininess: Float = 0f,
                rimTint: Color? = null,
            ): Color {
                val e1 = Vec3(v1.x - v0.x, v1.y - v0.y, v1.z - v0.z)
                val e2 = Vec3(v2.x - v0.x, v2.y - v0.y, v2.z - v0.z)
                val nx = e1.y * e2.z - e1.z * e2.y
                val ny = e1.z * e2.x - e1.x * e2.z
                val nz = e1.x * e2.y - e1.y * e2.x
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
                val ux = nx / len
                val uy = ny / len
                val uz = nz / len
                val ndl = abs(ux * KEY_LIGHT.x + uy * KEY_LIGHT.y + uz * KEY_LIGHT.z)
                val rim = abs(ux * RIM_LIGHT.x + uy * RIM_LIGHT.y + uz * RIM_LIGHT.z).pow(2f)
                val spec = if (shininess > 0f) {
                    val ndh = abs(ux * HALF_VEC.x + uy * HALF_VEC.y + uz * HALF_VEC.z)
                    ndh.pow(shininess) * 0.44f
                } else 0f
                val boost = 0.56f + ndl * 0.60f
                val rAdd = (rimTint?.red ?: 0.35f) * rim * 0.16f + spec
                val gAdd = (rimTint?.green ?: 0.72f) * rim * 0.16f + spec
                val bAdd = (rimTint?.blue ?: 0.96f) * rim * 0.18f + spec
                return Color(
                    red = (base.red * boost + rAdd).coerceIn(0f, 1f),
                    green = (base.green * boost + gAdd).coerceIn(0f, 1f),
                    blue = (base.blue * boost + bAdd).coerceIn(0f, 1f),
                    alpha = alphaOverride ?: base.alpha,
                )
            }

            fun MutableList<DrawableFace>.addBox(
                cx: Float,
                cy: Float,
                cz: Float,
                hx: Float,
                hy: Float,
                hz: Float,
                fill: Color,
                stroke: Color?,
                strokeW: Float = 0.75f,
                shininess: Float = 10f,
            ) {
                val verts = Car3dProjectionMath.boxVertices(cx, cy, cz, hx, hy, hz)
                val projected = verts.map { Car3dProjectionMath.project(it, camera, w, h) }
                if (projected.any { !it.visible }) return
                for (fIdx in Car3dProjectionMath.BOX_FACES) {
                    var avgD = 0f
                    val pts = ArrayList<Offset>(4)
                    for (vIdx in fIdx) {
                        val p = projected[vIdx]
                        avgD += p.depth
                        pts.add(Offset(p.x, p.y))
                    }
                    val shaded = shadeColor(fill, verts[fIdx[0]], verts[fIdx[1]], verts[fIdx[2]], fill.alpha, shininess)
                    add(DrawableFace(pts, avgD * 0.25f, shaded, stroke, strokeW))
                }
            }

            fun MutableList<DrawableFace>.addQuad(
                v0: Vec3,
                v1: Vec3,
                v2: Vec3,
                v3: Vec3,
                fill: Color,
                stroke: Color?,
                strokeW: Float = 0.60f,
                shininess: Float = 18f,
                rimTint: Color? = null,
            ) {
                val ps = listOf(v0, v1, v2, v3).map { Car3dProjectionMath.project(it, camera, w, h) }
                if (ps.any { !it.visible }) return
                val avgD = (ps[0].depth + ps[1].depth + ps[2].depth + ps[3].depth) * 0.25f
                val finalFill = shadeColor(fill, v0, v1, v2, fill.alpha, shininess, rimTint)
                add(DrawableFace(ps.map { Offset(it.x, it.y) }, avgD, finalFill, stroke, strokeW))
            }

            fun drawWheelGroup(list: List<Triple<Car3dPartId, Vec3, Float>>, alphaScale: Float) {
                for ((partId, center, _) in list) {
                    val st = scene.partById(partId)
                    val ringColor = if (selectedPartId == partId) PureWhite else healthColor(st?.health ?: PartHealth.NO_DATA, Color(0xFFB0C0D4))
                    drawSolid3dWheel(center, wheelSpin, ringColor, scene.brakingIntensity, alphaScale, camera, w, h)
                }
            }

            fun flushFaces(faces: MutableList<DrawableFace>) {
                faces.sortByDescending { it.depth }
                val polyPath = Path()
                for (face in faces) {
                    if (face.pts.size < 3) continue
                    polyPath.reset()
                    polyPath.moveTo(face.pts[0].x, face.pts[0].y)
                    for (i in 1 until face.pts.size) polyPath.lineTo(face.pts[i].x, face.pts[i].y)
                    polyPath.close()
                    drawPath(polyPath, color = face.fill)
                    face.stroke?.let { st ->
                        drawPath(polyPath, color = st, style = Stroke(width = face.strokeWidth, join = StrokeJoin.Round))
                    }
                }
            }

            // =========================================================================
            // STAGE A: Far-side wheels (behind chassis!) + recessed wheel-well liners
            // =========================================================================
            val farAlpha = when {
                isSolid -> 0.96f
                isHidden || camera.pitchDeg >= 55f -> 0.92f
                else -> 0.42f // softly recessed behind frosted X-ray body
            }
            drawWheelGroup(farWheels, alphaScale = farAlpha)

            // Underbody floorpan + subframes + inner dark wheel-well housings (prevents hollow fender see-through!)
            val coreFaces = ArrayList<DrawableFace>(420)
            coreFaces.addBox(0f, -0.23f, 0.02f, 0.72f, 0.026f, 1.92f, Color(0xFF0E141E), Color(0xFF2B374B).copy(alpha = 0.45f), 0.7f, 6f)
            coreFaces.addBox(-0.74f, -0.19f, 0.02f, 0.045f, 0.036f, 1.80f, Color(0xFF1F2A3B), Color(0xFF475569).copy(alpha = 0.42f), 0.65f, 12f)
            coreFaces.addBox(0.74f, -0.19f, 0.02f, 0.045f, 0.036f, 1.80f, Color(0xFF1F2A3B), Color(0xFF475569).copy(alpha = 0.42f), 0.65f, 12f)
            // Front & rear axle subframes + control arms
            coreFaces.addBox(0f, -0.18f, 1.28f, 0.82f, 0.026f, 0.065f, Color(0xFF263245), Color(0xFF64748B).copy(alpha = 0.48f), 0.65f, 12f)
            coreFaces.addBox(0f, -0.18f, -1.22f, 0.82f, 0.026f, 0.065f, Color(0xFF263245), Color(0xFF64748B).copy(alpha = 0.48f), 0.65f, 12f)

            // Recessed dark inner wheel-well liners behind each tire (tucked inside fender lip!)
            if (!isHidden) {
                val wellAlpha = if (isSolid) 0.98f else 0.52f
                val wellColor = Color(0xFF070A10).copy(alpha = wellAlpha)
                for (wz in listOf(1.28f, -1.22f)) {
                    for (sx in listOf(-1f, 1f)) {
                        val xOut = sx * 0.855f
                        val xIn = sx * 0.65f
                        for (k in 0 until 10) {
                            val a0 = (k.toFloat() / 10f) * PI.toFloat()
                            val a1 = ((k + 1).toFloat() / 10f) * PI.toFloat()
                            val rW = 0.388f
                            coreFaces.addQuad(
                                Vec3(xOut, -0.18f + sin(a0) * rW, wz + cos(a0) * rW),
                                Vec3(xIn, -0.18f + sin(a0) * rW, wz + cos(a0) * rW),
                                Vec3(xIn, -0.18f + sin(a1) * rW, wz + cos(a1) * rW),
                                Vec3(xOut, -0.18f + sin(a1) * rW, wz + cos(a1) * rW),
                                wellColor, null, 0f, 4f,
                            )
                        }
                    }
                }
            }

            // =========================================================================
            // STAGE B: Internals, Sculpted Powertrain, Seats & Modules (skipped in SOLID!)
            // =========================================================================
            val isEv = scene.fuelType.isElectricDrive && !scene.fuelType.isHybrid
            val ect = scene.coolantTempC ?: 40.0
            val egt = scene.egtTempC ?: 180.0
            val ectColor = thermalColor(ect, warm = 90.0, hot = 102.0, cold = Color(0xFF26C6DA))
            val egtColor = thermalColor(egt, warm = 520.0, hot = 780.0, cold = Color(0xFF607D9B))
            val cylCount = engineSpec?.pistonCount?.takeIf { it > 0 } ?: 4
            val layout = engineSpec?.layoutLabel ?: "I4"
            val isVBank = layout.startsWith("V") && cylCount >= 6
            val isBoxer = layout.startsWith("H") && cylCount >= 4

            if (!isSolid) {
                // Cabin seating & dashboard cockpit
                val seatCol = Color(0xFF192434).copy(alpha = 0.86f)
                val seatEdge = Color(0xFF475569).copy(alpha = 0.38f)
                for (sx in listOf(-0.36f, 0.36f)) {
                    coreFaces.addBox(sx, -0.02f, 0.06f, 0.21f, 0.052f, 0.23f, seatCol, seatEdge, 0.55f, 4f)
                    coreFaces.addBox(sx, 0.28f, -0.11f, 0.195f, 0.24f, 0.05f, seatCol, seatEdge, 0.55f, 4f)
                    coreFaces.addBox(sx, 0.58f, -0.15f, 0.10f, 0.072f, 0.042f, seatCol, seatEdge, 0.5f, 4f)
                }
                coreFaces.addBox(0f, 0.00f, -0.78f, 0.59f, 0.058f, 0.21f, seatCol, seatEdge, 0.55f, 4f)
                coreFaces.addBox(0f, 0.30f, -0.96f, 0.57f, 0.22f, 0.056f, seatCol, seatEdge, 0.55f, 4f)
                coreFaces.addBox(0f, 0.29f, 0.58f, 0.68f, 0.095f, 0.155f, Color(0xFF16202F).copy(alpha = 0.90f), Color(0xFF4F627A).copy(alpha = 0.42f), 0.6f, 8f)
                coreFaces.addBox(0f, 0.03f, 0.18f, 0.11f, 0.10f, 0.46f, Color(0xFF131B27).copy(alpha = 0.86f), Color(0xFF475569).copy(alpha = 0.35f), 0.55f, 6f)

                if (showEngineInterior) {
                    if (isEv) {
                        coreFaces.addBox(0f, 0.02f, 1.18f, 0.34f, 0.16f, 0.27f, Color(0xFF163D52), OfficialCyan.copy(alpha = 0.85f), 0.9f, 24f)
                        coreFaces.addBox(0f, 0.21f, 1.18f, 0.28f, 0.058f, 0.21f, Color(0xFF0E2C3C), OfficialCyan.copy(alpha = 0.9f), 0.8f, 22f)
                    } else {
                        val engHealth = scene.partById(Car3dPartId.ENGINE_BLOCK)?.health ?: PartHealth.NO_DATA
                        val engTint = healthColor(engHealth, neutral = Color(0xFF6B7F99))
                        val blockHalfW = if (isVBank || isBoxer) 0.36f else 0.21f
                        val blockHalfL = 0.28f + (cylCount.coerceAtMost(8) * 0.030f)
                        // Machined aluminum engine block + dark oil sump pan
                        coreFaces.addBox(0f, -0.09f, 1.22f, blockHalfW * 0.82f, 0.055f, blockHalfL * 0.92f, Color(0xFF1A222E), Color(0xFF475569).copy(alpha = 0.65f), 0.65f, 16f)
                        coreFaces.addBox(0f, 0.05f, 1.22f, blockHalfW, 0.145f, blockHalfL, engTint.copy(alpha = 0.66f), engTint.copy(alpha = 0.92f), 0.9f, 24f)
                        // Valve / cam covers + intake plenum runners
                        if (isVBank || isBoxer) {
                            coreFaces.addBox(-0.24f, 0.22f, 1.22f, 0.115f, 0.058f, blockHalfL - 0.03f, Color(0xFF283548), engTint.copy(alpha = 0.92f), 0.8f, 26f)
                            coreFaces.addBox(0.24f, 0.22f, 1.22f, 0.115f, 0.058f, blockHalfL - 0.03f, Color(0xFF283548), engTint.copy(alpha = 0.92f), 0.8f, 26f)
                            // Central brushed magnesium intake plenum ridge
                            coreFaces.addBox(0f, 0.27f, 1.22f, 0.125f, 0.055f, blockHalfL - 0.04f, Color(0xFF3E4E63), Color(0xFF94A3B8).copy(alpha = 0.72f), 0.75f, 32f)
                        } else {
                            coreFaces.addBox(0f, 0.22f, 1.22f, 0.155f, 0.058f, blockHalfL - 0.03f, Color(0xFF283548), engTint.copy(alpha = 0.92f), 0.8f, 26f)
                        }

                        // Twin intake ducts (dual intake) or single sculpted airbox
                        if (scene.hasDualIntake) {
                            coreFaces.addBox(0.35f, 0.26f, 1.38f, 0.085f, 0.052f, 0.26f, Color(0xFF0E4A5C).copy(alpha = 0.88f), OfficialCyan.copy(alpha = 0.92f), 0.75f, 24f)
                            coreFaces.addBox(-0.35f, 0.26f, 1.38f, 0.085f, 0.052f, 0.26f, Color(0xFF0E4A5C).copy(alpha = 0.88f), OfficialCyan.copy(alpha = 0.92f), 0.75f, 24f)
                        } else {
                            coreFaces.addBox(0.30f, 0.25f, 1.34f, 0.115f, 0.052f, 0.26f, Color(0xFF174050).copy(alpha = 0.86f), OfficialCyan.copy(alpha = 0.85f), 0.75f, 22f)
                        }
                        // Anodized fuel rail(s)
                        coreFaces.addBox(-0.24f, 0.26f, 1.20f, 0.034f, 0.030f, blockHalfL - 0.05f, AmberWarning.copy(alpha = 0.78f), AmberWarning.copy(alpha = 0.95f), 0.65f, 28f)
                        if (isVBank || isBoxer) {
                            coreFaces.addBox(0.24f, 0.26f, 1.20f, 0.034f, 0.030f, blockHalfL - 0.05f, AmberWarning.copy(alpha = 0.78f), AmberWarning.copy(alpha = 0.95f), 0.65f, 28f)
                        }

                        // Ribbed transmission bellhousing + rear propshaft / dual exhaust system
                        coreFaces.addBox(0f, -0.06f, 0.44f, 0.20f, 0.115f, 0.34f, Color(0xFF283446), GunmetalMuted.copy(alpha = 0.65f), 0.7f, 20f)
                        coreFaces.addBox(0f, -0.15f, -0.18f, 0.040f, 0.030f, 0.96f, egtColor.copy(alpha = 0.82f), egtColor, 0.75f, 26f)
                        coreFaces.addBox(0f, -0.14f, -0.58f, 0.115f, 0.072f, 0.26f, egtColor.copy(alpha = 0.88f), egtColor, 0.9f, 24f)
                        // Branch Y-pipes into dual rear mufflers & brushed chrome exhaust tips
                        coreFaces.addBox(-0.18f, -0.14f, -1.36f, 0.032f, 0.028f, 0.34f, egtColor.copy(alpha = 0.78f), egtColor, 0.65f, 24f)
                        coreFaces.addBox(0.18f, -0.14f, -1.36f, 0.032f, 0.028f, 0.34f, egtColor.copy(alpha = 0.78f), egtColor, 0.65f, 24f)
                        coreFaces.addBox(-0.34f, -0.13f, -1.68f, 0.13f, 0.068f, 0.22f, egtColor.copy(alpha = 0.82f), egtColor, 0.75f, 24f)
                        coreFaces.addBox(0.34f, -0.13f, -1.68f, 0.13f, 0.068f, 0.22f, egtColor.copy(alpha = 0.82f), egtColor, 0.75f, 24f)
                        coreFaces.addBox(-0.42f, -0.12f, -2.02f, 0.052f, 0.038f, 0.09f, Color(0xFF94A3B8), PureWhite.copy(alpha = 0.72f), 0.75f, 38f)
                        coreFaces.addBox(0.42f, -0.12f, -2.02f, 0.052f, 0.038f, 0.09f, Color(0xFF94A3B8), PureWhite.copy(alpha = 0.72f), 0.75f, 38f)
                    }

                    // Aluminum radiator core + side end tanks
                    val radCol = if (scene.isCoolingStatusLabel == "OVERHEAT") RedlineGlow else ectColor
                    coreFaces.addBox(0f, 0.08f, 1.84f, 0.52f, 0.17f, 0.036f, radCol.copy(alpha = 0.60f), radCol.copy(alpha = 0.92f), 0.9f, 20f)
                    coreFaces.addBox(-0.55f, 0.08f, 1.84f, 0.038f, 0.185f, 0.052f, Color(0xFF1F2937), Color(0xFF64748B).copy(alpha = 0.7f), 0.65f, 16f)
                    coreFaces.addBox(0.55f, 0.08f, 1.84f, 0.038f, 0.185f, 0.052f, Color(0xFF1F2937), Color(0xFF64748B).copy(alpha = 0.7f), 0.65f, 16f)

                    if (scene.fuelType.isHighVoltageRelevant || scene.hybridSocPct != null) {
                        val socFrac = ((scene.hybridSocPct ?: 60.0) / 100.0).coerceIn(0.05, 1.0).toFloat()
                        val hvColor = if (socFrac < 0.2f) AmberWarning else TelemetryEmerald
                        coreFaces.addBox(0f, -0.15f, -0.25f, 0.56f, 0.052f, 0.74f, hvColor.copy(alpha = 0.34f), hvColor.copy(alpha = 0.85f), 0.95f, 16f)
                        coreFaces.addBox(0f, -0.14f, -0.25f - 0.70f * (1f - socFrac) * 0.5f, 0.50f, 0.04f, 0.68f * socFrac, hvColor.copy(alpha = 0.68f), null)
                    }
                }

                // Electrical & body control modules
                if (showModulesAndPower) {
                    fun addModule(partId: Car3dPartId, hx: Float, hy: Float, hz: Float, baseColor: Color) {
                        val st = scene.partById(partId)
                        val isSel = selectedPartId == partId
                        val col = if (isSel) PureWhite else healthColor(st?.health ?: PartHealth.NO_DATA, baseColor)
                        coreFaces.addBox(partId.anchorX, partId.anchorY, partId.anchorZ, hx, hy, hz, col.copy(alpha = if (isSel) 0.90f else 0.66f), col.copy(alpha = 0.95f), if (isSel) 1.5f else 0.8f, 22f)
                    }
                    addModule(Car3dPartId.BATTERY_12V_ALT, 0.125f, 0.105f, 0.145f, if (scene.isChargingActive) TelemetryEmerald else AmberWarning)
                    addModule(Car3dPartId.ECU_POWERTRAIN_ECM, 0.105f, 0.085f, 0.125f, OfficialCyan)
                    addModule(Car3dPartId.ABS_ESP_MODULE, 0.105f, 0.075f, 0.105f, CrimsonRedline)
                    addModule(Car3dPartId.EPS_STEERING, 0.50f, 0.036f, 0.044f, OfficialCyan)
                    addModule(Car3dPartId.AC_CLIMATE_UNIT, 0.14f, 0.088f, 0.095f, if (pwr.resolvedAcOn) OfficialCyan else GunmetalDim)
                    addModule(Car3dPartId.CABIN_HVAC_BCM, 0.115f, 0.078f, 0.105f, AmberWarning)
                    addModule(Car3dPartId.INSTRUMENT_CLUSTER_ADAS, 0.23f, 0.050f, 0.048f, OfficialCyan)
                    addModule(Car3dPartId.MULTIMEDIA_AUDIO, 0.14f, 0.070f, 0.020f, if (pwr.resolvedMultimediaOn) OfficialCyan else GunmetalDim)
                    // SRS / Airbag yellow safety modules (steering wheel, passenger dash & curtain rails!)
                    addModule(Car3dPartId.SRS_AIRBAG, 0.088f, 0.068f, 0.052f, Color(0xFFFACC15))
                    coreFaces.addBox(0.32f, 0.42f, 0.56f, 0.16f, 0.058f, 0.052f, Color(0xFFFACC15).copy(alpha = 0.54f), Color(0xFFFEF08A).copy(alpha = 0.88f), 0.7f, 22f)
                    // Exterior Lighting / LCM control module & Central CAN Gateway
                    addModule(Car3dPartId.EXTERIOR_LIGHTING_LCM, 0.11f, 0.055f, 0.065f, if (hlActive) Color(0xFFE0F7FF) else OfficialCyan)
                    addModule(Car3dPartId.GATEWAY_CAN_GW, 0.085f, 0.062f, 0.085f, TelemetryEmerald)
                    if (scene.fuelType.isHighVoltageRelevant || scene.hybridSocPct != null || selectedPartId == Car3dPartId.OBC_CHARGER_DCDC) {
                        addModule(Car3dPartId.OBC_CHARGER_DCDC, 0.14f, 0.075f, 0.14f, Color(0xFFFF7043))
                    }
                }
            }
            flushFaces(coreFaces)

            // Animated internals (steering wheel + spokes, shrouded radiator fan, pistons, turbos, harness)
            if (!isSolid) {
                // Steering wheel with column & 3 sporty spokes
                val swCenter = Vec3(-0.34f, 0.40f, 0.42f)
                val swRing = (0..18).map { k ->
                    val a = (k.toFloat() / 18f) * 2f * PI.toFloat()
                    Vec3(swCenter.x + cos(a) * 0.145f, swCenter.y + sin(a) * 0.145f, swCenter.z - sin(a) * 0.045f)
                }
                drawSplineCurve(swRing, Color(0xFF94A3B8).copy(alpha = 0.88f), 2.1f, camera, w, h)
                for (sa in listOf(-0.2f, PI.toFloat() + 0.2f, -PI.toFloat() * 0.5f)) {
                    drawLightStrip(
                        swCenter,
                        Vec3(swCenter.x + cos(sa) * 0.14f, swCenter.y + sin(sa) * 0.14f, swCenter.z - sin(sa) * 0.04f),
                        Color(0xFF64748B).copy(alpha = 0.85f), 1.6f, camera, w, h,
                    )
                }

                if (showEngineInterior) {
                    // Shrouded 7-blade radiator cooling fan (clean automotive CAD detail!)
                    val fanProj = Car3dProjectionMath.project(Vec3(0f, 0.08f, 1.80f), camera, w, h)
                    if (fanProj.visible) {
                        val fR = (13.5f * fanProj.scale).coerceIn(7f, 22f)
                        val fanSpeed = when {
                            scene.isCoolingStatusLabel == "ACTIVE HIGH" || scene.isCoolingStatusLabel == "OVERHEAT" -> 22f
                            scene.isCoolingActive -> 12f
                            rpm > 300f -> 4f
                            else -> 0f
                        }
                        val fAng = animPhase * fanSpeed
                        val ringCol = if (scene.isCoolingStatusLabel == "OVERHEAT") RedlineGlow else ectColor
                        drawCircle(Color(0xCC0D131D), fR, Offset(fanProj.x, fanProj.y))
                        drawCircle(ringCol.copy(alpha = 0.72f), fR, Offset(fanProj.x, fanProj.y), style = Stroke(1.8f))
                        for (b in 0..6) {
                            val a = fAng + b * (2f * PI.toFloat() / 7f)
                            val tipA = a + 0.22f
                            drawLine(
                                Color(0xFFCBD5E1).copy(alpha = 0.78f),
                                Offset(fanProj.x + cos(a) * fR * 0.24f, fanProj.y + sin(a) * fR * 0.24f),
                                Offset(fanProj.x + cos(tipA) * fR * 0.86f, fanProj.y + sin(tipA) * fR * 0.86f),
                                2.2f, StrokeCap.Round,
                            )
                        }
                        drawCircle(Color(0xFF334155), fR * 0.25f, Offset(fanProj.x, fanProj.y))
                    }

                    if (!isEv) {
                        val pistonFreq = if (rpm > 100f) (rpm / 600f).coerceIn(1.2f, 14f) else 0f
                        val shownPistons = cylCount.coerceIn(1, 8)
                        val perBank = if (isVBank || isBoxer) (shownPistons / 2).coerceAtLeast(1) else shownPistons
                        val zStart = 1.22f - ((perBank - 1) * 0.14f) * 0.5f

                        for (c in 0 until shownPistons) {
                            val bankIdx = if (isVBank || isBoxer) (c % 2) else 0
                            val rowIdx = if (isVBank || isBoxer) (c / 2) else c
                            val px = when {
                                isVBank -> if (bankIdx == 0) -0.19f else 0.19f
                                isBoxer -> if (bankIdx == 0) -0.28f else 0.28f
                                else -> 0f
                            }
                            val pz = zStart + rowIdx * 0.14f
                            val phaseOff = (c.toFloat() / shownPistons) * 2f * PI.toFloat()
                            val stroke = if (pistonFreq > 0f) sin(animPhase * pistonFreq * 2f * PI.toFloat() + phaseOff) * 0.068f else 0f
                            val pProj = Car3dProjectionMath.project(Vec3(px, 0.12f + stroke, pz), camera, w, h)
                            if (pProj.visible) {
                                val r = (4.8f * pProj.scale).coerceIn(2.6f, 9.5f)
                                val firing = pistonFreq > 0f && stroke > 0.046f
                                val cylCol = when {
                                    firing && scene.fuelType.isCompressionIgnition -> Color(0xFFFFA726)
                                    firing -> PureWhite
                                    else -> OfficialCyan.copy(alpha = 0.85f)
                                }
                                drawCircle(cylCol, radius = r, center = Offset(pProj.x, pProj.y))
                                if (firing) drawCircle(AmberWarning.copy(alpha = 0.42f), radius = r * 1.9f, center = Offset(pProj.x, pProj.y))
                            }
                        }
                        if (rpm > 300f) {
                            for (tipX in listOf(-0.42f, 0.42f)) {
                                for (i in 0..1) {
                                    val t = ((animPhase * (0.9f + rpm / 4500f) + i * 0.5f + abs(tipX)) % 1f)
                                    val exProj = Car3dProjectionMath.project(Vec3(tipX, -0.12f, -2.04f - t * 0.68f), camera, w, h)
                                    if (exProj.visible) {
                                        drawCircle(egtColor.copy(alpha = (1f - t) * 0.45f), ((4.2f + t * 10f) * exProj.scale).coerceIn(2.5f, 16f), Offset(exProj.x, exProj.y))
                                    }
                                }
                            }
                        }
                        val turboPositions = if (scene.hasDualIntake) listOf(Vec3(0.36f, 0.27f, 1.56f), Vec3(-0.36f, 0.27f, 1.56f)) else listOf(Vec3(0.31f, 0.25f, 1.52f))
                        for (tPos in turboPositions) {
                            val tProj = Car3dProjectionMath.project(tPos, camera, w, h)
                            if (tProj.visible) {
                                val rr = (5.8f * tProj.scale).coerceIn(3.6f, 10.5f)
                                val ang = animPhase * (if (rpm > 200f) 11f else 0f)
                                drawCircle(Color(0xBB0D1824), rr, Offset(tProj.x, tProj.y))
                                drawCircle(OfficialCyan.copy(alpha = 0.8f), rr, Offset(tProj.x, tProj.y), style = Stroke(1.3f))
                                for (tb in 0..4) {
                                    val a = ang + tb * (2f * PI.toFloat() / 5f)
                                    drawLine(OfficialCyan, Offset(tProj.x, tProj.y), Offset(tProj.x + cos(a) * rr * 0.82f, tProj.y + sin(a) * rr * 0.82f), 1.4f, StrokeCap.Round)
                                }
                            }
                        }
                    }
                }

                if (pwr.hasLiveVehicle) {
                    if (pwr.resolvedInteriorLightsOn) {
                        val domeProj = Car3dProjectionMath.project(Vec3(0f, 0.88f, -0.08f), camera, w, h)
                        if (domeProj.visible) {
                            val gr = (36f * domeProj.scale).coerceIn(18f, 68f)
                            drawCircle(Brush.radialGradient(listOf(Color(0xBBFFE9A8), AmberWarning.copy(alpha = 0.24f), Color.Transparent), Offset(domeProj.x, domeProj.y), gr), gr, Offset(domeProj.x, domeProj.y))
                        }
                    }
                    if (pwr.resolvedMultimediaOn) {
                        val mmProj = Car3dProjectionMath.project(Vec3(0f, 0.40f, 0.48f), camera, w, h)
                        if (mmProj.visible) drawCircle(OfficialCyan.copy(alpha = 0.46f), (11f * mmProj.scale).coerceIn(5f, 16f), Offset(mmProj.x, mmProj.y))
                    }
                    if (pwr.resolvedAcOn && pwr.resolvedAcFanLevel > 0) {
                        val flowSpeed = 0.45f + pwr.resolvedAcFanLevel * 0.25f
                        for (vx in listOf(-0.34f, 0f, 0.34f)) {
                            for (i in 0..1) {
                                val t = ((animPhase * flowSpeed + i * 0.5f + abs(vx)) % 1f)
                                val acPt = Car3dProjectionMath.project(Vec3(vx, 0.38f + t * 0.08f, 0.42f - t * 0.72f), camera, w, h)
                                if (acPt.visible) drawCircle(OfficialCyan.copy(alpha = (1f - t) * 0.78f), (3.2f * acPt.scale).coerceIn(2f, 5.5f), Offset(acPt.x, acPt.y))
                            }
                        }
                    }
                    if (scene.isChargingActive) {
                        val batProj = Car3dProjectionMath.project(Vec3(Car3dPartId.BATTERY_12V_ALT.anchorX, Car3dPartId.BATTERY_12V_ALT.anchorY, Car3dPartId.BATTERY_12V_ALT.anchorZ), camera, w, h)
                        if (batProj.visible) {
                            val pulseR = (13f + (animPhase * 18f) % 18f) * batProj.scale.coerceIn(0.6f, 1.4f)
                            drawCircle(TelemetryEmerald.copy(alpha = 0.48f), pulseR, Offset(batProj.x, batProj.y), style = Stroke(1.5f))
                        }
                    }
                }

                // Animated 12V electrical harness lines
                if (showModulesAndPower) {
                    val bat = Vec3(Car3dPartId.BATTERY_12V_ALT.anchorX, Car3dPartId.BATTERY_12V_ALT.anchorY, Car3dPartId.BATTERY_12V_ALT.anchorZ)
                    val powerTargets = listOf(
                        Car3dPartId.ECU_POWERTRAIN_ECM,
                        Car3dPartId.COOLING_RADIATOR,
                        Car3dPartId.ABS_ESP_MODULE,
                        Car3dPartId.EPS_STEERING,
                        Car3dPartId.SRS_AIRBAG,
                        Car3dPartId.EXTERIOR_LIGHTING_LCM,
                        Car3dPartId.GATEWAY_CAN_GW,
                        Car3dPartId.AC_CLIMATE_UNIT,
                        Car3dPartId.CABIN_HVAC_BCM,
                        Car3dPartId.DOORS_AND_LOCKS,
                        Car3dPartId.INTERIOR_LIGHTING,
                        Car3dPartId.MULTIMEDIA_AUDIO,
                        Car3dPartId.INSTRUMENT_CLUSTER_ADAS,
                    )
                    val busActive = pwr.hasLiveVehicle
                    val pA = Car3dProjectionMath.project(bat, camera, w, h)
                    if (pA.visible) {
                        for (target in powerTargets) {
                            val pB = Car3dProjectionMath.project(Vec3(target.anchorX, target.anchorY, target.anchorZ), camera, w, h)
                            if (!pB.visible) continue
                            val drawAmps = (scene.partById(target)?.powerDrawAmps ?: 0.0).toFloat()
                            val wireCol = when {
                                !busActive -> GunmetalDim.copy(alpha = 0.24f)
                                drawAmps >= 12f -> AmberWarning.copy(alpha = if (lod.tier >= 1) 0.56f else 0.30f)
                                else -> TelemetryEmerald.copy(alpha = if (lod.tier >= 1) 0.42f else 0.24f)
                            }
                            drawLine(wireCol, Offset(pA.x, pA.y), Offset(pB.x, pB.y), strokeWidth = if (drawAmps >= 12f) 1.9f else 1.1f)
                            if (busActive && shouldAnimate) {
                                val t = ((animPhase * (0.45f + drawAmps / 24f) + target.ordinal * 0.21f) % 1f)
                                drawCircle(wireCol.copy(alpha = 0.94f), radius = if (lod.tier >= 1) 3.2f else 2.4f, center = Offset(pA.x + (pB.x - pA.x) * t, pA.y + (pB.y - pA.y) * t))
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // STAGE C: Sculpted Crowned Fastback Shell (Opaque Satin Solid OR Frosted X-Ray)
            // =========================================================================
            if (!isHidden) {
                val shellFaces = ArrayList<DrawableFace>(380)
                val fillAlpha = if (isSolid) 1.0f else 0.13f
                val glassAlpha = if (isSolid) 0.92f else 0.22f
                val edgeAlpha = if (isSolid) 0.22f else 0.28f
                val bodyBase = if (isSolid) Color(0xFF3E4E64) else Color(0xFF3E5673)
                val bodyEdge = Color(0xFF93C5FD).copy(alpha = edgeAlpha)
                val glassBase = if (isSolid) Color(0xFF0A192F) else Color(0xFF0A4D68)
                val glassEdge = OfficialCyan.copy(alpha = if (isSolid) 0.35f else 0.46f)
                val rimGlow = Color(0xFF60D5FF)

                for (i in 0 until SMOOTH_STATIONS.size - 1) {
                    val a = SMOOTH_STATIONS[i]
                    val b = SMOOTH_STATIONS[i + 1]
                    val isSlopedWindshield = (a.yRoof - b.yRoof) > 0.06f && b.z > 0.10f
                    val isSlopedRearGlass = (b.yRoof - a.yRoof) > 0.05f && a.z < -0.45f
                    val isTopGlass = isSlopedWindshield || isSlopedRearGlass || (a.isGlass && b.isGlass && (a.yRoof > 0.56f || b.yRoof > 0.56f))
                    val roofFill = if (isTopGlass) glassBase.copy(alpha = glassAlpha) else bodyBase.copy(alpha = fillAlpha)
                    val roofEdge = if (isTopGlass) glassEdge else if (!isSolid && i % 2 == 0) bodyEdge else null
                    val upperGlass = a.yRoof - a.yBelt > 0.12f || b.yRoof - b.yBelt > 0.12f
                    val upperFill = if (upperGlass) glassBase.copy(alpha = glassAlpha) else bodyBase.copy(alpha = fillAlpha)
                    val upperEdge = if (upperGlass) glassEdge else null

                    // Crowned left & right center roof / hood panels (eliminates flat cardboard roof!)
                    shellFaces.addQuad(
                        Vec3(-a.hwRoof, a.yRoof, a.z), Vec3(0f, a.yCrown, a.z),
                        Vec3(0f, b.yCrown, b.z), Vec3(-b.hwRoof, b.yRoof, b.z),
                        fill = roofFill, stroke = roofEdge, strokeW = 0.5f, shininess = if (isTopGlass) 48f else 34f, rimTint = rimGlow,
                    )
                    shellFaces.addQuad(
                        Vec3(0f, a.yCrown, a.z), Vec3(a.hwRoof, a.yRoof, a.z),
                        Vec3(b.hwRoof, b.yRoof, b.z), Vec3(0f, b.yCrown, b.z),
                        fill = roofFill, stroke = roofEdge, strokeW = 0.5f, shininess = if (isTopGlass) 48f else 34f, rimTint = rimGlow,
                    )
                    // Upper cabin tumblehome glass / fender shoulders
                    shellFaces.addQuad(
                        Vec3(-a.hwBelt, a.yBelt, a.z), Vec3(-a.hwRoof, a.yRoof, a.z),
                        Vec3(-b.hwRoof, b.yRoof, b.z), Vec3(-b.hwBelt, b.yBelt, b.z),
                        fill = upperFill, stroke = upperEdge, strokeW = 0.45f, shininess = if (upperGlass) 48f else 28f, rimTint = rimGlow,
                    )
                    shellFaces.addQuad(
                        Vec3(a.hwBelt, a.yBelt, a.z), Vec3(a.hwRoof, a.yRoof, a.z),
                        Vec3(b.hwRoof, b.yRoof, b.z), Vec3(b.hwBelt, b.yBelt, b.z),
                        fill = upperFill, stroke = upperEdge, strokeW = 0.45f, shininess = if (upperGlass) 48f else 28f, rimTint = rimGlow,
                    )
                    // Upper sculpted character crease (belt -> mid)
                    shellFaces.addQuad(
                        Vec3(-a.hwMid, a.yMid, a.z), Vec3(-a.hwBelt, a.yBelt, a.z),
                        Vec3(-b.hwBelt, b.yBelt, b.z), Vec3(-b.hwMid, b.yMid, b.z),
                        fill = bodyBase.copy(alpha = fillAlpha), stroke = if (!isSolid && i % 3 == 0) bodyEdge.copy(alpha = edgeAlpha * 0.65f) else null, strokeW = 0.45f, shininess = 32f, rimTint = rimGlow,
                    )
                    shellFaces.addQuad(
                        Vec3(a.hwMid, a.yMid, a.z), Vec3(a.hwBelt, a.yBelt, a.z),
                        Vec3(b.hwBelt, b.yBelt, b.z), Vec3(b.hwMid, b.yMid, b.z),
                        fill = bodyBase.copy(alpha = fillAlpha), stroke = if (!isSolid && i % 3 == 0) bodyEdge.copy(alpha = edgeAlpha * 0.65f) else null, strokeW = 0.45f, shininess = 32f, rimTint = rimGlow,
                    )
                    // Lower rocker skirt (floor -> mid)
                    shellFaces.addQuad(
                        Vec3(-a.hwLow, a.yFloor, a.z), Vec3(-a.hwMid, a.yMid, a.z),
                        Vec3(-b.hwMid, b.yMid, b.z), Vec3(-b.hwLow, b.yFloor, b.z),
                        fill = (if (isSolid) Color(0xFF1F2A3A) else bodyBase).copy(alpha = fillAlpha), stroke = null, strokeW = 0.4f, shininess = 20f, rimTint = rimGlow,
                    )
                    shellFaces.addQuad(
                        Vec3(a.hwLow, a.yFloor, a.z), Vec3(a.hwMid, a.yMid, a.z),
                        Vec3(b.hwMid, b.yMid, b.z), Vec3(b.hwLow, b.yFloor, b.z),
                        fill = (if (isSolid) Color(0xFF1F2A3A) else bodyBase).copy(alpha = fillAlpha), stroke = null, strokeW = 0.4f, shininess = 20f, rimTint = rimGlow,
                    )
                }

                // Front bumper fascia + recessed slatted grille + rear diffuser valence
                val rear = SMOOTH_STATIONS.first()
                shellFaces.addQuad(
                    Vec3(-rear.hwLow, rear.yFloor, rear.z), Vec3(rear.hwLow, rear.yFloor, rear.z),
                    Vec3(rear.hwBelt, rear.yBelt, rear.z), Vec3(-rear.hwBelt, rear.yBelt, rear.z),
                    Color(0xFF182231).copy(alpha = if (isSolid) 1f else 0.72f), bodyEdge, 0.8f, 20f,
                )
                shellFaces.addBox(0f, -0.09f, rear.z - 0.01f, 0.44f, 0.055f, 0.025f, Color(0xFF0B0F17), Color(0xFF334155).copy(alpha = 0.6f), 0.6f, 16f)

                val front = SMOOTH_STATIONS.last()
                shellFaces.addQuad(
                    Vec3(-front.hwLow, front.yFloor, front.z), Vec3(front.hwLow, front.yFloor, front.z),
                    Vec3(front.hwBelt, front.yBelt, front.z), Vec3(-front.hwBelt, front.yBelt, front.z),
                    Color(0xFF0E1520).copy(alpha = if (isSolid) 1f else 0.76f), bodyEdge, 0.8f, 22f,
                )
                // Dark recessed grille opening + brushed horizontal slats + lower splitter
                shellFaces.addBox(0f, -0.01f, front.z + 0.012f, 0.34f, 0.095f, 0.018f, Color(0xFF06090F), Color(0xFF475569).copy(alpha = 0.7f), 0.65f, 22f)
                shellFaces.addBox(0f, -0.165f, front.z + 0.03f, 0.56f, 0.014f, 0.045f, Color(0xFF141C28), OfficialCyan.copy(alpha = if (isSolid) 0.32f else 0.55f), 0.65f, 30f)

                // Connected aerodynamic side mirrors WITH door stalks (zero floating box!)
                for (sx in listOf(-1f, 1f)) {
                    shellFaces.addBox(sx * 0.88f, 0.47f, 0.54f, 0.046f, 0.018f, 0.028f, Color(0xFF182230), bodyEdge, 0.55f, 22f)
                    shellFaces.addBox(sx * 0.96f, 0.50f, 0.52f, 0.072f, 0.036f, 0.056f, bodyBase.copy(alpha = if (isSolid) 1f else 0.88f), bodyEdge, 0.65f, 34f)
                }
                // Shark-fin antenna & integrated trunk ducktail lip spoiler
                shellFaces.addBox(0f, 0.99f, -0.72f, 0.018f, 0.048f, 0.085f, Color(0xFF1E293B), OfficialCyan.copy(alpha = 0.6f), 0.65f, 36f)
                shellFaces.addBox(0f, 0.50f, -1.96f, 0.64f, 0.014f, 0.050f, Color(0xFF1E293B), bodyEdge, 0.65f, 32f)

                flushFaces(shellFaces)

                // Continuous exterior CAD contour rails, grille chrome slats, B/C pillars & curved fender flares
                val railColor = OfficialCyan.copy(alpha = if (isSolid) 0.32f else 0.56f)
                drawSplineCurve(SMOOTH_STATIONS.map { Vec3(-it.hwBelt, it.yBelt, it.z) }, railColor, 1.15f, camera, w, h)
                drawSplineCurve(SMOOTH_STATIONS.map { Vec3(it.hwBelt, it.yBelt, it.z) }, railColor, 1.15f, camera, w, h)
                drawSplineCurve(SMOOTH_STATIONS.map { Vec3(-it.hwRoof, it.yRoof, it.z) }, Color(0xFFCAE9FF).copy(alpha = if (isSolid) 0.34f else 0.50f), 1.0f, camera, w, h)
                drawSplineCurve(SMOOTH_STATIONS.map { Vec3(it.hwRoof, it.yRoof, it.z) }, Color(0xFFCAE9FF).copy(alpha = if (isSolid) 0.34f else 0.50f), 1.0f, camera, w, h)
                // B-pillar mullions for crisp sedan silhouette
                for (sx in listOf(-1f, 1f)) {
                    drawLightStrip(Vec3(sx * 0.88f, 0.48f, -0.14f), Vec3(sx * 0.64f, 0.93f, -0.14f), Color(0xFF0A0F18).copy(alpha = if (isSolid) 0.95f else 0.65f), 2.8f, camera, w, h)
                }
                // Brushed chrome front grille slats
                for (gy in listOf(0.04f, -0.01f, -0.06f)) {
                    drawLightStrip(Vec3(-0.31f, gy, front.z + 0.032f), Vec3(0.31f, gy, front.z + 0.032f), Color(0xFF94A3B8).copy(alpha = 0.72f), 1.2f, camera, w, h)
                }
                // Curved fender wheel-arch flare arcs
                for (wz in listOf(1.28f, -1.22f)) {
                    for (sx in listOf(-0.92f, 0.92f)) {
                        val archPts = (0..14).map { k ->
                            val ang = (k.toFloat() / 14f) * PI.toFloat()
                            Vec3(sx, -0.18f + sin(ang) * 0.405f, wz + cos(ang) * 0.405f)
                        }
                        drawSplineCurve(archPts, Color(0xFF93C5FD).copy(alpha = if (isSolid) 0.40f else 0.52f), 1.4f, camera, w, h)
                    }
                }

                // Sculpted LED DRL/Headlight blades, Rear LED lightbar & Door Lock status strips
                val hlColor = if (hlActive) Color(0xFFE0F7FF) else OfficialCyan.copy(alpha = 0.46f)
                val hlW = if (hlActive) 4.6f else 2.5f
                drawLightStrip(Vec3(-0.62f, 0.14f, 2.11f), Vec3(-0.33f, 0.15f, 2.13f), hlColor, hlW, camera, w, h)
                drawLightStrip(Vec3(0.33f, 0.15f, 2.13f), Vec3(0.62f, 0.14f, 2.11f), hlColor, hlW, camera, w, h)
                val brakeAlpha = 0.58f + scene.brakingIntensity.coerceIn(0f, 1f) * 0.42f
                drawLightStrip(Vec3(-0.68f, 0.34f, -2.09f), Vec3(0.68f, 0.34f, -2.09f), RedlineGlow.copy(alpha = brakeAlpha), if (scene.brakingIntensity > 0.25f) 7.0f else 3.8f, camera, w, h)

                val doorCol = when (scene.doorLockLabel) {
                    "LOCKED" -> TelemetryEmerald.copy(alpha = 0.85f)
                    "UNLOCKED" -> AmberWarning.copy(alpha = 0.90f)
                    "READ-ONLY" -> CrimsonRedline.copy(alpha = 0.70f)
                    else -> GunmetalMuted.copy(alpha = 0.38f)
                }
                drawLightStrip(Vec3(-0.92f, 0.36f, -0.35f), Vec3(-0.92f, 0.36f, -0.10f), doorCol, 2.8f, camera, w, h)
                drawLightStrip(Vec3(0.92f, 0.36f, -0.35f), Vec3(0.92f, 0.36f, -0.10f), doorCol, 2.8f, camera, w, h)
            }

            // =========================================================================
            // STAGE D: Near-side wheels (razor sharp outside fenders!) + Spare TPMS
            // =========================================================================
            drawWheelGroup(nearWheels, alphaScale = 1.0f)

            if (scene.hasSpareTpms) {
                val spPt = Car3dProjectionMath.project(Vec3(0f, 0.04f, -1.48f), camera, w, h)
                if (spPt.visible && !isSolid) {
                    val spSt = scene.partById(Car3dPartId.WHEEL_SPARE)
                    val spCol = if (selectedPartId == Car3dPartId.WHEEL_SPARE) PureWhite else healthColor(spSt?.health ?: PartHealth.NO_DATA, OfficialCyan)
                    val spR = (13f * spPt.scale).coerceIn(7f, 20f)
                    drawCircle(Color(0xFF141B26), spR, Offset(spPt.x, spPt.y))
                    drawCircle(spCol, spR, Offset(spPt.x, spPt.y), style = Stroke(2.0f))
                    drawCircle(spCol.copy(alpha = 0.5f), spR * 0.45f, Offset(spPt.x, spPt.y), style = Stroke(1.1f))
                }
            }

            // Acoustic heatmap sonar rings
            if (showAcousticHeatmap) {
                val noiseAnchorMap = listOf(
                    AcousticZone.ENGINE_BAY to Vec3(0f, 0.24f, 1.24f),
                    AcousticZone.FRONT_LEFT_WHEEL to Vec3(-0.92f, -0.12f, 1.28f),
                    AcousticZone.FRONT_RIGHT_WHEEL to Vec3(0.92f, -0.12f, 1.28f),
                    AcousticZone.CABIN_FRONT to Vec3(0f, 0.54f, 0.30f),
                    AcousticZone.CABIN_REAR to Vec3(0f, 0.54f, -0.55f),
                    AcousticZone.REAR_LEFT_WHEEL to Vec3(-0.92f, -0.12f, -1.22f),
                    AcousticZone.REAR_RIGHT_WHEEL to Vec3(0.92f, -0.12f, -1.22f),
                    AcousticZone.EXHAUST_EXTERIOR to Vec3(0f, -0.12f, -1.94f),
                )
                for ((zone, pos3d) in noiseAnchorMap) {
                    val samplePart = scene.parts.firstOrNull { it.acousticZone == zone && it.noiseDb != null } ?: continue
                    val db = samplePart.noiseDb ?: continue
                    val zCol = noiseSeverityColor(samplePart.noiseSeverity ?: ZoneSeverity.NORMAL)
                    val pt = Car3dProjectionMath.project(pos3d, camera, w, h)
                    if (!pt.visible) continue
                    val intensity = ((db - 35.0) / 55.0).coerceIn(0.25, 1.0).toFloat()
                    val baseR = (24f + intensity * 40f) * pt.scale.coerceIn(0.65f, 1.45f)
                    val pulse = 1f + 0.14f * sin(animPhase * 4.5f + zone.ordinal)
                    drawCircle(Brush.radialGradient(listOf(zCol.copy(alpha = 0.32f * intensity), Color.Transparent), Offset(pt.x, pt.y), baseR * pulse), baseR * pulse, Offset(pt.x, pt.y))
                    drawCircle(zCol.copy(alpha = 0.48f), baseR * (0.62f + (animPhase * 0.65f) % 0.65f), Offset(pt.x, pt.y), style = Stroke(1.4f))
                }
            }

            // Clean compact 3D Axis Gimbal Compass (bottom-right, matching Orbit 3D)
            drawCleanCompass(camera, w, h, textMeasurer)

            // Semantic-LOD Floating Callout Pins (EXACT parity with Orbit 3D!)
            if (pinMode != PinDisplayMode.OFF) {
                val rawPins = scene.parts
                    .filter { part ->
                        Car3dTurntableEngine.shouldShowPartAtLod(part.id, lod, pinMode, selectedPartId)
                    }
                    .mapNotNull { part ->
                        val p = Car3dProjectionMath.project(
                            Vec3(part.id.anchorX, part.id.anchorY + 0.10f, part.id.anchorZ),
                            camera, w, h,
                        )
                        if (!p.visible || p.x < -70f || p.x > w + 70f || p.y < -70f || p.y > h + 70f) null else {
                            val radialDy = when (part.id) {
                                Car3dPartId.COOLING_RADIATOR, Car3dPartId.WHEEL_FL, Car3dPartId.WHEEL_FR,
                                Car3dPartId.WHEEL_RL, Car3dPartId.WHEEL_RR, Car3dPartId.HV_BATTERY_BMS, Car3dPartId.DOORS_AND_LOCKS,
                                -> 48f
                                Car3dPartId.ENGINE_BLOCK -> -78f
                                Car3dPartId.INTERIOR_LIGHTING -> -52f
                                Car3dPartId.INTAKE_TURBO -> -46f
                                else -> -38f
                            }
                            val radialDx = when (part.id) {
                                Car3dPartId.COOLING_RADIATOR -> 52f
                                Car3dPartId.BATTERY_12V_ALT -> 58f
                                Car3dPartId.WHEEL_FL, Car3dPartId.WHEEL_RL, Car3dPartId.DOORS_AND_LOCKS -> -42f
                                Car3dPartId.WHEEL_FR, Car3dPartId.WHEEL_RR -> 42f
                                Car3dPartId.EXHAUST_CAT_DPF, Car3dPartId.WHEEL_SPARE -> -38f
                                Car3dPartId.INTAKE_TURBO -> -46f
                                else -> 0f
                            }
                            ProjectedPin(
                                partId = part.id,
                                anchorX = p.x,
                                anchorY = p.y,
                                labelX = p.x + radialDx,
                                labelY = p.y + radialDy,
                                depth = if (part.id == selectedPartId) 0.1f else p.depth,
                                scale = p.scale,
                            )
                        }
                    }

                val decluttered = Car3dProjectionMath.declutterPins(
                    rawPins = rawPins,
                    viewportWidth = w,
                    viewportHeight = h,
                    minDx = if (lod == DetailLod.COMPONENT) minPinDx * 1.28f else minPinDx,
                    minDy = if (lod == DetailLod.COMPONENT) minPinDy * 1.38f else minPinDy,
                    edgePadX = edgePadX,
                    edgePadY = edgePadY,
                )
                lastPinsRef.set(decluttered)

                for (pin in decluttered) {
                    val part = scene.partById(pin.partId) ?: continue
                    drawCleanCalloutPin(
                        pin = pin,
                        part = part,
                        isSelected = selectedPartId == pin.partId,
                        showMicro = lod == DetailLod.COMPONENT,
                        engineSpec = engineSpec,
                        topology = topology,
                        textMeasurer = textMeasurer,
                    )
                }
            } else {
                lastPinsRef.set(emptyList())
            }
        }
    }
}

private fun DrawScope.drawCleanStudioStage(
    camera: Car3dCamera,
    w: Float,
    h: Float,
    headlightsOn: Boolean,
) {
    val gridY = -0.54f
    val rearPt = Car3dProjectionMath.project(Vec3(0f, gridY, -1.7f), camera, w, h)
    val frontPt = Car3dProjectionMath.project(Vec3(0f, gridY, 1.7f), camera, w, h)
    val centerPt = Car3dProjectionMath.project(Vec3(0f, gridY, 0.04f), camera, w, h)
    if (centerPt.visible) {
        val sr = (188f * centerPt.scale).coerceIn(60f, 380f)
        drawCircle(
            brush = Brush.radialGradient(listOf(Color(0xAA010205), Color(0x55030712), Color.Transparent), Offset(centerPt.x, centerPt.y), sr),
            radius = sr,
            center = Offset(centerPt.x, centerPt.y),
        )
        if (rearPt.visible && frontPt.visible) {
            drawLine(Color(0x66000000), Offset(rearPt.x, rearPt.y), Offset(frontPt.x, frontPt.y), strokeWidth = (76f * centerPt.scale).coerceIn(28f, 165f), cap = StrokeCap.Round)
        }
    }

    val segments = 72
    for ((rad, alpha) in listOf(2.42f to 0.14f, 2.74f to 0.24f)) {
        val ringColor = OfficialCyan.copy(alpha = alpha)
        val path = Path()
        var started = false
        for (i in 0..segments) {
            val a = (i.toFloat() / segments) * 2f * PI.toFloat()
            val p = Car3dProjectionMath.project(Vec3(cos(a) * rad, gridY, sin(a) * rad), camera, w, h)
            if (p.visible) {
                if (!started) { path.moveTo(p.x, p.y); started = true } else path.lineTo(p.x, p.y)
            }
        }
        drawPath(path, ringColor, style = Stroke(width = if (rad > 2.6f) 1.4f else 0.9f))
    }

    for (k in 0..35) {
        val a = (k.toFloat() / 36f) * 2f * PI.toFloat()
        val major = k % 9 == 0
        val p0 = Car3dProjectionMath.project(Vec3(cos(a) * 2.66f, gridY, sin(a) * 2.66f), camera, w, h)
        val p1 = Car3dProjectionMath.project(Vec3(cos(a) * (if (major) 2.86f else 2.74f), gridY, sin(a) * (if (major) 2.86f else 2.74f)), camera, w, h)
        if (p0.visible && p1.visible) {
            drawLine(OfficialCyan.copy(alpha = if (major) 0.55f else 0.18f), Offset(p0.x, p0.y), Offset(p1.x, p1.y), strokeWidth = if (major) 2.0f else 1.0f, cap = StrokeCap.Round)
        }
    }

    if (headlightsOn) {
        val beamPath = Path()
        for (side in listOf(-0.48f, 0.48f)) {
            val origin = Car3dProjectionMath.project(Vec3(side, gridY + 0.06f, 2.13f), camera, w, h)
            val farL = Car3dProjectionMath.project(Vec3(side - 0.36f, gridY, 3.35f), camera, w, h)
            val farR = Car3dProjectionMath.project(Vec3(side + 0.36f, gridY, 3.35f), camera, w, h)
            if (origin.visible && farL.visible && farR.visible) {
                beamPath.reset()
                beamPath.moveTo(origin.x, origin.y)
                beamPath.lineTo(farL.x, farL.y)
                beamPath.lineTo(farR.x, farR.y)
                beamPath.close()
                drawPath(
                    beamPath,
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0x40D8F6FF), OfficialCyan.copy(alpha = 0.08f), Color.Transparent),
                        start = Offset(origin.x, origin.y),
                        end = Offset((farL.x + farR.x) * 0.5f, (farL.y + farR.y) * 0.5f),
                    ),
                )
            }
        }
    }
}

private fun DrawScope.drawSplineCurve(
    pts3d: List<Vec3>,
    color: Color,
    strokeW: Float,
    camera: Car3dCamera,
    w: Float,
    h: Float,
) {
    val path = Path()
    var started = false
    for (pt in pts3d) {
        val p = Car3dProjectionMath.project(pt, camera, w, h)
        if (p.visible) {
            if (!started) { path.moveTo(p.x, p.y); started = true } else path.lineTo(p.x, p.y)
        }
    }
    if (started) {
        drawPath(path, color = color, style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawCleanCompass(
    camera: Car3dCamera,
    w: Float,
    h: Float,
    textMeasurer: TextMeasurer,
) {
    val r = 14.dp.toPx()
    val pad = 26.dp.toPx()
    val cx = w - pad
    val cy = h - pad - 2.dp.toPx()
    drawCircle(Color(0xD006080D), r + 5.dp.toPx(), Offset(cx, cy))
    drawCircle(HairlineDivider, r + 5.dp.toPx(), Offset(cx, cy), style = Stroke(1.dp.toPx()))

    val yawRad = Math.toRadians(camera.yawDeg.toDouble())
    val fx = -sin(yawRad).toFloat() * r
    val fz = -cos(yawRad).toFloat() * r * 0.58f
    val rx = cos(yawRad).toFloat() * r * 0.85f
    val rz = -sin(yawRad).toFloat() * r * 0.52f
    drawLine(OfficialCyan, Offset(cx, cy), Offset(cx + fx, cy + fz), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    drawLine(TelemetryEmerald, Offset(cx, cy), Offset(cx + rx, cy + rz), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    drawLine(AmberWarning, Offset(cx, cy), Offset(cx, cy - r * 0.62f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    val lay = textMeasurer.measure(
        String.format(Locale.US, "%+.0f°", camera.yawDeg),
        TextStyle(color = GunmetalMuted, fontSize = 7.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
    )
    drawText(lay, topLeft = Offset(cx - lay.size.width * 0.5f, cy + r + 6.dp.toPx() - lay.size.height))
}

private fun DrawScope.drawLightStrip(
    a: Vec3,
    b: Vec3,
    color: Color,
    strokeW: Float,
    camera: Car3dCamera,
    w: Float,
    h: Float,
) {
    val p0 = Car3dProjectionMath.project(a, camera, w, h)
    val p1 = Car3dProjectionMath.project(b, camera, w, h)
    if (p0.visible && p1.visible) {
        drawLine(color, Offset(p0.x, p0.y), Offset(p1.x, p1.y), strokeWidth = strokeW, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawSolid3dWheel(
    center: Vec3,
    spinRad: Float,
    rimColor: Color,
    brakingIntensity: Float,
    alphaScale: Float,
    camera: Car3dCamera,
    w: Float,
    h: Float,
) {
    val rTire = 0.355f
    val rRim = 0.245f
    val sides = 32
    val xDir = if (center.x < 0) -0.125f else 0.125f
    val outer = ArrayList<Offset>(sides)
    val inner = ArrayList<Offset>(sides)
    val rimOuter = ArrayList<Offset>(sides)

    for (i in 0 until sides) {
        val a = (i.toFloat() / sides) * 2f * PI.toFloat()
        val wy = sin(a)
        val wz = cos(a)
        val pOut = Car3dProjectionMath.project(Vec3(center.x + xDir, center.y + wy * rTire, center.z + wz * rTire), camera, w, h)
        val pIn = Car3dProjectionMath.project(Vec3(center.x - xDir, center.y + wy * rTire, center.z + wz * rTire), camera, w, h)
        val pRim = Car3dProjectionMath.project(Vec3(center.x + xDir, center.y + wy * rRim, center.z + wz * rRim), camera, w, h)
        if (!pOut.visible || !pIn.visible || !pRim.visible) return
        outer.add(Offset(pOut.x, pOut.y))
        inner.add(Offset(pIn.x, pIn.y))
        rimOuter.add(Offset(pRim.x, pRim.y))
    }

    val treadPath = Path()
    val inPath = Path().apply {
        moveTo(inner[0].x, inner[0].y)
        for (i in 1 until sides) lineTo(inner[i].x, inner[i].y)
        close()
    }
    drawPath(inPath, Color(0xFF0C1017).copy(alpha = alphaScale))

    for (i in 0 until sides) {
        val n = (i + 1) % sides
        treadPath.reset()
        treadPath.moveTo(outer[i].x, outer[i].y)
        treadPath.lineTo(outer[n].x, outer[n].y)
        treadPath.lineTo(inner[n].x, inner[n].y)
        treadPath.lineTo(inner[i].x, inner[i].y)
        treadPath.close()
        val shade = (if (i < sides / 2) Color(0xFF1D2736) else Color(0xFF0E141F)).copy(alpha = alphaScale)
        drawPath(treadPath, shade)
    }

    val tirePath = Path().apply {
        moveTo(outer[0].x, outer[0].y)
        for (i in 1 until sides) lineTo(outer[i].x, outer[i].y)
        close()
    }
    drawPath(tirePath, Color(0xFF0F1622).copy(alpha = alphaScale))
    drawPath(tirePath, Color(0xFF334155).copy(alpha = 0.72f * alphaScale), style = Stroke(1.3f, join = StrokeJoin.Round))

    val rimPath = Path().apply {
        moveTo(rimOuter[0].x, rimOuter[0].y)
        for (i in 1 until sides) lineTo(rimOuter[i].x, rimOuter[i].y)
        close()
    }
    drawPath(rimPath, Color(0xFF141D2A).copy(alpha = alphaScale))
    drawPath(rimPath, rimColor.copy(alpha = 0.88f * alphaScale), style = Stroke(1.8f, join = StrokeJoin.Round))

    val hub = Car3dProjectionMath.project(Vec3(center.x + xDir, center.y, center.z), camera, w, h)
    if (hub.visible) {
        val discPts = (0 until 20).mapNotNull { k ->
            val a = (k.toFloat() / 20f) * 2f * PI.toFloat()
            val p = Car3dProjectionMath.project(Vec3(center.x + xDir * 0.76f, center.y + sin(a) * rRim * 0.68f, center.z + cos(a) * rRim * 0.68f), camera, w, h)
            if (p.visible) Offset(p.x, p.y) else null
        }
        if (discPts.size == 20) {
            val dPath = Path().apply {
                moveTo(discPts[0].x, discPts[0].y)
                for (i in 1 until discPts.size) lineTo(discPts[i].x, discPts[i].y)
                close()
            }
            val rotorCol = (if (brakingIntensity > 0.25f) Color(0xFFEA580C).copy(alpha = 0.72f) else Color(0xFF64748B).copy(alpha = 0.56f))
            drawPath(dPath, rotorCol.copy(alpha = rotorCol.alpha * alphaScale))
        }
        val calZ = if (center.z > 0) center.z - rRim * 0.58f else center.z + rRim * 0.58f
        val calPt = Car3dProjectionMath.project(Vec3(center.x + xDir * 0.86f, center.y + 0.04f, calZ), camera, w, h)
        if (calPt.visible) {
            val calColor = if (brakingIntensity > 0.2f) RedlineGlow else CrimsonRedline.copy(alpha = 0.90f)
            drawCircle(calColor.copy(alpha = calColor.alpha * alphaScale), (4.4f * hub.scale).coerceIn(2.6f, 8.5f), Offset(calPt.x, calPt.y))
        }

        for (s in 0..4) {
            for (twin in listOf(-0.085f, 0.085f)) {
                val a = spinRad + s * (2f * PI.toFloat() / 5f) + twin
                val spokePt = Car3dProjectionMath.project(
                    Vec3(center.x + xDir, center.y + sin(a) * rRim * 0.96f, center.z + cos(a) * rRim * 0.96f),
                    camera, w, h,
                )
                if (spokePt.visible) {
                    drawLine(rimColor.copy(alpha = 0.92f * alphaScale), Offset(hub.x, hub.y), Offset(spokePt.x, spokePt.y), strokeWidth = 1.65f, cap = StrokeCap.Round)
                }
            }
        }
        val capR = (4.2f * hub.scale).coerceIn(2.5f, 7.5f)
        drawCircle(Color(0xFF0F172A).copy(alpha = alphaScale), capR, Offset(hub.x, hub.y))
        drawCircle(rimColor.copy(alpha = alphaScale), capR, Offset(hub.x, hub.y), style = Stroke(1.3f))
    }
}

private fun DrawScope.drawCleanCalloutPin(
    pin: ProjectedPin,
    part: Car3dPartState,
    isSelected: Boolean,
    showMicro: Boolean,
    engineSpec: EngineGeometrySpec?,
    topology: ElectricalTopologySnapshot?,
    textMeasurer: TextMeasurer,
) {
    val accent = if (isSelected) OfficialCyan else healthColor(part.health, GunmetalMuted)
    val anchor = Offset(pin.anchorX, pin.anchorY)
    val labelPos = Offset(pin.labelX, pin.labelY)

    drawLine(accent.copy(alpha = if (isSelected) 0.95f else 0.58f), anchor, labelPos, strokeWidth = if (isSelected) 2.2f else 1.25f)
    drawCircle(accent.copy(alpha = 0.28f), if (isSelected) 9.5f else 6.2f, anchor)
    drawCircle(accent, if (isSelected) 4.4f else 3.1f, anchor)

    val labelStyle = TextStyle(color = if (isSelected) PureWhite else Color(0xFFDCE6F2), fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    val valStyle = TextStyle(color = accent, fontSize = 10.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
    val microStyle = TextStyle(color = Color(0xFF94A3B8), fontSize = 7.5.sp, fontFamily = FontFamily.Monospace)

    val valStr = if (part.badgeUnit.isNotBlank()) "${part.badgeValue} ${part.badgeUnit}" else part.badgeValue
    val topLay = textMeasurer.measure(part.shortLabel.uppercase(Locale.US), labelStyle)
    val botLay = textMeasurer.measure(valStr, valStyle)

    val microTag = if (showMicro && engineSpec != null && topology != null) {
        Car3dTurntableEngine.buildMicroDetail(part, engineSpec, topology)
    } else null
    val m1Lay = microTag?.let { textMeasurer.measure(it.line1, microStyle.copy(color = OfficialCyan.copy(alpha = 0.92f))) }
    val m2Lay = microTag?.let { textMeasurer.measure(it.line2, microStyle) }

    val padH = 10f
    val padV = 5f
    val textW = maxOf(topLay.size.width, botLay.size.width, m1Lay?.size?.width ?: 0, m2Lay?.size?.width ?: 0)
    val extraH = (m1Lay?.size?.height ?: 0) + (m2Lay?.size?.height ?: 0)
    val pillW = textW + padH * 2f
    val pillH = topLay.size.height + botLay.size.height + extraH + padV * 2f - 2f
    val left = labelPos.x - pillW * 0.5f
    val top = labelPos.y - pillH * 0.5f

    drawRoundRect(Color(0xEB06080D), Offset(left, top), Size(pillW, pillH), CornerRadius(10f, 10f))
    drawRoundRect(accent.copy(alpha = if (isSelected) 1f else 0.78f), Offset(left, top), Size(pillW, pillH), CornerRadius(10f, 10f), style = Stroke(if (isSelected) 2.2f else 1.2f))
    drawText(topLay, topLeft = Offset(labelPos.x - topLay.size.width * 0.5f, top + padV - 1f))
    drawText(botLay, topLeft = Offset(labelPos.x - botLay.size.width * 0.5f, top + padV + topLay.size.height - 3f))
    if (m1Lay != null) {
        val y1 = top + padV + topLay.size.height + botLay.size.height - 2f
        drawText(m1Lay, topLeft = Offset(labelPos.x - m1Lay.size.width * 0.5f, y1))
        if (m2Lay != null) {
            drawText(m2Lay, topLeft = Offset(labelPos.x - m2Lay.size.width * 0.5f, y1 + m1Lay.size.height - 1f))
        }
    }
}

internal fun healthColor(health: PartHealth, neutral: Color = OfficialCyan): Color = when (health) {
    PartHealth.OPTIMAL -> TelemetryEmerald
    PartHealth.SIMULATED -> OfficialCyan
    PartHealth.WATCH -> AmberWarning
    PartHealth.WARNING -> AmberWarning
    PartHealth.FAULT -> RedlineGlow
    PartHealth.NO_DATA -> neutral
}

internal fun noiseSeverityColor(severity: ZoneSeverity): Color = when (severity) {
    ZoneSeverity.QUIET -> OfficialCyan
    ZoneSeverity.NORMAL -> TelemetryEmerald
    ZoneSeverity.ELEVATED -> AmberWarning
    ZoneSeverity.ABNORMAL -> RedlineGlow
}

private fun thermalColor(tempC: Double, warm: Double, hot: Double, cold: Color): Color = when {
    tempC >= hot -> RedlineGlow
    tempC >= warm -> AmberWarning
    tempC >= warm * 0.65 -> TelemetryEmerald
    else -> cold
}
