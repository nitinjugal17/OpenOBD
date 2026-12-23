package com.example.openobd.ui.pro

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.pro.DiagnosticPlugin
import com.example.openobd.domain.pro.PluginExecutionReport
import com.example.openobd.domain.pro.PyCliLogLine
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

@Composable
fun ProAutomationTab(
    isConnected: Boolean,
    isBusy: Boolean,
    plugins: List<DiagnosticPlugin>,
    lastPluginReport: PluginExecutionReport?,
    pyCliLogs: List<PyCliLogLine>,
    runScriptLabel: String,
    onRunPlugin: (DiagnosticPlugin) -> Unit,
    onImportPluginJson: (String) -> Unit,
    onRunPyScript: (String) -> Unit,
    onClearPyLogs: () -> Unit,
) {
    var scriptText by remember {
        mutableStateOf(
            """
            # OpenOBD PyCLI example (Python-syntax)
            info = obd.ecu_info()
            print("ECU:", info)
            rpm = obd.read_pid("010C")
            print("RPM frame:", rpm)
            dtcs = obd.read_dtc()
            print("DTCs:", dtcs)
            """.trimIndent()
        )
    }
    var showPluginJsonDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Vehicle-Specific Procedure Plugins
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Extension, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                Text("PROCEDURE PLUGINS", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
            }
            OutlinedButton(onClick = { showPluginJsonDialog = true }, modifier = Modifier.testTag("pro_add_plugin_button")) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("JSON Plugin")
            }
        }

        plugins.forEach { plugin ->
            Surface(
                color = CarbonSurface,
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
                            Text(plugin.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                            Text("${plugin.vehicleScope} · ${plugin.steps.size} steps", style = MaterialTheme.typography.labelSmall, color = OfficialCyan)
                        }
                        Button(
                            onClick = { onRunPlugin(plugin) },
                            enabled = isConnected && !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald),
                            modifier = Modifier.testTag("pro_run_plugin_${plugin.id}"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Run", color = ObsidianBlack)
                        }
                    }
                    Text(plugin.description, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                }
            }
        }

        lastPluginReport?.let { rep ->
            val ok = rep.allPassed
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, (if (ok) TelemetryEmerald else AmberWarning).copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Last Run: ${rep.plugin.name}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        StatusPill(label = "${rep.passedCount}/${rep.results.size} PASS", color = if (ok) TelemetryEmerald else AmberWarning)
                    }
                    rep.results.forEach { r ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                imageVector = if (r.passed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                contentDescription = null,
                                tint = if (r.passed) TelemetryEmerald else CrimsonRedline,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "${r.step.title}: ${r.response} (${r.elapsedMs}ms)",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = SteelSilver,
                            )
                        }
                    }
                }
            }
        }

        // Extensible On-Device Python-Syntax CLI
        Surface(
            color = ElevatedPanel,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("pro_pycli_card"),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Terminal, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                    Column {
                        Text("OpenOBD PyCLI (Python-Syntax Engine)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        Text("On-device interpreter: obd.send, read_pid, read_dtc, clear_dtc, loops", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                    }
                }
                OutlinedTextField(
                    value = scriptText,
                    onValueChange = { scriptText = it },
                    minLines = 5,
                    maxLines = 10,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = PureWhite),
                    modifier = Modifier.fillMaxWidth().testTag("pro_pycli_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onRunPyScript(scriptText) },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                        modifier = Modifier.weight(1.2f).testTag("pro_pycli_run_button"),
                    ) {
                        Text(runScriptLabel, color = ObsidianBlack)
                    }
                    OutlinedButton(onClick = { onRunPyScript("help()") }, modifier = Modifier.weight(0.7f)) {
                        Text("help()")
                    }
                    OutlinedButton(onClick = onClearPyLogs, modifier = Modifier.weight(0.7f)) {
                        Text("Clear")
                    }
                }
                if (pyCliLogs.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianBlack, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        pyCliLogs.takeLast(18).forEach { line ->
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = when {
                                    line.isError -> CrimsonRedline
                                    line.isInput -> OfficialCyan
                                    else -> TelemetryEmerald
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPluginJsonDialog) {
        var jsonInput by remember {
            mutableStateOf(
                """
                {
                  "id": "custom_check",
                  "name": "Custom VIN & Voltage",
                  "vehicleScope": "Any CAN ECU",
                  "description": "Reads VIN and module voltage",
                  "steps": [
                    {"title": "Read VIN", "command": "0902", "expectedSubstring": "4902"},
                    {"title": "Read Voltage", "command": "0142", "expectedSubstring": "4142"}
                  ]
                }
                """.trimIndent()
            )
        }
        AlertDialog(
            onDismissRequest = { showPluginJsonDialog = false },
            containerColor = CarbonSurface,
            title = { Text("Import Procedure Plugin (JSON)", color = PureWhite) },
            text = {
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    minLines = 7,
                    textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, color = PureWhite),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    onImportPluginJson(jsonInput)
                    showPluginJsonDialog = false
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { showPluginJsonDialog = false }) { Text("Cancel") } },
        )
    }
}
