package com.example.openobd.ui.custompid

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.openobd.domain.obd.CustomPidDefinition
import com.example.openobd.domain.obd.CustomPidPreset
import com.example.openobd.domain.obd.CustomPidPresets
import com.example.openobd.domain.obd.CustomPidProtocolParser
import com.example.openobd.domain.obd.CustomPidReading
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.ui.ConnectionUiState
import com.example.openobd.ui.components.EmptyStateCard
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

@Composable
fun CustomPidEditorScreen(
    connection: ConnectionUiState,
    pids: List<CustomPidDefinition>,
    readings: Map<Long, CustomPidReading>,
    isPolling: Boolean,
    pollIntervalMs: Long,
    busyPidId: Long?,
    onSetPollInterval: (Long) -> Unit,
    onStartPolling: () -> Unit,
    onStopPolling: () -> Unit,
    onPollAllOnce: () -> Unit,
    onTestPidOnce: (CustomPidDefinition, ((CustomPidReading) -> Unit)?) -> Unit,
    onSavePid: (CustomPidDefinition) -> Unit,
    onToggleEnabled: (CustomPidDefinition, Boolean) -> Unit,
    onDeletePid: (Long) -> Unit,
    onAddPreset: (CustomPidPreset) -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val isConnected = connection.state == ConnectionState.CONNECTED
    val isSim = connection.activeDevice?.transportType == TransportType.SIMULATOR
    var editingPid by remember { mutableStateOf<CustomPidDefinition?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }
    var showPresetsDialog by remember { mutableStateOf(false) }
    var showImportExportDialog by remember { mutableStateOf(false) }

    val enabledCount = pids.count { it.enabled && !it.isWriteService }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("custom_pid_editor_screen"),
        containerColor = ObsidianBlack,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingPid = null
                    showEditorDialog = true
                },
                containerColor = CrimsonRedline,
                contentColor = PureWhite,
                modifier = Modifier.testTag("custom_pid_add_fab"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add custom PID")
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Top bar
            Surface(color = CarbonSurface, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("custom_pid_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CUSTOM PID EDITOR",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${pids.size} saved · $enabledCount enabled for polling",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPolling) TelemetryEmerald else GunmetalMuted,
                        )
                    }
                    IconButton(
                        onClick = { showImportExportDialog = true },
                        modifier = Modifier.testTag("custom_pid_io_button"),
                    ) {
                        Icon(Icons.Filled.FileDownload, contentDescription = "Import or export JSON", tint = OfficialCyan, modifier = Modifier.size(20.dp))
                    }
                    StatusPill(
                        label = when {
                            isSim -> "SIM"
                            isConnected -> "LIVE"
                            else -> "OFF"
                        },
                        color = if (isConnected) TelemetryEmerald else GunmetalMuted,
                        dot = isPolling,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Polling control strip
                item {
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isPolling) TelemetryEmerald.copy(alpha = 0.65f) else HairlineDivider,
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = { if (isPolling) onStopPolling() else onStartPolling() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isPolling) ElevatedPanel else TelemetryEmerald,
                                        contentColor = if (isPolling) CrimsonRedline else ObsidianBlack,
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .testTag("custom_pid_poll_toggle_button"),
                                ) {
                                    Icon(
                                        imageVector = if (isPolling) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isPolling) "Stop Polling" else "Poll Live",
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onPollAllOnce,
                                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("custom_pid_poll_once_button"),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Read All", color = OfficialCyan)
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("Rate:", style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                                listOf(500L to "0.5s", 1_000L to "1s", 2_000L to "2s", 5_000L to "5s").forEach { (ms, label) ->
                                    FilterChip(
                                        selected = pollIntervalMs == ms,
                                        onClick = { onSetPollInterval(ms) },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        colors = customPidChipColors(OfficialCyan),
                                        modifier = Modifier.testTag("custom_pid_rate_$ms"),
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                OutlinedButton(
                                    onClick = { showPresetsDialog = true },
                                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("custom_pid_presets_button"),
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("OEM Presets", color = AmberWarning, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (isPolling) {
                                Text(
                                    text = "Exclusive bus mode active — standard dashboard PIDs resume automatically when you stop or leave this screen.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TelemetryEmerald,
                                )
                            } else if (!isConnected) {
                                Text(
                                    text = "Offline: create, validate & dry-run equations now, then connect your car or Demo Mode to poll.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberWarning,
                                )
                            }
                        }
                    }
                }

                if (pids.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Tune,
                            title = "No Custom Manufacturer PIDs Yet",
                            description = "Add proprietary Mode 21 / Mode 22 PIDs with custom CAN headers (7E0, 7E1, 7C0) and Torque equations, or start from OEM presets.",
                            accent = OfficialCyan,
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = {
                                    editingPid = null
                                    showEditorDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline, contentColor = PureWhite),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).testTag("custom_pid_empty_new_button"),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New PID")
                            }
                            OutlinedButton(
                                onClick = { showPresetsDialog = true },
                                border = BorderStroke(1.dp, OfficialCyan),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).testTag("custom_pid_empty_presets_button"),
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Presets", color = OfficialCyan)
                            }
                        }
                    }
                } else {
                    items(pids, key = { it.id }) { pid ->
                        CustomPidCard(
                            pid = pid,
                            reading = readings[pid.id],
                            isBusy = busyPidId == pid.id,
                            onToggleEnabled = { onToggleEnabled(pid, it) },
                            onTestOnce = { onTestPidOnce(pid, null) },
                            onEdit = {
                                editingPid = pid
                                showEditorDialog = true
                            },
                            onDelete = { onDeletePid(pid.id) },
                        )
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        CustomPidFormDialog(
            initial = editingPid,
            isConnected = isConnected,
            onTestLive = { draft, onRes -> onTestPidOnce(draft, onRes) },
            onSave = { saved ->
                onSavePid(saved)
                showEditorDialog = false
            },
            onDismiss = { showEditorDialog = false },
        )
    }

    if (showPresetsDialog) {
        CustomPidPresetsDialog(
            onSelectPreset = { preset ->
                onAddPreset(preset)
            },
            onDismiss = { showPresetsDialog = false },
        )
    }

    if (showImportExportDialog) {
        CustomPidImportExportDialog(
            exportJson = onExportJson(),
            onImportJson = { raw ->
                onImportJson(raw)
                showImportExportDialog = false
            },
            onDismiss = { showImportExportDialog = false },
        )
    }
}

@Composable
private fun CustomPidCard(
    pid: CustomPidDefinition,
    reading: CustomPidReading?,
    isBusy: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onTestOnce: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val hasError = reading?.errorMessage != null
    val borderColor = when {
        hasError -> CrimsonRedline.copy(alpha = 0.55f)
        pid.isWriteService -> AmberWarning.copy(alpha = 0.6f)
        reading?.value != null -> TelemetryEmerald.copy(alpha = 0.5f)
        else -> HairlineDivider
    }
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("custom_pid_card_${pid.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.35f)),
                ) {
                    Text(
                        text = pid.displayShort,
                        color = OfficialCyan,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pid.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(pid.manufacturer)
                            append(" · ")
                            append(if (pid.normalizedHeader.isNotEmpty()) "TX ${pid.normalizedHeader}" else "TX 7DF")
                            append(" · ")
                            append(pid.normalizedCommand)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = GunmetalMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = pid.enabled && !pid.isWriteService,
                    onCheckedChange = onToggleEnabled,
                    enabled = !pid.isWriteService,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBlack,
                        checkedTrackColor = TelemetryEmerald,
                        uncheckedThumbColor = SteelSilver,
                        uncheckedTrackColor = ElevatedPanel,
                    ),
                    modifier = Modifier.testTag("custom_pid_switch_${pid.id}"),
                )
            }

            // Live reading + sparkline
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBlack, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = reading?.formattedValue ?: "--",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = when {
                            hasError -> CrimsonRedline
                            reading?.value != null -> TelemetryEmerald
                            else -> SteelSilver
                        },
                    )
                    Text(
                        text = when {
                            reading == null -> "Eq: ${pid.equation}"
                            reading.errorMessage != null -> reading.errorMessage
                            reading.extractedBytesHex.isNotEmpty() -> "RX [${reading.extractedBytesHex}] · ${pid.equation}"
                            else -> "Raw: ${reading.rawResponse.take(36)}"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (hasError) AmberWarning else GunmetalMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (reading != null && reading.history.size >= 2) {
                    CustomPidSparkline(
                        values = reading.history,
                        accent = TelemetryEmerald,
                        modifier = Modifier
                            .width(86.dp)
                            .height(34.dp),
                    )
                }
            }

            if (pid.isWriteService) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(14.dp))
                    Text(
                        text = "Write / diagnostic control service — auto-polling disabled for safety.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberWarning,
                    )
                }
            }

            // Action row (all >= 48.dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                OutlinedButton(
                    onClick = onTestOnce,
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("custom_pid_test_${pid.id}"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = OfficialCyan,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("Poll", color = OfficialCyan, style = MaterialTheme.typography.labelSmall)
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("custom_pid_edit_${pid.id}"),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit ${pid.name}", tint = SteelSilver, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("custom_pid_delete_${pid.id}"),
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete ${pid.name}", tint = CrimsonRedline, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun CustomPidSparkline(
    values: List<Double>,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val minV = values.minOrNull() ?: return@Canvas
        val maxV = values.maxOrNull() ?: return@Canvas
        val span = (maxV - minV).takeIf { it > 1e-6 } ?: 1.0
        val w = size.width
        val h = size.height
        val stepX = w / (values.size - 1).coerceAtLeast(1)
        val path = Path()
        values.forEachIndexed { idx, v ->
            val x = idx * stepX
            val norm = ((v - minV) / span).toFloat().coerceIn(0f, 1f)
            val y = h - (norm * (h - 6f) + 3f)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = accent,
            style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val lastNorm = ((values.last() - minV) / span).toFloat().coerceIn(0f, 1f)
        drawCircle(
            color = accent,
            radius = 4f,
            center = Offset(w, h - (lastNorm * (h - 6f) + 3f)),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomPidFormDialog(
    initial: CustomPidDefinition?,
    isConnected: Boolean,
    onTestLive: (CustomPidDefinition, (CustomPidReading) -> Unit) -> Unit,
    onSave: (CustomPidDefinition) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var shortName by remember { mutableStateOf(initial?.shortName.orEmpty()) }
    var manufacturer by remember { mutableStateOf(initial?.manufacturer ?: "Generic") }
    var headerHex by remember { mutableStateOf(initial?.headerHex ?: "7E0") }
    var commandHex by remember { mutableStateOf(initial?.commandHex.orEmpty()) }
    var expectedRespHex by remember { mutableStateOf(initial?.expectedResponseHeader.orEmpty()) }
    var equation by remember { mutableStateOf(initial?.equation ?: "(A*256+B)/100") }
    var unit by remember { mutableStateOf(initial?.unit.orEmpty()) }
    var minText by remember { mutableStateOf(initial?.minValue?.toString().orEmpty()) }
    var maxText by remember { mutableStateOf(initial?.maxValue?.toString().orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var sampleHex by remember { mutableStateOf("0A 4F") }
    var liveTestResult by remember { mutableStateOf<CustomPidReading?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    val draft = remember(name, shortName, manufacturer, headerHex, commandHex, expectedRespHex, equation, unit, minText, maxText, notes) {
        CustomPidDefinition(
            id = initial?.id ?: 0L,
            name = name,
            shortName = shortName,
            manufacturer = manufacturer,
            commandHex = commandHex,
            headerHex = headerHex,
            expectedResponseHeader = expectedRespHex,
            equation = equation,
            unit = unit,
            minValue = minText.toDoubleOrNull(),
            maxValue = maxText.toDoubleOrNull(),
            pollingIntervalMs = initial?.pollingIntervalMs ?: 1_000L,
            enabled = initial?.enabled ?: true,
            notes = notes,
            createdAtMs = initial?.createdAtMs ?: System.currentTimeMillis(),
        )
    }

    val validationErrors = remember(draft) { CustomPidProtocolParser.validate(draft) }
    val autoRespHeader = remember(commandHex) { CustomPidProtocolParser.computeExpectedResponseHeader(commandHex).orEmpty() }
    val dryRunResult = remember(equation, sampleHex, unit) {
        CustomPidProtocolParser.evaluateTestSample(equation, sampleHex, unit)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 20.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(ElevatedPanel, CarbonSurface)
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (initial == null) "NEW CUSTOM PID" else "EDIT CUSTOM PID",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                        color = PureWhite,
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("custom_pid_form_close")) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = SteelSilver)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (draft.isWriteService) {
                        Surface(
                            color = AmberWarning.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Service 0x${draft.normalizedCommand.take(2)} is a write/control command. Continuous polling will be disabled for vehicle safety.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberWarning,
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("PID Name *") },
                            singleLine = true,
                            colors = customPidFieldColors(),
                            modifier = Modifier.weight(2f).testTag("custom_pid_name_input"),
                        )
                        OutlinedTextField(
                            value = shortName,
                            onValueChange = { shortName = it.take(5).uppercase(Locale.US) },
                            label = { Text("Tag") },
                            singleLine = true,
                            colors = customPidFieldColors(),
                            modifier = Modifier.weight(0.9f).testTag("custom_pid_short_input"),
                        )
                    }

                    OutlinedTextField(
                        value = manufacturer,
                        onValueChange = { manufacturer = it },
                        label = { Text("Manufacturer / Module") },
                        singleLine = true,
                        colors = customPidFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("custom_pid_mfg_input"),
                    )

                    Text("CAN TX Header (ATSH):", style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("7DF" to "7DF (All)", "7E0" to "7E0 (ECM)", "7E1" to "7E1 (TCM)", "7E2" to "7E2 (ABS)", "7C0" to "7C0 (BCM)").forEach { (hdr, label) ->
                            FilterChip(
                                selected = CustomPidProtocolParser.normalizeHex(headerHex) == hdr,
                                onClick = { headerHex = hdr },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                colors = customPidChipColors(OfficialCyan),
                                modifier = Modifier.testTag("custom_pid_hdr_chip_$hdr"),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = headerHex,
                            onValueChange = { headerHex = it.uppercase(Locale.US) },
                            label = { Text("Header Hex") },
                            placeholder = { Text("7E0") },
                            singleLine = true,
                            colors = customPidFieldColors(),
                            modifier = Modifier.weight(1f).testTag("custom_pid_header_input"),
                        )
                        OutlinedTextField(
                            value = commandHex,
                            onValueChange = { commandHex = it.uppercase(Locale.US) },
                            label = { Text("Mode/PID Hex *") },
                            placeholder = { Text("221234") },
                            singleLine = true,
                            colors = customPidFieldColors(),
                            modifier = Modifier.weight(1.3f).testTag("custom_pid_command_input"),
                        )
                    }

                    OutlinedTextField(
                        value = expectedRespHex,
                        onValueChange = { expectedRespHex = it.uppercase(Locale.US) },
                        label = { Text("Expected Reply Header (optional)") },
                        placeholder = { Text(if (autoRespHeader.isNotEmpty()) "Auto: $autoRespHeader" else "e.g. 621234") },
                        supportingText = {
                            if (autoRespHeader.isNotEmpty()) {
                                Text("Auto-detected positive header: $autoRespHeader", color = OfficialCyan)
                            }
                        },
                        singleLine = true,
                        colors = customPidFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("custom_pid_resp_header_input"),
                    )

                    OutlinedTextField(
                        value = equation,
                        onValueChange = { equation = it },
                        label = { Text("Formula / Equation *") },
                        placeholder = { Text("(A*256+B)/100") },
                        singleLine = true,
                        colors = customPidFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("custom_pid_equation_input"),
                    )

                    // Quick equation helper tokens
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("A", "B", "C", "D", "(A*256+B)", "INT16(A,B)", "SIGNED(A)", "SIGNED16(INT16(A,B))", "-40", "/100").forEach { tok ->
                            Surface(
                                color = ElevatedPanel,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, HairlineDivider),
                                modifier = Modifier.clickable { equation = equation + tok },
                            ) {
                                Text(
                                    text = tok,
                                    color = OfficialCyan,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = unit,
                            onValueChange = { unit = it },
                            label = { Text("Unit") },
                            placeholder = { Text("°C") },
                            singleLine = true,
                            colors = customPidFieldColors(),
                            modifier = Modifier.weight(1f).testTag("custom_pid_unit_input"),
                        )
                        OutlinedTextField(
                            value = minText,
                            onValueChange = { minText = it },
                            label = { Text("Min") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = customPidFieldColors(),
                            modifier = Modifier.weight(1f).testTag("custom_pid_min_input"),
                        )
                        OutlinedTextField(
                            value = maxText,
                            onValueChange = { maxText = it },
                            label = { Text("Max") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = customPidFieldColors(),
                            modifier = Modifier.weight(1f).testTag("custom_pid_max_input"),
                        )
                    }

                    // Formula Dry-Run Calculator
                    Surface(
                        color = ObsidianBlack,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Science, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                                Text("Formula Dry-Run Tester", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = PureWhite)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedTextField(
                                    value = sampleHex,
                                    onValueChange = { sampleHex = it.uppercase(Locale.US) },
                                    label = { Text("Sample Bytes (A B ...)") },
                                    singleLine = true,
                                    colors = customPidFieldColors(),
                                    modifier = Modifier.weight(1.3f).testTag("custom_pid_sample_bytes_input"),
                                )
                                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                    Text("Result", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                    Text(
                                        text = dryRunResult.getOrNull()?.second ?: "Invalid",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Black,
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = if (dryRunResult.isSuccess) TelemetryEmerald else CrimsonRedline,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    // Optional live bus test right inside editor
                    AnimatedVisibility(visible = liveTestResult != null) {
                        val res = liveTestResult
                        if (res != null) {
                            Surface(
                                color = ObsidianBlack,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (res.errorMessage == null) TelemetryEmerald else CrimsonRedline,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (res.errorMessage == null) "Live Reply: ${res.formattedValue}" else "Live Test Error: ${res.errorMessage}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (res.errorMessage == null) TelemetryEmerald else CrimsonRedline,
                                    )
                                    if (res.rawResponse.isNotBlank()) {
                                        Text(
                                            text = "Raw: ${res.rawResponse} · Bytes: ${res.extractedBytesHex.ifBlank { "--" }}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = SteelSilver,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (optional)") },
                        maxLines = 2,
                        colors = customPidFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("custom_pid_notes_input"),
                    )

                    if (validationErrors.isNotEmpty()) {
                        Text(
                            text = validationErrors.first(),
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonRedline,
                        )
                    }
                }

                // Footer buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            if (validationErrors.isEmpty()) {
                                isTesting = true
                                onTestLive(draft) { res ->
                                    liveTestResult = res
                                    isTesting = false
                                }
                            }
                        },
                        enabled = validationErrors.isEmpty() && isConnected && !isTesting,
                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = if (isConnected) 0.8f else 0.3f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).testTag("custom_pid_form_test_live"),
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), color = OfficialCyan, strokeWidth = 2.dp)
                        } else {
                            Text("Test Live", color = if (isConnected) OfficialCyan else GunmetalMuted)
                        }
                    }
                    Button(
                        onClick = { onSave(draft) },
                        enabled = validationErrors.isEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline, contentColor = PureWhite),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1.2f).testTag("custom_pid_form_save"),
                    ) {
                        Text(if (initial == null) "Save PID" else "Update PID", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomPidPresetsDialog(
    onSelectPreset: (CustomPidPreset) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 28.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("OEM & SIMULATOR PRESETS", fontWeight = FontWeight.Black, color = PureWhite, fontSize = 15.sp)
                        Text("Tap any preset to add it to your editor", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = SteelSilver)
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(CustomPidPresets.ALL) { preset ->
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (preset.simulatorReady) TelemetryEmerald.copy(alpha = 0.45f) else HairlineDivider,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPreset(preset) }
                                .testTag("custom_pid_preset_${preset.commandHex}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(preset.name, fontWeight = FontWeight.Bold, color = PureWhite, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                        if (preset.simulatorReady) {
                                            StatusPill(label = "DEMO", color = TelemetryEmerald)
                                        }
                                    }
                                    Text(
                                        text = "${preset.manufacturer} · TX ${preset.headerHex} · ${preset.commandHex} · ${preset.equation} ${preset.unit}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = OfficialCyan,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (preset.notes.isNotBlank()) {
                                        Text(preset.notes, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted, maxLines = 2)
                                    }
                                }
                                Icon(Icons.Filled.Add, contentDescription = "Add preset", tint = TelemetryEmerald, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomPidImportExportDialog(
    exportJson: String,
    onImportJson: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var pasteText by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        title = { Text("Import / Export Custom PIDs", color = PureWhite, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Share or back up your proprietary PID definitions as JSON.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SteelSilver,
                )
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(exportJson))
                        copied = true
                    },
                    border = BorderStroke(1.dp, OfficialCyan),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("custom_pid_copy_export"),
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (copied) "Copied JSON to Clipboard!" else "Copy Current PIDs as JSON", color = OfficialCyan)
                }
                OutlinedTextField(
                    value = pasteText,
                    onValueChange = { pasteText = it },
                    label = { Text("Paste JSON to Import") },
                    minLines = 4,
                    maxLines = 8,
                    colors = customPidFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("custom_pid_import_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImportJson(pasteText) },
                enabled = pasteText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                modifier = Modifier.testTag("custom_pid_import_confirm"),
            ) {
                Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Import", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = SteelSilver)
            }
        },
    )
}

@Composable
private fun customPidChipColors(accent: Color) = FilterChipDefaults.filterChipColors(
    selectedContainerColor = accent.copy(alpha = 0.24f),
    selectedLabelColor = accent,
    containerColor = ElevatedPanel,
    labelColor = SteelSilver,
)

@Composable
private fun customPidFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = OfficialCyan,
    unfocusedBorderColor = HairlineDivider,
    focusedLabelColor = OfficialCyan,
    unfocusedLabelColor = GunmetalMuted,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    cursorColor = OfficialCyan,
    focusedContainerColor = ObsidianBlack,
    unfocusedContainerColor = ObsidianBlack,
)
