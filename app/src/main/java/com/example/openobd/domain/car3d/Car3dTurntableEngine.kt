package com.example.openobd.domain.car3d

import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Semantic Level-of-Detail tier driven smoothly by camera zoom factor.
 */
enum class DetailLod(val tier: Int, val label: String, val hint: String) {
    OVERVIEW(0, "Overview", "Pinch in or tap a part to inspect subsystems"),
    SUBSYSTEM(1, "Subsystems", "Zoom past 2.0× for wire gauges, ECU IDs & PIDs"),
    COMPONENT(2, "Micro-Detail", "Showing ECU addresses, fuses, AWG & live PID tags"),
    ;

    companion object {
        fun fromZoom(zoom: Float): DetailLod = when {
            zoom >= 2.0f -> COMPONENT
            zoom >= 1.35f -> SUBSYSTEM
            else -> OVERVIEW
        }
    }
}

/**
 * Calibrated studio turntable angle frames matching bundled photorealistic X-ray renders.
 */
enum class TurntableAngleFrame(val yawDeg: Float, val shortLabel: String) {
    FRONT_0(0f, "Front"),
    FRONT_RIGHT_45(45f, "Front 3/4"),
    RIGHT_SIDE_90(90f, "Right"),
    REAR_RIGHT_135(135f, "Rear 3/4"),
    REAR_180(180f, "Rear"),
    REAR_LEFT_225(225f, "Rear-L 3/4"),
    LEFT_SIDE_270(270f, "Left"),
    FRONT_LEFT_315(315f, "Front-L 3/4"),
    ;

    companion object {
        val RING: List<TurntableAngleFrame> = entries
    }
}

data class TurntableBlend(
    val primary: TurntableAngleFrame,
    val secondary: TurntableAngleFrame,
    val secondaryWeight: Float, // 0f = 100% primary .. 0.5f = midpoint
    val normalizedYawDeg: Float, // 0..360
)

data class TurntableAnchor2d(
    val normX: Float,
    val normY: Float,
    val labelOffsetX: Float = 0f,
    val labelOffsetY: Float = -0.14f,
    val isVisible: Boolean = true,
)

data class TurntableFocusSpec(
    val yawDeg: Float,
    val zoom: Float,
    val isTopDown: Boolean = false,
)

data class PanZoomState(
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
)

data class MicroDetailTag(
    val partId: Car3dPartId,
    val line1: String, // e.g. "0x7E0→7E8 · PID 010C"
    val line2: String, // e.g. "14 AWG · 20A · 6P/24V"
)

/**
 * Pure-Kotlin 360° turntable angle blender, real-world-to-image anchor interpolator,
 * focal-point pinch zoom math, and 3-tier semantic LOD resolver for Orbit 3D.
 */
object Car3dTurntableEngine {

    const val MIN_ZOOM = 1.0f
    const val MAX_ZOOM = 4.0f

    fun normalizeYaw360(yawDeg: Float): Float {
        var a = yawDeg % 360f
        if (a < 0f) a += 360f
        return a
    }

    /**
     * Finds the two bracketing 45° turntable frames for any continuous yaw in (-inf, +inf)
     * and computes a smooth cosine-eased crossfade weight.
     */
    fun resolveBlend(yawDeg: Float): TurntableBlend {
        val norm = normalizeYaw360(yawDeg)
        val step = 45f
        val idx0 = (norm / step).toInt().coerceIn(0, TurntableAngleFrame.RING.lastIndex)
        val idx1 = (idx0 + 1) % TurntableAngleFrame.RING.size
        val localFrac = ((norm - idx0 * step) / step).coerceIn(0f, 1f)
        // Cosine S-curve prevents sudden velocity spikes at frame boundaries
        val eased = (0.5 - 0.5 * cos(localFrac * PI)).toFloat()
        return if (eased <= 0.5f) {
            TurntableBlend(
                primary = TurntableAngleFrame.RING[idx0],
                secondary = TurntableAngleFrame.RING[idx1],
                secondaryWeight = eased,
                normalizedYawDeg = norm,
            )
        } else {
            TurntableBlend(
                primary = TurntableAngleFrame.RING[idx1],
                secondary = TurntableAngleFrame.RING[idx0],
                secondaryWeight = 1f - eased,
                normalizedYawDeg = norm,
            )
        }
    }

    /**
     * Computes exact 3D-turntable-projected anchor coordinates for any part across ANY yaw angle.
     * Calibrated specifically to match the 16:9 studio cutaway sedan silhouette framing.
     *
     * Note on vehicle axis convention:
     * +Z = Front nose, -Z = Rear tail, +X = Driver/Right side (visual matching studio renders),
     * +Y = Roof/Up.
     */
    fun projectAnchorForYaw(
        partId: Car3dPartId,
        yawDeg: Float,
        isTopDown: Boolean = false,
        frameOverrideMap: Map<TurntableAngleFrame, Map<Car3dPartId, TurntableAnchor2d>> = CALIBRATED_OVERRIDES,
    ): TurntableAnchor2d {
        if (isTopDown) {
            return TOP_DOWN_ANCHORS[partId] ?: projectProcedural(partId, 90f, isTopDown = true)
        }
        val blend = resolveBlend(yawDeg)
        val a0 = frameOverrideMap[blend.primary]?.get(partId)
            ?: projectProcedural(partId, blend.primary.yawDeg, isTopDown = false)
        val a1 = frameOverrideMap[blend.secondary]?.get(partId)
            ?: projectProcedural(partId, blend.secondary.yawDeg, isTopDown = false)
        val w = blend.secondaryWeight
        return TurntableAnchor2d(
            normX = a0.normX + (a1.normX - a0.normX) * w,
            normY = a0.normY + (a1.normY - a0.normY) * w,
            labelOffsetX = a0.labelOffsetX + (a1.labelOffsetX - a0.labelOffsetX) * w,
            labelOffsetY = a0.labelOffsetY + (a1.labelOffsetY - a0.labelOffsetY) * w,
            isVisible = if (w < 0.5f) a0.isVisible else a1.isVisible,
        )
    }

    private fun projectProcedural(partId: Car3dPartId, yawDeg: Float, isTopDown: Boolean): TurntableAnchor2d {
        if (isTopDown) {
            // Nose points RIGHT (+Z -> +X screen), Left/Right maps to screen Y
            val nx = (0.50f + partId.anchorZ * 0.175f).coerceIn(0.12f, 0.88f)
            val ny = (0.50f - partId.anchorX * 0.21f).coerceIn(0.16f, 0.84f)
            return TurntableAnchor2d(nx, ny, if (partId.anchorZ > 0f) 0.04f else -0.04f, if (partId.anchorX >= 0f) -0.14f else 0.14f)
        }
        val rad = Math.toRadians(yawDeg.toDouble())
        val sinY = kotlin.math.sin(rad).toFloat()
        val cosY = cos(rad).toFloat()
        // At yaw = 0° (Front): nose (+Z) points toward camera
        // At yaw = 90° (Right Side): nose (+Z) points RIGHT (+screenX)
        // At yaw = 180° (Rear): tail (-Z) points toward camera
        // At yaw = 270° (Left Side): nose (+Z) points LEFT (-screenX)
        val xRot = partId.anchorX * cosY + partId.anchorZ * sinY
        val zRot = -partId.anchorX * sinY + partId.anchorZ * cosY
        // Subtle elevated camera pitch (~16°) so depth shifts Y slightly like the studio renders
        val persp = 1f / (1f - zRot * 0.095f).coerceIn(0.72f, 1.38f)
        val nx = (0.50f + xRot * 0.178f * persp).coerceIn(0.10f, 0.90f)
        val ny = (0.525f - partId.anchorY * 0.255f * persp + zRot * 0.042f).coerceIn(0.14f, 0.84f)
        val lx = if (nx >= 0.50f) 0.055f else -0.055f
        val ly = if (ny >= 0.52f) 0.15f else -0.16f
        return TurntableAnchor2d(nx, ny, lx, ly)
    }

    /**
     * Optimal viewing angle & zoom factor when focusing directly on any vehicle part.
     */
    fun optimalFocusFor(partId: Car3dPartId): TurntableFocusSpec = when (partId) {
        Car3dPartId.COOLING_RADIATOR -> TurntableFocusSpec(0f, 2.05f)
        Car3dPartId.ENGINE_BLOCK, Car3dPartId.INTAKE_TURBO, Car3dPartId.FUEL_INJECTION, Car3dPartId.BATTERY_12V_ALT ->
            TurntableFocusSpec(45f, 2.15f)
        Car3dPartId.ECU_POWERTRAIN_ECM, Car3dPartId.ABS_ESP_MODULE, Car3dPartId.TRANSMISSION_TCM, Car3dPartId.EPS_STEERING ->
            TurntableFocusSpec(45f, 2.05f)
        Car3dPartId.AC_CLIMATE_UNIT, Car3dPartId.MULTIMEDIA_AUDIO, Car3dPartId.INSTRUMENT_CLUSTER_ADAS,
        Car3dPartId.CABIN_HVAC_BCM, Car3dPartId.INTERIOR_LIGHTING, Car3dPartId.DOORS_AND_LOCKS,
        -> TurntableFocusSpec(90f, 1.95f)
        Car3dPartId.HV_BATTERY_BMS -> TurntableFocusSpec(90f, 1.65f, isTopDown = true)
        Car3dPartId.EXHAUST_CAT_DPF -> TurntableFocusSpec(135f, 2.05f)
        Car3dPartId.WHEEL_SPARE -> TurntableFocusSpec(180f, 2.15f)
        Car3dPartId.WHEEL_FR -> TurntableFocusSpec(45f, 2.1f)
        Car3dPartId.WHEEL_RR -> TurntableFocusSpec(135f, 2.1f)
        Car3dPartId.WHEEL_FL -> TurntableFocusSpec(315f, 2.1f)
        Car3dPartId.WHEEL_RL -> TurntableFocusSpec(225f, 2.1f)
        Car3dPartId.SRS_AIRBAG -> TurntableFocusSpec(315f, 2.1f)
        Car3dPartId.EXTERIOR_LIGHTING_LCM -> TurntableFocusSpec(0f, 2.0f)
        Car3dPartId.OBC_CHARGER_DCDC -> TurntableFocusSpec(225f, 2.05f)
        Car3dPartId.GATEWAY_CAN_GW -> TurntableFocusSpec(45f, 2.1f)
    }

    /**
     * Focal-point pinch zoom: keeps the world point beneath `(focalX, focalY)` anchored
     * smoothly while clamping zoom inside `[MIN_ZOOM, MAX_ZOOM]` and pan inside viewport bounds.
     */
    fun applyFocalZoom(
        current: PanZoomState,
        zoomFactor: Float,
        panDx: Float,
        panDy: Float,
        focalX: Float,
        focalY: Float,
        viewW: Float,
        viewH: Float,
    ): PanZoomState {
        val nextZoom = (current.zoom * zoomFactor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val ratio = if (current.zoom > 0.001f) nextZoom / current.zoom else 1f
        val cx = viewW * 0.5f
        val cy = viewH * 0.5f
        val rawPanX = focalX - cx - (focalX - cx - current.panX) * ratio + panDx
        val rawPanY = focalY - cy - (focalY - cy - current.panY) * ratio + panDy
        return clampPan(PanZoomState(nextZoom, rawPanX, rawPanY), viewW, viewH)
    }

    fun clampPan(state: PanZoomState, viewW: Float, viewH: Float): PanZoomState {
        val z = state.zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (z <= 1.01f) return PanZoomState(1f, 0f, 0f)
        val maxX = viewW * (z - 1f) * 0.48f
        val maxY = viewH * (z - 1f) * 0.48f
        return PanZoomState(
            zoom = z,
            panX = state.panX.coerceIn(-maxX, maxX),
            panY = state.panY.coerceIn(-maxY, maxY),
        )
    }

    /**
     * Computes exact pan offset to center a normalized image anchor `(normX, normY)` at `targetZoom`.
     */
    fun panToCenterAnchor(
        normX: Float,
        normY: Float,
        targetZoom: Float,
        imgLeft: Float,
        imgTop: Float,
        imgW: Float,
        imgH: Float,
        viewW: Float,
        viewH: Float,
    ): PanZoomState {
        val z = targetZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val baseX = imgLeft + normX * imgW
        val baseY = imgTop + normY * imgH
        val rawPanX = -(baseX - viewW * 0.5f) * z
        val rawPanY = -(baseY - viewH * 0.5f) * z
        return clampPan(PanZoomState(z, rawPanX, rawPanY), viewW, viewH)
    }

    /**
     * Determines which parts appear at the current semantic zoom LOD tier.
     */
    fun shouldShowPartAtLod(
        partId: Car3dPartId,
        lod: DetailLod,
        pinMode: PinDisplayMode,
        selectedPartId: Car3dPartId?,
    ): Boolean {
        if (pinMode == PinDisplayMode.OFF) return false
        if (partId == selectedPartId) return true
        if (pinMode == PinDisplayMode.ALL) return true
        return when (lod) {
            DetailLod.OVERVIEW -> partId in OVERVIEW_KEY_PARTS
            DetailLod.SUBSYSTEM, DetailLod.COMPONENT -> true
        }
    }

    /**
     * Generates concise engineering micro-detail annotations shown only in LOD 2 (`zoom >= 2.0×`).
     */
    fun buildMicroDetail(
        part: Car3dPartState,
        engineSpec: EngineGeometrySpec?,
        topology: ElectricalTopologySnapshot?,
    ): MicroDetailTag {
        val cableHint = topology?.cables?.firstOrNull { edge ->
            val node = topology.nodes.firstOrNull { it.id == edge.toNodeId }
            node?.partId == part.id
        }?.let { "${it.wireGaugeLabel.substringBefore(' ')} AWG · ${it.fuseRatingA ?: "--"}A" }

        val line1 = when (part.id) {
            Car3dPartId.ENGINE_BLOCK -> "${part.ecuAddress ?: "0x7E0"} · PID 010C/0104"
            Car3dPartId.INTAKE_TURBO -> if (engineSpec?.hasDualIntake == true) "B1+B2 · PID 0110/010B/0166" else "PID 0110/010B/010F"
            Car3dPartId.COOLING_RADIATOR -> "PID 0105 · Fan ${cableHint ?: "10 AWG · 40A"}"
            Car3dPartId.FUEL_INJECTION -> "PID 0106/0107 · ${engineSpec?.injectorCount ?: 4}× ${engineSpec?.injectorTypeLabel?.substringBefore(' ') ?: "INJ"}"
            Car3dPartId.BATTERY_12V_ALT -> "PID 0142/ATRV · ${cableHint ?: "4 AWG · 120A"}"
            Car3dPartId.EXHAUST_CAT_DPF -> "PID 0178/017A/018B"
            Car3dPartId.HV_BATTERY_BMS -> "0x7E4→7EC · PID 015B"
            Car3dPartId.DOORS_AND_LOCKS -> "0x7A0 · UDS 2FF010"
            Car3dPartId.SRS_AIRBAG -> "${part.ecuAddress ?: "0x7E3"} · Restraints/B00xx"
            Car3dPartId.EXTERIOR_LIGHTING_LCM -> "${part.ecuAddress ?: "0x7A0"} · Lamps/DRL/Fog"
            Car3dPartId.OBC_CHARGER_DCDC -> "${part.ecuAddress ?: "0x7E5"} · AC/DC-DC"
            Car3dPartId.GATEWAY_CAN_GW -> "${part.ecuAddress ?: "0x710"} · CAN-HS/MS/DLC"
            else -> part.ecuAddress ?: (part.powerDrawAmps?.let { String.format(Locale.US, "%.1f A @ %.1fV", it, part.moduleVoltageV ?: 0.0) } ?: part.group.label)
        }
        val line2 = when (part.id) {
            Car3dPartId.ENGINE_BLOCK -> engineSpec?.let {
                if (it.pistonCount == 0) "BEV Motor · 0 Pistons"
                else "${it.layoutLabel} · ${it.pistonCount}P/${it.valveCount}V · Ø${it.boreMm.roundToInt()}×${it.strokeMm.roundToInt()}mm"
            } ?: "Engine block"
            Car3dPartId.INTAKE_TURBO -> engineSpec?.dualIntakeEvidence?.take(28) ?: "Airflow sensor"
            else -> listOfNotNull(
                cableHint,
                part.powerDrawWatts?.let { String.format(Locale.US, "%.0fW", it) },
                part.noiseDb?.let { String.format(Locale.US, "%.0fdB", it) },
                part.relatedDtcs.firstOrNull(),
            ).joinToString(" · ").ifBlank { part.basis.badge }
        }
        return MicroDetailTag(part.id, line1, line2)
    }

    /**
     * Picks the closest crisp studio turntable frame and distance for HUD/debug display.
     */
    fun nearestFrame(yawDeg: Float): TurntableAngleFrame {
        val norm = normalizeYaw360(yawDeg)
        return TurntableAngleFrame.RING.minByOrNull { f ->
            val d = kotlin.math.abs(norm - f.yawDeg)
            minOf(d, 360f - d)
        } ?: TurntableAngleFrame.FRONT_RIGHT_45
    }

    fun distPx(x1: Float, y1: Float, x2: Float, y2: Float): Float = hypot(x2 - x1, y2 - y1)

    private val OVERVIEW_KEY_PARTS = setOf(
        Car3dPartId.ENGINE_BLOCK,
        Car3dPartId.INTAKE_TURBO,
        Car3dPartId.COOLING_RADIATOR,
        Car3dPartId.BATTERY_12V_ALT,
        Car3dPartId.SRS_AIRBAG,
        Car3dPartId.EXHAUST_CAT_DPF,
        Car3dPartId.HV_BATTERY_BMS,
        Car3dPartId.ECU_POWERTRAIN_ECM,
        Car3dPartId.WHEEL_FR,
    )

    // Calibrated exact anchor overrides across ALL 8 photorealistic studio turntable renders
    val CALIBRATED_OVERRIDES: Map<TurntableAngleFrame, Map<Car3dPartId, TurntableAnchor2d>> = buildMap {
        val f45 = mapOf(
            Car3dPartId.ENGINE_BLOCK to TurntableAnchor2d(0.745f, 0.440f, 0.08f, -0.22f),
            Car3dPartId.INTAKE_TURBO to TurntableAnchor2d(0.775f, 0.345f, -0.02f, -0.19f),
            Car3dPartId.FUEL_INJECTION to TurntableAnchor2d(0.715f, 0.380f, -0.09f, -0.19f),
            Car3dPartId.COOLING_RADIATOR to TurntableAnchor2d(0.840f, 0.545f, 0.07f, 0.21f),
            Car3dPartId.BATTERY_12V_ALT to TurntableAnchor2d(0.875f, 0.385f, 0.03f, -0.18f),
            Car3dPartId.ECU_POWERTRAIN_ECM to TurntableAnchor2d(0.555f, 0.460f, -0.06f, -0.25f),
            Car3dPartId.TRANSMISSION_TCM to TurntableAnchor2d(0.640f, 0.475f, -0.01f, 0.25f),
            Car3dPartId.ABS_ESP_MODULE to TurntableAnchor2d(0.695f, 0.495f, 0.05f, 0.25f),
            Car3dPartId.EPS_STEERING to TurntableAnchor2d(0.625f, 0.320f, -0.04f, -0.16f),
            Car3dPartId.INSTRUMENT_CLUSTER_ADAS to TurntableAnchor2d(0.585f, 0.295f, -0.06f, -0.15f),
            Car3dPartId.CABIN_HVAC_BCM to TurntableAnchor2d(0.475f, 0.390f, -0.10f, -0.22f),
            Car3dPartId.AC_CLIMATE_UNIT to TurntableAnchor2d(0.610f, 0.395f, 0.01f, -0.18f),
            Car3dPartId.INTERIOR_LIGHTING to TurntableAnchor2d(0.430f, 0.250f, -0.04f, -0.13f),
            Car3dPartId.MULTIMEDIA_AUDIO to TurntableAnchor2d(0.545f, 0.340f, 0.02f, -0.19f),
            Car3dPartId.DOORS_AND_LOCKS to TurntableAnchor2d(0.420f, 0.480f, -0.09f, 0.22f),
            Car3dPartId.HV_BATTERY_BMS to TurntableAnchor2d(0.480f, 0.560f, 0.02f, 0.21f),
            Car3dPartId.EXHAUST_CAT_DPF to TurntableAnchor2d(0.435f, 0.575f, -0.06f, 0.23f),
            Car3dPartId.WHEEL_FR to TurntableAnchor2d(0.625f, 0.720f, 0.01f, 0.13f),
            Car3dPartId.WHEEL_RR to TurntableAnchor2d(0.195f, 0.535f, -0.04f, 0.18f),
            Car3dPartId.WHEEL_FL to TurntableAnchor2d(0.855f, 0.655f, 0.06f, 0.14f),
            Car3dPartId.WHEEL_RL to TurntableAnchor2d(0.295f, 0.440f, -0.07f, -0.19f),
            Car3dPartId.WHEEL_SPARE to TurntableAnchor2d(0.220f, 0.415f, -0.08f, -0.18f),
            Car3dPartId.SRS_AIRBAG to TurntableAnchor2d(0.560f, 0.310f, -0.07f, -0.17f),
            Car3dPartId.EXTERIOR_LIGHTING_LCM to TurntableAnchor2d(0.790f, 0.525f, 0.08f, 0.05f),
            Car3dPartId.OBC_CHARGER_DCDC to TurntableAnchor2d(0.275f, 0.485f, -0.08f, -0.12f),
            Car3dPartId.GATEWAY_CAN_GW to TurntableAnchor2d(0.595f, 0.425f, -0.02f, -0.22f),
        )
        fun mirrorX(src: Map<Car3dPartId, TurntableAnchor2d>): Map<Car3dPartId, TurntableAnchor2d> =
            src.mapValues { (_, a) -> a.copy(normX = 1f - a.normX, labelOffsetX = -a.labelOffsetX) }

        val f0 = mapOf(
            Car3dPartId.COOLING_RADIATOR to TurntableAnchor2d(0.500f, 0.610f, 0.0f, 0.20f),
            Car3dPartId.ENGINE_BLOCK to TurntableAnchor2d(0.485f, 0.450f, -0.02f, -0.22f),
            Car3dPartId.INTAKE_TURBO to TurntableAnchor2d(0.545f, 0.415f, 0.08f, -0.20f),
            Car3dPartId.FUEL_INJECTION to TurntableAnchor2d(0.435f, 0.430f, -0.10f, -0.18f),
            Car3dPartId.BATTERY_12V_ALT to TurntableAnchor2d(0.605f, 0.505f, 0.12f, -0.14f),
            Car3dPartId.ECU_POWERTRAIN_ECM to TurntableAnchor2d(0.395f, 0.375f, -0.12f, -0.18f),
            Car3dPartId.ABS_ESP_MODULE to TurntableAnchor2d(0.665f, 0.535f, 0.14f, 0.08f),
            Car3dPartId.EPS_STEERING to TurntableAnchor2d(0.500f, 0.540f, 0.0f, 0.22f),
            Car3dPartId.EXHAUST_CAT_DPF to TurntableAnchor2d(0.385f, 0.510f, -0.13f, 0.10f),
            Car3dPartId.WHEEL_FR to TurntableAnchor2d(0.295f, 0.695f, -0.08f, 0.13f),
            Car3dPartId.WHEEL_FL to TurntableAnchor2d(0.705f, 0.695f, 0.08f, 0.13f),
            Car3dPartId.MULTIMEDIA_AUDIO to TurntableAnchor2d(0.500f, 0.290f, 0.0f, -0.16f),
            Car3dPartId.INTERIOR_LIGHTING to TurntableAnchor2d(0.500f, 0.215f, 0.0f, -0.12f),
            Car3dPartId.AC_CLIMATE_UNIT to TurntableAnchor2d(0.520f, 0.340f, 0.08f, -0.17f),
            Car3dPartId.DOORS_AND_LOCKS to TurntableAnchor2d(0.310f, 0.390f, -0.11f, -0.12f),
            Car3dPartId.TRANSMISSION_TCM to TurntableAnchor2d(0.500f, 0.510f, 0.0f, 0.20f),
            Car3dPartId.CABIN_HVAC_BCM to TurntableAnchor2d(0.420f, 0.330f, -0.11f, -0.16f),
            Car3dPartId.INSTRUMENT_CLUSTER_ADAS to TurntableAnchor2d(0.585f, 0.300f, 0.10f, -0.16f),
            Car3dPartId.HV_BATTERY_BMS to TurntableAnchor2d(0.500f, 0.580f, 0.0f, 0.19f),
            Car3dPartId.WHEEL_RL to TurntableAnchor2d(0.680f, 0.560f, 0.12f, -0.08f, isVisible = false),
            Car3dPartId.WHEEL_RR to TurntableAnchor2d(0.320f, 0.560f, -0.12f, -0.08f, isVisible = false),
            Car3dPartId.WHEEL_SPARE to TurntableAnchor2d(0.500f, 0.450f, 0.0f, -0.18f, isVisible = false),
            Car3dPartId.SRS_AIRBAG to TurntableAnchor2d(0.585f, 0.320f, 0.12f, -0.14f),
            Car3dPartId.EXTERIOR_LIGHTING_LCM to TurntableAnchor2d(0.500f, 0.555f, 0.0f, 0.16f),
            Car3dPartId.OBC_CHARGER_DCDC to TurntableAnchor2d(0.500f, 0.490f, -0.12f, 0.14f, isVisible = false),
            Car3dPartId.GATEWAY_CAN_GW to TurntableAnchor2d(0.460f, 0.365f, -0.12f, -0.10f),
        )
        val r90 = mapOf(
            Car3dPartId.COOLING_RADIATOR to TurntableAnchor2d(0.870f, 0.550f, 0.06f, 0.18f),
            Car3dPartId.BATTERY_12V_ALT to TurntableAnchor2d(0.815f, 0.400f, 0.07f, -0.16f),
            Car3dPartId.ENGINE_BLOCK to TurntableAnchor2d(0.775f, 0.425f, 0.02f, -0.20f),
            Car3dPartId.INTAKE_TURBO to TurntableAnchor2d(0.750f, 0.375f, -0.03f, -0.18f),
            Car3dPartId.FUEL_INJECTION to TurntableAnchor2d(0.760f, 0.460f, 0.02f, 0.22f),
            Car3dPartId.ECU_POWERTRAIN_ECM to TurntableAnchor2d(0.665f, 0.435f, -0.03f, -0.22f),
            Car3dPartId.TRANSMISSION_TCM to TurntableAnchor2d(0.690f, 0.500f, 0.01f, 0.22f),
            Car3dPartId.ABS_ESP_MODULE to TurntableAnchor2d(0.720f, 0.485f, 0.05f, 0.21f),
            Car3dPartId.EPS_STEERING to TurntableAnchor2d(0.650f, 0.490f, -0.02f, 0.20f),
            Car3dPartId.AC_CLIMATE_UNIT to TurntableAnchor2d(0.625f, 0.400f, 0.01f, -0.18f),
            Car3dPartId.MULTIMEDIA_AUDIO to TurntableAnchor2d(0.575f, 0.355f, 0.02f, -0.18f),
            Car3dPartId.INSTRUMENT_CLUSTER_ADAS to TurntableAnchor2d(0.600f, 0.315f, 0.03f, -0.15f),
            Car3dPartId.INTERIOR_LIGHTING to TurntableAnchor2d(0.475f, 0.255f, -0.02f, -0.12f),
            Car3dPartId.CABIN_HVAC_BCM to TurntableAnchor2d(0.545f, 0.440f, -0.05f, -0.21f),
            Car3dPartId.DOORS_AND_LOCKS to TurntableAnchor2d(0.480f, 0.470f, -0.02f, 0.20f),
            Car3dPartId.HV_BATTERY_BMS to TurntableAnchor2d(0.460f, 0.595f, 0.0f, 0.19f),
            Car3dPartId.EXHAUST_CAT_DPF to TurntableAnchor2d(0.455f, 0.615f, -0.06f, 0.20f),
            Car3dPartId.WHEEL_FR to TurntableAnchor2d(0.740f, 0.660f, 0.03f, 0.15f),
            Car3dPartId.WHEEL_RR to TurntableAnchor2d(0.250f, 0.660f, -0.02f, 0.15f),
            Car3dPartId.WHEEL_FL to TurntableAnchor2d(0.740f, 0.660f, 0.05f, -0.20f, isVisible = false),
            Car3dPartId.WHEEL_RL to TurntableAnchor2d(0.250f, 0.660f, -0.05f, -0.20f, isVisible = false),
            Car3dPartId.WHEEL_SPARE to TurntableAnchor2d(0.130f, 0.545f, -0.07f, -0.16f),
            Car3dPartId.SRS_AIRBAG to TurntableAnchor2d(0.590f, 0.335f, -0.03f, -0.18f),
            Car3dPartId.EXTERIOR_LIGHTING_LCM to TurntableAnchor2d(0.865f, 0.475f, 0.05f, -0.08f),
            Car3dPartId.OBC_CHARGER_DCDC to TurntableAnchor2d(0.210f, 0.480f, -0.05f, -0.16f),
            Car3dPartId.GATEWAY_CAN_GW to TurntableAnchor2d(0.625f, 0.460f, 0.01f, 0.20f),
        )
        val r135 = mapOf(
            Car3dPartId.EXHAUST_CAT_DPF to TurntableAnchor2d(0.460f, 0.550f, 0.0f, 0.21f),
            Car3dPartId.WHEEL_SPARE to TurntableAnchor2d(0.235f, 0.660f, -0.06f, -0.16f),
            Car3dPartId.WHEEL_RR to TurntableAnchor2d(0.415f, 0.720f, 0.0f, 0.14f),
            Car3dPartId.WHEEL_FR to TurntableAnchor2d(0.815f, 0.525f, 0.06f, 0.15f),
            Car3dPartId.WHEEL_RL to TurntableAnchor2d(0.190f, 0.510f, -0.07f, -0.14f),
            Car3dPartId.WHEEL_FL to TurntableAnchor2d(0.680f, 0.360f, 0.08f, -0.14f, isVisible = false),
            Car3dPartId.ENGINE_BLOCK to TurntableAnchor2d(0.785f, 0.375f, 0.06f, -0.18f),
            Car3dPartId.INTAKE_TURBO to TurntableAnchor2d(0.755f, 0.335f, 0.01f, -0.17f),
            Car3dPartId.BATTERY_12V_ALT to TurntableAnchor2d(0.810f, 0.330f, 0.07f, -0.15f),
            Car3dPartId.COOLING_RADIATOR to TurntableAnchor2d(0.840f, 0.425f, 0.07f, 0.12f),
            Car3dPartId.ECU_POWERTRAIN_ECM to TurntableAnchor2d(0.705f, 0.410f, -0.04f, -0.21f),
            Car3dPartId.DOORS_AND_LOCKS to TurntableAnchor2d(0.560f, 0.465f, 0.0f, 0.21f),
            Car3dPartId.INTERIOR_LIGHTING to TurntableAnchor2d(0.485f, 0.245f, -0.02f, -0.12f),
            Car3dPartId.MULTIMEDIA_AUDIO to TurntableAnchor2d(0.610f, 0.360f, 0.0f, -0.18f),
            Car3dPartId.AC_CLIMATE_UNIT to TurntableAnchor2d(0.640f, 0.390f, -0.01f, -0.18f),
            Car3dPartId.CABIN_HVAC_BCM to TurntableAnchor2d(0.540f, 0.420f, -0.05f, -0.20f),
            Car3dPartId.HV_BATTERY_BMS to TurntableAnchor2d(0.500f, 0.565f, 0.0f, 0.21f),
            Car3dPartId.FUEL_INJECTION to TurntableAnchor2d(0.745f, 0.380f, -0.05f, -0.18f),
            Car3dPartId.TRANSMISSION_TCM to TurntableAnchor2d(0.680f, 0.465f, 0.04f, 0.21f),
            Car3dPartId.ABS_ESP_MODULE to TurntableAnchor2d(0.720f, 0.480f, 0.06f, 0.19f),
            Car3dPartId.EPS_STEERING to TurntableAnchor2d(0.690f, 0.400f, -0.02f, -0.16f),
            Car3dPartId.INSTRUMENT_CLUSTER_ADAS to TurntableAnchor2d(0.585f, 0.315f, -0.04f, -0.16f),
            Car3dPartId.SRS_AIRBAG to TurntableAnchor2d(0.560f, 0.325f, -0.06f, -0.16f),
            Car3dPartId.EXTERIOR_LIGHTING_LCM to TurntableAnchor2d(0.815f, 0.400f, 0.07f, -0.06f, isVisible = false),
            Car3dPartId.OBC_CHARGER_DCDC to TurntableAnchor2d(0.320f, 0.500f, -0.06f, -0.16f),
            Car3dPartId.GATEWAY_CAN_GW to TurntableAnchor2d(0.640f, 0.440f, -0.02f, 0.20f),
        )
        val r180 = mapOf(
            Car3dPartId.EXHAUST_CAT_DPF to TurntableAnchor2d(0.500f, 0.670f, 0.0f, 0.16f),
            Car3dPartId.WHEEL_SPARE to TurntableAnchor2d(0.585f, 0.440f, 0.10f, -0.15f),
            Car3dPartId.INTERIOR_LIGHTING to TurntableAnchor2d(0.500f, 0.265f, 0.0f, -0.12f),
            Car3dPartId.MULTIMEDIA_AUDIO to TurntableAnchor2d(0.500f, 0.350f, -0.02f, -0.16f),
            Car3dPartId.WHEEL_RL to TurntableAnchor2d(0.285f, 0.665f, -0.09f, 0.14f),
            Car3dPartId.WHEEL_RR to TurntableAnchor2d(0.715f, 0.665f, 0.09f, 0.14f),
            Car3dPartId.DOORS_AND_LOCKS to TurntableAnchor2d(0.320f, 0.440f, -0.12f, -0.10f),
            Car3dPartId.CABIN_HVAC_BCM to TurntableAnchor2d(0.415f, 0.455f, -0.11f, -0.13f),
            Car3dPartId.HV_BATTERY_BMS to TurntableAnchor2d(0.500f, 0.560f, 0.0f, 0.20f),
            Car3dPartId.TRANSMISSION_TCM to TurntableAnchor2d(0.500f, 0.590f, 0.0f, 0.20f),
            Car3dPartId.ENGINE_BLOCK to TurntableAnchor2d(0.500f, 0.390f, 0.0f, -0.18f, isVisible = false),
            Car3dPartId.INTAKE_TURBO to TurntableAnchor2d(0.530f, 0.370f, 0.07f, -0.16f, isVisible = false),
            Car3dPartId.COOLING_RADIATOR to TurntableAnchor2d(0.500f, 0.410f, 0.0f, -0.18f, isVisible = false),
            Car3dPartId.BATTERY_12V_ALT to TurntableAnchor2d(0.420f, 0.400f, -0.09f, -0.15f, isVisible = false),
            Car3dPartId.FUEL_INJECTION to TurntableAnchor2d(0.480f, 0.390f, -0.05f, -0.16f, isVisible = false),
            Car3dPartId.ECU_POWERTRAIN_ECM to TurntableAnchor2d(0.460f, 0.420f, -0.08f, -0.14f, isVisible = false),
            Car3dPartId.ABS_ESP_MODULE to TurntableAnchor2d(0.380f, 0.520f, -0.11f, 0.06f, isVisible = false),
            Car3dPartId.EPS_STEERING to TurntableAnchor2d(0.500f, 0.450f, 0.0f, -0.15f, isVisible = false),
            Car3dPartId.AC_CLIMATE_UNIT to TurntableAnchor2d(0.540f, 0.360f, 0.08f, -0.15f, isVisible = false),
            Car3dPartId.INSTRUMENT_CLUSTER_ADAS to TurntableAnchor2d(0.455f, 0.340f, -0.08f, -0.16f, isVisible = false),
            Car3dPartId.WHEEL_FL to TurntableAnchor2d(0.300f, 0.550f, -0.10f, -0.12f, isVisible = false),
            Car3dPartId.WHEEL_FR to TurntableAnchor2d(0.700f, 0.550f, 0.10f, -0.12f, isVisible = false),
            Car3dPartId.SRS_AIRBAG to TurntableAnchor2d(0.455f, 0.325f, -0.10f, -0.15f, isVisible = false),
            Car3dPartId.EXTERIOR_LIGHTING_LCM to TurntableAnchor2d(0.500f, 0.470f, 0.0f, -0.18f),
            Car3dPartId.OBC_CHARGER_DCDC to TurntableAnchor2d(0.370f, 0.470f, -0.12f, -0.08f),
            Car3dPartId.GATEWAY_CAN_GW to TurntableAnchor2d(0.500f, 0.430f, 0.08f, -0.15f, isVisible = false),
        )
        put(TurntableAngleFrame.FRONT_0, f0)
        put(TurntableAngleFrame.FRONT_RIGHT_45, f45)
        put(TurntableAngleFrame.RIGHT_SIDE_90, r90)
        put(TurntableAngleFrame.REAR_RIGHT_135, r135)
        put(TurntableAngleFrame.REAR_180, r180)
        put(TurntableAngleFrame.REAR_LEFT_225, mirrorX(r135))
        put(TurntableAngleFrame.LEFT_SIDE_270, mirrorX(r90))
        put(TurntableAngleFrame.FRONT_LEFT_315, mirrorX(f45))
    }

    // Calibrated Top-Down anchors (nose points RIGHT)
    val TOP_DOWN_ANCHORS: Map<Car3dPartId, TurntableAnchor2d> = mapOf(
        Car3dPartId.COOLING_RADIATOR to TurntableAnchor2d(0.80f, 0.50f, 0.07f, 0.0f),
        Car3dPartId.ENGINE_BLOCK to TurntableAnchor2d(0.71f, 0.50f, 0.01f, -0.22f),
        Car3dPartId.INTAKE_TURBO to TurntableAnchor2d(0.72f, 0.39f, 0.03f, -0.18f),
        Car3dPartId.FUEL_INJECTION to TurntableAnchor2d(0.70f, 0.60f, 0.03f, 0.18f),
        Car3dPartId.BATTERY_12V_ALT to TurntableAnchor2d(0.77f, 0.63f, 0.08f, 0.16f),
        Car3dPartId.ECU_POWERTRAIN_ECM to TurntableAnchor2d(0.62f, 0.36f, -0.03f, -0.20f),
        Car3dPartId.ABS_ESP_MODULE to TurntableAnchor2d(0.62f, 0.63f, -0.03f, 0.20f),
        Car3dPartId.EPS_STEERING to TurntableAnchor2d(0.66f, 0.50f, 0.0f, -0.18f),
        Car3dPartId.TRANSMISSION_TCM to TurntableAnchor2d(0.58f, 0.50f, 0.0f, 0.19f),
        Car3dPartId.AC_CLIMATE_UNIT to TurntableAnchor2d(0.56f, 0.42f, -0.01f, -0.20f),
        Car3dPartId.MULTIMEDIA_AUDIO to TurntableAnchor2d(0.52f, 0.50f, 0.0f, -0.15f),
        Car3dPartId.INSTRUMENT_CLUSTER_ADAS to TurntableAnchor2d(0.54f, 0.60f, -0.02f, 0.16f),
        Car3dPartId.CABIN_HVAC_BCM to TurntableAnchor2d(0.49f, 0.38f, -0.04f, -0.18f),
        Car3dPartId.INTERIOR_LIGHTING to TurntableAnchor2d(0.43f, 0.50f, 0.0f, -0.16f),
        Car3dPartId.DOORS_AND_LOCKS to TurntableAnchor2d(0.44f, 0.29f, -0.05f, -0.13f),
        Car3dPartId.HV_BATTERY_BMS to TurntableAnchor2d(0.41f, 0.50f, 0.0f, 0.22f),
        Car3dPartId.EXHAUST_CAT_DPF to TurntableAnchor2d(0.28f, 0.50f, -0.05f, 0.18f),
        Car3dPartId.WHEEL_FL to TurntableAnchor2d(0.71f, 0.25f, 0.02f, -0.11f),
        Car3dPartId.WHEEL_FR to TurntableAnchor2d(0.71f, 0.75f, 0.02f, 0.11f),
        Car3dPartId.WHEEL_RL to TurntableAnchor2d(0.29f, 0.25f, -0.02f, -0.11f),
        Car3dPartId.WHEEL_RR to TurntableAnchor2d(0.29f, 0.75f, -0.02f, 0.11f),
        Car3dPartId.WHEEL_SPARE to TurntableAnchor2d(0.21f, 0.50f, -0.06f, -0.15f),
        Car3dPartId.SRS_AIRBAG to TurntableAnchor2d(0.54f, 0.42f, -0.02f, -0.18f),
        Car3dPartId.EXTERIOR_LIGHTING_LCM to TurntableAnchor2d(0.84f, 0.50f, 0.06f, 0.0f),
        Car3dPartId.OBC_CHARGER_DCDC to TurntableAnchor2d(0.24f, 0.62f, -0.05f, 0.16f),
        Car3dPartId.GATEWAY_CAN_GW to TurntableAnchor2d(0.59f, 0.46f, 0.02f, -0.16f),
    )
}
