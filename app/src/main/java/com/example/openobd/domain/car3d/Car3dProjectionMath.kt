package com.example.openobd.domain.car3d

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

data class Vec3(val x: Float, val y: Float, val z: Float)

data class Car3dCamera(
    val yawDeg: Float = CarCameraPreset.HERO_3_4.yawDeg,
    val pitchDeg: Float = CarCameraPreset.HERO_3_4.pitchDeg,
    val zoom: Float = CarCameraPreset.HERO_3_4.zoom,
    val panY: Float = CarCameraPreset.HERO_3_4.panY,
    val panX: Float = 0f,
) {
    fun clamped(): Car3dCamera = copy(
        yawDeg = normalizeAngleDeg(yawDeg),
        pitchDeg = pitchDeg.coerceIn(-28f, 84f),
        zoom = zoom.coerceIn(0.68f, 3.40f),
        panY = panY.coerceIn(-0.48f, 0.48f),
        panX = panX.coerceIn(-0.48f, 0.48f),
    )

    companion object {
        fun normalizeAngleDeg(deg: Float): Float {
            var a = deg % 360f
            if (a > 180f) a -= 360f
            if (a < -180f) a += 360f
            return a
        }

        fun lerpAngleDeg(from: Float, to: Float, t: Float): Float {
            val delta = normalizeAngleDeg(to - from)
            return normalizeAngleDeg(from + delta * t)
        }

        fun lerp(from: Car3dCamera, to: Car3dCamera, t: Float): Car3dCamera {
            val k = t.coerceIn(0f, 1f)
            return Car3dCamera(
                yawDeg = lerpAngleDeg(from.yawDeg, to.yawDeg, k),
                pitchDeg = from.pitchDeg + (to.pitchDeg - from.pitchDeg) * k,
                zoom = from.zoom + (to.zoom - from.zoom) * k,
                panY = from.panY + (to.panY - from.panY) * k,
                panX = from.panX + (to.panX - from.panX) * k,
            )
        }

        /** Smart focus camera preset targeting any individual component inside the CAD Mesh viewport. */
        fun optimalFocusFor(partId: Car3dPartId): Car3dCamera = when (partId) {
            Car3dPartId.COOLING_RADIATOR -> Car3dCamera(yawDeg = 18f, pitchDeg = 18f, zoom = 2.25f, panY = 0.08f)
            Car3dPartId.ENGINE_BLOCK, Car3dPartId.INTAKE_TURBO, Car3dPartId.FUEL_INJECTION -> Car3dCamera(yawDeg = 42f, pitchDeg = 30f, zoom = 2.30f, panY = 0.14f)
            Car3dPartId.BATTERY_12V_ALT, Car3dPartId.ABS_ESP_MODULE -> Car3dCamera(yawDeg = -36f, pitchDeg = 28f, zoom = 2.25f, panY = 0.12f)
            Car3dPartId.ECU_POWERTRAIN_ECM -> Car3dCamera(yawDeg = 50f, pitchDeg = 30f, zoom = 2.30f, panY = 0.10f)
            Car3dPartId.EPS_STEERING, Car3dPartId.TRANSMISSION_TCM -> Car3dCamera(yawDeg = 54f, pitchDeg = 20f, zoom = 2.15f, panY = -0.02f)
            Car3dPartId.HV_BATTERY_BMS -> Car3dCamera(yawDeg = 22f, pitchDeg = 68f, zoom = 1.95f, panY = 0.0f)
            Car3dPartId.CABIN_HVAC_BCM, Car3dPartId.AC_CLIMATE_UNIT, Car3dPartId.MULTIMEDIA_AUDIO, Car3dPartId.INSTRUMENT_CLUSTER_ADAS -> Car3dCamera(yawDeg = 58f, pitchDeg = 32f, zoom = 2.20f, panY = 0.18f)
            Car3dPartId.INTERIOR_LIGHTING -> Car3dCamera(yawDeg = 72f, pitchDeg = 26f, zoom = 2.05f, panY = 0.24f)
            Car3dPartId.DOORS_AND_LOCKS -> Car3dCamera(yawDeg = -84f, pitchDeg = 14f, zoom = 2.05f, panY = 0.08f)
            Car3dPartId.EXHAUST_CAT_DPF, Car3dPartId.WHEEL_SPARE -> Car3dCamera(yawDeg = 148f, pitchDeg = 16f, zoom = 2.15f, panY = 0.02f)
            Car3dPartId.WHEEL_FL -> Car3dCamera(yawDeg = -64f, pitchDeg = 12f, zoom = 2.25f, panY = -0.04f)
            Car3dPartId.WHEEL_FR -> Car3dCamera(yawDeg = 64f, pitchDeg = 12f, zoom = 2.25f, panY = -0.04f)
            Car3dPartId.WHEEL_RL -> Car3dCamera(yawDeg = -118f, pitchDeg = 12f, zoom = 2.25f, panY = -0.04f)
            Car3dPartId.WHEEL_RR -> Car3dCamera(yawDeg = 118f, pitchDeg = 12f, zoom = 2.25f, panY = -0.04f)
            Car3dPartId.SRS_AIRBAG -> Car3dCamera(yawDeg = -52f, pitchDeg = 26f, zoom = 2.25f, panY = 0.14f)
            Car3dPartId.EXTERIOR_LIGHTING_LCM -> Car3dCamera(yawDeg = 16f, pitchDeg = 14f, zoom = 2.20f, panY = 0.04f)
            Car3dPartId.OBC_CHARGER_DCDC -> Car3dCamera(yawDeg = -142f, pitchDeg = 22f, zoom = 2.20f, panY = 0.06f)
            Car3dPartId.GATEWAY_CAN_GW -> Car3dCamera(yawDeg = 46f, pitchDeg = 28f, zoom = 2.20f, panY = 0.14f)
        }.clamped()
    }
}

data class ProjectedPoint(
    val x: Float,
    val y: Float,
    val depth: Float,
    val scale: Float,
    val visible: Boolean,
)

data class ProjectedPin(
    val partId: Car3dPartId,
    val anchorX: Float,
    val anchorY: Float,
    val labelX: Float,
    val labelY: Float,
    val depth: Float,
    val scale: Float,
)

/**
 * Pure-Kotlin perspective projection & hit-testing math for the interactive 3D car viewport.
 * Coordinate convention: `+X` = passenger/right, `+Y` = up, `+Z` = front bumper.
 */
object Car3dProjectionMath {

    private const val CAMERA_DISTANCE = 6.6f
    private const val BASE_FOV_FACTOR = 1.18f

    fun project(
        point: Vec3,
        camera: Car3dCamera,
        viewportWidth: Float,
        viewportHeight: Float,
    ): ProjectedPoint {
        if (viewportWidth <= 0f || viewportHeight <= 0f) {
            return ProjectedPoint(0f, 0f, 0f, 0f, visible = false)
        }
        val yawRad = Math.toRadians(camera.yawDeg.toDouble())
        val pitchRad = Math.toRadians(camera.pitchDeg.toDouble())

        val cosY = cos(yawRad).toFloat()
        val sinY = sin(yawRad).toFloat()
        val cosP = cos(pitchRad).toFloat()
        val sinP = sin(pitchRad).toFloat()

        // Rotate around Y (yaw)
        val rx = point.x * cosY + point.z * sinY
        val rz1 = -point.x * sinY + point.z * cosY

        // Rotate around X (pitch)
        val ry = point.y * cosP - rz1 * sinP
        val rz = point.y * sinP + rz1 * cosP

        val camZ = CAMERA_DISTANCE / camera.zoom - rz
        if (camZ <= 0.6f) {
            return ProjectedPoint(0f, 0f, camZ, 0f, visible = false)
        }

        val minDim = min(viewportWidth, viewportHeight)
        val focal = minDim * BASE_FOV_FACTOR
        val perspective = focal / camZ

        val screenX = viewportWidth * (0.5f + camera.panX * 0.35f) + rx * perspective
        val screenY = viewportHeight * (0.52f + camera.panY * 0.35f) - ry * perspective
        return ProjectedPoint(
            x = screenX,
            y = screenY,
            depth = camZ,
            scale = perspective / (minDim * 0.22f),
            visible = true,
        )
    }

    /**
     * Nudges closely stacked projected callout pins apart vertically so badges remain legible
     * on compact phone screens and across arbitrary orbit angles.
     */
    fun declutterPins(
        rawPins: List<ProjectedPin>,
        viewportWidth: Float,
        viewportHeight: Float,
        minDx: Float,
        minDy: Float,
        edgePadX: Float,
        edgePadY: Float,
    ): List<ProjectedPin> {
        if (rawPins.size <= 1) return rawPins
        val sorted = rawPins.sortedBy { it.labelY }.toMutableList()
        val maxY = (viewportHeight - edgePadY).coerceAtLeast(edgePadY)
        val maxX = (viewportWidth - edgePadX).coerceAtLeast(edgePadX)
        for (pass in 0 until 6) {
            for (i in 1 until sorted.size) {
                for (j in 0 until i) {
                    val cur = sorted[i]
                    val prev = sorted[j]
                    val dx = cur.labelX - prev.labelX
                    val absDx = abs(dx)
                    val dy = cur.labelY - prev.labelY
                    val absDy = abs(dy)
                    if (absDx < minDx && absDy < minDy) {
                        val pushY = (minDy - absDy) * 0.54f + 1.2f
                        val newCurY = (cur.labelY + pushY).coerceIn(edgePadY, maxY)
                        val newPrevY = (prev.labelY - pushY * 0.50f).coerceIn(edgePadY, maxY)
                        // Gently fan apart horizontally if pins hit vertical limits or overlap tightly
                        val stuckVert = abs(newCurY - newPrevY) < minDy * 0.88f
                        val pushX = if (stuckVert && pass >= 1) (minDx - absDx) * 0.28f + 2f else 0f
                        val dirX = if (dx >= 0f) 1f else -1f
                        sorted[i] = cur.copy(
                            labelX = (cur.labelX + dirX * pushX).coerceIn(edgePadX, maxX),
                            labelY = newCurY,
                        )
                        sorted[j] = prev.copy(
                            labelX = (prev.labelX - dirX * pushX * 0.65f).coerceIn(edgePadX, maxX),
                            labelY = newPrevY,
                        )
                    }
                }
            }
        }
        return sorted.map { p ->
            p.copy(
                labelX = p.labelX.coerceIn(edgePadX, maxX),
                labelY = p.labelY.coerceIn(edgePadY, maxY),
            )
        }.sortedByDescending { it.depth }
    }

    fun hitTestPin(
        tapX: Float,
        tapY: Float,
        pins: List<ProjectedPin>,
        radiusPx: Float,
    ): Car3dPartId? {
        var best: Car3dPartId? = null
        var bestScore = Float.MAX_VALUE
        for (pin in pins) {
            val dLabel = hypot(tapX - pin.labelX, tapY - pin.labelY)
            val dAnchor = hypot(tapX - pin.anchorX, tapY - pin.anchorY)
            val d = min(dLabel, dAnchor)
            if (d <= radiusPx) {
                // Slightly prefer nearer (lower depth) pins when distances tie
                val score = d + pin.depth * 0.4f
                if (score < bestScore) {
                    bestScore = score
                    best = pin.partId
                }
            }
        }
        return best
    }

    /** Generates 8 corners of an axis-aligned 3D box centered at `(cx, cy, cz)`. */
    fun boxVertices(
        cx: Float,
        cy: Float,
        cz: Float,
        hx: Float,
        hy: Float,
        hz: Float,
    ): List<Vec3> = listOf(
        Vec3(cx - hx, cy - hy, cz - hz), // 0
        Vec3(cx + hx, cy - hy, cz - hz), // 1
        Vec3(cx + hx, cy + hy, cz - hz), // 2
        Vec3(cx - hx, cy + hy, cz - hz), // 3
        Vec3(cx - hx, cy - hy, cz + hz), // 4
        Vec3(cx + hx, cy - hy, cz + hz), // 5
        Vec3(cx + hx, cy + hy, cz + hz), // 6
        Vec3(cx - hx, cy + hy, cz + hz), // 7
    )

    val BOX_FACES: List<IntArray> = listOf(
        intArrayOf(0, 1, 2, 3), // rear
        intArrayOf(4, 5, 6, 7), // front
        intArrayOf(0, 4, 7, 3), // left
        intArrayOf(1, 5, 6, 2), // right
        intArrayOf(3, 2, 6, 7), // top
        intArrayOf(0, 1, 5, 4), // bottom
    )
}
