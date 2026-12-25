package com.example.openobd.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dashboard.DashboardLayoutConfig
import com.example.openobd.domain.dashboard.DashboardPreset
import com.example.openobd.domain.dashboard.GaugeSkinTheme
import com.example.openobd.domain.dashboard.GaugeTileStyle
import com.example.openobd.domain.dashboard.TelemetryMetric
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import com.example.openobd.ui.components.toPalette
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
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import kotlin.math.roundToInt

/**
 * Full-featured racing telemetry layout customizer bottom sheet:
 * - One-tap presets (Street, Track, Fuel Trim, Thermal)
 * - Primary Hero gauge & secondary center readout selectors
 * - Shift light strip toggle & redline/max RPM tuning
 * - Gauge tile style toggle (Mini Arc vs Bar)
 * - Drag-to-reorder + accessible Up/Down reordering for pinned telemetry PIDs
 * - Add/Remove PID library with live sensor previews
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardCustomizerSheet(
    layout: DashboardLayoutConfig,
    snapshot: VehicleHealthSnapshot?,
    unitSystem: UnitSystem,
    onDismiss: () -> Unit,
    onApplyPreset: (DashboardPreset) -> Unit,
    onSetHeroMetric: (TelemetryMetric) -> Unit,
    onSetSecondaryLeft: (TelemetryMetric) -> Unit,
    onSetSecondaryRight: (TelemetryMetric) -> Unit,
    onSetTileStyle: (GaugeTileStyle) -> Unit,
    onSetSkinTheme: (GaugeSkinTheme) -> Unit,
    onSetShowShiftLights: (Boolean) -> Unit,
    onSetRedlineConfig: (maxRpm: Int, redlineRpm: Int) -> Unit,
    onMovePinned: (fromIndex: Int, toIndex: Int) -> Unit,
    onTogglePinned: (TelemetryMetric) -> Unit,
    onResetLayout: () -> Unit,
    onSetUnitSystem: (UnitSystem) -> Unit = {},
    fuelEconomy: FuelEconomySnapshot? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draggingMetric by remember { mutableStateOf<TelemetryMetric?>(null) }
    var dragAccumulatedPx by remember { mutableFloatStateOf(0f) }
    var itemHeightPx by remember { mutableIntStateOf(168) }

    val availableMetrics = remember(layout.pinnedMetrics) {
        TelemetryMetric.entries.filter { it !in layout.pinnedMetrics }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianBlack,
        contentColor = PureWhite,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dashboard_customizer_sheet"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Sheet Title Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CUSTOMIZE GAUGES",
                            style = MaterialTheme.typography.headlineMedium,
                            color = PureWhite,
                        )
                        Text(
                            text = "Select, reorder & tune live racing telemetry PIDs",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }
                    TextButton(
                        onClick = onResetLayout,
                        modifier = Modifier.testTag("reset_dashboard_layout_button"),
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = GunmetalMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset", color = GunmetalMuted)
                    }
                }
            }

            // Global Measurement Units (Metric / Imperial)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CustomizerSectionLabel("Global Units")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UnitSystem.entries.forEach { unit ->
                            val selected = unitSystem == unit
                            FilterChip(
                                selected = selected,
                                onClick = { onSetUnitSystem(unit) },
                                label = { Text(unit.displayName, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = OfficialCyan,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                                modifier = Modifier.testTag("customizer_unit_chip_${unit.name}"),
                            )
                        }
                    }
                }
            }

            // Racing Presets
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CustomizerSectionLabel("Layout Presets")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DashboardPreset.entries.forEach { preset ->
                            val selected = layout.activePresetId == preset.id
                            FilterChip(
                                selected = selected,
                                onClick = { onApplyPreset(preset) },
                                label = {
                                    Text(
                                        text = preset.displayName,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonRedline,
                                    selectedLabelColor = PureWhite,
                                    containerColor = CarbonSurface,
                                    labelColor = SteelSilver,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = HairlineDivider,
                                    selectedBorderColor = CrimsonRedline,
                                ),
                                modifier = Modifier.testTag("preset_chip_${preset.id}"),
                            )
                        }
                    }
                }
            }

            // Custom Gauge Skin Themes
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CustomizerSectionLabel("Gauge Skin Theme")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GaugeSkinTheme.entries.forEach { skinTheme ->
                            val palette = skinTheme.toPalette()
                            val selected = layout.skinTheme == skinTheme
                            Surface(
                                onClick = { onSetSkinTheme(skinTheme) },
                                color = palette.cardSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) palette.primaryAccent else HairlineDivider,
                                ),
                                modifier = Modifier
                                    .width(142.dp)
                                    .testTag("customizer_skin_${skinTheme.id}"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        palette.swatchColors.forEach { swatch ->
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(swatch),
                                            )
                                        }
                                    }
                                    Text(
                                        text = skinTheme.displayName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = skinTheme.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Tile Display Style & Shift Lights
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Gauge Style", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GaugeTileStyle.entries.forEach { style ->
                                    val selected = layout.tileStyle == style
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSetTileStyle(style) },
                                        label = { Text(style.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                            selectedLabelColor = OfficialCyan,
                                            containerColor = ElevatedPanel,
                                            labelColor = SteelSilver,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = HairlineDivider,
                                            selectedBorderColor = OfficialCyan,
                                        ),
                                        modifier = Modifier.testTag("tile_style_${style.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = HairlineDivider)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("LED Shift Lights", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                Text(
                                    text = "12-LED bar synced to RPM redline",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = GunmetalMuted,
                                )
                            }
                            Switch(
                                checked = layout.showShiftLights,
                                onCheckedChange = onSetShowShiftLights,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = PureWhite,
                                    checkedTrackColor = CrimsonRedline,
                                ),
                                modifier = Modifier.testTag("shift_lights_switch"),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Shift / Redline RPM", style = MaterialTheme.typography.labelMedium, color = SteelSilver)
                                Text(
                                    text = "${layout.redlineRpm} / ${layout.maxRpm} rpm",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = CrimsonRedline,
                                )
                            }
                            Slider(
                                value = layout.redlineRpm.toFloat(),
                                onValueChange = { value ->
                                    val snapped = ((value / 100f).roundToInt() * 100)
                                        .coerceIn(3500, layout.maxRpm - 500)
                                    onSetRedlineConfig(layout.maxRpm, snapped)
                                },
                                valueRange = 3500f..(layout.maxRpm - 500).toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = CrimsonRedline,
                                    activeTrackColor = CrimsonRedline,
                                    inactiveTrackColor = HairlineDivider,
                                ),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Tachometer Scale Max", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(6000, 7000, 8000, 9000, 10000).forEach { maxOption ->
                                        val selected = layout.maxRpm == maxOption
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                val safeRedline = layout.redlineRpm.coerceAtMost(maxOption - 500)
                                                onSetRedlineConfig(maxOption, safeRedline)
                                            },
                                            label = { Text("${maxOption / 1000}K", style = MaterialTheme.typography.labelSmall) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = ElevatedPanel,
                                                selectedLabelColor = AmberWarning,
                                                containerColor = ObsidianBlack,
                                                labelColor = GunmetalMuted,
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = selected,
                                                borderColor = HairlineDivider,
                                                selectedBorderColor = AmberWarning,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Hero Gauge & Secondary Readout Selectors
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CustomizerSectionLabel("Primary Hero Gauge")
                    MetricChipRow(
                        selectedMetric = layout.heroMetric,
                        onSelect = onSetHeroMetric,
                        tagPrefix = "hero_pick",
                    )
                    CustomizerSectionLabel("Hero Center Left Readout")
                    MetricChipRow(
                        selectedMetric = layout.heroSecondaryLeft,
                        onSelect = onSetSecondaryLeft,
                        tagPrefix = "hero_left_pick",
                    )
                    CustomizerSectionLabel("Hero Center Right Readout")
                    MetricChipRow(
                        selectedMetric = layout.heroSecondaryRight,
                        onSelect = onSetSecondaryRight,
                        tagPrefix = "hero_right_pick",
                    )
                }
            }

            // Active Pinned PIDs (Drag or Arrow Reorder)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    CustomizerSectionLabel("Active Telemetry Slots (${layout.pinnedMetrics.size})")
                    Text(
                        text = "Long-press drag handle or use arrows to rearrange grid order.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
            }

            itemsIndexed(
                items = layout.pinnedMetrics,
                key = { _, metric -> "pinned_${metric.name}" },
            ) { index, metric ->
                val isDragging = draggingMetric == metric
                val live = metric.formatMetric(snapshot, unitSystem, fuelEconomy = fuelEconomy)

                Surface(
                    color = if (isDragging) ElevatedPanel else CarbonSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = if (isDragging) 1.5.dp else 1.dp,
                        color = if (isDragging) OfficialCyan else HairlineDivider,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 1f else 0f)
                        .offset {
                            IntOffset(
                                x = 0,
                                y = if (isDragging) dragAccumulatedPx.roundToInt() else 0,
                            )
                        }
                        .onSizeChanged { sz -> if (sz.height > 0) itemHeightPx = sz.height }
                        .testTag("customizer_row_${metric.name.lowercase()}"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Drag handle (48dp touch target)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .pointerInput(metric, index, layout.pinnedMetrics.size) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggingMetric = metric
                                            dragAccumulatedPx = 0f
                                        },
                                        onDragEnd = {
                                            draggingMetric = null
                                            dragAccumulatedPx = 0f
                                        },
                                        onDragCancel = {
                                            draggingMetric = null
                                            dragAccumulatedPx = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragAccumulatedPx += dragAmount.y
                                            val currentIdx = layout.pinnedMetrics.indexOf(metric)
                                            if (currentIdx < 0) return@detectDragGesturesAfterLongPress
                                            val threshold = itemHeightPx * 0.65f
                                            if (dragAccumulatedPx > threshold && currentIdx < layout.pinnedMetrics.lastIndex) {
                                                onMovePinned(currentIdx, currentIdx + 1)
                                                dragAccumulatedPx -= itemHeightPx
                                            } else if (dragAccumulatedPx < -threshold && currentIdx > 0) {
                                                onMovePinned(currentIdx, currentIdx - 1)
                                                dragAccumulatedPx += itemHeightPx
                                            }
                                        },
                                    )
                                },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DragHandle,
                                contentDescription = "Hold and drag to reorder ${metric.displayName}",
                                tint = if (isDragging) OfficialCyan else GunmetalMuted,
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = metric.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${metric.pidHint} · ${metric.category.label} · ${live.valueText} ${live.unitText}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalMuted,
                                maxLines = 1,
                            )
                        }

                        IconButton(
                            onClick = { onMovePinned(index, index - 1) },
                            enabled = index > 0,
                            modifier = Modifier.testTag("customizer_up_${metric.name.lowercase()}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowUp,
                                contentDescription = "Move ${metric.displayName} up",
                                tint = if (index > 0) SteelSilver else GunmetalDim,
                            )
                        }
                        IconButton(
                            onClick = { onMovePinned(index, index + 1) },
                            enabled = index < layout.pinnedMetrics.lastIndex,
                            modifier = Modifier.testTag("customizer_down_${metric.name.lowercase()}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Move ${metric.displayName} down",
                                tint = if (index < layout.pinnedMetrics.lastIndex) SteelSilver else GunmetalDim,
                            )
                        }
                        IconButton(
                            onClick = { onTogglePinned(metric) },
                            enabled = layout.pinnedMetrics.size > 1,
                            modifier = Modifier.testTag("customizer_remove_${metric.name.lowercase()}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Remove ${metric.displayName}",
                                tint = if (layout.pinnedMetrics.size > 1) CrimsonRedline else GunmetalDim,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Available PIDs to Add
            if (availableMetrics.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(4.dp))
                    CustomizerSectionLabel("Add Telemetry PIDs (${availableMetrics.size})")
                }
                itemsIndexed(
                    items = availableMetrics,
                    key = { _, metric -> "avail_${metric.name}" },
                ) { _, metric ->
                    val live = metric.formatMetric(snapshot, unitSystem, fuelEconomy = fuelEconomy)
                    Surface(
                        color = ElevatedPanel.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = metric.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SteelSilver,
                                )
                                Text(
                                    text = "${metric.pidHint} · ${metric.category.label} · ${live.valueText} ${live.unitText}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GunmetalMuted,
                                )
                            }
                            IconButton(
                                onClick = { onSetHeroMetric(metric) },
                                modifier = Modifier.testTag("avail_hero_${metric.name.lowercase()}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = "Set ${metric.displayName} as hero gauge",
                                    tint = AmberWarning,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { onTogglePinned(metric) },
                                modifier = Modifier.testTag("avail_add_${metric.name.lowercase()}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Add ${metric.displayName} gauge",
                                    tint = TelemetryEmerald,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customizer_done_button"),
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun CustomizerSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = OfficialCyan,
    )
}

@Composable
private fun MetricChipRow(
    selectedMetric: TelemetryMetric,
    onSelect: (TelemetryMetric) -> Unit,
    tagPrefix: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TelemetryMetric.entries.forEach { metric ->
            val selected = metric == selectedMetric
            FilterChip(
                selected = selected,
                onClick = { onSelect(metric) },
                label = {
                    Text(
                        text = metric.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CrimsonRedline,
                    selectedLabelColor = PureWhite,
                    containerColor = CarbonSurface,
                    labelColor = SteelSilver,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = HairlineDivider,
                    selectedBorderColor = CrimsonRedline,
                ),
                modifier = Modifier.testTag("${tagPrefix}_${metric.name.lowercase()}"),
            )
        }
    }
}
