package com.example.openobd.ui.car3d

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.car3d.Car3dDetailTarget
import com.example.openobd.domain.car3d.Car3dHubGuideEngine
import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.car3d.Car3dPartState
import com.example.openobd.domain.car3d.Car3dSceneSnapshot
import com.example.openobd.domain.car3d.EngineGeometrySpec
import com.example.openobd.domain.car3d.ValueBasis
import com.example.openobd.domain.obd.VehicleLockState
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Car3dPartInspectorPanel(
    part: Car3dPartState?,
    allParts: List<Car3dPartState>,
    scene: Car3dSceneSnapshot? = null,
    engineSpec: EngineGeometrySpec? = null,
    lockState: VehicleLockState = VehicleLockState(),
    onSelectPart: (Car3dPartId) -> Unit,
    onFocusPartOn3d: (Car3dPartId) -> Unit = {},
    onOpenTarget: (Car3dDetailTarget) -> Unit,
    onAskAiAboutPart: (Car3dPartState) -> Unit,
    onToggleHeadlights: () -> Unit = {},
    onToggleInteriorLights: () -> Unit = {},
    onToggleAc: () -> Unit = {},
    onCycleAcFan: () -> Unit = {},
    onToggleMultimedia: () -> Unit = {},
    onToggleRearDefog: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (part == null) {
            Text(
                text = "Tap any glowing pin on the 3D car — or choose a module below — to inspect live parameters, power draw, DTCs, and noise.",
                style = MaterialTheme.typography.bodySmall,
                color = GunmetalMuted,
            )
        } else {
            val hColor = healthColor(part.health)
            // Header card
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, hColor.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth().testTag("car3d_selected_part_card"),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(hColor),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = part.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Black,
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append(part.group.label)
                                    part.ecuAddress?.let { append(" · $it") }
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = GunmetalMuted,
                            )
                        }
                        Surface(
                            color = hColor.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, hColor.copy(alpha = 0.7f)),
                        ) {
                            Text(
                                text = "${part.health.label} · ${part.basis.badge}",
                                color = hColor,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = part.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB8C3D4),
                    )
                    if (!part.isFuelApplicable) {
                        Text(
                            text = "Not fitted / skipped for the detected powertrain.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning,
                        )
                    }
                }
            }

            // Contextual live status / quick switches for Cooling, Charging, Dual Intake, Doors, A/C, Lights, Media
            if (scene != null) {
                when (part.id) {
                    Car3dPartId.AC_CLIMATE_UNIT -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = scene.powerBreakdown.resolvedAcOn,
                                onClick = onToggleAc,
                                label = { Text(if (scene.powerBreakdown.resolvedAcOn) "A/C: ON" else "A/C: OFF", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OfficialCyan.copy(alpha = 0.25f), selectedLabelColor = OfficialCyan),
                                modifier = Modifier.height(30.dp),
                            )
                            FilterChip(
                                selected = scene.powerBreakdown.resolvedAcFanLevel > 0,
                                onClick = onCycleAcFan,
                                label = { Text("Blower: Lv ${scene.powerBreakdown.resolvedAcFanLevel}/4", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f), selectedLabelColor = TelemetryEmerald),
                                modifier = Modifier.height(30.dp),
                            )
                        }
                    }
                    Car3dPartId.INTERIOR_LIGHTING -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = scene.powerBreakdown.resolvedInteriorLightsOn,
                                onClick = onToggleInteriorLights,
                                label = { Text(if (scene.powerBreakdown.resolvedInteriorLightsOn) "Cabin Lights: ON" else "Cabin Lights: OFF", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AmberWarning.copy(alpha = 0.25f), selectedLabelColor = AmberWarning),
                                modifier = Modifier.height(30.dp),
                            )
                        }
                    }
                    Car3dPartId.MULTIMEDIA_AUDIO -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = scene.powerBreakdown.resolvedMultimediaOn,
                                onClick = onToggleMultimedia,
                                label = { Text(if (scene.powerBreakdown.resolvedMultimediaOn) "Multimedia: ON" else "Multimedia: STANDBY", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TelemetryEmerald.copy(alpha = 0.24f), selectedLabelColor = TelemetryEmerald),
                                modifier = Modifier.height(30.dp),
                            )
                        }
                    }
                    Car3dPartId.CABIN_HVAC_BCM -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = scene.powerBreakdown.resolvedHeadlightsOn,
                                onClick = onToggleHeadlights,
                                label = { Text(if (scene.powerBreakdown.resolvedHeadlightsOn) "Headlights: ON" else "Headlights: OFF", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AmberWarning.copy(alpha = 0.24f), selectedLabelColor = AmberWarning),
                                modifier = Modifier.height(30.dp),
                            )
                            FilterChip(
                                selected = scene.powerBreakdown.resolvedRearDefogOn,
                                onClick = onToggleRearDefog,
                                label = { Text(if (scene.powerBreakdown.resolvedRearDefogOn) "Defog: ON" else "Defog: OFF", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonRedline.copy(alpha = 0.24f), selectedLabelColor = CrimsonRedline),
                                modifier = Modifier.height(30.dp),
                            )
                        }
                    }
                    Car3dPartId.COOLING_RADIATOR -> {
                        val coolCol = if (scene.isCoolingStatusLabel == "OVERHEAT") CrimsonRedline else if (scene.isCoolingActive) OfficialCyan else TelemetryEmerald
                        Surface(
                            color = coolCol.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, coolCol.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "IS COOLING: ${scene.isCoolingStatusLabel} · ${if (scene.isCoolingActive) "Cooling loop / fan active" else "Engine below fan threshold"}",
                                color = coolCol,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                    Car3dPartId.BATTERY_12V_ALT -> {
                        val chgCol = if (scene.isChargingActive) TelemetryEmerald else AmberWarning
                        Surface(
                            color = chgCol.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, chgCol.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "IS CHARGING: ${if (scene.isChargingActive) "YES" else "NO"} · ${scene.isChargingStatusLabel}",
                                color = chgCol,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                    Car3dPartId.DOORS_AND_LOCKS -> {
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "DOORS: ${scene.doorLockLabel} · BCM: ${lockState.bodyCapability.badge} · ECU Settings ${if (lockState.ecuSettingsLocked) "Locked" else "Armed"}",
                                color = OfficialCyan,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                    Car3dPartId.INTAKE_TURBO -> {
                        if (scene.hasDualIntake) {
                            Surface(
                                color = OfficialCyan.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "DUAL AIR INTAKE / DUAL-BANK ACTIVE (${if (scene.hasDualBank) "Bank 1 + Bank 2" else "Twin Path"})",
                                    color = OfficialCyan,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                    else -> {}
                }
            }

            // Live parameters grid
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "LIVE PARAMETERS",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                        color = OfficialCyan,
                    )
                    part.metrics.chunked(2).forEach { rowItems ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowItems.forEach { m ->
                                val mc = if (m.basis == ValueBasis.OFFLINE) GunmetalDim else healthColor(m.health, OfficialCyan)
                                Surface(
                                    color = ElevatedPanel,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = m.label.uppercase(Locale.US),
                                                fontSize = 9.sp,
                                                color = GunmetalMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = m.basis.badge,
                                                fontSize = 8.sp,
                                                color = if (m.basis == ValueBasis.MEASURED) TelemetryEmerald else GunmetalDim,
                                                fontFamily = FontFamily.Monospace,
                                            )
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = m.value,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Black,
                                                ),
                                                color = if (m.value == "--") GunmetalDim else mc,
                                                maxLines = 1,
                                            )
                                            if (m.unit.isNotBlank()) {
                                                Text(
                                                    text = m.unit,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = GunmetalMuted,
                                                    modifier = Modifier.padding(bottom = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // Electrical draw + Acoustic zone strip
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.Bolt, null, tint = AmberWarning, modifier = Modifier.size(14.dp))
                            Text("POWER DRAW", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = AmberWarning)
                        }
                        Text(
                            text = part.powerDrawWatts?.let { String.format(Locale.US, "%.0f W", it) } ?: "-- W",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black),
                            color = if (part.powerDrawWatts != null) PureWhite else GunmetalDim,
                        )
                        Text(
                            text = buildString {
                                part.powerDrawAmps?.let { append(String.format(Locale.US, "%.1f A", it)) } ?: append("-- A")
                                part.moduleVoltageV?.let { append(String.format(Locale.US, " @ %.1fV", it)) }
                                append(" · ${part.powerBasis.badge}")
                            },
                            fontSize = 9.5.sp,
                            color = GunmetalMuted,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        val nCol = part.noiseSeverity?.let { noiseSeverityColor(it) } ?: OfficialCyan
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.GraphicEq, null, tint = nCol, modifier = Modifier.size(14.dp))
                            Text("ZONE NOISE", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = nCol)
                        }
                        Text(
                            text = part.noiseDb?.let { String.format(Locale.US, "%.1f dB", it) } ?: "-- dB",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black),
                            color = if (part.noiseDb != null) nCol else GunmetalDim,
                        )
                        Text(
                            text = part.dominantHz?.let { String.format(Locale.US, "%.0f Hz · %s", it, part.acousticZone.shortLabel) }
                                ?: "${part.acousticZone.shortLabel} (mic off)",
                            fontSize = 9.5.sp,
                            color = GunmetalMuted,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }

            // Related DTCs
            if (part.relatedDtcs.isNotEmpty()) {
                Surface(
                    color = CrimsonRedline.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Warning, null, tint = CrimsonRedline, modifier = Modifier.size(15.dp))
                            Text("ACTIVE CODES (${part.relatedDtcs.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CrimsonRedline)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            part.relatedDtcs.take(8).forEach { code ->
                                Surface(
                                    color = ObsidianBlack,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.6f)),
                                    modifier = Modifier.clickable { onOpenTarget(Car3dDetailTarget.DTC_ANALYZER) },
                                ) {
                                    Text(
                                        text = code,
                                        color = PureWhite,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Per-part 3-Step Plain-English Guide + Focus on 3D action
            if (scene != null) {
                val guideSteps = Car3dHubGuideEngine.guideStepsForPart(part, scene, engineSpec)
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.40f)),
                    modifier = Modifier.fillMaxWidth().testTag("car3d_part_guide_card"),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("HOW TO CHECK (3 STEPS)", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = OfficialCyan)
                            Surface(
                                color = OfficialCyan.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                onClick = { onFocusPartOn3d(part.id) },
                                modifier = Modifier.testTag("car3d_part_focus_btn"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(Icons.Filled.MyLocation, null, tint = OfficialCyan, modifier = Modifier.size(11.dp))
                                    Text("Focus 3D", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = OfficialCyan)
                                }
                            }
                        }
                        guideSteps.forEachIndexed { idx, line ->
                            Text("${idx + 1}. $line", fontSize = 9.5.sp, color = Color(0xFFCBD5E1))
                        }
                    }
                }
            }

            // Action CTAs
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onOpenTarget(part.actionTarget) },
                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).testTag("car3d_open_part_tool"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(part.actionTarget.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { onAskAiAboutPart(part) },
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Filled.AutoAwesome, null, tint = OfficialCyan, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ask AI", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        HorizontalDivider(color = HairlineDivider)

        // Quick-select part roster
        Text(
            text = "ALL CAR PARTS & MODULES (${allParts.size})",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
            color = GunmetalMuted,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            allParts.forEach { item ->
                val selected = part?.id == item.id
                val col = healthColor(item.health, GunmetalMuted)
                Surface(
                    color = if (selected) OfficialCyan.copy(alpha = 0.22f) else CarbonSurface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (selected) OfficialCyan else col.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clickable { onSelectPart(item.id) }
                        .testTag("car3d_chip_${item.id.name.lowercase(Locale.US)}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(col))
                        Text(
                            text = item.shortLabel,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) PureWhite else Color(0xFFC8D2E1),
                        )
                    }
                }
            }
        }
    }
}
