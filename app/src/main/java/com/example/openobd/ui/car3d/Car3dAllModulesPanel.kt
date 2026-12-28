package com.example.openobd.ui.car3d

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.openobd.domain.car3d.Car3dModuleDirectoryEntry
import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.car3d.Car3dSceneSnapshot
import com.example.openobd.domain.car3d.ModuleDirectoryCategory
import com.example.openobd.domain.car3d.PartHealth
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

/**
 * Unified All-Cars Module & ECU Directory inside the 3D Car X-Ray screen.
 * Surfaces all 26 physical 3D parts (incl. SRS/Airbag, Ext Lights/LCM, BMS/HV, OBC/DC-DC,
 * Gateway, EPS/SAS, BCM/Doors, TPMS) plus every ECU from Full Scan, Caruspex, Honda HDS & OpenDBC.
 */
@Composable
fun Car3dAllModulesPanel(
    scene: Car3dSceneSnapshot,
    selectedPartId: Car3dPartId?,
    onFocusPart: (Car3dPartId) -> Unit,
    onSelectPart: (Car3dPartId) -> Unit,
    onOpenTarget: (Car3dDetailTarget) -> Unit,
    onSyncAllLibs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var category by remember { mutableStateOf(ModuleDirectoryCategory.ALL) }
    var search by remember { mutableStateOf("") }

    val filtered = remember(scene.moduleDirectory, category, search) {
        val q = search.trim().lowercase(Locale.US)
        scene.moduleDirectory.filter { entry ->
            val catOk = category == ModuleDirectoryCategory.ALL || entry.category == category
            val qOk = q.isEmpty() ||
                entry.name.lowercase(Locale.US).contains(q) ||
                entry.shortCode.lowercase(Locale.US).contains(q) ||
                entry.addressHex.lowercase(Locale.US).contains(q) ||
                entry.sourceBadge.lowercase(Locale.US).contains(q) ||
                entry.detailNote.lowercase(Locale.US).contains(q)
            catOk && qOk
        }
    }

    LazyColumn(
        modifier = modifier.testTag("car3d_all_modules_panel"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Summary Hero KPI Card
        item {
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ALL VEHICLE MODULES & ECUs",
                                color = OfficialCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = "${scene.moduleDirectory.size} total · ${scene.onlineModuleCount} live/OK · ${scene.faultModuleCount} alert · ${scene.matchedDbcMessageCount} DBC msgs",
                                color = GunmetalMuted,
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        TextButton(onClick = onSyncAllLibs) {
                            Icon(Icons.Filled.Sync, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync", color = TelemetryEmerald, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MiniModuleKpi("SRS", scene.srsStatusLabel, if (scene.srsStatusLabel.contains("DTC")) CrimsonRedline else TelemetryEmerald, Modifier.weight(1f))
                        MiniModuleKpi("BMS", scene.bmsStatusLabel, if (scene.bmsStatusLabel.startsWith("N/A")) GunmetalMuted else OfficialCyan, Modifier.weight(1f))
                        MiniModuleKpi("SAS", scene.steeringAngleDeg?.let { String.format(Locale.US, "%+.0f°", it) } ?: "--", OfficialCyan, Modifier.weight(1f))
                        MiniModuleKpi("PIDs", "${scene.decodedSensorCount}", AmberWarning, Modifier.weight(1f))
                    }
                }
            }
        }

        // Instant Search
        item {
            val sampleCanHint = remember(scene.parts) {
                val engineAddr = scene.partById(Car3dPartId.ENGINE_BLOCK)?.ecuAddress.orEmpty()
                if (engineAddr.contains("18DA", ignoreCase = true) || engineAddr.contains("18DB", ignoreCase = true)) {
                    "0x18DA10F1"
                } else {
                    "0x7E0"
                }
            }
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter SRS, airbag, BMS, steering, $sampleCanHint, light, TPMS…", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp)) },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = GunmetalMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OfficialCyan,
                    unfocusedBorderColor = HairlineDivider,
                    focusedTextColor = PureWhite,
                    unfocusedTextColor = PureWhite,
                    focusedContainerColor = CarbonSurface,
                    unfocusedContainerColor = CarbonSurface,
                ),
                modifier = Modifier.fillMaxWidth().testTag("car3d_modules_search"),
            )
        }

        // Category Filter Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ModuleDirectoryCategory.entries.forEach { cat ->
                    val count = if (cat == ModuleDirectoryCategory.ALL) scene.moduleDirectory.size
                    else scene.moduleDirectory.count { it.category == cat }
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text("${cat.label} ($count)", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OfficialCyan.copy(alpha = 0.24f),
                            selectedLabelColor = OfficialCyan,
                            containerColor = CarbonSurface,
                            labelColor = GunmetalMuted,
                        ),
                        modifier = Modifier.height(32.dp).testTag("car3d_modcat_${cat.name.lowercase(Locale.US)}"),
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No modules match \"$search\". Try clearing the filter or tap Run 1-Click Check to sweep all ECUs.",
                        color = GunmetalMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { entry ->
                ModuleDirectoryRow(
                    entry = entry,
                    isSelected = entry.linkedPartId != null && entry.linkedPartId == selectedPartId,
                    onFocus = { pid ->
                        onSelectPart(pid)
                        onFocusPart(pid)
                    },
                    onOpenTool = { onOpenTarget(entry.actionTarget) },
                )
            }
        }
    }
}

@Composable
private fun MiniModuleKpi(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.38f)),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 8.sp, color = GunmetalMuted, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Text(value, fontSize = 10.sp, color = accent, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ModuleDirectoryRow(
    entry: Car3dModuleDirectoryEntry,
    isSelected: Boolean,
    onFocus: (Car3dPartId) -> Unit,
    onOpenTool: () -> Unit,
) {
    val accent = when (entry.health) {
        PartHealth.FAULT -> CrimsonRedline
        PartHealth.WARNING, PartHealth.WATCH -> AmberWarning
        PartHealth.OPTIMAL -> TelemetryEmerald
        PartHealth.SIMULATED -> OfficialCyan
        PartHealth.NO_DATA -> GunmetalDim
    }
    val badgeColor = when (entry.sourceBadge) {
        "LIVE", "SCAN" -> TelemetryEmerald
        "SIM" -> OfficialCyan
        "CPX", "HDS", "DBC", "OBDb" -> AmberWarning
        "EST" -> Color(0xFF93C5FD)
        else -> GunmetalMuted
    }
    Surface(
        color = if (isSelected) ElevatedPanel else CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isSelected) OfficialCyan else accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                val pid = entry.linkedPartId
                if (pid != null) onFocus(pid) else onOpenTool()
            },
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
                Text(
                    text = entry.name,
                    color = PureWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    color = badgeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(5.dp),
                ) {
                    Text(
                        text = entry.sourceBadge,
                        color = badgeColor,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = entry.headlineValue,
                    color = if (entry.health == PartHealth.NO_DATA) GunmetalMuted else accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Text(
                text = "${entry.addressHex} · ${entry.statusLabel}" +
                    (if (entry.dtcCount > 0) " · ${entry.dtcCount} DTC" else "") +
                    (if (entry.sensorCount > 0) " · ${entry.sensorCount} sig" else ""),
                color = OfficialCyan.copy(alpha = 0.85f),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.detailNote,
                color = GunmetalMuted,
                fontSize = 9.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (entry.linkedPartId != null) {
                    TextButton(
                        onClick = { onFocus(entry.linkedPartId) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp),
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Focus 3D", fontSize = 9.5.sp, color = OfficialCyan, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(
                    onClick = onOpenTool,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(entry.actionTarget.label, fontSize = 9.5.sp, color = TelemetryEmerald, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
