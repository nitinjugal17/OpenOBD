package com.example.openobd.ui.wiring

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.openobd.domain.wiring.ObdPinState
import com.example.openobd.domain.wiring.VehicleCircuitNode
import com.example.openobd.domain.wiring.WireCheckStatus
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
import com.example.ui.theme.TelemetryEmerald

fun wireStatusColor(status: WireCheckStatus): Color = when (status) {
    WireCheckStatus.PASS -> TelemetryEmerald
    WireCheckStatus.WARN -> AmberWarning
    WireCheckStatus.FAULT -> CrimsonRedline
    WireCheckStatus.UNKNOWN -> GunmetalMuted
}

fun wireStatusLabel(status: WireCheckStatus): String = when (status) {
    WireCheckStatus.PASS -> "OK"
    WireCheckStatus.WARN -> "WARN"
    WireCheckStatus.FAULT -> "FAULT"
    WireCheckStatus.UNKNOWN -> "INFO"
}

/**
 * Interactive vector SAE J1962 16-pin OBD-II DLC connector pinout diagram with
 * live color-coded wire status overlaid on every pin.
 */
@Composable
fun ObdDlcPinoutCard(
    pinStates: List<ObdPinState>,
    selectedPinNumber: Int,
    onSelectPin: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val topRow = remember(pinStates) { pinStates.filter { it.definition.number in 1..8 }.sortedBy { it.definition.number } }
    val bottomRow = remember(pinStates) { pinStates.filter { it.definition.number in 9..16 }.sortedBy { it.definition.number } }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = modifier.testTag("wiring_dlc_pinout_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SAE J1962 16-PIN DLC PORT",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = "Front face view · Tap any pin to inspect wire color & live spec",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                }
                Text(
                    text = "LIVE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = OfficialCyan,
                )
            }

            // Trapezoid connector housing with interactive pin buttons
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianBlack)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val inset = size.width * 0.055f
                    val housing = Path().apply {
                        moveTo(4f, 4f)
                        lineTo(size.width - 4f, 4f)
                        lineTo(size.width - inset, size.height - 4f)
                        lineTo(inset, size.height - 4f)
                        close()
                    }
                    drawPath(housing, color = Color(0xFF141821))
                    drawPath(housing, color = OfficialCyan.copy(alpha = 0.45f), style = Stroke(width = 2.dp.toPx()))
                    // Center alignment notch bar
                    drawRoundRect(
                        color = HairlineDivider,
                        topLeft = Offset(size.width * 0.36f, size.height / 2f - 3.dp.toPx()),
                        size = Size(size.width * 0.28f, 6.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx()),
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PinRow(topRow, selectedPinNumber, onSelectPin)
                    PinRow(bottomRow, selectedPinNumber, onSelectPin, horizontalInset = true)
                }
            }

            // Legend row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                LegendDot("OK", TelemetryEmerald)
                LegendDot("WARN", AmberWarning)
                LegendDot("FAULT", CrimsonRedline)
                LegendDot("OEM/INFO", GunmetalMuted)
            }
        }
    }
}

@Composable
private fun PinRow(
    pins: List<ObdPinState>,
    selectedPinNumber: Int,
    onSelectPin: (Int) -> Unit,
    horizontalInset: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (horizontalInset) 10.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        pins.forEach { pin ->
            val isSelected = pin.definition.number == selectedPinNumber
            val accent = wireStatusColor(pin.status)
            Surface(
                onClick = { onSelectPin(pin.definition.number) },
                color = if (isSelected) accent.copy(alpha = 0.26f) else ElevatedPanel,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) accent else accent.copy(alpha = 0.5f)),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .testTag("wiring_pin_${pin.definition.number}"),
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 1.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "${pin.definition.number}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                        ),
                        color = PureWhite,
                        maxLines = 1,
                    )
                    Text(
                        text = pin.definition.shortName.take(5),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}

/**
 * Interactive Vehicle Electrical Bus Topology schematic showing power, ground,
 * CAN-HS, and sensor harness relationships color-coded from live OBD telemetry.
 */
@Composable
fun VehicleBusTopologyCard(
    nodes: List<VehicleCircuitNode>,
    selectedNodeId: String,
    onSelectNode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = modifier.testTag("wiring_topology_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "VEHICLE ELECTRICAL BUS TOPOLOGY",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = PureWhite,
            )
            Text(
                text = "Power, Ground, CAN-HS & 5V sensor map · Tap any module node",
                style = MaterialTheme.typography.labelSmall,
                color = GunmetalMuted,
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianBlack)
                    .padding(6.dp),
            ) {
                val widthPx = constraints.maxWidth.toFloat()
                val heightPx = constraints.maxHeight.toFloat()
                val nodeById = remember(nodes) { nodes.associateBy { it.id } }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val drawnEdges = mutableSetOf<String>()
                    nodes.forEach { src ->
                        src.linkedNodeIds.forEach { dstId ->
                            val key = listOf(src.id, dstId).sorted().joinToString("-")
                            if (!drawnEdges.add(key)) return@forEach
                            val dst = nodeById[dstId] ?: return@forEach
                            val start = Offset(src.normalizedX * size.width, src.normalizedY * size.height)
                            val end = Offset(dst.normalizedX * size.width, dst.normalizedY * size.height)
                            val edgeColor = when {
                                src.status == WireCheckStatus.FAULT || dst.status == WireCheckStatus.FAULT -> CrimsonRedline
                                src.status == WireCheckStatus.WARN || dst.status == WireCheckStatus.WARN -> AmberWarning
                                src.id == "gnd" || dst.id == "gnd" -> TelemetryEmerald.copy(alpha = 0.7f)
                                src.id == "batt" || dst.id == "batt" || src.id == "fuse" || dst.id == "fuse" -> AmberWarning.copy(alpha = 0.7f)
                                else -> OfficialCyan.copy(alpha = 0.7f)
                            }
                            drawLine(
                                color = edgeColor,
                                start = start,
                                end = end,
                                strokeWidth = 2.4.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }

                // Position tappable node chips cleanly using offsets inside BoxWithConstraints
                nodes.forEach { node ->
                    val isSelected = node.id == selectedNodeId
                    val accent = wireStatusColor(node.status)
                    val nodeW = 76.dp
                    val nodeH = 44.dp
                    val leftDp = ((node.normalizedX * maxWidth.value) - nodeW.value / 2f).coerceIn(0f, (maxWidth.value - nodeW.value).coerceAtLeast(0f)).dp
                    val topDp = ((node.normalizedY * maxHeight.value) - nodeH.value / 2f).coerceIn(0f, (maxHeight.value - nodeH.value).coerceAtLeast(0f)).dp

                    Surface(
                        onClick = { onSelectNode(node.id) },
                        color = if (isSelected) accent.copy(alpha = 0.25f) else ElevatedPanel,
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(if (isSelected) 2.dp else 1.2.dp, accent),
                        modifier = Modifier
                            .padding(start = leftDp, top = topDp)
                            .width(nodeW)
                            .heightIn(min = nodeH)
                            .testTag("wiring_node_${node.id}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = node.shortTag,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 10.sp,
                                ),
                                color = PureWhite,
                                maxLines = 1,
                            )
                            Text(
                                text = wireStatusLabel(node.status),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                                color = accent,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Fullscreen pinch-to-zoom & pan diagram viewer for high-resolution inspection of
 * open-source schematics or user-picked Photo Picker harness photos.
 */
@Composable
fun FullscreenDiagramViewer(
    title: String,
    imageModel: String,
    subtitle: String?,
    sourceUrl: String?,
    onOpenInBrowser: (String) -> Unit,
    onClose: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack.copy(alpha = 0.98f))
            .testTag("wiring_fullscreen_viewer"),
    ) {
        AsyncImage(
            model = imageModel,
            contentDescription = title,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.4f
                        }
                    })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 5f)
                        scale = newScale
                        offset = if (newScale > 1.01f) offset + pan else Offset.Zero
                    }
                },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianBlack.copy(alpha = 0.78f))
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("wiring_viewer_close"),
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Close diagram viewer", tint = PureWhite)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                subtitle?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!sourceUrl.isNullOrBlank()) {
                IconButton(
                    onClick = { onOpenInBrowser(sourceUrl) },
                    modifier = Modifier.testTag("wiring_viewer_open_browser"),
                ) {
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = "Open source page", tint = OfficialCyan)
                }
            }
        }

        Surface(
            color = CarbonSurface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Filled.ZoomIn, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                Text(
                    text = "Pinch to zoom · Double-tap to reset (${String.format(java.util.Locale.US, "%.1f", scale)}×)",
                    style = MaterialTheme.typography.labelSmall,
                    color = PureWhite,
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text = label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalDim)
    }
}
