package com.example.openobd.ui.intelligence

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.ai.ExternalAiParsedResult
import com.example.openobd.domain.ai.ExternalAiSavedResult
import com.example.openobd.domain.ai.ExternalAiSearchMode
import com.example.openobd.domain.ai.ExternalAiTarget
import com.example.openobd.domain.dtc.PitWallFlag
import com.example.openobd.domain.intelligence.Vehicle360Dossier
import com.example.openobd.domain.intelligence.Vehicle360ToolTarget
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

enum class Vehicle360Tab(val label: String) {
    OVERVIEW("Overview"),
    TANDEM_TOOLS("Tandem Tools"),
    EXTERNAL_AI("External AI"),
    SAVED_AI("Saved AI"),
}

@Composable
fun Vehicle360Screen(
    dossier: Vehicle360Dossier?,
    isBuilding: Boolean,
    initialTab: Vehicle360Tab,
    initialFocusDtc: String,
    activeAiBackend: ActiveAiBackend,
    hasLiveEcuVin: Boolean,
    externalAiDraftText: String,
    externalAiDraftSourceApp: String,
    externalAiDraftParsed: ExternalAiParsedResult?,
    externalAiDraftError: String?,
    savedExternalAiResults: List<ExternalAiSavedResult>,
    extraContextBlock: String = "",
    onRefreshDossier: () -> Unit,
    onSyncVinToProfile: () -> Unit,
    onNavigateTool: (Vehicle360ToolTarget, String) -> Unit,
    onDraftTextChange: (String) -> Unit,
    onDraftSourceChange: (String) -> Unit,
    onParseDraft: (queryHint: String, vehicleLabel: String, sourceApp: String) -> Unit,
    onClearDraft: () -> Unit,
    onSaveDraftResult: (vehicleLabel: String, vinMasked: String, dtcCode: String, mode: ExternalAiSearchMode, query: String) -> Unit,
    onToggleSavedChecklist: (Long, Set<Int>) -> Unit,
    onDeleteSavedResult: (Long) -> Unit,
    onLaunchExternalAi: (ExternalAiTarget, fullPrompt: String, conciseQuery: String) -> Unit,
    onCopyPrompt: (String) -> Unit,
    onShareText: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }
    var tab by remember(initialTab) { mutableStateOf(initialTab) }
    var focusDtc by remember(initialFocusDtc) { mutableStateOf(initialFocusDtc.trim().uppercase(Locale.US)) }

    LaunchedEffect(Unit) {
        if (dossier == null) onRefreshDossier()
    }

    val activeSources = dossier?.sourceCoverage?.count { it.active } ?: 0
    val totalSources = dossier?.sourceCoverage?.size ?: 10

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("vehicle_360_screen"),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("v360_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "VEHICLE 360° & EXTERNAL AI",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black, letterSpacing = 0.4.sp),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (dossier != null) "${dossier.vehicleLabel} · $activeSources/$totalSources sources in tandem"
                    else "Uniting HDS, OBDb, Caruspex, opendbc & all tools",
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onRefreshDossier, modifier = Modifier.testTag("v360_refresh")) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh 360° dossier", tint = OfficialCyan)
            }
            if (dossier != null) {
                IconButton(
                    onClick = {
                        onShareText(
                            "OpenOBD AI — Vehicle 360° Dossier (${dossier.vehicleLabel})",
                            "${dossier.plainSummary}\n\n${dossier.buildExternalAiContextBlock(focusDtc)}",
                        )
                    },
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "Share dossier", tint = SteelSilver)
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))

        // Tab Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface.copy(alpha = 0.7f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Vehicle360Tab.entries.forEach { t ->
                val label = if (t == Vehicle360Tab.SAVED_AI && savedExternalAiResults.isNotEmpty()) {
                    "${t.label} (${savedExternalAiResults.size})"
                } else t.label
                FilterChip(
                    selected = tab == t,
                    onClick = { tab = t },
                    label = { Text(label, maxLines = 1, softWrap = false, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OfficialCyan.copy(alpha = 0.24f),
                        selectedLabelColor = OfficialCyan,
                        containerColor = ElevatedPanel,
                        labelColor = SteelSilver,
                    ),
                    modifier = Modifier.testTag("v360_tab_${t.name.lowercase(Locale.US)}"),
                )
            }
        }

        when (tab) {
            Vehicle360Tab.OVERVIEW -> OverviewTab(
                dossier = dossier,
                isBuilding = isBuilding,
                hasLiveEcuVin = hasLiveEcuVin,
                onSyncVinToProfile = onSyncVinToProfile,
                onJumpExternalAi = { dtc ->
                    if (dtc.isNotBlank()) focusDtc = dtc
                    tab = Vehicle360Tab.EXTERNAL_AI
                },
                onNavigateTool = onNavigateTool,
            )
            Vehicle360Tab.TANDEM_TOOLS -> TandemToolsTab(
                dossier = dossier,
                onNavigateTool = onNavigateTool,
            )
            Vehicle360Tab.EXTERNAL_AI -> ExternalAiSearchTab(
                dossier = dossier,
                initialFocusDtc = focusDtc,
                activeAiBackend = activeAiBackend,
                extraContextBlock = extraContextBlock,
                draftText = externalAiDraftText,
                draftSourceApp = externalAiDraftSourceApp,
                draftParsed = externalAiDraftParsed,
                draftError = externalAiDraftError,
                onDraftTextChange = onDraftTextChange,
                onDraftSourceChange = onDraftSourceChange,
                onParseDraft = onParseDraft,
                onClearDraft = onClearDraft,
                onSaveDraftResult = { label, vinMasked, dtc, mode, query ->
                    onSaveDraftResult(label, vinMasked, dtc, mode, query)
                },
                onSavedAndViewHistory = { tab = Vehicle360Tab.SAVED_AI },
                onLaunchExternalAi = onLaunchExternalAi,
                onCopyPrompt = onCopyPrompt,
                onOpenUrl = onOpenUrl,
                onOpenDtcInEngineer = { code -> onNavigateTool(Vehicle360ToolTarget.RACE_ENGINEER_DTC, code) },
                onShowMessage = onShowMessage,
            )
            Vehicle360Tab.SAVED_AI -> SavedExternalAiTab(
                results = savedExternalAiResults,
                onToggleChecklist = onToggleSavedChecklist,
                onDelete = onDeleteSavedResult,
                onOpenUrl = onOpenUrl,
                onOpenDtcInEngineer = { code -> onNavigateTool(Vehicle360ToolTarget.RACE_ENGINEER_DTC, code) },
                onShareText = onShareText,
                onGoToCompose = { tab = Vehicle360Tab.EXTERNAL_AI },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewTab(
    dossier: Vehicle360Dossier?,
    isBuilding: Boolean,
    hasLiveEcuVin: Boolean,
    onSyncVinToProfile: () -> Unit,
    onJumpExternalAi: (String) -> Unit,
    onNavigateTool: (Vehicle360ToolTarget, String) -> Unit,
) {
    if (isBuilding && dossier == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = OfficialCyan)
                Text("Synthesizing HDS, OBDb, Caruspex, opendbc & live data…", color = SteelSilver, style = MaterialTheme.typography.bodySmall)
            }
        }
        return
    }
    if (dossier == null) return

    val flagColor = when (dossier.pitWallFlag) {
        PitWallFlag.BOX_NOW -> CrimsonRedline
        PitWallFlag.CAUTION_LIMP -> AmberWarning
        PitWallFlag.STAY_OUT -> TelemetryEmerald
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("v360_overview_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Health Score Hero Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, flagColor.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth().testTag("v360_health_hero"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                            Surface(
                                color = flagColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, flagColor.copy(alpha = 0.6f)),
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("${dossier.overallHealthScore}", style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black), color = flagColor)
                                    Text("/100", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = SteelSilver)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dossier.vehicleLabel, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Filled.Flag, contentDescription = null, tint = flagColor, modifier = Modifier.size(13.dp))
                                    Text(dossier.pitWallFlag.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black), color = flagColor, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                    Text(dossier.plainSummary, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onJumpExternalAi(dossier.triageItems.firstOrNull()?.code.orEmpty()) },
                            colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).testTag("v360_btn_external_ai"),
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("External AI Search", color = ObsidianBlack, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, fontSize = 12.sp)
                        }
                        if (hasLiveEcuVin) {
                            OutlinedButton(
                                onClick = onSyncVinToProfile,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.65f)),
                            ) {
                                Icon(Icons.Filled.Sync, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sync VIN", color = TelemetryEmerald, maxLines = 1, softWrap = false, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // 2. All 10 Intelligence Sources Working in Tandem
        item {
            SectionCard(title = "TANDEM SOURCE COVERAGE", accent = TelemetryEmerald, icon = Icons.Filled.Hub) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    dossier.sourceCoverage.forEach { src ->
                        val c = if (src.active) TelemetryEmerald else GunmetalMuted
                        Surface(
                            color = c.copy(alpha = if (src.active) 0.14f else 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, c.copy(alpha = if (src.active) 0.5f else 0.25f)),
                        ) {
                            Text(
                                text = if (src.active && src.hitCount > 0) "${src.name} (${src.hitCount})" else src.name,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                color = if (src.active) c else SteelSilver,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                dossier.sourceCoverage.filter { it.active }.take(6).forEach { src ->
                    Text("• ${src.name}: ${src.detail}", style = MaterialTheme.typography.bodySmall, color = SteelSilver, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // 3. Vehicle Identity, Specs & DLC Socket
        item {
            SectionCard(title = "IDENTITY, BUS & OBD SOCKET", accent = OfficialCyan, icon = Icons.Filled.DirectionsCar) {
                if (dossier.vin.isNotBlank()) InfoRow("VIN / Frame", dossier.vin)
                dossier.vinDecode?.let { v ->
                    if (v.manufacturer.isNotBlank()) InfoRow("Manufacturer", "${v.manufacturer} (${v.country})")
                    if (v.modelYear != null) InfoRow("Model Year", "${v.modelYear}")
                    v.checkDigitValid?.let { ok -> InfoRow("ISO 3779 Check", if (ok) "VALID" else "INVALID", if (ok) TelemetryEmerald else CrimsonRedline) }
                }
                dossier.generation?.let { g ->
                    InfoRow("Generation", "${g.displayTitle} · ${g.yearSpan}")
                    InfoRow("Protocol / Bus", "${g.busLabel} · ${g.connectorLabel}")
                    InfoRow("Recommended Tool", g.toolHint, OfficialCyan)
                }
                if (dossier.engineSummary.isNotBlank()) InfoRow("Engines", dossier.engineSummary)
                if (dossier.dimensionsSummary.isNotBlank()) InfoRow("Dimensions", dossier.dimensionsSummary)
                if (dossier.dlcSocketLocation.isNotBlank()) InfoRow("DLC Port", dossier.dlcSocketLocation, AmberWarning)
            }
        }

        // 4. Prioritized Cross-Tool Actions
        item {
            SectionCard(title = "RECOMMENDED NEXT ACTIONS", accent = AmberWarning, icon = Icons.Filled.AutoAwesome) {
                dossier.nextActions.forEach { act ->
                    val pc = when (act.priority) {
                        "URGENT" -> CrimsonRedline
                        "RECOMMENDED" -> OfficialCyan
                        else -> TelemetryEmerald
                    }
                    Surface(
                        onClick = {
                            if (act.target == Vehicle360ToolTarget.EXTERNAL_AI) onJumpExternalAi(act.argument)
                            else onNavigateTool(act.target, act.argument)
                        },
                        color = ElevatedPanel,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, pc.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TinyBadge(act.priority, pc)
                                    Text(act.title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(act.detail, style = MaterialTheme.typography.bodySmall, color = SteelSilver, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = pc, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // 5. Active DTC Triage Preview
        if (dossier.triageItems.isNotEmpty()) {
            item {
                SectionCard(title = "ACTIVE DTC TRIAGE (${dossier.triageItems.size})", accent = CrimsonRedline, icon = Icons.Filled.Warning) {
                    dossier.triageItems.take(6).forEach { t ->
                        val c = when (t.severity) {
                            4 -> CrimsonRedline
                            2, 3 -> AmberWarning
                            else -> TelemetryEmerald
                        }
                        Surface(
                            onClick = { onNavigateTool(Vehicle360ToolTarget.RACE_ENGINEER_DTC, t.code) },
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, c.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(modifier = Modifier.padding(9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(t.code, style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black), color = c)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.description, style = MaterialTheme.typography.bodySmall, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${t.bucket.label} · ${t.costLabel}", style = MaterialTheme.typography.labelSmall, color = SteelSilver, maxLines = 1)
                                }
                                TinyBadge("ENG", OfficialCyan)
                            }
                        }
                    }
                }
            }
        }

        // 6. Saved External AI Summary Link
        if (dossier.savedExternalAiCount > 0) {
            item {
                SectionCard(title = "SAVED EXTERNAL AI INSIGHTS", accent = OfficialCyan, icon = Icons.Filled.VerifiedUser) {
                    Text(
                        "${dossier.savedExternalAiCount} imported result(s) stored offline for ${dossier.vehicleLabel}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    if (dossier.latestExternalAiHeadline.isNotBlank()) {
                        Text("Latest: ${dossier.latestExternalAiHeadline}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = PureWhite)
                    }
                }
            }
        }
    }
}

@Composable
private fun TandemToolsTab(
    dossier: Vehicle360Dossier?,
    onNavigateTool: (Vehicle360ToolTarget, String) -> Unit,
) {
    if (dossier == null) return
    val snap = dossier.liveToolSnapshot
    val cards = listOf(
        TandemCardSpec(
            title = "Honda / Acura HDS Suite",
            subtitle = if (dossier.hondaMatchedSystems.isNotEmpty() || dossier.hondaDtcMatches.isNotEmpty())
                "${dossier.hondaMatchedSystems.size} sys · ${dossier.hondaCanRuleCount} CAN rules · ${dossier.hondaDtcMatches.size} DTC help"
            else "36,000 DTCs · 182 systems · 25,833 signals offline",
            badge = "HDS",
            color = CrimsonRedline,
            icon = Icons.Filled.Build,
            target = Vehicle360ToolTarget.HONDA_HDS,
            arg = dossier.triageItems.firstOrNull()?.code.orEmpty(),
        ),
        TandemCardSpec(
            title = "OBDb Signal Catalog",
            subtitle = if (dossier.obdbMatches.isNotEmpty())
                "${dossier.obdbMatches.first().repo} · ${dossier.obdbRecommendedPids.size} ready PID(s)"
            else "940-vehicle catalog + dynamic GitHub sync",
            badge = "OBDb",
            color = TelemetryEmerald,
            icon = Icons.Filled.Memory,
            target = Vehicle360ToolTarget.OBDB_BROWSER,
        ),
        TandemCardSpec(
            title = "commaai/opendbc CAN DBCs",
            subtitle = if (dossier.dbcMatches.isNotEmpty())
                "${dossier.dbcMatches.first().entry.name} · ${dossier.dbcMatches.first().entry.msgCount} msgs"
            else "92 vehicle DBCs · live CAN Sniffer decode",
            badge = "DBC",
            color = OfficialCyan,
            icon = Icons.Filled.Cable,
            target = Vehicle360ToolTarget.OPENDBC,
            arg = dossier.dbcMatches.firstOrNull()?.entry?.name.orEmpty(),
        ),
        TandemCardSpec(
            title = "Caruspex Vehicles & VIN",
            subtitle = dossier.generation?.displayTitle ?: "8,751 gens · 253 DLC sockets · JDM frames",
            badge = "CPX",
            color = OfficialCyan,
            icon = Icons.Filled.DirectionsCar,
            target = Vehicle360ToolTarget.CARUSPEX_VEHICLES,
            arg = dossier.vehicleLabel,
        ),
        TandemCardSpec(
            title = "Caruspex Recalls (RDW / NHTSA)",
            subtitle = if (dossier.recalls.isNotEmpty())
                "${dossier.recalls.size} matched (${dossier.doNotDriveRecallCount} DO NOT DRIVE)"
            else "12,949 official recalls offline",
            badge = "RCL",
            color = if (dossier.doNotDriveRecallCount > 0) CrimsonRedline else AmberWarning,
            icon = Icons.Filled.VerifiedUser,
            target = Vehicle360ToolTarget.CARUSPEX_RECALLS,
            arg = dossier.makeHint,
        ),
        TandemCardSpec(
            title = "Caruspex UDS ECUs & EV PIDs",
            subtitle = "${dossier.ecuAddresses.size} brand ECUs · ${dossier.caruspexPidPacks.size} PID pack(s)",
            badge = "ECU",
            color = TelemetryEmerald,
            icon = Icons.Filled.Memory,
            target = Vehicle360ToolTarget.CARUSPEX_ECUS,
            arg = dossier.makeHint,
        ),
        TandemCardSpec(
            title = "Caruspex Service Reset Guides",
            subtitle = if (dossier.serviceGuides.isNotEmpty())
                "${dossier.serviceGuides.size} button sequence(s) for ${dossier.makeHint}"
            else "198 English oil/service reset guides",
            badge = "SVC",
            color = AmberWarning,
            icon = Icons.Filled.Build,
            target = Vehicle360ToolTarget.CARUSPEX_SERVICE,
            arg = dossier.makeHint,
        ),
        TandemCardSpec(
            title = "Race Engineer DTC Analyzer",
            subtitle = "AI + Core + Caruspex + HDS + OBDb + opendbc + PDFs",
            badge = "AI+",
            color = CrimsonRedline,
            icon = Icons.Filled.AutoAwesome,
            target = Vehicle360ToolTarget.RACE_ENGINEER_DTC,
            arg = dossier.triageItems.firstOrNull()?.code.orEmpty(),
        ),
        TandemCardSpec(
            title = "One-Screen Performance Wall",
            subtitle = buildList {
                snap.dynoPeakWhp?.let { add("${it.toInt()} WHP") }
                snap.gForcePeakG?.let { add(String.format(Locale.US, "%.2fG", it)) }
                snap.egtPeakC?.let { add("${it.toInt()}°C EGT") }
                snap.acousticSplDb?.let { add(String.format(Locale.US, "%.0fdB", it)) }
            }.joinToString(" · ").ifBlank { "Dyno · G-G · EGT · Acoustics · 15 tiles" },
            badge = "ONE",
            color = TelemetryEmerald,
            icon = Icons.Filled.Speed,
            target = Vehicle360ToolTarget.PERF_WALL,
        ),
        TandemCardSpec(
            title = "Battery & Alternator Tester",
            subtitle = snap.batterySohPct?.let { "SOH ${it.toInt()}% · ${snap.batteryVerdict}" } ?: "SOC, SOH, CCA, cranking & ripple",
            badge = "BATT",
            color = TelemetryEmerald,
            icon = Icons.Filled.BatteryChargingFull,
            target = Vehicle360ToolTarget.BATTERY,
        ),
        TandemCardSpec(
            title = "TPMS & Load Pressure",
            subtitle = snap.tpmsAvgPsi?.let { String.format(Locale.US, "Avg %.1f psi · %d low", it, snap.tpmsLowCount) } ?: "BLE TPMS & target PSI calc",
            badge = "TPMS",
            color = OfficialCyan,
            icon = Icons.Filled.TireRepair,
            target = Vehicle360ToolTarget.TPMS,
        ),
        TandemCardSpec(
            title = "EGT & Turbine Monitor",
            subtitle = snap.egtPeakC?.let { "${it.toInt()}°C · Boost ${String.format(Locale.US, "%+.1f psi", snap.egtBoostPsi ?: 0.0)}" } ?: "Direct 0178 / 013C / MAF model",
            badge = "EGT",
            color = AmberWarning,
            icon = Icons.Filled.Whatshot,
            target = Vehicle360ToolTarget.EGT,
        ),
        TandemCardSpec(
            title = "Noise & Acoustics Analyzer",
            subtitle = snap.acousticSplDb?.let { String.format(Locale.US, "%.1f dB · %d finding(s)", it, snap.acousticFindingsCount) } ?: "Multi-mic 512-pt FFT NVH map",
            badge = "NVH",
            color = TelemetryEmerald,
            icon = Icons.Filled.GraphicEq,
            target = Vehicle360ToolTarget.ACOUSTICS,
        ),
        TandemCardSpec(
            title = "Technical Manuals RAG",
            subtitle = if (dossier.manualQuotes.isNotEmpty()) "${dossier.manualQuotes.size} matching excerpt(s)" else "PDF / TXT / MD offline search",
            badge = "PDF",
            color = OfficialCyan,
            icon = Icons.AutoMirrored.Filled.MenuBook,
            target = Vehicle360ToolTarget.MANUALS,
        ),
        TandemCardSpec(
            title = "Full Multi-ECU Scan",
            subtitle = snap.fullScanHealthScore?.let { "Health $it/100 across ${snap.fullScanModulesCount} modules" } ?: "ECM, TCM, ABS, SRS, BCM, IPC",
            badge = "SCAN",
            color = CrimsonRedline,
            icon = Icons.Filled.VerifiedUser,
            target = Vehicle360ToolTarget.FULL_SCAN,
        ),
        TandemCardSpec(
            title = "Clear DTCs & ECU Locks",
            subtitle = "Unlock safety lock, erase Mode 04 / UDS 14 faults & verify",
            badge = "LOCK",
            color = AmberWarning,
            icon = Icons.Filled.Warning,
            target = Vehicle360ToolTarget.ECU_CONTROLS,
        ),
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("v360_tandem_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(cards, key = { it.title }) { card ->
            Surface(
                onClick = { onNavigateTool(card.target, card.arg) },
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, card.color.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(card.icon, contentDescription = null, tint = card.color, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(card.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(card.subtitle, style = MaterialTheme.typography.bodySmall, color = SteelSilver, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TinyBadge(card.badge, card.color)
                }
            }
        }
    }
}

private data class TandemCardSpec(
    val title: String,
    val subtitle: String,
    val badge: String,
    val color: Color,
    val icon: ImageVector,
    val target: Vehicle360ToolTarget,
    val arg: String = "",
)

@Composable
internal fun SectionCard(
    title: String,
    accent: Color,
    icon: ImageVector,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black, letterSpacing = 0.4.sp), color = PureWhite)
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))
            content()
        }
    }
}

@Composable
internal fun InfoRow(label: String, value: String, valueColor: Color = PureWhite) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = GunmetalMuted, modifier = Modifier.padding(end = 8.dp))
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold), color = valueColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun TinyBadge(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, color.copy(alpha = 0.45f))) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.5.sp),
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
