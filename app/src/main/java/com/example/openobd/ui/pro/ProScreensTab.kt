package com.example.openobd.ui.pro

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.pro.CustomEcuParameter
import com.example.openobd.domain.pro.CustomParameterScreen
import com.example.openobd.domain.pro.CustomWidgetKind
import com.example.openobd.domain.pro.ScreenRecordingSession
import com.example.openobd.ui.components.StatusPill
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
import java.util.Locale

@Composable
fun ProScreensTab(
    screens: List<CustomParameterScreen>,
    snapshot: VehicleHealthSnapshot?,
    isRecording: Boolean,
    recordedFrames: Int,
    lastRecording: ScreenRecordingSession?,
    onSaveScreens: (List<CustomParameterScreen>) -> Unit,
    onStartRecording: (CustomParameterScreen) -> Unit,
    onStopRecording: () -> Unit,
    onExportRecording: (asJson: Boolean) -> Unit,
    onProbeDid: (String) -> Unit,
) {
    var selectedScreenId by remember(screens) { mutableStateOf(screens.firstOrNull()?.id.orEmpty()) }
    val activeScreen = screens.firstOrNull { it.id == selectedScreenId } ?: screens.firstOrNull()
    var showAddParamDialog by remember { mutableStateOf(false) }
    var showNewScreenDialog by remember { mutableStateOf(false) }
    var editingParam by remember { mutableStateOf<CustomEcuParameter?>(null) }
    var playbackIndex by remember(lastRecording) { mutableFloatStateOf(0f) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Screen Selector + Create Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            screens.forEach { scr ->
                val selected = scr.id == activeScreen?.id
                FilterChip(
                    selected = selected,
                    onClick = { selectedScreenId = scr.id },
                    label = { Text(scr.title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OfficialCyan.copy(alpha = 0.25f),
                        selectedLabelColor = OfficialCyan,
                        containerColor = CarbonSurface,
                        labelColor = SteelSilver,
                    ),
                    modifier = Modifier.testTag("pro_screen_chip_${scr.id}"),
                )
            }
            FilterChip(
                selected = false,
                onClick = { showNewScreenDialog = true },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("New Screen") },
                modifier = Modifier.testTag("pro_new_screen_button"),
            )
        }

        // Live Screen Recorder Bar
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, if (isRecording) CrimsonRedline.copy(alpha = 0.65f) else HairlineDivider),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SCREEN RECORDER", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        Text(
                            text = if (isRecording) "Recording live frames ($recordedFrames captured)" else "Capture parameter screen frames to CSV/JSON",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isRecording) CrimsonRedline else GunmetalMuted,
                        )
                    }
                    StatusPill(
                        label = if (isRecording) "REC" else "$recordedFrames FR",
                        color = if (isRecording) CrimsonRedline else OfficialCyan,
                        dot = isRecording,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (isRecording) onStopRecording()
                            else activeScreen?.let(onStartRecording)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = if (isRecording) AmberWarning else CrimsonRedline),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pro_record_toggle_button"),
                    ) {
                        Icon(if (isRecording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isRecording) "Stop" else "Record")
                    }
                    OutlinedButton(
                        onClick = { onExportRecording(false) },
                        enabled = (lastRecording?.frames?.isNotEmpty() == true) || recordedFrames > 0,
                        modifier = Modifier.weight(0.8f).testTag("pro_export_csv_button"),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CSV")
                    }
                    OutlinedButton(
                        onClick = { onExportRecording(true) },
                        enabled = (lastRecording?.frames?.isNotEmpty() == true) || recordedFrames > 0,
                        modifier = Modifier.weight(0.8f).testTag("pro_export_json_button"),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("JSON")
                    }
                }
                if (lastRecording != null && lastRecording.frames.size > 1 && !isRecording) {
                    val idx = playbackIndex.toInt().coerceIn(0, lastRecording.frames.lastIndex)
                    val frame = lastRecording.frames[idx]
                    Text(
                        text = "Playback ${idx + 1}/${lastRecording.frames.size}: " +
                            frame.values.entries.take(3).joinToString(" · ") { "${it.key}=${String.format(Locale.US, "%.1f", it.value)}" },
                        style = MaterialTheme.typography.labelSmall,
                        color = OfficialCyan,
                    )
                    Slider(
                        value = playbackIndex,
                        onValueChange = { playbackIndex = it },
                        valueRange = 0f..lastRecording.frames.lastIndex.toFloat(),
                    )
                }
            }
        }

        // Active Screen Designer & Parameter Cards
        if (activeScreen != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(activeScreen.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Text(activeScreen.description.ifBlank { "${activeScreen.parameters.size} parameter widgets" }, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                }
                OutlinedButton(
                    onClick = { showAddParamDialog = true },
                    modifier = Modifier.testTag("pro_add_param_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Widget")
                }
            }

            activeScreen.parameters.forEach { param ->
                val liveVal = param.resolveFromSnapshot(snapshot)
                val norm = ((liveVal ?: param.minValue) - param.minValue) / (param.maxValue - param.minValue).coerceAtLeast(1.0)
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(param.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                                Text(
                                    text = "${param.requestHex} · ${param.widgetKind.label} · x${String.format(Locale.US, "%.2f", param.factor)} + ${String.format(Locale.US, "%.1f", param.offset)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GunmetalMuted,
                                )
                            }
                            Text(
                                text = param.formatValue(liveVal),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                color = if (liveVal != null) TelemetryEmerald else SteelSilver,
                            )
                        }
                        if (param.widgetKind == CustomWidgetKind.BAR || param.widgetKind == CustomWidgetKind.GAUGE) {
                            LinearProgressIndicator(
                                progress = { norm.toFloat().coerceIn(0f, 1f) },
                                color = OfficialCyan,
                                trackColor = GunmetalDim,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = { onProbeDid(param.requestHex) }) {
                                Text("Poll Raw", color = OfficialCyan)
                            }
                            IconButton(onClick = { editingParam = param }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit parameter scaling", tint = SteelSilver)
                            }
                            IconButton(
                                onClick = {
                                    val updated = screens.map { s ->
                                        if (s.id == activeScreen.id) s.copy(parameters = s.parameters.filterNot { it.id == param.id })
                                        else s
                                    }
                                    onSaveScreens(updated)
                                },
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete parameter widget", tint = CrimsonRedline)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewScreenDialog) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewScreenDialog = false },
            containerColor = CarbonSurface,
            title = { Text("Create Custom ECU Screen", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Screen Title") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            val newScr = CustomParameterScreen(title = title.trim(), description = desc.trim())
                            onSaveScreens(screens + newScr)
                            selectedScreenId = newScr.id
                        }
                        showNewScreenDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewScreenDialog = false }) { Text("Cancel") } },
        )
    }

    if (showAddParamDialog && activeScreen != null) {
        ParameterEditorDialog(
            title = "Add ECU Parameter Widget",
            initial = CustomEcuParameter(name = "Boost Pressure", requestHex = "010B", unit = "kPa", maxValue = 255.0),
            onDismiss = { showAddParamDialog = false },
            onSave = { newParam ->
                val updated = screens.map { s ->
                    if (s.id == activeScreen.id) s.copy(parameters = s.parameters + newParam) else s
                }
                onSaveScreens(updated)
                showAddParamDialog = false
            },
        )
    }

    editingParam?.let { target ->
        if (activeScreen != null) {
            ParameterEditorDialog(
                title = "Data Editor · ${target.name}",
                initial = target,
                onDismiss = { editingParam = null },
                onSave = { edited ->
                    val updated = screens.map { s ->
                        if (s.id == activeScreen.id) {
                            s.copy(parameters = s.parameters.map { if (it.id == target.id) edited else it })
                        } else s
                    }
                    onSaveScreens(updated)
                    editingParam = null
                },
            )
        }
    }
}

@Composable
private fun ParameterEditorDialog(
    title: String,
    initial: CustomEcuParameter,
    onDismiss: () -> Unit,
    onSave: (CustomEcuParameter) -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var reqHex by remember { mutableStateOf(initial.requestHex) }
    var factor by remember { mutableStateOf(initial.factor.toString()) }
    var offset by remember { mutableStateOf(initial.offset.toString()) }
    var unit by remember { mutableStateOf(initial.unit) }
    var sampleWrite by remember { mutableStateOf("50") }
    val editedCandidate = initial.copy(
        name = name.trim().ifBlank { initial.name },
        requestHex = reqHex.trim().uppercase().ifBlank { initial.requestHex },
        factor = factor.toDoubleOrNull() ?: initial.factor,
        offset = offset.toDoubleOrNull() ?: initial.offset,
        unit = unit.trim(),
    )
    val writePreview = editedCandidate.buildWritePreviewHex(sampleWrite.toDoubleOrNull() ?: 0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        title = { Text(title, color = PureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Label") }, singleLine = true)
                OutlinedTextField(value = reqHex, onValueChange = { reqHex = it }, label = { Text("PID / UDS Request Hex") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = factor, onValueChange = { factor = it }, label = { Text("Factor") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = offset, onValueChange = { offset = it }, label = { Text("Offset") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit") }, singleLine = true)
                if (writePreview != null) {
                    OutlinedTextField(value = sampleWrite, onValueChange = { sampleWrite = it }, label = { Text("Write Value Preview") }, singleLine = true)
                    Text("UDS 0x2E frame: $writePreview", style = MaterialTheme.typography.labelSmall, color = AmberWarning)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(editedCandidate) }, colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan)) {
                Text("Save", color = ObsidianBlack)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
