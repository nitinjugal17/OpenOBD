package com.example.openobd.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitFormatter
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.obd.CommandRiskLevel
import com.example.openobd.domain.obd.EcuDeepInfo
import com.example.openobd.domain.obd.FlashSafetyCheckItem
import com.example.openobd.domain.obd.FlashSessionOutcome
import com.example.openobd.domain.obd.FlashStageStatus
import com.example.openobd.domain.obd.FlashWorkbenchState
import com.example.openobd.domain.obd.ObdCommandCatalog
import com.example.openobd.domain.obd.ObdCommandSpec
import com.example.openobd.domain.obd.TerminalEntryKind
import com.example.openobd.domain.obd.TerminalLogEntry
import com.example.openobd.domain.obd.VehicleLockState
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.ui.components.CommandHelpAssistantPanel
import com.example.openobd.ui.components.StatusPill
import com.example.openobd.ui.components.riskColorFor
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class WorkbenchTab(val label: String) {
    TERMINAL("Terminal"),
    FLASH("ECU Flash"),
}

private val quickCommands = listOf("ATZ", "ATI", "ATRV", "ATDP", "0100", "0101", "010C", "03", "0902", "0904", "0906", "1003", "22F190")

@Composable
fun FlashAndTerminalScreen(
    connection: ConnectionUiState,
    snapshot: VehicleHealthSnapshot?,
    ecuInfo: EcuDeepInfo?,
    lockState: VehicleLockState,
    terminalEntries: List<TerminalLogEntry>,
    terminalHistory: List<String>,
    isPollingPausedForTerminal: Boolean,
    isRunningTerminalCommand: Boolean,
    flashState: FlashWorkbenchState,
    unitSystem: UnitSystem = UnitSystem.METRIC,
    initialFlashTab: Boolean = false,
    onExecuteCommand: (String) -> Unit,
    onClearTerminal: () -> Unit,
    onShareTerminalLog: () -> Unit,
    onTogglePollingPause: (Boolean) -> Unit,
    onToggleEcuSettingsLock: (Boolean) -> Unit,
    onToggleDtcClearLock: (Boolean) -> Unit = {},
    onLoadFirmwareUri: (Uri) -> Unit,
    onLoadSampleFirmware: () -> Unit,
    onCaptureFlashBackup: () -> Unit,
    onProbeBootloader: () -> Unit,
    onStartFlashWorkflow: () -> Unit,
    onAskAiAssistant: (prompt: String, badge: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenCustomPids: () -> Unit = {},
) {
    BackHandler { onClose() }

    var activeTab by remember(initialFlashTab) {
        mutableStateOf(if (initialFlashTab) WorkbenchTab.FLASH else WorkbenchTab.TERMINAL)
    }
    var commandInput by remember { mutableStateOf("") }
    var showHelpInline by remember { mutableStateOf(true) }
    var pendingRiskyCommand by remember { mutableStateOf<Pair<String, CommandRiskLevel>?>(null) }

    val isConnected = connection.state == ConnectionState.CONNECTED
    val isSimulator = connection.activeDevice?.transportType == TransportType.SIMULATOR

    val firmwarePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onLoadFirmwareUri(uri)
    }

    val submitCommand: (String) -> Unit = { raw ->
        val normalized = raw.trim().uppercase(java.util.Locale.US)
        if (normalized.isNotEmpty()) {
            val risk = ObdCommandCatalog.classifyCommandRisk(normalized)
            if (risk == CommandRiskLevel.WRITE_CAUTION || risk == CommandRiskLevel.FLASH_CRITICAL) {
                pendingRiskyCommand = normalized to risk
            } else {
                onExecuteCommand(normalized)
                commandInput = ""
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
    ) {
        // Top Header Bar
        Surface(color = CarbonSurface, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("terminal_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = PureWhite,
                        )
                    }
                    Column {
                        Text(
                            text = "ECU TERMINAL & FLASH",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        Text(
                            text = if (isSimulator) {
                                "Virtual ELM327 Simulator (Flash Test Mode)"
                            } else if (isConnected) {
                                "${connection.activeDevice?.name ?: "Adapter"} · Live Bus"
                            } else {
                                "Offline · Help Assistant & File Checksum Ready"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isConnected) TelemetryEmerald else GunmetalMuted,
                        )
                    }
                }
                IconButton(
                    onClick = onOpenCustomPids,
                    modifier = Modifier.testTag("terminal_open_custom_pids_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "Open custom PID editor",
                        tint = OfficialCyan,
                        modifier = Modifier.size(20.dp),
                    )
                }
                StatusPill(
                    label = when {
                        isSimulator -> "SIM"
                        isConnected -> "LIVE"
                        else -> "OFF"
                    },
                    color = if (isConnected) TelemetryEmerald else GunmetalMuted,
                )
            }
        }

        // Mode Switcher Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = activeTab == WorkbenchTab.TERMINAL,
                onClick = { activeTab = WorkbenchTab.TERMINAL },
                leadingIcon = { Icon(Icons.Filled.Terminal, null, modifier = Modifier.size(16.dp)) },
                label = { Text("Terminal", fontWeight = FontWeight.Bold) },
                colors = tabChipColors(OfficialCyan),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = activeTab == WorkbenchTab.TERMINAL,
                    borderColor = HairlineDivider,
                    selectedBorderColor = OfficialCyan,
                ),
                modifier = Modifier.testTag("workbench_tab_terminal"),
            )
            FilterChip(
                selected = activeTab == WorkbenchTab.FLASH,
                onClick = { activeTab = WorkbenchTab.FLASH },
                leadingIcon = { Icon(Icons.Filled.Memory, null, modifier = Modifier.size(16.dp)) },
                label = { Text("ECU Flash", fontWeight = FontWeight.Bold) },
                colors = tabChipColors(CrimsonRedline),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = activeTab == WorkbenchTab.FLASH,
                    borderColor = HairlineDivider,
                    selectedBorderColor = CrimsonRedline,
                ),
                modifier = Modifier.testTag("workbench_tab_flash"),
            )
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = { showHelpInline = !showHelpInline },
                modifier = Modifier.testTag("toggle_help_assistant_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = "Toggle command help assistant",
                    tint = if (showHelpInline) OfficialCyan else GunmetalMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        HorizontalDivider(color = HairlineDivider)

        // Adaptive Layout: side-by-side on tablets (>= 840.dp), stacked on phones
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widePane = maxWidth >= 840.dp
            if (widePane) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(modifier = Modifier.weight(1.2f).fillMaxHeight()) {
                        if (activeTab == WorkbenchTab.TERMINAL) {
                            TerminalPane(
                                isConnected = isConnected,
                                entries = terminalEntries,
                                history = terminalHistory,
                                commandInput = commandInput,
                                isPollingPaused = isPollingPausedForTerminal,
                                isRunning = isRunningTerminalCommand,
                                showInlineHelp = false,
                                onInputChange = { commandInput = it },
                                onSubmit = submitCommand,
                                onClear = onClearTerminal,
                                onShare = onShareTerminalLog,
                                onTogglePause = onTogglePollingPause,
                                onAskAiEntry = { entry ->
                                    onAskAiAssistant(
                                        "Explain this OBD-II/UDS frame: TX='${entry.pairedTx ?: "N/A"}' RX='${entry.text}'. " +
                                            "Decoded hint: ${entry.decodedHint ?: "none"}. Tell me what this means for my car and next safe steps.",
                                        "Frame ${entry.pairedTx ?: "RX"}",
                                    )
                                },
                                onAskAiCommand = { spec ->
                                    onAskAiAssistant(
                                        "Explain OBD-II/UDS command ${spec.command} (${spec.title}) on my vehicle: syntax, safety precautions, and how to interpret its reply.",
                                        "Cmd ${spec.command}",
                                    )
                                },
                            )
                        } else {
                            FlashWorkbenchPane(
                                isConnected = isConnected,
                                isSimulator = isSimulator,
                                snapshot = snapshot,
                                ecuInfo = ecuInfo,
                                lockState = lockState,
                                flashState = flashState,
                                unitSystem = unitSystem,
                                onPickFirmware = { firmwarePicker.launch(arrayOf("*/*")) },
                                onLoadSampleFirmware = onLoadSampleFirmware,
                                onToggleWriteLock = onToggleEcuSettingsLock,
                                onCaptureBackup = onCaptureFlashBackup,
                                onProbeBootloader = onProbeBootloader,
                                onStartFlash = onStartFlashWorkflow,
                                onAskAi = {
                                    onAskAiAssistant(
                                        "Review my ECU flash readiness: " +
                                            "VIN=${flashState.backupVin ?: ecuInfo?.vinInfo?.vin ?: "unknown"}, " +
                                            "CalID=${flashState.backupCalId ?: ecuInfo?.calibrationId ?: "unknown"}, " +
                                            "CVN=${flashState.backupCvn ?: ecuInfo?.cvn ?: "unknown"}, " +
                                            "Firmware=${flashState.firmware?.fileName ?: "none"} (SHA256=${flashState.firmware?.shortSha256 ?: "n/a"}). " +
                                            "Explain safe factory flashing requirements and precautions.",
                                        "ECU Flash Assist",
                                    )
                                },
                            )
                        }
                    }
                    CommandHelpAssistantPanel(
                        terminalInputQuery = commandInput,
                        isConnected = isConnected,
                        onInsertCommand = {
                            commandInput = it
                            activeTab = WorkbenchTab.TERMINAL
                        },
                        onQuickRunCommand = {
                            activeTab = WorkbenchTab.TERMINAL
                            submitCommand(it)
                        },
                        onAskAiAboutCommand = { spec ->
                            onAskAiAssistant(
                                "Explain OBD-II/UDS command ${spec.command} (${spec.title}) on my vehicle: syntax, safety precautions, and expected output.",
                                "Cmd ${spec.command}",
                            )
                        },
                        modifier = Modifier.weight(0.85f).fillMaxHeight(),
                    )
                }
            } else {
                if (activeTab == WorkbenchTab.TERMINAL) {
                    TerminalPane(
                        isConnected = isConnected,
                        entries = terminalEntries,
                        history = terminalHistory,
                        commandInput = commandInput,
                        isPollingPaused = isPollingPausedForTerminal,
                        isRunning = isRunningTerminalCommand,
                        showInlineHelp = showHelpInline,
                        onInputChange = { commandInput = it },
                        onSubmit = submitCommand,
                        onClear = onClearTerminal,
                        onShare = onShareTerminalLog,
                        onTogglePause = onTogglePollingPause,
                        onAskAiEntry = { entry ->
                            onAskAiAssistant(
                                "Explain this OBD-II/UDS frame: TX='${entry.pairedTx ?: "N/A"}' RX='${entry.text}'. " +
                                    "Decoded hint: ${entry.decodedHint ?: "none"}. Tell me what this means for my car and next safe steps.",
                                "Frame ${entry.pairedTx ?: "RX"}",
                            )
                        },
                        onAskAiCommand = { spec ->
                            onAskAiAssistant(
                                "Explain OBD-II/UDS command ${spec.command} (${spec.title}) on my vehicle: syntax, safety precautions, and expected output.",
                                "Cmd ${spec.command}",
                            )
                        },
                        modifier = Modifier.padding(12.dp),
                    )
                } else {
                    FlashWorkbenchPane(
                        isConnected = isConnected,
                        isSimulator = isSimulator,
                        snapshot = snapshot,
                        ecuInfo = ecuInfo,
                        lockState = lockState,
                        flashState = flashState,
                        unitSystem = unitSystem,
                        onPickFirmware = { firmwarePicker.launch(arrayOf("*/*")) },
                        onLoadSampleFirmware = onLoadSampleFirmware,
                        onToggleWriteLock = onToggleEcuSettingsLock,
                        onCaptureBackup = onCaptureFlashBackup,
                        onProbeBootloader = onProbeBootloader,
                        onStartFlash = onStartFlashWorkflow,
                        onAskAi = {
                            onAskAiAssistant(
                                "Review my ECU flash readiness: " +
                                    "VIN=${flashState.backupVin ?: ecuInfo?.vinInfo?.vin ?: "unknown"}, " +
                                    "CalID=${flashState.backupCalId ?: ecuInfo?.calibrationId ?: "unknown"}, " +
                                    "CVN=${flashState.backupCvn ?: ecuInfo?.cvn ?: "unknown"}, " +
                                    "Firmware=${flashState.firmware?.fileName ?: "none"} (SHA256=${flashState.firmware?.shortSha256 ?: "n/a"}). " +
                                    "Explain safe factory flashing requirements and precautions.",
                                "ECU Flash Assist",
                            )
                        },
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }

    // Confirmation gate for WRITE_CAUTION / FLASH_CRITICAL raw terminal commands
    pendingRiskyCommand?.let { (cmd, risk) ->
        val compactCmd = cmd.uppercase(java.util.Locale.US).replace(Regex("\\s+"), "")
        val isDtcClearCmd = compactCmd.startsWith("04") || compactCmd.startsWith("14")
        val blockedByLock = if (isDtcClearCmd) lockState.dtcClearLocked else lockState.ecuSettingsLocked
        AlertDialog(
            onDismissRequest = { pendingRiskyCommand = null },
            containerColor = CarbonSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = if (blockedByLock) Icons.Filled.Lock else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = if (risk == CommandRiskLevel.FLASH_CRITICAL) CrimsonRedline else AmberWarning,
                    )
                    Text(
                        text = when {
                            blockedByLock && isDtcClearCmd -> "DTC Clear Lock Active"
                            blockedByLock -> "ECU Write Lock Active"
                            else -> "Confirm ${risk.badge}"
                        },
                        color = PureWhite,
                    )
                }
            },
            text = {
                val spec = ObdCommandCatalog.searchCommands(cmd).firstOrNull { it.command.equals(cmd, true) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Command: $cmd",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                        color = OfficialCyan,
                    )
                    Text(
                        text = spec?.description ?: "This command modifies ECU settings, clears data, or requests privileged diagnostic/flash sessions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    if (blockedByLock) {
                        Text(
                            text = if (isDtcClearCmd) {
                                "Unlock 'DTC Clear Safety Lock' to send $cmd (Mode 04 / UDS 14). Keep ignition ON with engine OFF."
                            } else {
                                "Unlock 'ECU Settings & Flash Write Lock' first if you intentionally want to send this command."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberWarning,
                        )
                    } else if (risk == CommandRiskLevel.FLASH_CRITICAL && !isSimulator) {
                        Text(
                            text = "On a real vehicle, wrong security keys or session/download writes can trigger lockouts or disable the ECU. Proceed only if you know the exact OEM procedure.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonRedline,
                        )
                    }
                }
            },
            confirmButton = {
                if (blockedByLock) {
                    Button(
                        onClick = {
                            if (isDtcClearCmd) {
                                onToggleDtcClearLock(false)
                            } else {
                                onToggleEcuSettingsLock(false)
                            }
                            pendingRiskyCommand = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberWarning),
                    ) {
                        Text("Unlock Lock", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            pendingRiskyCommand = null
                            onExecuteCommand(cmd)
                            commandInput = ""
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (risk == CommandRiskLevel.FLASH_CRITICAL) CrimsonRedline else AmberWarning,
                        ),
                        modifier = Modifier.testTag("confirm_risky_command_button"),
                    ) {
                        Text(
                            text = "Send $cmd",
                            color = if (risk == CommandRiskLevel.FLASH_CRITICAL) PureWhite else ObsidianBlack,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRiskyCommand = null }) {
                    Text("Cancel", color = GunmetalMuted)
                }
            },
        )
    }
}

@Composable
private fun TerminalPane(
    isConnected: Boolean,
    entries: List<TerminalLogEntry>,
    history: List<String>,
    commandInput: String,
    isPollingPaused: Boolean,
    isRunning: Boolean,
    showInlineHelp: Boolean,
    onInputChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onClear: () -> Unit,
    onShare: () -> Unit,
    onTogglePause: (Boolean) -> Unit,
    onAskAiEntry: (TerminalLogEntry) -> Unit,
    onAskAiCommand: (ObdCommandSpec) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(entries.size) {
        if (entries.isNotEmpty()) {
            listState.animateScrollToItem(entries.lastIndex)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Console Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = isPollingPaused,
                    onClick = { onTogglePause(!isPollingPaused) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isPollingPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(if (isPollingPaused) "Polling Paused" else "Pause Polling", style = MaterialTheme.typography.labelSmall) },
                    colors = tabChipColors(AmberWarning),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isPollingPaused,
                        borderColor = HairlineDivider,
                        selectedBorderColor = AmberWarning,
                    ),
                    modifier = Modifier.testTag("terminal_pause_polling_chip"),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onShare,
                    enabled = entries.isNotEmpty(),
                    modifier = Modifier.testTag("terminal_share_log_button"),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "Share terminal log", tint = SteelSilver, modifier = Modifier.size(19.dp))
                }
                IconButton(
                    onClick = onClear,
                    enabled = entries.isNotEmpty(),
                    modifier = Modifier.testTag("terminal_clear_log_button"),
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear terminal log", tint = SteelSilver, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Terminal Console Output Surface
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (entries.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Filled.Terminal, null, tint = OfficialCyan.copy(alpha = 0.7f), modifier = Modifier.size(34.dp))
                    Text("ELM327 / OBD-II / UDS Terminal Ready", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Text(
                        text = if (isConnected) {
                            "Type any AT, Mode 01–0A, or UDS command below, or tap a command from the Help Assistant."
                        } else {
                            "Connect an adapter or launch the Simulator to execute commands. The offline Command Help Assistant works anytime."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize().testTag("terminal_log_list"),
                ) {
                    items(entries, key = { it.id }) { entry ->
                        TerminalEntryRow(entry = entry, onAskAi = { onAskAiEntry(entry) })
                    }
                }
            }
        }

        AnimatedVisibility(visible = isRunning) {
            LinearProgressIndicator(
                color = OfficialCyan,
                trackColor = HairlineDivider,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Quick-Action Command Strip (+ Recent History)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val strip = (history.take(4) + quickCommands).distinct()
            strip.forEach { cmd ->
                val risk = ObdCommandCatalog.classifyCommandRisk(cmd)
                val accent = riskColorFor(risk)
                FilterChip(
                    selected = false,
                    onClick = { onInputChange(cmd) },
                    label = {
                        Text(
                            cmd,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = ElevatedPanel,
                        labelColor = accent,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = false,
                        borderColor = accent.copy(alpha = 0.45f),
                        selectedBorderColor = accent,
                    ),
                    modifier = Modifier.testTag("terminal_quick_$cmd"),
                )
            }
        }

        // Command Execution Input Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = commandInput,
                onValueChange = { onInputChange(it.uppercase(Locale.US)) },
                singleLine = true,
                placeholder = { Text("ATRV, 010C, 0902, 1003, 22F190…", color = GunmetalDim) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(
                    onSend = { if (isConnected && !isRunning) onSubmit(commandInput) },
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OfficialCyan,
                    unfocusedBorderColor = HairlineDivider,
                    focusedTextColor = PureWhite,
                    unfocusedTextColor = PureWhite,
                    cursorColor = OfficialCyan,
                    focusedContainerColor = CarbonSurface,
                    unfocusedContainerColor = CarbonSurface,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("terminal_command_input"),
            )
            Button(
                onClick = { onSubmit(commandInput) },
                enabled = isConnected && !isRunning && commandInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                modifier = Modifier.testTag("terminal_send_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Execute command", tint = ObsidianBlack, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("RUN", color = ObsidianBlack, fontWeight = FontWeight.Bold)
            }
        }

        // Contextual Inline Command Help Assistant (phones)
        AnimatedVisibility(visible = showInlineHelp) {
            CommandHelpAssistantPanel(
                terminalInputQuery = commandInput,
                isConnected = isConnected,
                onInsertCommand = onInputChange,
                onQuickRunCommand = onSubmit,
                onAskAiAboutCommand = onAskAiCommand,
            )
        }
    }
}

@Composable
private fun TerminalEntryRow(
    entry: TerminalLogEntry,
    onAskAi: () -> Unit,
) {
    val timeStr = remember(entry.timestampMs) {
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(entry.timestampMs))
    }
    val (prefix, color) = when (entry.kind) {
        TerminalEntryKind.TX -> "TX >" to OfficialCyan
        TerminalEntryKind.RX -> "RX <" to TelemetryEmerald
        TerminalEntryKind.SYSTEM -> "SYS" to GunmetalMuted
        TerminalEntryKind.WARNING -> "WARN" to AmberWarning
        TerminalEntryKind.ERROR -> "ERR!" to CrimsonRedline
    }
    Surface(
        color = if (entry.kind == TerminalEntryKind.RX) ElevatedPanel else ObsidianBlack.copy(alpha = 0.6f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (entry.kind == TerminalEntryKind.RX) color.copy(alpha = 0.25f) else HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$timeStr  $prefix  ${entry.text}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (entry.kind == TerminalEntryKind.TX) FontWeight.Bold else FontWeight.Normal,
                    ),
                    color = color,
                    modifier = Modifier.weight(1f),
                )
                if (entry.kind == TerminalEntryKind.RX || entry.kind == TerminalEntryKind.ERROR) {
                    IconButton(onClick = onAskAi) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Ask AI Mechanic about this response",
                            tint = AmberWarning,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            if (!entry.decodedHint.isNullOrBlank()) {
                Text(
                    text = "↳ ${entry.decodedHint}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = SteelSilver,
                )
            }
        }
    }
}

@Composable
private fun FlashWorkbenchPane(
    isConnected: Boolean,
    isSimulator: Boolean,
    snapshot: VehicleHealthSnapshot?,
    ecuInfo: EcuDeepInfo?,
    lockState: VehicleLockState,
    flashState: FlashWorkbenchState,
    unitSystem: UnitSystem,
    onPickFirmware: () -> Unit,
    onLoadSampleFirmware: () -> Unit,
    onToggleWriteLock: (Boolean) -> Unit,
    onCaptureBackup: () -> Unit,
    onProbeBootloader: () -> Unit,
    onStartFlash: () -> Unit,
    onAskAi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val voltage = snapshot?.voltageV ?: ecuInfo?.batteryVoltageV
    val rpm = snapshot?.rpm
    val speed = snapshot?.speedKmh
    val speedFormatted = UnitFormatter.formatSpeed(speed ?: 0.0, unitSystem)
    val hasBackup = !flashState.backupVin.isNullOrBlank() || ecuInfo?.vinInfo != null

    val safetyChecks = listOf(
        FlashSafetyCheckItem(
            label = "Adapter Connected",
            passed = isConnected,
            detail = if (isConnected) (if (isSimulator) "Simulator active (safe test bench)" else "Live adapter connected") else "Connect adapter or simulator first",
        ),
        FlashSafetyCheckItem(
            label = "Battery Voltage >= 12.2V",
            passed = voltage != null && voltage >= 12.2,
            warningOnly = voltage != null && voltage in 12.2..13.1,
            detail = when {
                voltage == null -> "Unknown voltage (read ATRV)"
                voltage >= 13.2 -> String.format(Locale.US, "%.2f V (Optimal maintainer level)", voltage)
                voltage >= 12.2 -> String.format(Locale.US, "%.2f V (Connect 13.2V+ charger on real car)", voltage)
                else -> String.format(Locale.US, "%.2f V — TOO LOW", voltage)
            },
        ),
        FlashSafetyCheckItem(
            label = "Engine Off (RPM = 0)",
            passed = isSimulator || rpm == null || rpm < 100.0,
            detail = if (isSimulator) "Simulator allows bench flash test" else "${rpm?.toInt() ?: 0} rpm (Ignition ON, engine OFF required)",
        ),
        FlashSafetyCheckItem(
            label = "Vehicle Stationary",
            passed = isSimulator || speed == null || speed < 1.0,
            detail = "${speedFormatted.first} ${speedFormatted.second}",
        ),
        FlashSafetyCheckItem(
            label = "ECU Write Lock Unlocked",
            passed = !lockState.ecuSettingsLocked,
            detail = if (lockState.ecuSettingsLocked) "Locked for safety — tap Unlock below" else "Unlocked for session",
        ),
        FlashSafetyCheckItem(
            label = "Firmware & Checksum Loaded",
            passed = flashState.firmware != null,
            detail = flashState.firmware?.let { "${it.fileName} (CRC ${it.crc32Hex})" } ?: "Load .bin / .hex / .s19 / .odx / .frf",
        ),
        FlashSafetyCheckItem(
            label = "Backup ECU ID Captured",
            passed = hasBackup,
            detail = if (hasBackup) "VIN ${flashState.backupVin ?: ecuInfo?.vinInfo?.vin}" else "Capture 0902/0904/0906 before flashing",
        ),
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Honest Safety Banner
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (isSimulator) OfficialCyan.copy(alpha = 0.55f) else AmberWarning.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = if (isSimulator) Icons.Filled.Science else Icons.Filled.Security,
                        contentDescription = null,
                        tint = if (isSimulator) OfficialCyan else AmberWarning,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = if (isSimulator) "SIMULATOR FLASH BENCH ACTIVE" else "PROTECTED REAL-VEHICLE GUARD",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isSimulator) OfficialCyan else AmberWarning,
                        )
                        Text(
                            text = if (isSimulator) {
                                "Exercises the real UDS reprogramming pipeline (1003 → 8502 → 1002 → 2701/2702 → 34 → 36 → 37 → 1101) with live Cal ID & CVN verification."
                            } else {
                                "Generic ELM327 adapters lack OEM-signed 0x27 seed-key algorithms. Real cars allow safe Checksum Verification, Backup ID Capture, and Read-Only Bootloader Probing — writes are safely blocked to prevent bricking."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSilver,
                        )
                    }
                }
            }
        }

        // Firmware File Loader & Integrity Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth().testTag("flash_firmware_card"),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("FIRMWARE PACKAGE & CHECKSUM", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onPickFirmware,
                            border = BorderStroke(1.dp, OfficialCyan),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("flash_pick_file_button"),
                        ) {
                            Icon(Icons.Filled.FileOpen, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Load File", color = OfficialCyan, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onLoadSampleFirmware,
                            border = BorderStroke(1.dp, TelemetryEmerald),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("flash_load_sample_button"),
                        ) {
                            Icon(Icons.Filled.UploadFile, null, tint = TelemetryEmerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sample Image", color = TelemetryEmerald, maxLines = 1)
                        }
                    }

                    flashState.firmware?.let { fw ->
                        Surface(
                            color = ObsidianBlack,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(fw.fileName, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                                Text(
                                    text = "${fw.format.label} · ${fw.sizeBytes} bytes · CRC-32: ${fw.crc32Hex}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = TelemetryEmerald,
                                )
                                Text(
                                    text = "SHA-256: ${fw.shortSha256}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = GunmetalMuted,
                                )
                                fw.detectedCalHint?.let {
                                    Text("Detected Cal Hint: $it", style = MaterialTheme.typography.labelSmall, color = OfficialCyan)
                                }
                                Text(
                                    text = fw.previewHex,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 9.sp),
                                    color = SteelSilver,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pre-Flash Safety Checklist
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth().testTag("flash_safety_checklist_card"),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("PRE-FLASH SAFETY CHECKLIST", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        TextButton(onClick = { onToggleWriteLock(!lockState.ecuSettingsLocked) }) {
                            Text(
                                text = if (lockState.ecuSettingsLocked) "Unlock" else "Lock",
                                color = if (lockState.ecuSettingsLocked) AmberWarning else TelemetryEmerald,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    safetyChecks.forEach { item ->
                        val iconTint = when {
                            item.passed && item.warningOnly -> AmberWarning
                            item.passed -> TelemetryEmerald
                            else -> CrimsonRedline
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = if (item.passed) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(16.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.label, style = MaterialTheme.typography.labelMedium, color = PureWhite)
                                Text(item.detail, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                            }
                        }
                    }
                }
            }
        }

        // Flash Actions (Backup, Probe, Start Flash, Ask AI)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onCaptureBackup,
                        enabled = isConnected && !flashState.isBusy,
                        border = BorderStroke(1.dp, OfficialCyan),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).testTag("flash_backup_id_button"),
                    ) {
                        Text("Backup ECU ID", color = if (isConnected) OfficialCyan else GunmetalDim, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onProbeBootloader,
                        enabled = isConnected && !flashState.isBusy,
                        border = BorderStroke(1.dp, AmberWarning),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).testTag("flash_probe_bootloader_button"),
                    ) {
                        Text("Probe UDS", color = if (isConnected) AmberWarning else GunmetalDim, maxLines = 1)
                    }
                }
                Button(
                    onClick = onStartFlash,
                    enabled = isConnected && !flashState.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSimulator) CrimsonRedline else AmberWarning,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("flash_start_button"),
                ) {
                    Icon(
                        imageVector = if (isSimulator) Icons.Filled.Memory else Icons.Filled.Security,
                        contentDescription = null,
                        tint = if (isSimulator) PureWhite else ObsidianBlack,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isSimulator) "Run Simulated UDS Flash Sequence" else "Verify & Probe Flash Readiness",
                        color = if (isSimulator) PureWhite else ObsidianBlack,
                        fontWeight = FontWeight.Bold,
                    )
                }
                OutlinedButton(
                    onClick = onAskAi,
                    border = BorderStroke(1.dp, HairlineDivider),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("flash_ask_ai_button"),
                ) {
                    Icon(Icons.Filled.AutoAwesome, null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ask AI Mechanic About This ECU & Flash", color = SteelSilver)
                }
            }
        }

        // Progress, Probe Result, & Stages
        if (flashState.isBusy || flashState.progress > 0f || flashState.summary != null || flashState.bootloaderProbe != null) {
            item {
                val outcomeColor = when (flashState.outcome) {
                    FlashSessionOutcome.SIMULATED_COMPLETE -> TelemetryEmerald
                    FlashSessionOutcome.BLOCKED_UNSAFE_GATEWAY,
                    FlashSessionOutcome.BLOCKED_SAFETY_CHECK -> AmberWarning
                    FlashSessionOutcome.FAILED -> CrimsonRedline
                    else -> OfficialCyan
                }
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, outcomeColor.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().testTag("flash_status_card"),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (flashState.isBusy || flashState.progress > 0f) {
                            LinearProgressIndicator(
                                progress = { flashState.progress.coerceIn(0f, 1f) },
                                color = outcomeColor,
                                trackColor = HairlineDivider,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        flashState.summary?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = outcomeColor)
                        }
                        flashState.bootloaderProbe?.let { probe ->
                            Text(
                                text = "UDS Probe: ${probe.rawSummary}" +
                                    (probe.oemPartNumber?.let { " · P/N $it" } ?: "") +
                                    (probe.softwareVersion?.let { " · SW $it" } ?: ""),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = SteelSilver,
                            )
                        }
                        if (flashState.postCalId != null || flashState.postCvn != null) {
                            Text(
                                text = "Post-Flash Verify → Cal ID: ${flashState.postCalId ?: "--"} · CVN: ${flashState.postCvn ?: "--"}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                color = TelemetryEmerald,
                            )
                        }
                        flashState.stages.forEach { st ->
                            val stColor = when (st.status) {
                                FlashStageStatus.DONE -> TelemetryEmerald
                                FlashStageStatus.RUNNING -> OfficialCyan
                                FlashStageStatus.WARNING, FlashStageStatus.BLOCKED -> AmberWarning
                                FlashStageStatus.FAILED -> CrimsonRedline
                                FlashStageStatus.PENDING -> GunmetalMuted
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${st.title} (${st.udsService})", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                                    Text(st.detail, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                }
                                StatusPill(label = st.status.name, color = stColor, dot = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun tabChipColors(accent: Color) = FilterChipDefaults.filterChipColors(
    selectedContainerColor = accent.copy(alpha = 0.22f),
    selectedLabelColor = accent,
    selectedLeadingIconColor = accent,
    containerColor = ElevatedPanel,
    labelColor = SteelSilver,
)
