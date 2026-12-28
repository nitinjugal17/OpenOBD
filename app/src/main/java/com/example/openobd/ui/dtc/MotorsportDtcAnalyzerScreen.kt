package com.example.openobd.ui.dtc

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.dtc.FixLikelihood
import com.example.openobd.domain.dtc.MotorsportAiState
import com.example.openobd.domain.dtc.MotorsportDtcReport
import com.example.openobd.domain.dtc.PitWallFlag
import com.example.openobd.domain.obd.DtcRecord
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MotorsportDtcAnalyzerScreen(
    initialCode: String = "",
    initialVehicleLabel: String = "",
    activeDtcs: List<DtcRecord> = emptyList(),
    report: MotorsportDtcReport? = null,
    isAnalyzingOffline: Boolean = false,
    aiState: MotorsportAiState = MotorsportAiState.Idle,
    activeAiBackend: ActiveAiBackend = ActiveAiBackend.UNAVAILABLE,
    onAnalyzeOffline: (code: String, vehicleLabel: String, milFlashing: Boolean, redWarning: Boolean) -> Unit,
    onEnhanceWithAi: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenHondaSuite: (String) -> Unit,
    onOpenCaruspex: (String) -> Unit,
    onOpenObdbBrowser: () -> Unit,
    onOpenOpendbc: () -> Unit,
    onOpenExternalAi: (String) -> Unit = {},
    onShareReport: (String) -> Unit,
    isConnected: Boolean = false,
    dtcClearLocked: Boolean = true,
    onOpenClearDtcs: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val activeDistinctCodes = remember(activeDtcs) {
        activeDtcs.map { it.code.uppercase(Locale.US) }.distinct()
    }
    var codeInput by remember(initialCode, activeDistinctCodes) {
        mutableStateOf(
            initialCode.trim().uppercase(Locale.US)
                .ifBlank { activeDistinctCodes.firstOrNull().orEmpty() }
        )
    }
    var vehicleInput by remember(initialVehicleLabel) {
        mutableStateOf(initialVehicleLabel.trim())
    }
    var milFlashing by remember { mutableStateOf(false) }
    var redWarning by remember { mutableStateOf(false) }
    var checkedSteps by remember(report?.code, report?.aiEnhanced) { mutableStateOf(emptySet<Int>()) }

    LaunchedEffect(initialCode, activeDistinctCodes) {
        if (report == null && codeInput.isNotBlank()) {
            onAnalyzeOffline(codeInput, vehicleInput, milFlashing, redWarning)
        }
    }

    val quickCodes = remember(activeDistinctCodes) {
        (activeDistinctCodes + listOf("P0171", "P0300", "P0299", "P0420", "B0001", "U0100")).distinct().take(7)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("motorsport_dtc_screen"),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("motorsport_dtc_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "RACE ENGINEER DTC ANALYZER",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "AI + All 4 Offline Libs · Track Talk & Precise Fixes",
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (report != null) {
                IconButton(onClick = { onShareReport(report.buildShareReport()) }) {
                    Icon(Icons.Filled.Share, contentDescription = "Share report", tint = OfficialCyan)
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))

        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("motorsport_dtc_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Input & Pit-Wall Flags card
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = codeInput,
                                onValueChange = { codeInput = it.uppercase(Locale.US).filter { c -> c.isLetterOrDigit() || c == '-' }.take(10) },
                                label = { Text("DTC Code") },
                                singleLine = true,
                                colors = engFieldColors(CrimsonRedline),
                                modifier = Modifier.weight(0.9f),
                            )
                            OutlinedTextField(
                                value = vehicleInput,
                                onValueChange = { vehicleInput = it.take(40) },
                                label = { Text("Vehicle (Make Model)") },
                                singleLine = true,
                                colors = engFieldColors(OfficialCyan),
                                modifier = Modifier.weight(1.3f),
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            quickCodes.forEach { qc ->
                                val isLive = qc in activeDistinctCodes
                                FilterChip(
                                    selected = codeInput == qc,
                                    onClick = {
                                        codeInput = qc
                                        onAnalyzeOffline(qc, vehicleInput, milFlashing, redWarning)
                                    },
                                    label = { Text(if (isLive) "$qc ●" else qc, fontFamily = FontFamily.Monospace, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = if (isLive) CrimsonRedline.copy(alpha = 0.25f) else OfficialCyan.copy(alpha = 0.22f),
                                        selectedLabelColor = if (isLive) CrimsonRedline else OfficialCyan,
                                    ),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            FilterChip(
                                selected = milFlashing,
                                onClick = {
                                    milFlashing = !milFlashing
                                    onAnalyzeOffline(codeInput, vehicleInput, milFlashing, redWarning)
                                },
                                label = { Text("MIL flashing", maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonRedline.copy(alpha = 0.25f), selectedLabelColor = CrimsonRedline),
                            )
                            FilterChip(
                                selected = redWarning,
                                onClick = {
                                    redWarning = !redWarning
                                    onAnalyzeOffline(codeInput, vehicleInput, milFlashing, redWarning)
                                },
                                label = { Text("Red warning lamp", maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonRedline.copy(alpha = 0.25f), selectedLabelColor = CrimsonRedline),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onAnalyzeOffline(codeInput, vehicleInput, milFlashing, redWarning) },
                                enabled = codeInput.isNotBlank() && !isAnalyzingOffline,
                                colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Filled.Speed, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Analyze Offline", color = ObsidianBlack, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = onEnhanceWithAi,
                                enabled = report != null && aiState !is MotorsportAiState.Loading,
                                colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (aiState is MotorsportAiState.Loading) "Thinking…" else "Enhance AI",
                                    color = ObsidianBlack,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (isConnected || activeDtcs.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onOpenClearDtcs,
                                border = BorderStroke(1.dp, (if (dtcClearLocked) AmberWarning else CrimsonRedline).copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth().testTag("motorsport_open_clear_dtcs"),
                            ) {
                                Text(
                                    text = if (dtcClearLocked) "Clear DTCs & ECU Locks (Locked)" else "Clear DTCs / Verify Sync (ECU Controls)",
                                    color = if (dtcClearLocked) AmberWarning else CrimsonRedline,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            if (isAnalyzingOffline) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = TelemetryEmerald)
                    }
                }
            }

            // AI status notice (if API key/local model not ready)
            if (aiState is MotorsportAiState.Notice) {
                item {
                    Surface(
                        color = AmberWarning.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(aiState.title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = AmberWarning)
                            Text(aiState.message, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                            OutlinedButton(onClick = onOpenAiSettings, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("AI Settings", maxLines = 1, softWrap = false, fontSize = 12.sp)
                            }
                            Spacer(Modifier.height(2.dp))
                            Button(
                                onClick = { onOpenExternalAi(report?.code ?: codeInput) },
                                colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                                modifier = Modifier.testTag("motorsport_open_external_ai"),
                            ) {
                                Text("Use External AI (No Key Needed)", color = ObsidianBlack, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (report != null) {
                val flagColor = when (report.flag) {
                    PitWallFlag.BOX_NOW -> CrimsonRedline
                    PitWallFlag.CAUTION_LIMP -> AmberWarning
                    PitWallFlag.STAY_OUT -> TelemetryEmerald
                }

                // 2. Pit-Wall Flag Hero Card
                item {
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.5.dp, flagColor.copy(alpha = 0.75f)),
                        modifier = Modifier.fillMaxWidth().testTag("motorsport_verdict_card"),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Flag, contentDescription = null, tint = flagColor, modifier = Modifier.size(20.dp))
                                    Text(report.flag.label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black, letterSpacing = 0.5.sp), color = flagColor)
                                }
                                EngBadge("COST: ${report.estimatedCostLabel.uppercase(Locale.US)}", AmberWarning)
                            }
                            Text(
                                text = report.aiHeadline.ifBlank { "${report.code} — ${report.officialTitle}" },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            Text(report.flag.radioCall, style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold), color = flagColor)
                            Text(report.plainMotorsportSummary, style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                            Text("Track Impact: ${report.trackImpact}", style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                report.sourceBadges.forEach { b ->
                                    val c = if (b.label == "AI") OfficialCyan else TelemetryEmerald
                                    EngBadge("${b.label} (${b.hitCount})", c)
                                }
                            }
                        }
                    }
                }

                // 3. Correlations & Live Telemetry
                if (report.correlationNotes.isNotEmpty() || report.telemetryEvidence.isNotEmpty()) {
                    item {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("TELEMETRY & CODE CORRELATION", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = OfficialCyan)
                                report.correlationNotes.forEach { note ->
                                    Text("• $note", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = AmberWarning)
                                }
                                report.telemetryEvidence.forEach { ev ->
                                    Text("• $ev", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = SteelSilver)
                                }
                            }
                        }
                    }
                }

                // 4. Precise Ranked Fixes header
                item {
                    Text(
                        text = "RANKED PRECISE FIXES (${report.preciseFixes.size})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                        color = GunmetalMuted,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }

                itemsIndexed(report.preciseFixes, key = { idx, f -> "${f.rank}_${f.title}_$idx" }) { _, fix ->
                    val lc = when (fix.likelihood) {
                        FixLikelihood.PRIMARY -> CrimsonRedline
                        FixLikelihood.LIKELY -> AmberWarning
                        FixLikelihood.CHECK_NEXT -> OfficialCyan
                    }
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${fix.rank}. ${fix.title}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = PureWhite,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                )
                                EngBadge(fix.likelihood.label, lc)
                            }
                            Text(fix.motorsportExplanation, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                            if (fix.targetSpec.isNotBlank()) {
                                Text("Pass Spec: ${fix.targetSpec}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = TelemetryEmerald)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Tools: ${fix.toolsNeeded.ifBlank { "Basic hand tools" }}", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted, modifier = Modifier.weight(1f).padding(end = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                EngBadge(fix.sourceTag, OfficialCyan)
                            }
                        }
                    }
                }

                // 5. Interactive Pit-Wall Checklist
                item {
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("PIT-WALL CHECKLIST (${checkedSteps.size}/${report.pitWallChecklist.size})", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = TelemetryEmerald)
                            report.pitWallChecklist.forEachIndexed { idx, step ->
                                val done = idx in checkedSteps
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            checkedSteps = if (done) checkedSteps - idx else checkedSteps + idx
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(
                                        imageVector = if (done) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (done) TelemetryEmerald else GunmetalMuted,
                                        modifier = Modifier.size(18.dp).padding(top = 1.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(step, style = MaterialTheme.typography.bodySmall, color = if (done) GunmetalMuted else PureWhite)
                                }
                            }
                        }
                    }
                }

                // 6. Local Library Deep-Dive Evidence & Cross-Links
                item {
                    Surface(
                        color = ElevatedPanel,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text("OFFLINE LIBRARY DOSSIER", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = OfficialCyan)
                            if (report.socketLocationHint.isNotBlank()) {
                                Text("DLC Socket: ${report.socketLocationHint}", style = MaterialTheme.typography.bodySmall, color = AmberWarning)
                            }
                            if (report.hondaHdsSummary.isNotBlank()) {
                                Text("Honda HDS: ${report.hondaHdsSummary}", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                                if (report.hondaHdsHelpExcerpt.isNotBlank()) {
                                    Text(report.hondaHdsHelpExcerpt.take(360), style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                                }
                            }
                            if (report.relatedRecallSummary.isNotBlank()) {
                                Text("Recalls: ${report.relatedRecallSummary}", style = MaterialTheme.typography.bodySmall, color = CrimsonRedline)
                            }
                            if (report.relatedObdbPids.isNotEmpty()) {
                                Text(
                                    "OBDb Live PIDs: " + report.relatedObdbPids.joinToString(" · ") { "${it.signalName} (${it.requestHex})" },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = TelemetryEmerald,
                                )
                            }
                            if (report.relatedDbcMessages.isNotEmpty()) {
                                Text(
                                    "opendbc CAN Frames: " + report.relatedDbcMessages.joinToString(" · ") { "${it.addressHex} ${it.messageName}" },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = OfficialCyan,
                                )
                            }
                            if (report.manualQuotes.isNotEmpty()) {
                                Text("Manual PDF: ${report.manualQuotes.first()}", style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                            }
                            if (report.partsToInspect.isNotEmpty()) {
                                Text("Parts to Inspect: ${report.partsToInspect.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { onOpenHondaSuite(report.code) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text("Honda HDS", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                                OutlinedButton(onClick = { onOpenCaruspex(report.code) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text("Caruspex", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                                OutlinedButton(onClick = onOpenObdbBrowser, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text("OBDb PIDs", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                                OutlinedButton(onClick = onOpenOpendbc, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text("opendbc", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EngBadge(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.sp),
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun engFieldColors(accent: Color) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = accent,
    unfocusedBorderColor = HairlineDivider,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedLabelColor = accent,
    unfocusedLabelColor = GunmetalMuted,
    focusedContainerColor = ElevatedPanel,
    unfocusedContainerColor = ElevatedPanel,
)
