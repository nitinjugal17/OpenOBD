package com.example.openobd.ui.acoustics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.acoustics.AcousticZone
import com.example.openobd.domain.acoustics.ZoneNoiseSummary
import com.example.openobd.domain.acoustics.ZoneSeverity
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
import kotlin.math.roundToInt

/**
 * Interactive top-down vehicle acoustic heatmap covering Engine Bay, 4 Wheels,
 * Cabin Front/Rear, and Exhaust / Rear Exterior zones.
 */
@Composable
fun VehicleAcousticMapCanvas(
    selectedZone: AcousticZone,
    zoneSummaries: List<ZoneNoiseSummary>,
    activeMicZones: Set<AcousticZone>,
    onSelectZone: (AcousticZone) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Latest/highest-severity summary per zone across drive conditions
    val summaryByZone = AcousticZone.entries.associateWith { z ->
        zoneSummaries
            .filter { it.zone == z }
            .maxByOrNull { it.avgSplDb }
    }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = modifier.fillMaxWidth(),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.92f)
                .padding(12.dp),
        ) {
            val widthPx = constraints.maxWidth.toFloat()
            val heightPx = constraints.maxHeight.toFloat()

            // Top-down vehicle silhouette & heat halos
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val bodyW = w * 0.44f
                val bodyH = h * 0.80f
                val bodyX = (w - bodyW) / 2f
                val bodyY = h * 0.10f

                // Heat halo glow behind mapped zones
                AcousticZone.entries.forEach { z ->
                    val s = summaryByZone[z] ?: return@forEach
                    val col = severityColor(s.severity)
                    val cx = z.mapX * w
                    val cy = z.mapY * h
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(col.copy(alpha = 0.36f), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = w * 0.21f,
                        ),
                        radius = w * 0.21f,
                        center = Offset(cx, cy),
                    )
                }

                // 4 Wheels
                val wheelW = w * 0.065f
                val wheelH = h * 0.14f
                val wheelPositions = listOf(
                    Offset(bodyX - wheelW * 0.6f, bodyY + bodyH * 0.11f),
                    Offset(bodyX + bodyW - wheelW * 0.4f, bodyY + bodyH * 0.11f),
                    Offset(bodyX - wheelW * 0.6f, bodyY + bodyH * 0.72f),
                    Offset(bodyX + bodyW - wheelW * 0.4f, bodyY + bodyH * 0.72f),
                )
                wheelPositions.forEach { pos ->
                    drawRoundRect(
                        color = ElevatedPanel,
                        topLeft = pos,
                        size = Size(wheelW, wheelH),
                        cornerRadius = CornerRadius(10f, 10f),
                    )
                    drawRoundRect(
                        color = GunmetalDim.copy(alpha = 0.6f),
                        topLeft = pos,
                        size = Size(wheelW, wheelH),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(width = 2f),
                    )
                }

                // Main chassis body
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(ElevatedPanel, ObsidianBlack.copy(alpha = 0.9f), ElevatedPanel),
                        startY = bodyY,
                        endY = bodyY + bodyH,
                    ),
                    topLeft = Offset(bodyX, bodyY),
                    size = Size(bodyW, bodyH),
                    cornerRadius = CornerRadius(bodyW * 0.22f, bodyW * 0.22f),
                )
                drawRoundRect(
                    color = GunmetalMuted.copy(alpha = 0.55f),
                    topLeft = Offset(bodyX, bodyY),
                    size = Size(bodyW, bodyH),
                    cornerRadius = CornerRadius(bodyW * 0.22f, bodyW * 0.22f),
                    style = Stroke(width = 3f),
                )

                // Windshield & rear glass outlines
                drawRoundRect(
                    color = OfficialCyan.copy(alpha = 0.12f),
                    topLeft = Offset(bodyX + bodyW * 0.10f, bodyY + bodyH * 0.25f),
                    size = Size(bodyW * 0.80f, bodyH * 0.14f),
                    cornerRadius = CornerRadius(12f, 12f),
                )
                drawRoundRect(
                    color = OfficialCyan.copy(alpha = 0.08f),
                    topLeft = Offset(bodyX + bodyW * 0.12f, bodyY + bodyH * 0.66f),
                    size = Size(bodyW * 0.76f, bodyH * 0.12f),
                    cornerRadius = CornerRadius(10f, 10f),
                )

                // Front hood seam line
                drawLine(
                    color = HairlineDivider,
                    start = Offset(bodyX + bodyW * 0.12f, bodyY + bodyH * 0.23f),
                    end = Offset(bodyX + bodyW * 0.88f, bodyY + bodyH * 0.23f),
                    strokeWidth = 2f,
                )
                // Cabin divider line
                drawLine(
                    color = HairlineDivider,
                    start = Offset(bodyX + bodyW * 0.12f, bodyY + bodyH * 0.52f),
                    end = Offset(bodyX + bodyW * 0.88f, bodyY + bodyH * 0.52f),
                    strokeWidth = 1.5f,
                )
            }

            // Direction labels
            Text(
                text = "FRONT",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = GunmetalDim,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            Text(
                text = "REAR",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = GunmetalDim,
                modifier = Modifier.align(Alignment.BottomCenter),
            )

            // Interactive zone nodes (>= 48dp touch area via padding)
            AcousticZone.entries.forEach { zone ->
                val summary = summaryByZone[zone]
                val isSelected = zone == selectedZone
                val hasActiveMic = zone in activeMicZones
                val badgeColor = summary?.let { severityColor(it.severity) } ?: GunmetalMuted

                val offsetX = ((zone.mapX * widthPx) - (widthPx * 0.125f)).roundToInt()
                val offsetY = ((zone.mapY * heightPx) - (heightPx * 0.075f)).roundToInt()

                Column(
                    modifier = Modifier
                        .offset { IntOffset(offsetX, offsetY) }
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) badgeColor.copy(alpha = 0.26f)
                            else ObsidianBlack.copy(alpha = 0.86f),
                        )
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) badgeColor else badgeColor.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelectZone(zone) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .semantics {
                            contentDescription = "${zone.displayName}. " + (
                                summary?.let { String.format(Locale.US, "%.0f dB, %s", it.avgSplDb, it.severity.label) }
                                    ?: "Not measured yet"
                                )
                        }
                        .testTag("acoustic_zone_${zone.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (hasActiveMic) "● ${zone.shortLabel}" else zone.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isSelected) PureWhite else badgeColor,
                        maxLines = 1,
                    )
                    Text(
                        text = summary?.let { String.format(Locale.US, "%.0f dB", it.avgSplDb) } ?: "-- dB",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (summary != null) badgeColor else GunmetalDim,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

internal fun severityColor(severity: ZoneSeverity): Color = when (severity) {
    ZoneSeverity.QUIET -> OfficialCyan
    ZoneSeverity.NORMAL -> TelemetryEmerald
    ZoneSeverity.ELEVATED -> AmberWarning
    ZoneSeverity.ABNORMAL -> RedlineGlow
}

internal fun severityAccent(severity: String): Color = when (severity.uppercase(Locale.US)) {
    "CRITICAL" -> RedlineGlow
    "WARNING" -> CrimsonRedline
    "WATCH" -> AmberWarning
    else -> OfficialCyan
}
