package com.example.openobd.ui

import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.openobd.data.local.ChatSessionEntity
import com.example.openobd.data.local.UiChatMessage
import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.ai.PartCondition
import com.example.openobd.domain.ai.PartIdentificationResult
import com.example.openobd.domain.manual.ManualCitation
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.ui.components.EmptyStateCard
import com.example.openobd.ui.components.OfficialCitationLinkCard
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiMechanicScreen(
    aiState: AiUiState,
    messages: List<UiChatMessage>,
    sessions: List<ChatSessionEntity>,
    vehicleProfile: VehicleProfile,
    manualCount: Int,
    dtcCount: Int,
    anomalyCount: Int,
    onOpenCamera: () -> Unit,
    onAttachPhoto: (Uri, String) -> Unit,
    onClearPhoto: () -> Unit,
    onToggleOfficialSources: (Boolean) -> Unit,
    onToggleSearchManuals: (Boolean) -> Unit,
    onSendMessage: (String) -> Unit,
    onToggleChecklistStep: (UiChatMessage, String) -> Unit,
    onNewChat: () -> Unit,
    onOpenSession: (Long) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onReScanVehicle: () -> Unit,
    onShareReport: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenManuals: () -> Unit,
    onOpenExternalAi: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var showHistorySheet by remember { mutableStateOf(false) }
    var previewCitation by remember { mutableStateOf<ManualCitation?>(null) }
    val listState = rememberLazyListState()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAttachPhoto(uri, "Gallery Part Photo")
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
    ) {
        // Header bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI MECHANIC",
                        style = MaterialTheme.typography.headlineMedium,
                        color = PureWhite,
                    )
                    Text(
                        text = "${vehicleProfile.displayTitle()} · $dtcCount DTC · $anomalyCount Alert · $manualCount Manual(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showHistorySheet = true }, modifier = Modifier.testTag("ai_history_button")) {
                        Icon(Icons.Filled.History, "Chat history", tint = SteelSilver)
                    }
                    IconButton(onClick = onNewChat, modifier = Modifier.testTag("ai_new_chat_button")) {
                        Icon(Icons.Filled.AddComment, "New chat", tint = SteelSilver)
                    }
                    IconButton(onClick = onShareReport, modifier = Modifier.testTag("ai_share_report_button")) {
                        Icon(Icons.Filled.Share, "Export report", tint = SteelSilver)
                    }
                }
            }

            // Grounding toggles & Backend pill
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                val backendColor = when (aiState.activeBackend) {
                    ActiveAiBackend.CLOUD_GEMINI -> OfficialCyan
                    ActiveAiBackend.CLOUD_OPENAI -> TelemetryEmerald
                    ActiveAiBackend.LOCAL_MEDIAPIPE -> AmberWarning
                    ActiveAiBackend.UNAVAILABLE -> CrimsonRedline
                }
                StatusPill(
                    label = aiState.activeBackend.badgeLabel,
                    color = backendColor,
                    onClick = onOpenSettings,
                )
                FilterChip(
                    selected = aiState.searchManuals,
                    onClick = { onToggleSearchManuals(!aiState.searchManuals) },
                    leadingIcon = {
                        Icon(
                            Icons.AutoMirrored.Filled.MenuBook,
                            null,
                            modifier = Modifier.size(16.dp),
                            tint = if (aiState.searchManuals) TelemetryEmerald else GunmetalMuted,
                        )
                    },
                    label = { Text("Manuals ($manualCount)", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldContainer,
                        selectedLabelColor = TelemetryEmerald,
                        containerColor = ElevatedPanel,
                        labelColor = GunmetalMuted,
                    ),
                )
                FilterChip(
                    selected = aiState.checkOfficialSources,
                    onClick = { onToggleOfficialSources(!aiState.checkOfficialSources) },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Public,
                            null,
                            modifier = Modifier.size(16.dp),
                            tint = if (aiState.checkOfficialSources) OfficialCyan else GunmetalMuted,
                        )
                    },
                    label = { Text("Official Web", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanContainer,
                        selectedLabelColor = OfficialCyan,
                        containerColor = ElevatedPanel,
                        labelColor = GunmetalMuted,
                    ),
                )
                FilterChip(
                    selected = false,
                    onClick = onOpenExternalAi,
                    leadingIcon = {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            null,
                            modifier = Modifier.size(15.dp),
                            tint = TelemetryEmerald,
                        )
                    },
                    label = { Text("External AI", style = MaterialTheme.typography.labelSmall, color = TelemetryEmerald) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = ElevatedPanel,
                        labelColor = TelemetryEmerald,
                    ),
                    modifier = Modifier.testTag("ai_open_external_ai_chip"),
                )
            }
        }

        // Messages area
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (aiState.activeBackend == ActiveAiBackend.UNAVAILABLE) {
                item {
                    Surface(
                        color = AmberContainer.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth().testTag("ai_no_key_external_handoff_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "NO AI API KEY OR LOCAL MODEL CONNECTED",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                                color = AmberWarning,
                            )
                            Text(
                                text = "Use Vehicle 360° External AI Handoff to copy your full grounded dossier to ChatGPT, Perplexity, Claude, Gemini Web, or Google Search — then Share or Paste the answer back offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SteelSilver,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = onOpenExternalAi,
                                    colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Search External AI", color = ObsidianBlack, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = onOpenSettings,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Text("AI Settings", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
            if (messages.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.AutoAwesome,
                        title = "Verified DIY Diagnostics & Part ID",
                        description = "Ask about any DTC, anomaly, or symptom — or snap a photo of a broken part. OpenOBD AI checks your uploaded manuals FIRST, then verifies missing OEM parts & torque specs on official websites.",
                        accent = CrimsonRedline,
                    )
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("QUICK GARAGE PROMPTS", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        val quickPrompts = listOf(
                            "Analyze current live telemetry, anomalies, and DTCs with a full DIY checklist.",
                            "Search my uploaded manual for torque specs and replacement steps for this fault.",
                            "What physical checks prove whether this is a vacuum leak or a faulty MAF sensor?",
                        )
                        quickPrompts.forEach { prompt ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSendMessage(prompt) },
                                color = CarbonSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, HairlineDivider),
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SteelSilver,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    ChatMessageCard(
                        message = msg,
                        vehicleProfile = vehicleProfile,
                        onToggleStep = { stepId -> onToggleChecklistStep(msg, stepId) },
                        onReScanVehicle = onReScanVehicle,
                        onOpenUrl = { url ->
                            if (url.startsWith("https://") || url.startsWith("http://")) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                                }
                            }
                        },
                        onInspectCitation = { cite -> previewCitation = cite },
                    )
                }
            }

            if (aiState.isGenerating) {
                item {
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.5f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = aiState.statusText.ifBlank { "Thinking…" },
                                style = MaterialTheme.typography.labelMedium,
                                color = CrimsonRedline,
                            )
                            LinearProgressIndicator(
                                color = CrimsonRedline,
                                trackColor = HairlineDivider,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            aiState.setupPrompt?.let { prompt ->
                item {
                    Surface(
                        color = AmberContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AmberWarning),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Warning, null, tint = AmberWarning)
                                Text(prompt.title, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                            }
                            Text(prompt.message, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                            Button(
                                onClick = onOpenSettings,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("ai_setup_open_settings_button"),
                            ) {
                                Icon(Icons.Filled.Settings, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Configure API Key or Offline Model")
                            }
                        }
                    }
                }
            }

            aiState.errorText?.let { err ->
                item {
                    Surface(
                        color = CrimsonContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CrimsonRedline),
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        }

        // Composer dock
        Surface(
            color = CarbonSurface,
            border = BorderStroke(1.dp, HairlineDivider),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedVisibility(visible = aiState.pendingImage != null) {
                    aiState.pendingImage?.let { img ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElevatedPanel)
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AsyncImage(
                                model = File(img.localPath),
                                contentDescription = img.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Broken Part Photo Attached", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                Text("Ready for visual part ID & wear inspection", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                            }
                            IconButton(onClick = onClearPhoto) {
                                Icon(Icons.Filled.Close, "Remove photo", tint = GunmetalMuted)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onOpenCamera,
                        modifier = Modifier.testTag("ai_camera_photo_button"),
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = "Open broken-part camera scanner", tint = OfficialCyan)
                    }
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("ai_gallery_photo_button"),
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = "Pick part photo from gallery", tint = TelemetryEmerald)
                    }
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("Ask about DTC, spec, or part…", style = MaterialTheme.typography.bodySmall) },
                        maxLines = 3,
                        colors = openObdTextFieldColors(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_prompt_input"),
                    )
                    IconButton(
                        onClick = {
                            onSendMessage(inputText)
                            inputText = ""
                        },
                        enabled = !aiState.isGenerating && (inputText.isNotBlank() || aiState.pendingImage != null),
                        modifier = Modifier.testTag("ai_send_button"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send diagnostic request",
                            tint = if (!aiState.isGenerating && (inputText.isNotBlank() || aiState.pendingImage != null)) {
                                CrimsonRedline
                            } else {
                                GunmetalDim
                            },
                        )
                    }
                }
            }
        }
    }

    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            containerColor = CarbonSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("SAVED DIAGNOSTIC CHATS", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                if (sessions.isEmpty()) {
                    Text(
                        "No saved AI sessions yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                        modifier = Modifier.padding(bottom = 24.dp),
                    )
                } else {
                    sessions.forEach { s ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onOpenSession(s.id)
                                    showHistorySheet = false
                                },
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.title, style = MaterialTheme.typography.titleSmall, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${s.vehicleLabel} · ${s.contextBadge} · ${s.backendLabel}", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                }
                                IconButton(onClick = { onDeleteSession(s.id) }) {
                                    Icon(Icons.Filled.Delete, "Delete chat", tint = GunmetalMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
    previewCitation?.let { cite ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { previewCitation = null },
            containerColor = CarbonSurface,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(cite.documentTitle, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                    StatusPill(label = "Matched Page ${cite.pageNumber}", color = TelemetryEmerald, dot = false)
                }
            },
            text = {
                Text(
                    text = cite.excerpt,
                    style = MaterialTheme.typography.bodySmall,
                    color = SteelSilver,
                )
            },
            confirmButton = {
                Button(
                    onClick = { previewCitation = null },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                ) {
                    Text("Close")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        previewCitation = null
                        onOpenManuals()
                    },
                    border = BorderStroke(1.dp, TelemetryEmerald),
                ) {
                    Text("Open Library", color = TelemetryEmerald)
                }
            },
        )
    }
}

@Composable
private fun ChatMessageCard(
    message: UiChatMessage,
    vehicleProfile: VehicleProfile,
    onToggleStep: (String) -> Unit,
    onReScanVehicle: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onInspectCitation: (ManualCitation) -> Unit,
) {
    val isUser = message.role == "USER"
    Surface(
        color = if (isUser) CrimsonContainer.copy(alpha = 0.65f) else CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (isUser) CrimsonRedline.copy(alpha = 0.55f) else HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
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
                Text(
                    text = if (isUser) "YOU" else "AI MASTER TECHNICIAN",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) CrimsonRedline else TelemetryEmerald,
                )
                if (!isUser && message.backendLabel.isNotBlank()) {
                    StatusPill(label = message.backendLabel, color = OfficialCyan, dot = false)
                }
            }

            if (!message.attachedImagePath.isNullOrBlank()) {
                AsyncImage(
                    model = File(message.attachedImagePath),
                    contentDescription = "Attached part photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            }

            // Structured Broken-Part Identification Card (from Pass-1 Vision ID)
            message.partIdentification?.let { part ->
                val condColor = when (part.condition) {
                    PartCondition.CRITICAL_REPLACE -> CrimsonRedline
                    PartCondition.WORN_SERVICE -> AmberWarning
                    PartCondition.SUSPECT_CHECK -> OfficialCyan
                    PartCondition.NORMAL -> TelemetryEmerald
                }
                Surface(
                    color = ObsidianBlack,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, condColor.copy(alpha = 0.65f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = part.partName.uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = PureWhite,
                                modifier = Modifier.weight(1f),
                            )
                            StatusPill(label = part.condition.label, color = condColor, dot = false)
                        }
                        Text(
                            text = buildString {
                                append("System: ${part.subsystem} · Confidence: ${part.confidence}")
                                if (part.partNumberMarking.isNotBlank()) append(" · Marking: ${part.partNumberMarking}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = OfficialCyan,
                        )
                        if (part.visibleDamage.isNotBlank()) {
                            Text(part.visibleDamage, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                        }
                        if (part.estimatedPartCostUsd.isNotBlank()) {
                            Text(
                                text = "Estimated part cost: ${part.estimatedPartCostUsd}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TelemetryEmerald,
                            )
                        }
                        if (part.suggestedReplacements.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Suggested replacement part #:",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = OfficialCyan,
                                )
                                part.suggestedReplacements.take(3).forEach { r ->
                                    Text(
                                        text = "• [${r.type}] ${r.brand} ${r.partNumber}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PureWhite,
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { onOpenUrl(part.buildOfficialManualUrl(vehicleProfile)) },
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = OfficialCyan, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Verify OEM Manual for ${part.partName}", color = OfficialCyan, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            if (!message.warningBanner.isNullOrBlank()) {
                Surface(
                    color = AmberContainer,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)),
                ) {
                    Text(
                        text = message.warningBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberWarning,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium,
                color = SteelSilver,
            )

            // Interactive DIY Verification & Fix Checklist
            if (message.checklistSteps.isNotEmpty()) {
                val doneCount = message.checklistSteps.count { it.isChecked }
                Surface(
                    color = ObsidianBlack,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "INTERACTIVE DIY CHECKLIST",
                                style = MaterialTheme.typography.labelMedium,
                                color = TelemetryEmerald,
                            )
                            Text(
                                text = "$doneCount / ${message.checklistSteps.size} done",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (doneCount == message.checklistSteps.size) TelemetryEmerald else GunmetalMuted,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { doneCount.toFloat() / message.checklistSteps.size.toFloat() },
                            color = TelemetryEmerald,
                            trackColor = HairlineDivider,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        message.checklistSteps.forEach { step ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onToggleStep(step.id) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (step.isChecked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                    contentDescription = if (step.isChecked) "Verified" else "Unchecked",
                                    tint = if (step.isChecked) TelemetryEmerald else GunmetalMuted,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = step.text,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        textDecoration = if (step.isChecked) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    color = if (step.isChecked) GunmetalMuted else SteelSilver,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onReScanVehicle,
                            border = BorderStroke(1.dp, TelemetryEmerald),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Filled.Refresh, null, tint = TelemetryEmerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Re-Scan Vehicle to Verify Fix", color = TelemetryEmerald)
                        }
                    }
                }
            }

            // Verified Manual Citations (Emerald)
            if (message.manualCitations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("VERIFIED IN UPLOADED MANUALS", style = MaterialTheme.typography.labelSmall, color = TelemetryEmerald)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        message.manualCitations.forEach { cite ->
                            StatusPill(
                                label = "${cite.documentTitle} · p.${cite.pageNumber}",
                                color = TelemetryEmerald,
                                onClick = { onInspectCitation(cite) },
                            )
                        }
                    }
                }
            }

            // Verified Official Web Sources (Official OEM/Gov/Standards badges + clickable links)
            if (message.webCitations.isNotEmpty()) {
                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "GROUNDED WEB CITATIONS (${message.webCitations.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = OfficialCyan,
                    )
                    message.webCitations.forEachIndexed { idx, web ->
                        OfficialCitationLinkCard(
                            citation = web,
                            testTag = "ai_chat_citation_${message.id}_$idx",
                            onOpenUrl = onOpenUrl,
                            onCopyUrl = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(web.url)) },
                        )
                    }
                }
            }
        }
    }
}
