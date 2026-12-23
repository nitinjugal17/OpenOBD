package com.example.openobd.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.openobd.domain.obd.AllUnitsSensorReport
import com.example.openobd.domain.obd.DiscoveredSensorRecord
import com.example.openobd.domain.obd.SensorDecodeStatus
import com.example.openobd.domain.obd.SensorSourceType
import com.example.openobd.domain.obd.UnitSensorScanSummary
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald

private enum class SensorStatusFilter(val label: String) {
    ALL("All"),
    DECODED("Decoded"),
    UNDECODED("Undecoded"),
    MODE_01("Mode 01"),
    UDS_22("UDS 22"),
}

@Composable
fun AllSensorsDecoderScreen(
    report: AllUnitsSensorReport?,
    isConnected: Boolean,
    onStartScan: () -> Unit,
    onExportReport: (asJson: Boolean) -> Unit,
    onShareReport: (AllUnitsSensorReport) -> Unit,
    onInspectInTerminal: (DiscoveredSensorRecord) -> Unit,
    onAnalyzeWithAi: (DiscoveredSensorRecord) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var statusFilter by remember { mutableStateOf(SensorStatusFilter.ALL) }
    var selectedUnitId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var exportMenuOpen by remember { mutableStateOf(false) }

    val allSensors = report?.sensors.orEmpty()
    val filteredSensors = remember(allSensors, statusFilter, selectedUnitId, searchQuery) {
        val q = searchQuery.trim().lowercase()
        allSensors.filter { s ->
            val matchesUnit = selectedUnitId == null || s.unitId == selectedUnitId
            val matchesStatus = when (statusFilter) {
                SensorStatusFilter.ALL -> true
                SensorStatusFilter.DECODED -> s.status == SensorDecodeStatus.DECODED
                SensorStatusFilter.UNDECODED -> s.status == SensorDecodeStatus.UNDECODED
                SensorStatusFilter.MODE_01 -> s.sourceType == SensorSourceType.MODE_01
                SensorStatusFilter.UDS_22 -> s.sourceType == SensorSourceType.UDS_22
            }
            val matchesQuery = q.isEmpty() ||
                s.command.lowercase().contains(q) ||
                s.label.lowercase().contains(q) ||
                s.unitId.lowercase().contains(q) ||
                s.unitName.lowercase().contains(q) ||
                s.rawResponse.lowercase().contains(q) ||
                s.payloadHex.lowercase().contains(q) ||
                (s.undecodedReason?.lowercase()?.contains(q) == true) ||
                s.candidateInterpretations.any { it.lowercase().contains(q) }
            matchesUnit && matchesStatus && matchesQuery
        }.sortedWith(
            compareBy<DiscoveredSensorRecord>(
                { if (it.status == SensorDecodeStatus.UNDECODED) 0 else 1 },
                { it.unitId },
                { it.sourceType.ordinal },
                { it.command },
            )
        )
    }

    val decodedCount = remember(allSensors) { allSensors.count { it.status == SensorDecodeStatus.DECODED } }
    val undecodedCount = remember(allSensors) { allSensors.count { it.status == SensorDecodeStatus.UNDECODED } }
    val mode01Count = remember(allSensors) { allSensors.count { it.sourceType == SensorSourceType.MODE_01 } }
    val uds22Count = remember(allSensors) { allSensors.count { it.sourceType == SensorSourceType.UDS_22 } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("all_sensors_screen"),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("all_sensors_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = PureWhite,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ALL SENSORS & DECODER",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                    ),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = report?.let { "${it.vehicleLabel} · ${it.protocolName}" }
                        ?: "All ECUs · Mode 01 & UDS 0x22 decoder",
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(
                    onClick = { exportMenuOpen = true },
                    enabled = report != null && report.sensors.isNotEmpty(),
                    modifier = Modifier.testTag("all_sensors_export_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "Export sensor report",
                        tint = if (report != null && report.sensors.isNotEmpty()) OfficialCyan else GunmetalDim,
                    )
                }
                DropdownMenu(
                    expanded = exportMenuOpen,
                    onDismissRequest = { exportMenuOpen = false },
                    containerColor = ElevatedPanel,
                ) {
                    DropdownMenuItem(
                        text = { Text("Export as JSON", color = PureWhite) },
                        onClick = {
                            exportMenuOpen = false
                            onExportReport(true)
                        },
                        modifier = Modifier.testTag("all_sensors_export_json_item"),
                    )
                    DropdownMenuItem(
                        text = { Text("Export as CSV", color = PureWhite) },
                        onClick = {
                            exportMenuOpen = false
                            onExportReport(false)
                        },
                        modifier = Modifier.testTag("all_sensors_export_csv_item"),
                    )
                }
            }
            IconButton(
                onClick = { report?.let(onShareReport) },
                enabled = report != null && report.sensors.isNotEmpty(),
                modifier = Modifier.testTag("all_sensors_share_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Share text report",
                    tint = if (report != null && report.sensors.isNotEmpty()) PureWhite else GunmetalDim,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(HairlineDivider),
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Coverage Hero Card
            item {
                SensorCoverageHeroCard(
                    report = report,
                    isConnected = isConnected,
                    onStartScan = onStartScan,
                )
            }

            if (report != null && report.sensors.isNotEmpty()) {
                // Status filter chips
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SensorStatusFilter.entries.forEach { filter ->
                            val count = when (filter) {
                                SensorStatusFilter.ALL -> allSensors.size
                                SensorStatusFilter.DECODED -> decodedCount
                                SensorStatusFilter.UNDECODED -> undecodedCount
                                SensorStatusFilter.MODE_01 -> mode01Count
                                SensorStatusFilter.UDS_22 -> uds22Count
                            }
                            val accent = when (filter) {
                                SensorStatusFilter.UNDECODED -> AmberWarning
                                SensorStatusFilter.DECODED -> TelemetryEmerald
                                else -> OfficialCyan
                            }
                            FilterChip(
                                selected = statusFilter == filter,
                                onClick = { statusFilter = filter },
                                label = { Text("${filter.label} ($count)", maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.22f),
                                    selectedLabelColor = accent,
                                    containerColor = CarbonSurface,
                                    labelColor = SteelSilver,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = statusFilter == filter,
                                    borderColor = HairlineDivider,
                                    selectedBorderColor = accent.copy(alpha = 0.7f),
                                ),
                                modifier = Modifier.testTag("sensor_filter_${filter.name.lowercase()}"),
                            )
                        }
                    }
                }

                // ECU Unit chips
                if (report.units.isNotEmpty()) {
                    item {
                        UnitFilterChipRow(
                            units = report.units,
                            selectedUnitId = selectedUnitId,
                            onSelectUnit = { selectedUnitId = it },
                        )
                    }
                }

                // Search bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search PID, DID, label, unit or hex…", color = GunmetalMuted) },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = null, tint = GunmetalMuted)
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear search", tint = SteelSilver)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = OfficialCyan,
                            unfocusedBorderColor = HairlineDivider,
                            focusedTextColor = PureWhite,
                            unfocusedTextColor = PureWhite,
                            focusedContainerColor = CarbonSurface,
                            unfocusedContainerColor = CarbonSurface,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("all_sensors_search_input"),
                    )
                }

                // Count header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${filteredSensors.size} sensor${if (filteredSensors.size == 1) "" else "s"} shown",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = SteelSilver,
                        )
                        if (undecodedCount > 0 && statusFilter != SensorStatusFilter.UNDECODED) {
                            Text(
                                text = "Undecoded sorted first",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberWarning,
                            )
                        }
                    }
                }

                if (filteredSensors.isEmpty()) {
                    item {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("No matching sensors", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                Text(
                                    "Try clearing your search or choosing another status/unit filter.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = GunmetalMuted,
                                )
                            }
                        }
                    }
                } else {
                    items(filteredSensors, key = { it.id }) { record ->
                        if (record.status == SensorDecodeStatus.UNDECODED) {
                            UndecodedSensorCard(
                                record = record,
                                onInspectInTerminal = { onInspectInTerminal(record) },
                                onAnalyzeWithAi = { onAnalyzeWithAi(record) },
                            )
                        } else {
                            DecodedSensorCard(
                                record = record,
                                onInspectInTerminal = { onInspectInTerminal(record) },
                            )
                        }
                    }
                }
            } else if (report == null || !report.isScanning) {
                item {
                    EmptySensorScanCard(
                        isConnected = isConnected,
                        onStartScan = onStartScan,
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SensorCoverageHeroCard(
    report: AllUnitsSensorReport?,
    isConnected: Boolean,
    onStartScan: () -> Unit,
) {
    val isScanning = report?.isScanning == true
    val respondingCount = report?.respondingUnits?.size ?: 0
    val totalUnits = report?.units?.size ?: 0
    val decodedCount = report?.decodedSensors?.size ?: 0
    val undecodedCount = report?.undecodedSensors?.size ?: 0
    val coveragePct = report?.decodeCoveragePct ?: 0

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            when {
                isScanning -> OfficialCyan.copy(alpha = 0.7f)
                undecodedCount > 0 -> AmberWarning.copy(alpha = 0.6f)
                decodedCount > 0 -> TelemetryEmerald.copy(alpha = 0.6f)
                else -> HairlineDivider
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sensor_coverage_hero_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(OfficialCyan.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Radar,
                            contentDescription = null,
                            tint = OfficialCyan,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "DECODE COVERAGE",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                            ),
                            color = PureWhite,
                        )
                        Text(
                            text = when {
                                isScanning -> report.currentStepLabel.ifBlank { "Scanning units…" }
                                report == null -> "Ready to probe all responding ECUs"
                                else -> "$respondingCount of $totalUnits ECU units responded"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (report != null && report.totalSensorsDetected > 0) {
                    Surface(
                        color = (if (coveragePct >= 80) TelemetryEmerald else AmberWarning).copy(alpha = 0.18f),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = "$coveragePct%",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (coveragePct >= 80) TelemetryEmerald else AmberWarning,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            if (report != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricPillBox(
                        label = "UNITS",
                        value = "$respondingCount/$totalUnits",
                        accent = OfficialCyan,
                        modifier = Modifier.weight(1f),
                    )
                    MetricPillBox(
                        label = "DECODED",
                        value = decodedCount.toString(),
                        accent = TelemetryEmerald,
                        modifier = Modifier.weight(1f),
                    )
                    MetricPillBox(
                        label = "UNDECODED",
                        value = undecodedCount.toString(),
                        accent = if (undecodedCount > 0) AmberWarning else SteelSilver,
                        modifier = Modifier.weight(1f),
                    )
                }

                LinearProgressIndicator(
                    progress = {
                        if (isScanning) report.progressFraction.coerceIn(0f, 1f)
                        else (coveragePct / 100f).coerceIn(0f, 1f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (isScanning) OfficialCyan else TelemetryEmerald,
                    trackColor = if (isScanning) ElevatedPanel else AmberWarning.copy(alpha = if (undecodedCount > 0) 0.45f else 0.2f),
                )
            }

            Button(
                onClick = onStartScan,
                enabled = isConnected && !isScanning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = OfficialCyan,
                    contentColor = ObsidianBlack,
                    disabledContainerColor = ElevatedPanel,
                    disabledContentColor = GunmetalMuted,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("all_sensors_scan_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Memory,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        !isConnected -> "Connect Adapter or Simulator to Scan"
                        isScanning -> "Scanning All Units & Sensors…"
                        report == null -> "Scan All Units & Sensors"
                        else -> "Re-Scan All Units & Sensors"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MetricPillBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                color = GunmetalMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun UnitFilterChipRow(
    units: List<UnitSensorScanSummary>,
    selectedUnitId: String?,
    onSelectUnit: (String?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selectedUnitId == null,
            onClick = { onSelectUnit(null) },
            label = { Text("All Units") },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = OfficialCyan.copy(alpha = 0.2f),
                selectedLabelColor = OfficialCyan,
                containerColor = ElevatedPanel,
                labelColor = SteelSilver,
            ),
            modifier = Modifier.testTag("unit_filter_all"),
        )
        units.filter { it.responded }.forEach { unit ->
            val hasUndecoded = unit.undecodedCount > 0
            val labelText = if (hasUndecoded) {
                "${unit.unitId} (${unit.decodedCount}✓ · ${unit.undecodedCount}?)"
            } else {
                "${unit.unitId} (${unit.decodedCount}✓)"
            }
            FilterChip(
                selected = selectedUnitId == unit.unitId,
                onClick = { onSelectUnit(if (selectedUnitId == unit.unitId) null else unit.unitId) },
                label = { Text(labelText, maxLines = 1) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = (if (hasUndecoded) AmberWarning else TelemetryEmerald).copy(alpha = 0.22f),
                    selectedLabelColor = if (hasUndecoded) AmberWarning else TelemetryEmerald,
                    containerColor = ElevatedPanel,
                    labelColor = SteelSilver,
                ),
                modifier = Modifier.testTag("unit_filter_${unit.unitId.lowercase()}"),
            )
        }
    }
}

@Composable
private fun DecodedSensorCard(
    record: DiscoveredSensorRecord,
    onInspectInTerminal: () -> Unit,
) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sensor_card_${record.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    CompactTagPill(record.unitId, OfficialCyan)
                    CompactTagPill(record.command, SteelSilver, monospace = true)
                    CompactTagPill(record.category.label, GunmetalMuted)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Decoded",
                        tint = TelemetryEmerald,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "DECODED",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TelemetryEmerald,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.label,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = PureWhite,
                    )
                    if (record.formulaNote.isNotBlank()) {
                        Text(
                            text = record.formulaNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = record.decodedValue ?: "--",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = TelemetryEmerald,
                    )
                    if (record.unit.isNotBlank()) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = record.unit,
                            style = MaterialTheme.typography.labelMedium,
                            color = SteelSilver,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "TX ${record.txHeader} · ${record.sourceType.label} · HEX ${record.payloadHex.ifBlank { "--" }}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onInspectInTerminal,
                    modifier = Modifier.testTag("sensor_terminal_btn_${record.command.lowercase()}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Terminal,
                        contentDescription = "Inspect ${record.command} in Terminal",
                        tint = OfficialCyan,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun UndecodedSensorCard(
    record: DiscoveredSensorRecord,
    onInspectInTerminal: () -> Unit,
    onAnalyzeWithAi: () -> Unit,
) {
    var expanded by remember(record.id) { mutableStateOf(record.candidateInterpretations.isNotEmpty()) }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.72f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("undecoded_sensor_card_${record.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    CompactTagPill(record.unitId, OfficialCyan)
                    CompactTagPill(record.command, AmberWarning, monospace = true)
                    CompactTagPill(record.sourceType.label, SteelSilver)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = "Undecoded",
                        tint = AmberWarning,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "UNDECODED",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = AmberWarning,
                    )
                }
            }

            Text(
                text = record.label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = PureWhite,
            )

            record.undecodedReason?.let { reason ->
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberWarning.copy(alpha = 0.92f),
                )
            }

            // Raw hex box
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "PAYLOAD (${record.byteCount} byte${if (record.byteCount == 1) "" else "s"}) · TX ${record.txHeader} → RX ${record.rxHeader}",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.5.sp),
                        color = GunmetalMuted,
                    )
                    Text(
                        text = record.payloadHex.ifBlank { "(empty payload)" },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = PureWhite,
                    )
                    Text(
                        text = "RAW: ${record.rawResponse}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = SteelSilver,
                    )
                }
            }

            // Expandable candidate decodings
            if (record.candidateInterpretations.isNotEmpty()) {
                Surface(
                    onClick = { expanded = !expanded },
                    color = ElevatedPanel.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("toggle_candidates_${record.command.lowercase()}"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Candidate Decodings (${record.candidateInterpretations.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = OfficialCyan,
                            )
                            Icon(
                                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (expanded) "Collapse candidates" else "Expand candidates",
                                tint = OfficialCyan,
                            )
                        }
                        AnimatedVisibility(visible = expanded) {
                            Column(
                                modifier = Modifier.padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                record.candidateInterpretations.forEach { line ->
                                    Text(
                                        text = "• $line",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = SteelSilver,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Further-analysis actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onInspectInTerminal,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("undecoded_terminal_${record.command.lowercase()}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Terminal,
                        contentDescription = null,
                        tint = OfficialCyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Terminal", color = PureWhite, maxLines = 1)
                }
                Button(
                    onClick = onAnalyzeWithAi,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberWarning,
                        contentColor = ObsidianBlack,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("undecoded_ai_${record.command.lowercase()}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Analyze w/ AI", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun CompactTagPill(
    text: String,
    accent: Color,
    monospace: Boolean = false,
) {
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            ),
            color = accent,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptySensorScanCard(
    isConnected: Boolean,
    onStartScan: () -> Unit,
) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("all_sensors_empty_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Radar,
                contentDescription = null,
                tint = OfficialCyan,
                modifier = Modifier.size(40.dp),
            )
            Text(
                text = "Discover Every Sensor Across All ECUs",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = PureWhite,
            )
            Text(
                text = "Probes Mode 01 supported PID bitmasks (0100–01C0), discovers extra CAN modules, and reads UDS 0x22 DIDs. Everything that can't be decoded is flagged with raw hex and candidate interpretations for deeper analysis.",
                style = MaterialTheme.typography.bodySmall,
                color = GunmetalMuted,
            )
            if (isConnected) {
                Button(
                    onClick = onStartScan,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OfficialCyan,
                        contentColor = ObsidianBlack,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("all_sensors_empty_scan_button"),
                ) {
                    Text("Start Full Sensor Scan", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
