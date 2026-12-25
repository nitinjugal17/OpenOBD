package com.example.openobd.ui.intelligence

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.ai.ExternalAiParsedResult
import com.example.openobd.domain.ai.ExternalAiPromptBuilder
import com.example.openobd.domain.ai.ExternalAiSavedResult
import com.example.openobd.domain.ai.ExternalAiSearchMode
import com.example.openobd.domain.ai.ExternalAiTarget
import com.example.openobd.domain.ai.ExternalAiVerdict
import com.example.openobd.domain.intelligence.Vehicle360Dossier
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExternalAiSearchTab(
    dossier: Vehicle360Dossier?,
    initialFocusDtc: String,
    activeAiBackend: ActiveAiBackend,
    extraContextBlock: String = "",
    draftText: String,
    draftSourceApp: String,
    draftParsed: ExternalAiParsedResult?,
    draftError: String?,
    onDraftTextChange: (String) -> Unit,
    onDraftSourceChange: (String) -> Unit,
    onParseDraft: (queryHint: String, vehicleLabel: String, sourceApp: String) -> Unit,
    onClearDraft: () -> Unit,
    onSaveDraftResult: (vehicleLabel: String, vinMasked: String, dtcCode: String, mode: ExternalAiSearchMode, query: String) -> Unit,
    onSavedAndViewHistory: () -> Unit,
    onLaunchExternalAi: (ExternalAiTarget, fullPrompt: String, conciseQuery: String) -> Unit,
    onCopyPrompt: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenDtcInEngineer: (String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var mode by remember {
        mutableStateOf(if (initialFocusDtc.isNotBlank()) ExternalAiSearchMode.DIAGNOSE_DTC else ExternalAiSearchMode.FULL_VEHICLE_HEALTH)
    }
    var dtcInput by remember(initialFocusDtc) { mutableStateOf(initialFocusDtc.trim().uppercase(Locale.US)) }
    var customQuestion by remember { mutableStateOf("") }
    var maskVin by remember { mutableStateOf(true) }
    var showPromptPreview by remember { mutableStateOf(false) }

    val vehicleLabel = dossier?.vehicleLabel.orEmpty().ifBlank { "Vehicle" }
    val rawVin = dossier?.vin.orEmpty()
    val contextBlock = remember(dossier, dtcInput, extraContextBlock) {
        val base = dossier?.buildExternalAiContextBlock(dtcInput).orEmpty()
        if (extraContextBlock.isBlank()) base
        else if (base.isBlank()) extraContextBlock
        else "$extraContextBlock\n\n$base"
    }
    val fullPrompt = remember(vehicleLabel, rawVin, maskVin, dtcInput, mode, customQuestion, contextBlock) {
        ExternalAiPromptBuilder.buildGroundedPrompt(
            vehicleLabel = vehicleLabel,
            rawVin = rawVin,
            maskVinSerial = maskVin,
            dtcCode = dtcInput,
            mode = mode,
            customQuestion = customQuestion,
            dossierContextBlock = contextBlock,
        )
    }
    val conciseQuery = remember(vehicleLabel, dtcInput, mode, customQuestion) {
        ExternalAiPromptBuilder.buildConciseSearchQuery(vehicleLabel, dtcInput, mode, customQuestion)
    }
    val activeSrcCount = dossier?.sourceCoverage?.count { it.active } ?: 0

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("v360_ext_ai_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Offline/No-API Status Banner
        item {
            val isDisconnected = activeAiBackend == ActiveAiBackend.UNAVAILABLE
            val bannerColor = if (isDisconnected) AmberWarning else TelemetryEmerald
            Surface(
                color = bannerColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = if (isDisconnected) "NO API KEY NEEDED · EXTERNAL AI HANDOFF" else "AI CONNECTED (${activeAiBackend.badgeLabel}) · SECOND OPINION MODE",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black, letterSpacing = 0.3.sp),
                        color = bannerColor,
                    )
                    Text(
                        text = "1) Package all local vehicle data → 2) Launch ChatGPT / Perplexity / Claude / Gemini / Google → 3) Share or paste the reply back to parse & save offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                }
            }
        }

        // Step 1: Compose & Ground
        item {
            SectionCard(title = "1. BUILD GROUNDED SEARCH PROMPT", accent = OfficialCyan, icon = Icons.Filled.Search) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ExternalAiSearchMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.label, maxLines = 1, softWrap = false, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.24f),
                                selectedLabelColor = OfficialCyan,
                            ),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = dtcInput,
                        onValueChange = { dtcInput = it.uppercase(Locale.US).filter { c -> c.isLetterOrDigit() || c == '-' }.take(10) },
                        label = { Text("Focus DTC") },
                        singleLine = true,
                        colors = extFieldColors(CrimsonRedline),
                        modifier = Modifier.weight(0.85f).testTag("ext_ai_dtc_input"),
                    )
                    OutlinedTextField(
                        value = customQuestion,
                        onValueChange = { customQuestion = it.take(300) },
                        label = { Text("Symptom / Question (optional)") },
                        singleLine = true,
                        colors = extFieldColors(OfficialCyan),
                        modifier = Modifier.weight(1.45f).testTag("ext_ai_question_input"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mask VIN serial for privacy", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = PureWhite)
                        Text(
                            if (rawVin.isNotBlank()) ExternalAiPromptBuilder.maskVin(rawVin, maskVin)
                            else "Keeps WMI/Year/Make/Model; hides last 6 digits",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = GunmetalMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = maskVin,
                        onCheckedChange = { maskVin = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = TelemetryEmerald),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TinyBadge("Bundled: $activeSrcCount/10 sources · ${fullPrompt.length} chars", TelemetryEmerald)
                    Text(
                        text = if (showPromptPreview) "Hide prompt" else "Preview prompt",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = OfficialCyan,
                        modifier = Modifier.clickable { showPromptPreview = !showPromptPreview }.padding(4.dp),
                    )
                }
                if (showPromptPreview) {
                    Surface(color = ObsidianBlack, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.35f))) {
                        Text(
                            text = fullPrompt,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                            color = SteelSilver,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }

        // Step 2: Launch External AI / Search
        item {
            SectionCard(title = "2. SEND TO EXTERNAL AI OR SEARCH", accent = TelemetryEmerald, icon = Icons.Filled.Share) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onLaunchExternalAi(ExternalAiTarget.SHARE_SHEET, fullPrompt, conciseQuery) },
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).testTag("ext_ai_share_btn"),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Share to AI App", color = ObsidianBlack, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { onCopyPrompt(fullPrompt) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.65f)),
                        modifier = Modifier.weight(1f).testTag("ext_ai_copy_btn"),
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Copy Full Prompt", color = OfficialCyan, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExternalAiTarget.entries.filter { it != ExternalAiTarget.SHARE_SHEET }.forEach { target ->
                        OutlinedButton(
                            onClick = { onLaunchExternalAi(target, fullPrompt, conciseQuery) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("ext_ai_launch_${target.name.lowercase(Locale.US)}"),
                        ) {
                            Text(target.shortLabel, fontSize = 11.5.sp, color = PureWhite, maxLines = 1, softWrap = false)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(13.dp))
                        }
                    }
                }
                Text(
                    "Tip: Full prompt is always copied automatically. In the external AI app, tap Share → OpenOBD AI (or Copy & paste below) to bring structured results back.",
                    style = MaterialTheme.typography.labelSmall,
                    color = GunmetalMuted,
                )
            }
        }

        // Step 3: Bring Results Back & Parse
        item {
            SectionCard(title = "3. IMPORT & PARSE RESULT BACK", accent = AmberWarning, icon = Icons.Filled.DownloadDone) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("ChatGPT", "Perplexity", "Claude", "Gemini", "Grok", "Web Search").forEach { src ->
                        FilterChip(
                            selected = draftSourceApp.equals(src, ignoreCase = true),
                            onClick = { onDraftSourceChange(src) },
                            label = { Text(src, maxLines = 1, softWrap = false, fontSize = 11.sp) },
                        )
                    }
                }
                OutlinedTextField(
                    value = draftText,
                    onValueChange = onDraftTextChange,
                    label = { Text("Paste AI JSON or Markdown reply here") },
                    minLines = 4,
                    maxLines = 8,
                    colors = extFieldColors(AmberWarning),
                    modifier = Modifier.fillMaxWidth().testTag("ext_ai_paste_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val clipText = clipboard.getText()?.text?.trim().orEmpty()
                            if (clipText.isEmpty()) {
                                onShowMessage("Clipboard is empty — copy the reply from your AI app first.")
                            } else {
                                onDraftTextChange(clipText)
                                onParseDraft(customQuestion.ifBlank { mode.label }, vehicleLabel, draftSourceApp)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp),
                        modifier = Modifier.weight(1f).testTag("ext_ai_paste_btn"),
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Paste Clipboard", maxLines = 1, softWrap = false, fontSize = 11.5.sp, color = OfficialCyan)
                    }
                    Button(
                        onClick = { onParseDraft(customQuestion.ifBlank { mode.label }, vehicleLabel, draftSourceApp) },
                        enabled = draftText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AmberWarning),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp),
                        modifier = Modifier.weight(1f).testTag("ext_ai_parse_btn"),
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Parse Result", maxLines = 1, softWrap = false, fontSize = 11.5.sp, color = ObsidianBlack, fontWeight = FontWeight.Bold)
                    }
                }
                if (draftText.isNotBlank()) {
                    Text(
                        text = "Clear draft",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                        modifier = Modifier.clickable(onClick = onClearDraft).padding(2.dp),
                    )
                }
                if (!draftError.isNullOrBlank()) {
                    Text(draftError, style = MaterialTheme.typography.bodySmall, color = CrimsonRedline)
                }
            }
        }

        // Parsed Preview Card
        if (draftParsed != null) {
            item {
                ParsedResultPreviewCard(
                    parsed = draftParsed,
                    onOpenUrl = onOpenUrl,
                    onOpenDtcInEngineer = onOpenDtcInEngineer,
                    onSave = {
                        val vinMasked = ExternalAiPromptBuilder.maskVin(rawVin, maskSerial = true)
                        onSaveDraftResult(
                            vehicleLabel,
                            vinMasked,
                            dtcInput.ifBlank { draftParsed.mentionedDtcs.firstOrNull().orEmpty() },
                            mode,
                            customQuestion.ifBlank { mode.defaultQuestion },
                        )
                        onSavedAndViewHistory()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParsedResultPreviewCard(
    parsed: ExternalAiParsedResult,
    onOpenUrl: (String) -> Unit,
    onOpenDtcInEngineer: (String) -> Unit,
    onSave: () -> Unit,
) {
    val vc = verdictColor(parsed.verdict)
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, vc.copy(alpha = 0.75f)),
        modifier = Modifier.fillMaxWidth().testTag("ext_ai_parsed_preview"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TinyBadge(parsed.verdict.label, vc)
                TinyBadge(parsed.parseFormat, OfficialCyan)
            }
            if (parsed.headline.isNotBlank()) {
                Text(parsed.headline, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite)
            }
            if (parsed.summary.isNotBlank()) {
                Text(parsed.summary, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
            }
            if (parsed.warnings.isNotEmpty()) {
                Surface(color = CrimsonRedline.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.5f))) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        parsed.warnings.forEach { w ->
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = CrimsonRedline, modifier = Modifier.size(14.dp))
                                Text(w, style = MaterialTheme.typography.bodySmall, color = PureWhite)
                            }
                        }
                    }
                }
            }
            if (parsed.causes.isNotEmpty()) {
                Text("CAUSES & FIXES (${parsed.causes.size})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black), color = OfficialCyan)
                parsed.causes.forEachIndexed { idx, fix ->
                    Surface(color = ElevatedPanel, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                TinyBadge(fix.likelihood, if (fix.likelihood == "PRIMARY") CrimsonRedline else AmberWarning)
                                Text("${idx + 1}. ${fix.title}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                            }
                            if (fix.explanation.isNotBlank()) Text(fix.explanation, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                            if (fix.targetSpec.isNotBlank()) Text("Spec: ${fix.targetSpec}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = TelemetryEmerald)
                            if (fix.tools.isNotBlank()) Text("Tools: ${fix.tools}", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        }
                    }
                }
            }
            if (parsed.checks.isNotEmpty()) {
                Text("CHECKS (${parsed.checks.size})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black), color = TelemetryEmerald)
                parsed.checks.forEach { c ->
                    Text("• $c", style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                }
            }
            if (parsed.parts.isNotEmpty()) {
                Text("PARTS: ${parsed.parts.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = AmberWarning)
            }
            if (parsed.mentionedDtcs.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    parsed.mentionedDtcs.forEach { code ->
                        Surface(
                            onClick = { onOpenDtcInEngineer(code) },
                            color = CrimsonRedline.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.45f)),
                        ) {
                            Text("$code → ENG", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold), color = CrimsonRedline, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                        }
                    }
                }
            }
            if (parsed.sources.isNotEmpty()) {
                Text("SOURCES (${parsed.sources.size})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black), color = OfficialCyan)
                parsed.sources.forEach { src ->
                    Surface(
                        onClick = { onOpenUrl(src.url) },
                        color = ElevatedPanel,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(src.title, style = MaterialTheme.typography.labelMedium, color = OfficialCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(src.url, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
            Button(
                onClick = onSave,
                colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald),
                modifier = Modifier.fillMaxWidth().testTag("ext_ai_save_btn"),
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save to Vehicle Dossier (Offline)", color = ObsidianBlack, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavedExternalAiTab(
    results: List<ExternalAiSavedResult>,
    onToggleChecklist: (Long, Set<Int>) -> Unit,
    onDelete: (Long) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenDtcInEngineer: (String) -> Unit,
    onShareText: (String, String) -> Unit,
    onGoToCompose: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val fmt = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.US) }
    val filtered = remember(results, query) {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) results else results.filter { r ->
            r.vehicleLabel.lowercase(Locale.US).contains(q) ||
                r.dtcCode.lowercase(Locale.US).contains(q) ||
                r.sourceApp.lowercase(Locale.US).contains(q) ||
                r.parsed.headline.lowercase(Locale.US).contains(q) ||
                r.parsed.summary.lowercase(Locale.US).contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("v360_saved_ai_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Filter saved results (vehicle, DTC, app)") },
                singleLine = true,
                colors = extFieldColors(OfficialCyan),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (filtered.isEmpty()) {
            item {
                Surface(color = CarbonSurface, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.35f)), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(28.dp))
                        Text("No Saved External AI Results Yet", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        Text("Compose a grounded prompt in External AI, open ChatGPT / Perplexity / Claude / Gemini, and import the reply back here for offline access forever.", style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                        Button(onClick = onGoToCompose, colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan)) {
                            Text("Start External AI Search", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                val vc = verdictColor(item.parsed.verdict)
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, vc.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                TinyBadge(item.sourceApp, OfficialCyan)
                                TinyBadge(item.parsed.parseFormat, TelemetryEmerald)
                                if (item.dtcCode.isNotBlank()) TinyBadge(item.dtcCode, CrimsonRedline)
                            }
                            Text(fmt.format(Date(item.timestampMs)), style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        }
                        Text(item.parsed.headline.ifBlank { item.vehicleLabel }, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        Text("${item.vehicleLabel} · ${item.parsed.verdict.label}", style = MaterialTheme.typography.labelSmall, color = vc)
                        if (item.parsed.summary.isNotBlank()) {
                            Text(item.parsed.summary, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                        }
                        if (item.parsed.checks.isNotEmpty()) {
                            item.parsed.checks.forEachIndexed { idx, step ->
                                val done = idx in item.checkedSteps
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val next = if (done) item.checkedSteps - idx else item.checkedSteps + idx
                                            onToggleChecklist(item.id, next)
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = if (done) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (done) TelemetryEmerald else SteelSilver,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = step,
                                        style = MaterialTheme.typography.bodySmall.copy(textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None),
                                        color = if (done) GunmetalMuted else PureWhite,
                                    )
                                }
                            }
                        }
                        if (item.parsed.mentionedDtcs.isNotEmpty() || item.parsed.sources.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                item.parsed.mentionedDtcs.take(5).forEach { code ->
                                    Surface(
                                        onClick = { onOpenDtcInEngineer(code) },
                                        color = ElevatedPanel,
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.4f)),
                                    ) {
                                        Text("$code → ENG", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = CrimsonRedline, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                                item.parsed.sources.take(3).forEach { src ->
                                    Surface(
                                        onClick = { onOpenUrl(src.url) },
                                        color = ElevatedPanel,
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)),
                                    ) {
                                        Text(src.title, style = MaterialTheme.typography.labelSmall, color = OfficialCyan, maxLines = 1, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { onShareText("External AI — ${item.vehicleLabel}", item.parsed.buildShareText(item.vehicleLabel, item.dtcCode)) }) {
                                Icon(Icons.Filled.Share, contentDescription = "Share saved result", tint = OfficialCyan, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDelete(item.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete saved result", tint = GunmetalMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun verdictColor(v: ExternalAiVerdict) = when (v) {
    ExternalAiVerdict.BOX_NOW -> CrimsonRedline
    ExternalAiVerdict.CAUTION -> AmberWarning
    ExternalAiVerdict.OK -> TelemetryEmerald
    ExternalAiVerdict.INFO -> OfficialCyan
}

@Composable
private fun extFieldColors(accent: androidx.compose.ui.graphics.Color) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = accent,
    unfocusedBorderColor = accent.copy(alpha = 0.35f),
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedLabelColor = accent,
    unfocusedLabelColor = GunmetalMuted,
    cursorColor = accent,
)
