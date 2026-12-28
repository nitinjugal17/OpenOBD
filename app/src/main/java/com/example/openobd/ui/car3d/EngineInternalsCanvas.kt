package com.example.openobd.ui.car3d

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.car3d.CylinderHealthStatus
import com.example.openobd.domain.car3d.CylinderLiveState
import com.example.openobd.domain.car3d.EngineGeometrySpec
import com.example.openobd.domain.car3d.EngineInternalsCalculator
import com.example.openobd.domain.car3d.EngineInternalsSnapshot
import com.example.openobd.domain.car3d.FourStrokePhase
import com.example.openobd.domain.car3d.ValueBasis
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RedlineGlow
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun EngineInternalsCutawayCanvas(
    engine: EngineInternalsSnapshot,
    selectedCylinder: Int,
    onSelectCylinder: (Int) -> Unit,
    modifier: Modifier = Modifier,
    bankFilter: Int = 0, // 0 = All (up to 6), 1 = Bank 1 (odd), 2 = Bank 2 (even)
) {
    val textMeasurer = rememberTextMeasurer()
    val filteredCyls = remember(engine.cylinders, bankFilter) {
        when (bankFilter) {
            1 -> engine.cylinders.filter { it.cylinderNumber % 2 == 1 }
            2 -> engine.cylinders.filter { it.cylinderNumber % 2 == 0 }
            else -> engine.cylinders
        }.ifEmpty { engine.cylinders }.take(6)
    }
    val shownCount = filteredCyls.size.coerceAtLeast(1)

    Box(
        modifier = modifier
            .background(Brush.verticalGradient(listOf(Color(0xFF10151E), ObsidianBlack)))
            .pointerInput(filteredCyls) {
                detectTapGestures { pos ->
                    val slotW = size.width / shownCount.toFloat()
                    val idx = (pos.x / slotW).toInt().coerceIn(0, shownCount - 1)
                    onSelectCylinder(filteredCyls[idx].cylinderNumber)
                }
            }
            .testTag("engine_internals_canvas"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 10f || h <= 10f) return@Canvas

            val shown = filteredCyls
            val padH = 14f
            val blockTop = h * 0.25f
            val blockBottom = h * 0.68f
            val deckY = blockTop + 8f
            val boreTop = deckY + 12f
            val boreH = (blockBottom - boreTop - 16f).coerceAtLeast(48f)
            val crankCenterY = blockBottom + (h - blockBottom) * 0.42f
            val crankR = (boreH * 0.22f).coerceIn(10f, 32f)
            val pistonH = (boreH * 0.28f).coerceAtLeast(16f)
            val strokeTravel = (boreH - pistonH - 8f).coerceAtLeast(16f)

            val slotW = (w - padH * 2f) / shown.size.toFloat()
            val boreW = (slotW * 0.54f).coerceIn(34f, 118f)

            // Outer engine block & cylinder head silhouette
            drawRoundRect(
                color = Color(0xFF1B2330),
                topLeft = Offset(padH, h * 0.08f),
                size = Size(w - padH * 2f, blockTop - h * 0.08f + 10f),
                cornerRadius = CornerRadius(14f, 14f),
            )
            drawRoundRect(
                color = GunmetalMuted.copy(alpha = 0.55f),
                topLeft = Offset(padH, h * 0.08f),
                size = Size(w - padH * 2f, blockTop - h * 0.08f + 10f),
                cornerRadius = CornerRadius(14f, 14f),
                style = Stroke(1.6f),
            )
            // Crankcase + oil pan sump
            drawRoundRect(
                color = Color(0xFF141A24),
                topLeft = Offset(padH + 4f, blockTop + 6f),
                size = Size(w - padH * 2f - 8f, h * 0.88f - blockTop),
                cornerRadius = CornerRadius(16f, 16f),
            )
            // Overhead camshaft rails
            val camY = h * 0.145f
            drawLine(OfficialCyan.copy(alpha = 0.45f), Offset(padH + 14f, camY), Offset(w - padH - 14f, camY), strokeWidth = 3f)
            drawLine(AmberWarning.copy(alpha = 0.45f), Offset(padH + 14f, camY), Offset(w - padH - 14f, camY), strokeWidth = 1.5f)
            // Main crankshaft centerline
            drawLine(GunmetalDim.copy(alpha = 0.65f), Offset(padH + 10f, crankCenterY), Offset(w - padH - 10f, crankCenterY), strokeWidth = 4f)

            val smallStyle = TextStyle(color = GunmetalMuted, fontSize = 8.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            val cylStyle = TextStyle(color = PureWhite, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black)

            // Draw each cylinder
            for ((idx, cyl) in shown.withIndex()) {
                val cx = padH + slotW * idx + slotW * 0.5f
                val left = cx - boreW * 0.5f
                val isSel = cyl.cylinderNumber == selectedCylinder
                val healthCol = cylHealthColor(cyl.health)

                // Selection highlight frame
                if (isSel) {
                    drawRoundRect(
                        color = OfficialCyan.copy(alpha = 0.10f),
                        topLeft = Offset(padH + slotW * idx + 2f, h * 0.04f),
                        size = Size(slotW - 4f, h * 0.90f),
                        cornerRadius = CornerRadius(10f, 10f),
                    )
                    drawRoundRect(
                        color = OfficialCyan.copy(alpha = 0.65f),
                        topLeft = Offset(padH + slotW * idx + 2f, h * 0.04f),
                        size = Size(slotW - 4f, h * 0.90f),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(1.4f),
                    )
                }

                // Cylinder bore cavity
                drawRoundRect(
                    color = Color(0xFF0A0D13),
                    topLeft = Offset(left, boreTop),
                    size = Size(boreW, boreH),
                    cornerRadius = CornerRadius(4f, 4f),
                )

                // Piston top position (0f TDC -> boreTop + 4f; 1f BDC -> boreTop + strokeTravel + 4f)
                val pistonTopY = boreTop + 4f + cyl.pistonNormalized * strokeTravel
                val chamberH = (pistonTopY - boreTop).coerceAtLeast(3f)

                // Combustion chamber charge / flame front tint
                val chamberColor = when {
                    cyl.health == CylinderHealthStatus.MISFIRE && cyl.sparkOrInjectionActive -> RedlineGlow.copy(alpha = 0.72f)
                    cyl.phase == FourStrokePhase.POWER -> {
                        val intensity = (1f - cyl.pistonNormalized * 0.75f).coerceIn(0.18f, 0.92f)
                        if (cyl.sparkOrInjectionActive) PureWhite.copy(alpha = 0.75f)
                        else AmberWarning.copy(alpha = intensity)
                    }
                    cyl.phase == FourStrokePhase.INTAKE -> OfficialCyan.copy(alpha = 0.25f + 0.25f * cyl.intakeValveNormalized)
                    cyl.phase == FourStrokePhase.COMPRESSION -> Color(0xFF38BDF8).copy(alpha = 0.16f + (1f - cyl.pistonNormalized) * 0.35f)
                    else -> Color(0xFFFF7043).copy(alpha = 0.28f + 0.22f * cyl.exhaustValveNormalized)
                }
                drawRect(
                    brush = Brush.verticalGradient(listOf(chamberColor, chamberColor.copy(alpha = chamberColor.alpha * 0.35f)), startY = boreTop, endY = pistonTopY),
                    topLeft = Offset(left + 2f, boreTop + 1f),
                    size = Size(boreW - 4f, chamberH),
                )

                // Bore walls (cross-hatch feel via metallic border)
                drawLine(Color(0xFF64748B), Offset(left, boreTop), Offset(left, boreTop + boreH), strokeWidth = 2.6f)
                drawLine(Color(0xFF64748B), Offset(left + boreW, boreTop), Offset(left + boreW, boreTop + boreH), strokeWidth = 2.6f)

                // Intake Valve (Left, Cyan) & Exhaust Valve (Right, Orange)
                val valveDropMax = 13f
                val intDrop = cyl.intakeValveNormalized * valveDropMax
                val exhDrop = cyl.exhaustValveNormalized * valveDropMax
                val intX = cx - boreW * 0.25f
                val exhX = cx + boreW * 0.25f
                drawValve(intX, camY, boreTop + intDrop, OfficialCyan, cyl.intakeValveNormalized > 0.08f)
                drawValve(exhX, camY, boreTop + exhDrop, Color(0xFFFF7043), cyl.exhaustValveNormalized > 0.08f)

                // Camshaft rotating lobes
                val camAngle = (cyl.crankAngleDeg * 0.5) * PI / 180.0
                drawCircle(OfficialCyan.copy(alpha = 0.85f), radius = 5f, center = Offset(intX + (cos(camAngle) * 2.5).toFloat(), camY + (sin(camAngle) * 3.5).toFloat()))
                drawCircle(AmberWarning.copy(alpha = 0.85f), radius = 5f, center = Offset(exhX + (cos(camAngle + 1.8) * 2.5).toFloat(), camY + (sin(camAngle + 1.8) * 3.5).toFloat()))

                // Spark plug / Glow plug / Twin-Spark centered at deck
                val isTwinSpark = engine.spec.sparkCount == engine.spec.pistonCount * 2 && engine.spec.pistonCount > 0
                val isGlow = engine.spec.glowPlugCount > 0
                val plugOffsets = if (isTwinSpark) listOf(-boreW * 0.12f, boreW * 0.12f) else listOf(0f)
                for (dx in plugOffsets) {
                    val px = cx + dx
                    drawLine(if (isGlow) AmberWarning.copy(alpha = 0.85f) else Color(0xFFD1D5DB), Offset(px, h * 0.08f), Offset(px, boreTop + 3f), strokeWidth = if (isTwinSpark) 2.0f else 2.8f)
                    if (cyl.sparkOrInjectionActive) {
                        val flashCol = if (cyl.health == CylinderHealthStatus.MISFIRE) RedlineGlow else if (isGlow) AmberWarning else PureWhite
                        drawCircle(flashCol.copy(alpha = 0.9f), radius = if (isTwinSpark) 5.5f else 7.5f, center = Offset(px, boreTop + 5f))
                        drawCircle(AmberWarning.copy(alpha = 0.65f), radius = if (isTwinSpark) 9f else 12f, center = Offset(px, boreTop + 5f))
                    }
                }

                // Connecting rod + Crank throw (exact angle)
                val thetaRad = Math.toRadians(cyl.crankAngleDeg)
                val crankPinX = cx + (sin(thetaRad) * crankR).toFloat()
                val crankPinY = crankCenterY - (cos(thetaRad) * crankR).toFloat()
                val wristY = pistonTopY + pistonH * 0.62f

                // Crank journal web & counterweights
                drawCircle(Color(0xFF334155), radius = crankR + 5f, center = Offset(cx, crankCenterY))
                drawCircle(Color(0xFF475569), radius = crankR + 5f, center = Offset(cx, crankCenterY), style = Stroke(1.4f))
                drawLine(Color(0xFF94A3B8), Offset(cx, crankCenterY), Offset(crankPinX, crankPinY), strokeWidth = 6f, cap = StrokeCap.Round)
                drawCircle(OfficialCyan, radius = 4.2f, center = Offset(crankPinX, crankPinY))

                // Connecting rod
                drawLine(Color(0xFFCBD5E1), Offset(cx, wristY), Offset(crankPinX, crankPinY), strokeWidth = 5.5f, cap = StrokeCap.Round)

                // Piston skirt + crown + compression rings
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFFE2E8F0), Color(0xFF64748B)), startY = pistonTopY, endY = pistonTopY + pistonH),
                    topLeft = Offset(left + 3f, pistonTopY),
                    size = Size(boreW - 6f, pistonH),
                    cornerRadius = CornerRadius(4f, 4f),
                )
                // 3 piston rings (2 compression + 1 oil scraper)
                drawLine(Color(0xFF1E293B), Offset(left + 4f, pistonTopY + 4f), Offset(left + boreW - 4f, pistonTopY + 4f), strokeWidth = 1.6f)
                drawLine(Color(0xFF1E293B), Offset(left + 4f, pistonTopY + 8f), Offset(left + boreW - 4f, pistonTopY + 8f), strokeWidth = 1.6f)
                drawLine(AmberWarning.copy(alpha = 0.7f), Offset(left + 4f, pistonTopY + 12f), Offset(left + boreW - 4f, pistonTopY + 12f), strokeWidth = 1.4f)
                // Wrist pin
                drawCircle(Color(0xFF0F172A), radius = 4f, center = Offset(cx, wristY))

                // Bore caliper line on Cylinder #1 (below bore bottom so BDC piston never overlaps)
                if (idx == 0) {
                    val calY = boreTop + boreH + 10f
                    drawLine(OfficialCyan.copy(alpha = 0.85f), Offset(left, calY), Offset(left + boreW, calY), strokeWidth = 1.6f)
                    val boreLay = textMeasurer.measure(String.format(Locale.US, "Ø%.1fmm", engine.spec.boreMm), smallStyle.copy(color = OfficialCyan))
                    drawText(boreLay, topLeft = Offset(cx - boreLay.size.width * 0.5f, calY + 3f))
                }

                // Cylinder number & stroke phase pill at top
                val phaseCol = when (cyl.phase) {
                    FourStrokePhase.INTAKE -> OfficialCyan
                    FourStrokePhase.COMPRESSION -> Color(0xFF38BDF8)
                    FourStrokePhase.POWER -> AmberWarning
                    FourStrokePhase.EXHAUST -> Color(0xFFFF7043)
                }
                val cLay = textMeasurer.measure("C${cyl.cylinderNumber}", cylStyle.copy(color = if (cyl.health == CylinderHealthStatus.MISFIRE) RedlineGlow else PureWhite))
                drawText(cLay, topLeft = Offset(cx - cLay.size.width * 0.5f, 4f))

                val pLay = textMeasurer.measure(cyl.phase.shortLabel, smallStyle.copy(color = phaseCol))
                drawText(pLay, topLeft = Offset(cx - pLay.size.width * 0.5f, h - pLay.size.height - 4f))

                // Health dot on cylinder head
                drawCircle(healthCol, radius = 4f, center = Offset(cx + boreW * 0.36f, h * 0.08f + 10f))
            }

            // Twin cyan air-intake runner indicator hoisted outside cylinder loop (no per-cyl overdraw)
            if (engine.hasDualIntake) {
                val bLay = textMeasurer.measure("DUAL INTAKE · B1 + B2", cylStyle.copy(color = OfficialCyan, fontSize = 8.5.sp))
                drawRoundRect(
                    color = Color(0xDD0B1622),
                    topLeft = Offset(w * 0.5f - bLay.size.width * 0.5f - 8f, h * 0.08f - 8f),
                    size = Size(bLay.size.width + 16f, bLay.size.height + 6f),
                    cornerRadius = CornerRadius(6f, 6f),
                )
                drawText(bLay, topLeft = Offset(w * 0.5f - bLay.size.width * 0.5f, h * 0.08f - 5f))
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawValve(
    x: Float,
    topY: Float,
    seatY: Float,
    color: Color,
    isOpen: Boolean,
) {
    val stemColor = if (isOpen) color else Color(0xFF94A3B8)
    // Valve spring coils
    val coilTop = topY + 7f
    val coilBot = (seatY - 6f).coerceAtLeast(coilTop + 4f)
    for (s in 0..2) {
        val y = coilTop + (coilBot - coilTop) * (s / 2f)
        drawLine(Color(0xFF64748B), Offset(x - 4f, y), Offset(x + 4f, y), strokeWidth = 1.1f)
    }
    drawLine(stemColor, Offset(x, topY + 3f), Offset(x, seatY), strokeWidth = 2.5f)
    drawLine(stemColor, Offset(x - 7.5f, seatY), Offset(x + 7.5f, seatY), strokeWidth = 3f, cap = StrokeCap.Round)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EngineInternalsPanel(
    spec: EngineGeometrySpec,
    snapshot: com.example.openobd.domain.anomaly.VehicleHealthSnapshot?,
    egtUiState: com.example.openobd.domain.egt.EgtMonitorUiState,
    detectedVehicle: com.example.openobd.domain.obd.VehicleDetectionResult,
    dtcs: List<com.example.openobd.domain.obd.DtcRecord>,
    isConnected: Boolean,
    isSimulated: Boolean,
    modifier: Modifier = Modifier,
) {
    var slowMo by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var selectedCyl by remember { mutableIntStateOf(1) }
    var bankFilter by remember { mutableIntStateOf(0) }
    var crankAngle by remember { mutableDoubleStateOf(12.0) }

    val rpm = (snapshot?.rpm ?: 0.0).takeIf { isConnected } ?: 0.0
    val latestRpm by rememberUpdatedState(rpm)
    val animate = !paused && (rpm > 80.0 || slowMo)

    LaunchedEffect(animate, slowMo) {
        if (!animate) return@LaunchedEffect
        var prevNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (prevNanos == 0L) {
                    prevNanos = nanos
                    return@withFrameNanos
                }
                val dt = ((nanos - prevNanos) / 1_000_000_000.0).coerceIn(0.0, 0.05)
                prevNanos = nanos
                // Real engine spins too fast for the eye -> visually scale cleanly, or lock slow-mo 120°/s
                val degPerSec = if (slowMo) 120.0 else (180.0 + (latestRpm / 6500.0) * 620.0)
                crankAngle = EngineInternalsCalculator.normalize720(crankAngle + dt * degPerSec)
            }
        }
    }

    val engine = remember(spec, snapshot, egtUiState, detectedVehicle, dtcs, crankAngle, isConnected, isSimulated) {
        EngineInternalsCalculator.calculate(
            spec = spec,
            snapshot = snapshot,
            egtUiState = egtUiState,
            detectedVehicle = detectedVehicle,
            dtcs = dtcs,
            crankAngleDeg = crankAngle,
            isConnected = isConnected,
            isSimulated = isSimulated,
        )
    }
    val cyl = engine.cylinders.firstOrNull { it.cylinderNumber == selectedCyl } ?: engine.cylinders.firstOrNull()

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header + Animation Controls
        Surface(
            color = ElevatedPanel,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().testTag("car3d_engine_panel"),
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (engine.isElectricMotor) "ELECTRIC DRIVE UNIT (BEV)" else "${spec.layoutLabel} · ${String.format(Locale.US, "%.1fL", spec.displacementLiters)} ${spec.valvetrainLabel}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = PureWhite,
                        )
                        Text(
                            text = if (engine.isElectricMotor) "No pistons/valves fitted" else "Firing: ${spec.firingOrderText} · Crank ${engine.cycleCrankAngleDeg.toInt()}° / 720°",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = GunmetalMuted,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = slowMo,
                            onClick = { slowMo = !slowMo; if (slowMo) paused = false },
                            label = { Text("Slow-Mo", fontSize = 9.5.sp) },
                            leadingIcon = { Icon(Icons.Filled.SlowMotionVideo, null, modifier = Modifier.size(14.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmberWarning.copy(alpha = 0.25f),
                                selectedLabelColor = AmberWarning,
                            ),
                            modifier = Modifier.height(28.dp),
                        )
                        FilterChip(
                            selected = paused,
                            onClick = { paused = !paused },
                            label = { Text(if (paused) "Run" else "Hold", fontSize = 9.5.sp) },
                            leadingIcon = { Icon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, null, modifier = Modifier.size(14.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                selectedLabelColor = OfficialCyan,
                            ),
                            modifier = Modifier.height(28.dp),
                        )
                    }
                }

                if (engine.isElectricMotor) {
                    Surface(
                        color = OfficialCyan.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("BEV Electric Drive Unit", color = OfficialCyan, fontWeight = FontWeight.Black, fontSize = 12.sp)
                            Text("Single-speed reduction gear & traction inverter — no pistons, valves, spark plugs, or engine oil required. Inspect HV Battery & Cables tab for live pack telemetry.", color = PureWhite, fontSize = 10.5.sp)
                        }
                    }
                } else {
                    if (engine.cylinders.size > 4) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to "All (${engine.cylinders.size.coerceAtMost(6)})", 1 to "Bank 1", 2 to "Bank 2").forEach { (idx, label) ->
                                FilterChip(
                                    selected = bankFilter == idx,
                                    onClick = { bankFilter = idx },
                                    label = { Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = OfficialCyan.copy(alpha = 0.24f),
                                        selectedLabelColor = OfficialCyan,
                                    ),
                                    modifier = Modifier.height(26.dp),
                                )
                            }
                        }
                    }

                    // Live animated cutaway canvas
                    EngineInternalsCutawayCanvas(
                        engine = engine,
                        selectedCylinder = selectedCyl,
                        onSelectCylinder = { selectedCyl = it },
                        bankFilter = bankFilter,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(198.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )

                    // Legend
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("● Intake (Cyan)", fontSize = 9.sp, color = OfficialCyan, fontFamily = FontFamily.Monospace)
                        Text("● Power (Amber)", fontSize = 9.sp, color = AmberWarning, fontFamily = FontFamily.Monospace)
                        Text("● Exhaust (Coral)", fontSize = 9.sp, color = Color(0xFFFF7043), fontFamily = FontFamily.Monospace)
                        Text("Tap cyl to inspect", fontSize = 9.sp, color = GunmetalMuted)
                    }
                }
            }
        }

        if (!engine.isElectricMotor) {
        // Core Hardware Counts & Dual-Intake Spec Strip (actual card/Caruspex/PID counts!)
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("car3d_engine_hardware_counts"),
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("ENGINE HARDWARE & INTAKE", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = OfficialCyan)
                    Surface(
                        color = (if (spec.isEstimatedSpec) AmberWarning else TelemetryEmerald).copy(alpha = 0.16f),
                        shape = RoundedCornerShape(5.dp),
                    ) {
                        Text(
                            text = spec.specSourceLabel.uppercase(Locale.US),
                            color = if (spec.isEstimatedSpec) AmberWarning else TelemetryEmerald,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EngStatTile("PISTONS", "${spec.pistonCount}", spec.layoutLabel, if (spec.isEstimatedSpec) "EST" else "CARD", PureWhite, Modifier.weight(1f))
                    EngStatTile("VALVES", "${spec.valveCount}V", "", if (spec.isEstimatedSpec) "EST" else "CARD", OfficialCyan, Modifier.weight(1f))
                    if (spec.glowPlugCount > 0) {
                        EngStatTile("GLOW PLUGS", "${spec.glowPlugCount}", "CRDi", if (spec.isEstimatedSpec) "EST" else "CARD", AmberWarning, Modifier.weight(1f))
                    } else {
                        EngStatTile("SPARKS", "${spec.sparkCount}", if (spec.sparkCount == spec.pistonCount * 2 && spec.pistonCount > 0) "2×" else "", if (spec.isEstimatedSpec) "EST" else "CARD", AmberWarning, Modifier.weight(1f))
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EngStatTile("INJECTORS", "${spec.injectorCount}", spec.injectorTypeLabel.substringBefore(' '), if (spec.isEstimatedSpec) "EST" else "CARD", TelemetryEmerald, Modifier.weight(1f))
                    EngStatTile("AIR INTAKE", if (spec.hasDualIntake) "DUAL" else "SINGLE", if (spec.hasDualBank) "B1+B2" else "B1", if (spec.hasDualIntake) "LIVE" else "EST", if (spec.hasDualIntake) OfficialCyan else PureWhite, Modifier.weight(1f))
                    EngStatTile("CODE", spec.engineCodeLabel.ifBlank { "--" }, "", if (spec.isEstimatedSpec) "EST" else "CARD", OfficialCyan, Modifier.weight(1f))
                }
                Text(
                    text = "Intake: ${spec.dualIntakeEvidence}",
                    fontSize = 9.sp,
                    color = GunmetalMuted,
                )
            }
        }

        // Core Geometry & Live Performance Grid (Bore, Stroke, CR, Piston Speed, Timing)
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("BORE, STROKE & TIMING SPECS", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = OfficialCyan)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EngStatTile("BORE", String.format(Locale.US, "%.1f", spec.boreMm), "mm", "EST", PureWhite, Modifier.weight(1f))
                    EngStatTile("STROKE", String.format(Locale.US, "%.1f", spec.strokeMm), "mm", "EST", PureWhite, Modifier.weight(1f))
                    EngStatTile("B/S RATIO", String.format(Locale.US, "%.2f", spec.boreToStrokeRatio), "", "EST", OfficialCyan, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EngStatTile("COMP RATIO", String.format(Locale.US, "%.1f:1", spec.compressionRatio), "", "EST", AmberWarning, Modifier.weight(1f))
                    EngStatTile("PISTON SPD", engine.meanPistonSpeedMs?.let { String.format(Locale.US, "%.1f", it) } ?: "--", "m/s", if (engine.meanPistonSpeedMs != null) "EST" else "OFF", TelemetryEmerald, Modifier.weight(1f))
                    EngStatTile("TIMING 010E", engine.timingAdvanceDeg?.let { String.format(Locale.US, "%.1f°", it) } ?: "--", "BTDC", engine.timingBasis.badge, OfficialCyan, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EngStatTile("MAX INT LIFT", String.format(Locale.US, "%.1f", spec.intakeValveLiftMaxMm), "mm", "EST", OfficialCyan, Modifier.weight(1f))
                    EngStatTile("MAX EXH LIFT", String.format(Locale.US, "%.1f", spec.exhaustValveLiftMaxMm), "mm", "EST", Color(0xFFFF7043), Modifier.weight(1f))
                    EngStatTile("VALVE SYNC", engine.valveTimingStatus, "", if (isConnected) "LIVE" else "OFF", if (engine.camshaftIssueCodes.isNotEmpty()) CrimsonRedline else TelemetryEmerald, Modifier.weight(1f))
                }
                Text(
                    text = "${spec.geometryCharacter} · Con-Rod ${String.format(Locale.US, "%.0f mm", spec.connectingRodMm)} · Clearance ${String.format(Locale.US, "%.1f cc/cyl", spec.clearanceVolumeCc)}",
                    fontSize = 9.5.sp,
                    color = GunmetalMuted,
                )
            }
        }
        } // end if (!engine.isElectricMotor)

        // Selected Cylinder Live Inspector
        if (cyl != null && !engine.isElectricMotor) {
            val hc = cylHealthColor(cyl.health)
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, hc.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "CYLINDER #${cyl.cylinderNumber} · ${cyl.phase.displayLabel.uppercase(Locale.US)}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = PureWhite,
                            fontFamily = FontFamily.Monospace,
                        )
                        Surface(
                            color = hc.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, hc.copy(alpha = 0.6f)),
                        ) {
                            Text(cyl.health.label, color = hc, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EngStatTile("PISTON POS", String.format(Locale.US, "%.1f", cyl.pistonDisplacementMm), "mm", "KIN", PureWhite, Modifier.weight(1f))
                        EngStatTile("INT VALVE", String.format(Locale.US, "%.1f", cyl.intakeValveLiftMm), "mm", "KIN", OfficialCyan, Modifier.weight(1f))
                        EngStatTile("EXH VALVE", String.format(Locale.US, "%.1f", cyl.exhaustValveLiftMm), "mm", "KIN", Color(0xFFFF7043), Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EngStatTile("CHAMBER", String.format(Locale.US, "%.0f", cyl.chamberVolumeCc), "cc", "KIN", OfficialCyan, Modifier.weight(1f))
                        EngStatTile("INST SPD", if (isConnected) String.format(Locale.US, "%.1f", cyl.pistonInstantSpeedMs) else "--", "m/s", if (isConnected) "EST" else "OFF", TelemetryEmerald, Modifier.weight(1f))
                        EngStatTile("PK PRESS", cyl.estimatedPeakBar?.let { String.format(Locale.US, "%.0f", it) } ?: "--", "bar", if (cyl.estimatedPeakBar != null) "EST" else "OFF", AmberWarning, Modifier.weight(1f))
                    }
                    Text(cyl.issueSummary, fontSize = 10.sp, color = Color(0xFFC8D2E1))
                }
            }
        }

        // Engine Issues Summary
        if (engine.engineIssues.isNotEmpty()) {
            Surface(
                color = CrimsonRedline.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Warning, null, tint = CrimsonRedline, modifier = Modifier.size(15.dp))
                        Text("ENGINE INTERNALS ALERTS (${engine.engineIssues.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CrimsonRedline)
                    }
                    engine.engineIssues.forEach { line ->
                        Text("• $line", fontSize = 10.sp, color = PureWhite)
                    }
                }
            }
        }

        HorizontalDivider(color = HairlineDivider)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            engine.cylinders.forEach { c ->
                val sel = c.cylinderNumber == selectedCyl
                val col = cylHealthColor(c.health)
                Surface(
                    color = if (sel) OfficialCyan.copy(alpha = 0.22f) else CarbonSurface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (sel) OfficialCyan else col.copy(alpha = 0.5f)),
                    modifier = Modifier.clickable { selectedCyl = c.cylinderNumber },
                ) {
                    Row(modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(col))
                        Text("Cyl ${c.cylinderNumber} (${c.phase.shortLabel})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PureWhite, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun EngStatTile(
    label: String,
    value: String,
    unit: String,
    basis: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(color = ElevatedPanel, shape = RoundedCornerShape(9.dp), modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, fontSize = 7.5.sp, color = GunmetalMuted, maxLines = 1)
                Text(basis, fontSize = 7.sp, color = if (basis == "LIVE") TelemetryEmerald else GunmetalDim, fontFamily = FontFamily.Monospace)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(value, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = 12.5.sp, color = if (value == "--") GunmetalDim else color, maxLines = 1)
                if (unit.isNotBlank()) Text(unit, fontSize = 8.sp, color = GunmetalMuted, modifier = Modifier.padding(bottom = 1.dp))
            }
        }
    }
}

private fun cylHealthColor(status: CylinderHealthStatus): Color = when (status) {
    CylinderHealthStatus.HEALTHY -> TelemetryEmerald
    CylinderHealthStatus.WATCH -> AmberWarning
    CylinderHealthStatus.MISFIRE -> RedlineGlow
    CylinderHealthStatus.INJECTOR_FAULT -> CrimsonRedline
    CylinderHealthStatus.TIMING_WARN -> AmberWarning
    CylinderHealthStatus.OFFLINE -> GunmetalDim
}
