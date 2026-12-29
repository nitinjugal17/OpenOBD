package com.example.openobd.ui.obscura

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.obscura.EmbeddedObscuraConfig
import com.example.openobd.domain.obscura.EmbeddedObscuraStatus
import com.example.openobd.domain.obscura.EmbeddedServerState
import com.example.openobd.domain.obscura.ObscuraCheckResult
import com.example.openobd.domain.obscura.ObscuraConfig
import com.example.openobd.domain.obscura.ObscuraDiscoveredResource
import com.example.openobd.domain.obscura.ObscuraExecutionEngine
import com.example.openobd.domain.obscura.ObscuraGateStatus
import com.example.openobd.domain.obscura.ObscuraSetupSnippets
import com.example.openobd.domain.obscura.ObscuraTargetPlan
import com.example.openobd.domain.obscura.ObscuraUiState
import com.example.openobd.ui.components.SectionHeader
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ObscuraAutomationScreen(
    uiState: ObscuraUiState,
    config: ObscuraConfig,
    embeddedConfig: EmbeddedObscuraConfig = EmbeddedObscuraConfig(),
    embeddedStatus: EmbeddedObscuraStatus = EmbeddedObscuraStatus(),
    vehicleLabel: String,
    topDtcCode: String,
    onSaveConfig: (ObscuraConfig) -> Unit,
    onToggleEmbeddedServer: (Boolean) -> Unit = {},
    onUpdateEmbeddedConfig: (EmbeddedObscuraConfig) -> Unit = {},
    onRotateEmbeddedToken: () -> Unit = {},
    onProbeServer: () -> Unit,
    onRefreshTargets: (partOrIcQuery: String, materialQuery: String, customUrl: String) -> Unit,
    onToggleTarget: (String) -> Unit,
    onRunCheckAll: () -> Unit,
    onPullDiscovered: (List<ObscuraDiscoveredResource>) -> Unit,
    onRunSearch: (String) -> Unit,
    onOpenVault: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var partQuery by remember(topDtcCode) { mutableStateOf(topDtcCode.ifBlank { "TJA1050" }) }
    var materialQuery by remember { mutableStateOf("ethylene glycol") }
    var customUrl by remember { mutableStateOf("") }
    var searchQuery by remember(vehicleLabel, topDtcCode) {
        mutableStateOf(listOf(vehicleLabel, topDtcCode, "wiring diagram").filter { it.isNotBlank() }.joinToString(" "))
    }

    fun copyText(label: String, value: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText(label, value))
        onShowMessage("Copied $label")
    }

    Surface(
        modifier = modifier.fillMaxSize().testTag("obscura_screen"),
        color = ObsidianBlack,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Surface(color = CarbonSurface) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onClose, modifier = Modifier.testTag("obscura_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "OBSCURA WEB AUTOMATION",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Black,
                                color = PureWhite,
                            )
                            Text(
                                text = vehicleLabel.ifBlank { "Automated multi-site check & Offline Vault pull" },
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val (pillLabel, pillColor) = when {
                            embeddedStatus.isRunning -> "EMBEDDED :${embeddedStatus.boundPort}" to TelemetryEmerald
                            uiState.serverStatus.connected -> "MCP LIVE" to TelemetryEmerald
                            config.enabled -> "DIRECT FALLBACK" to OfficialCyan
                            else -> "OFFLINE" to GunmetalMuted
                        }
                        StatusPill(label = pillLabel, color = pillColor)
                    }

                    SecondaryTabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = CarbonSurface,
                        contentColor = OfficialCyan,
                        indicator = {
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(selectedTab, matchContentSize = false),
                                color = OfficialCyan,
                            )
                        },
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Auto Pull", maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("obscura_tab_pull"),
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Search", maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("obscura_tab_search"),
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text("Server", maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("obscura_tab_server"),
                        )
                    }

                    if (uiState.isRunning || uiState.isProbing || uiState.isPullingAssets || uiState.isSearching) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = OfficialCyan,
                            trackColor = ElevatedPanel,
                        )
                    }
                }
            }

            when (selectedTab) {
                0 -> AutoPullTab(
                    uiState = uiState,
                    embeddedConfig = embeddedConfig,
                    embeddedStatus = embeddedStatus,
                    onToggleEmbeddedServer = onToggleEmbeddedServer,
                    partQuery = partQuery,
                    materialQuery = materialQuery,
                    customUrl = customUrl,
                    onPartChange = { partQuery = it },
                    onMaterialChange = { materialQuery = it },
                    onCustomUrlChange = { customUrl = it },
                    onRefreshTargets = { onRefreshTargets(partQuery, materialQuery, customUrl) },
                    onToggleTarget = onToggleTarget,
                    onRunCheckAll = onRunCheckAll,
                    onPullDiscovered = onPullDiscovered,
                    onOpenVault = onOpenVault,
                    onOpenExternalUrl = onOpenExternalUrl,
                )
                1 -> SearchTab(
                    uiState = uiState,
                    searchQuery = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onRunSearch = { onRunSearch(searchQuery) },
                    onOpenExternalUrl = onOpenExternalUrl,
                    onPullUrl = { url ->
                        customUrl = url
                        onRefreshTargets(partQuery, materialQuery, url)
                        selectedTab = 0
                    },
                )
                else -> ServerConfigTab(
                    uiState = uiState,
                    config = config,
                    embeddedConfig = embeddedConfig,
                    embeddedStatus = embeddedStatus,
                    onToggleEmbeddedServer = onToggleEmbeddedServer,
                    onUpdateEmbeddedConfig = onUpdateEmbeddedConfig,
                    onRotateEmbeddedToken = onRotateEmbeddedToken,
                    onSaveConfig = onSaveConfig,
                    onProbeServer = onProbeServer,
                    onCopy = ::copyText,
                    onOpenExternalUrl = onOpenExternalUrl,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutoPullTab(
    uiState: ObscuraUiState,
    embeddedConfig: EmbeddedObscuraConfig,
    embeddedStatus: EmbeddedObscuraStatus,
    onToggleEmbeddedServer: (Boolean) -> Unit,
    partQuery: String,
    materialQuery: String,
    customUrl: String,
    onPartChange: (String) -> Unit,
    onMaterialChange: (String) -> Unit,
    onCustomUrlChange: (String) -> Unit,
    onRefreshTargets: () -> Unit,
    onToggleTarget: (String) -> Unit,
    onRunCheckAll: () -> Unit,
    onPullDiscovered: (List<ObscuraDiscoveredResource>) -> Unit,
    onOpenVault: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
) {
    val selectedCount = uiState.targets.count { it.selected }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Quick On-Device Embedded MCP Server ON/OFF bar
        item {
            val embColor = when (embeddedStatus.state) {
                EmbeddedServerState.RUNNING -> TelemetryEmerald
                EmbeddedServerState.STARTING -> AmberWarning
                EmbeddedServerState.ERROR -> CrimsonRedline
                EmbeddedServerState.STOPPED -> GunmetalMuted
            }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, embColor.copy(alpha = 0.55f)),
                modifier = Modifier.testTag("obscura_embedded_quick_card"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "On-Device MCP Server",
                                style = MaterialTheme.typography.titleSmall,
                                color = PureWhite,
                                fontWeight = FontWeight.Bold,
                            )
                            StatusPill(
                                label = if (embeddedStatus.isRunning) "ON :${embeddedStatus.boundPort}" else embeddedStatus.state.label,
                                color = embColor,
                            )
                        }
                        Text(
                            if (embeddedStatus.isRunning) {
                                "WebView V8 active on ${embeddedStatus.endpointUrl} · ${embeddedStatus.requestsServed} req served"
                            } else {
                                "Toggle ON to run Obscura-compatible MCP inside this app (zero PC/Docker needed)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = embeddedConfig.enabled || embeddedStatus.isRunning,
                        onCheckedChange = onToggleEmbeddedServer,
                        colors = SwitchDefaults.colors(checkedThumbColor = PureWhite, checkedTrackColor = TelemetryEmerald),
                        modifier = Modifier.testTag("obscura_embedded_quick_switch"),
                    )
                }
            }
        }

        // Policy & status summary banner
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "One-Tap Resource Automation",
                            style = MaterialTheme.typography.titleSmall,
                            color = PureWhite,
                            fontWeight = FontWeight.Bold,
                        )
                        StatusPill(label = uiState.activeEngineLabel, color = OfficialCyan, dot = false)
                    }
                    Text(
                        "Automatically checks selected sites, pulls open manuals/PDFs/PNGs/DBCs straight into your Offline Vault, " +
                            "and stops honestly at HTTP 403, CAPTCHA, or login gates (no stealth/bypass) with one-tap Browser Share-Back.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                    if (uiState.progressLabel.isNotBlank() || uiState.lastSummary.isNotBlank()) {
                        Text(
                            text = uiState.progressLabel.ifBlank { uiState.lastSummary },
                            style = MaterialTheme.typography.labelSmall,
                            color = TelemetryEmerald,
                        )
                    }
                    uiState.error?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = CrimsonRedline)
                    }
                }
            }
        }

        // Inputs + Rebuild plan
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = partQuery,
                            onValueChange = onPartChange,
                            label = { Text("DTC / Part / IC") },
                            singleLine = true,
                            colors = textFieldColors(),
                            modifier = Modifier.weight(1f).testTag("obscura_part_input"),
                        )
                        OutlinedTextField(
                            value = materialQuery,
                            onValueChange = onMaterialChange,
                            label = { Text("Fluid / Material") },
                            singleLine = true,
                            colors = textFieldColors(),
                            modifier = Modifier.weight(1f).testTag("obscura_material_input"),
                        )
                    }
                    OutlinedTextField(
                        value = customUrl,
                        onValueChange = onCustomUrlChange,
                        label = { Text("Optional Custom HTTPS URL") },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                        colors = textFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("obscura_custom_url_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onRefreshTargets,
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f).testTag("obscura_build_plan_button"),
                        ) {
                            Text("Update Plan", color = OfficialCyan, maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = onRunCheckAll,
                            enabled = !uiState.isRunning && selectedCount > 0,
                            colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                            modifier = Modifier.weight(1.4f).testTag("obscura_run_all_button"),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Check & Pull ($selectedCount)", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenVault,
                        border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().testTag("obscura_open_vault_button"),
                    ) {
                        Icon(Icons.Filled.CloudDone, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Open Offline Asset Vault (${uiState.totalVaultedCount} saved)", color = TelemetryEmerald, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Target checklist
        item { SectionHeader(title = "Web Sources Plan (${uiState.targets.size})") }
        items(uiState.targets, key = { it.id }) { target ->
            TargetPlanCard(
                target = target,
                onToggle = { onToggleTarget(target.id) },
                onOpenBrowser = { onOpenExternalUrl(target.url) },
            )
        }

        // Results
        if (uiState.results.isNotEmpty()) {
            item { SectionHeader(title = "Automation Results (${uiState.results.size})") }
            items(uiState.results, key = { "res_${it.target.id}" }) { res ->
                CheckResultCard(
                    result = res,
                    onPullDiscovered = { onPullDiscovered(res.discoveredResources) },
                    onOpenExternalUrl = onOpenExternalUrl,
                )
            }
        }
    }
}

@Composable
private fun TargetPlanCard(
    target: ObscuraTargetPlan,
    onToggle: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (target.selected) OfficialCyan.copy(alpha = 0.45f) else HairlineDivider),
        modifier = Modifier.fillMaxWidth().clickable { onToggle() },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Checkbox(
                checked = target.selected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(checkedColor = OfficialCyan, checkmarkColor = ObsidianBlack),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        target.siteName,
                        style = MaterialTheme.typography.titleSmall,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    StatusPill(
                        label = target.category.label,
                        color = if (target.prefersRenderedBrowser) AmberWarning else TelemetryEmerald,
                        dot = false,
                    )
                }
                Text(
                    target.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onOpenBrowser) {
                Icon(Icons.Filled.OpenInBrowser, contentDescription = "Open in browser", tint = SteelSilver, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun CheckResultCard(
    result: ObscuraCheckResult,
    onPullDiscovered: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
) {
    var expanded by remember(result.target.id) { mutableStateOf(result.gateStatus == ObscuraGateStatus.OPEN) }
    val statusColor = when (result.gateStatus) {
        ObscuraGateStatus.OPEN -> TelemetryEmerald
        ObscuraGateStatus.BLOCKED_403, ObscuraGateStatus.BLOCKED_CAPTCHA, ObscuraGateStatus.LOGIN_REQUIRED -> AmberWarning
        ObscuraGateStatus.NOT_CHECKED -> GunmetalMuted
        ObscuraGateStatus.ERROR, ObscuraGateStatus.SKIPPED_SSRF -> CrimsonRedline
    }
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(result.target.siteName, style = MaterialTheme.typography.titleSmall, color = PureWhite, fontWeight = FontWeight.Bold)
                    Text(
                        "${result.engineUsed.label} · ${result.durationMs} ms" +
                            if (result.savedVaultSummary.isNotBlank()) " · ${result.savedVaultSummary}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                }
                StatusPill(label = result.gateStatus.label, color = statusColor)
            }
            Text(result.note, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
            if (expanded && result.markdownPreview.isNotBlank()) {
                Surface(color = ObsidianBlack, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, HairlineDivider)) {
                    Text(
                        text = result.markdownPreview.take(900),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = SteelSilver,
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (result.discoveredResources.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onPullDiscovered,
                        border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Pull ${result.discoveredResources.size} Asset(s)", color = TelemetryEmerald, maxLines = 1, softWrap = false)
                    }
                }
                OutlinedButton(
                    onClick = { onOpenExternalUrl(result.finalUrl) },
                    border = BorderStroke(1.dp, (if (result.gateStatus.isBlocked) AmberWarning else OfficialCyan).copy(alpha = 0.7f)),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        if (result.gateStatus.isBlocked) "Browser + Share-Back" else "Open Page",
                        color = if (result.gateStatus.isBlocked) AmberWarning else OfficialCyan,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchTab(
    uiState: ObscuraUiState,
    searchQuery: String,
    onQueryChange: (String) -> Unit,
    onRunSearch: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onPullUrl: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(color = CarbonSurface, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, HairlineDivider)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Automated Web Search", style = MaterialTheme.typography.titleSmall, color = PureWhite, fontWeight = FontWeight.Bold)
                    Text(
                        if (uiState.serverStatus.connected && uiState.serverStatus.hasWebSearchTool) {
                            "Uses your Obscura server's `web_search` tool (Keenable API)."
                        } else {
                            "No Obscura `web_search` detected — generates direct automotive search URLs (or enable OBSCURA_WEB_SEARCH=keenable on your server)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onQueryChange,
                        label = { Text("Search Query") },
                        singleLine = true,
                        colors = textFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("obscura_search_input"),
                    )
                    Button(
                        onClick = onRunSearch,
                        enabled = !uiState.isSearching && searchQuery.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                        modifier = Modifier.fillMaxWidth().testTag("obscura_search_button"),
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Search Automotive Sources", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        items(uiState.searchHits, key = { it.url }) { hit ->
            Surface(color = CarbonSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, HairlineDivider)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(hit.title, style = MaterialTheme.typography.titleSmall, color = PureWhite, fontWeight = FontWeight.SemiBold)
                    if (hit.snippet.isNotBlank()) {
                        Text(hit.snippet, style = MaterialTheme.typography.bodySmall, color = GunmetalMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    Text(hit.url, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = OfficialCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onPullUrl(hit.url) },
                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.65f)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Queue Auto-Pull", color = TelemetryEmerald, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { onOpenExternalUrl(hit.url) },
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.65f)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Open", color = OfficialCyan, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerConfigTab(
    uiState: ObscuraUiState,
    config: ObscuraConfig,
    embeddedConfig: EmbeddedObscuraConfig,
    embeddedStatus: EmbeddedObscuraStatus,
    onToggleEmbeddedServer: (Boolean) -> Unit,
    onUpdateEmbeddedConfig: (EmbeddedObscuraConfig) -> Unit,
    onRotateEmbeddedToken: () -> Unit,
    onSaveConfig: (ObscuraConfig) -> Unit,
    onProbeServer: () -> Unit,
    onCopy: (String, String) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
) {
    var serverUrl by remember(config.serverUrl) { mutableStateOf(config.serverUrl) }
    var bearerToken by remember(config.bearerToken) { mutableStateOf(config.bearerToken) }
    var showToken by remember { mutableStateOf(false) }
    var showEmbeddedToken by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Full On-Device Embedded Obscura-Compatible MCP Server Card
        item {
            val embColor = when (embeddedStatus.state) {
                EmbeddedServerState.RUNNING -> TelemetryEmerald
                EmbeddedServerState.STARTING -> AmberWarning
                EmbeddedServerState.ERROR -> CrimsonRedline
                EmbeddedServerState.STOPPED -> GunmetalMuted
            }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, embColor.copy(alpha = 0.6f)),
                modifier = Modifier.testTag("obscura_embedded_server_card"),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Embedded Obscura MCP Server (On-Device)",
                                style = MaterialTheme.typography.titleSmall,
                                color = PureWhite,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Android System WebView (Chromium/V8) · loopback 127.0.0.1 only",
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalMuted,
                            )
                        }
                        Switch(
                            checked = embeddedConfig.enabled || embeddedStatus.isRunning,
                            onCheckedChange = onToggleEmbeddedServer,
                            colors = SwitchDefaults.colors(checkedThumbColor = PureWhite, checkedTrackColor = TelemetryEmerald),
                            modifier = Modifier.testTag("obscura_embedded_server_switch"),
                        )
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(embeddedStatus.state.label, embColor)
                        if (embeddedStatus.isRunning) {
                            StatusPill(embeddedStatus.endpointUrl, OfficialCyan, dot = false)
                        }
                        if (embeddedStatus.fallbackPortUsed) {
                            StatusPill("FALLBACK PORT", AmberWarning, dot = false)
                        }
                        StatusPill(
                            if (embeddedStatus.webViewAvailable) "WebView V8 READY" else "WebView MISSING",
                            if (embeddedStatus.webViewAvailable) TelemetryEmerald else CrimsonRedline,
                            dot = false,
                        )
                    }

                    Text("Loopback Port", style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(3000 to "3000", 3001 to "3001", 8765 to "8765", 0 to "Auto").forEach { (portVal, label) ->
                            FilterChip(
                                selected = embeddedConfig.port == portVal,
                                onClick = { onUpdateEmbeddedConfig(embeddedConfig.copy(port = portVal)) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = OfficialCyan,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                            )
                        }
                    }

                    Surface(color = ObsidianBlack, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, HairlineDivider)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val tok = embeddedConfig.bearerToken
                            val shownTok = when {
                                tok.isBlank() -> "(auto-generated on start)"
                                showEmbeddedToken -> tok
                                else -> tok.take(8) + "••••••••••••••••" + tok.takeLast(6)
                            }
                            Text(
                                text = "Bearer Token: $shownTok",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = OfficialCyan,
                            )
                            Text(
                                text = "Served: ${embeddedStatus.requestsServed} · Rejected: ${embeddedStatus.requestsRejected} · Active: ${embeddedStatus.activeConnections}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = SteelSilver,
                            )
                            Text(
                                text = "Last: ${embeddedStatus.lastEvent}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = GunmetalMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            embeddedStatus.lastError?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = CrimsonRedline)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showEmbeddedToken = !showEmbeddedToken },
                            border = BorderStroke(1.dp, SteelSilver.copy(alpha = 0.5f)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (showEmbeddedToken) "Hide" else "Show", color = SteelSilver, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                if (embeddedConfig.bearerToken.isNotBlank()) onCopy("Embedded MCP Token", embeddedConfig.bearerToken)
                            },
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.65f)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Copy Token", color = OfficialCyan, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onRotateEmbeddedToken,
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.65f)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Rotate", color = AmberWarning, maxLines = 1, softWrap = false)
                        }
                    }

                    ToggleRow("Auto-use Embedded Server for Auto-Pull", embeddedConfig.autoUseWhenRunning) {
                        onUpdateEmbeddedConfig(embeddedConfig.copy(autoUseWhenRunning = it))
                    }
                    ToggleRow("Allow browser_evaluate JS (external MCP)", embeddedConfig.allowJsEval) {
                        onUpdateEmbeddedConfig(embeddedConfig.copy(allowJsEval = it))
                    }

                    val fwdPort = if (embeddedStatus.boundPort > 0) embeddedStatus.boundPort else embeddedConfig.port.takeIf { it > 0 } ?: 3000
                    SnippetCard("Drive From PC via USB (Optional)", "adb forward tcp:$fwdPort tcp:$fwdPort", onCopy)

                    Text(
                        "Runs locally inside OpenOBD AI while switched ON — never binds public Wi-Fi/LAN, enforces 32-byte Bearer auth + Origin block + HTTPS-only SSRF guard + zero JS bridges.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
            }
        }

        item {
            Surface(color = CarbonSurface, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, HairlineDivider)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("External Obscura Companion (Optional)", style = MaterialTheme.typography.titleSmall, color = PureWhite, fontWeight = FontWeight.Bold)
                        StatusPill(
                            label = if (uiState.serverStatus.connected) "CONNECTED" else "NOT LINKED",
                            color = if (uiState.serverStatus.connected) TelemetryEmerald else AmberWarning,
                        )
                    }
                    Text(
                        "Obscura (Rust + V8, Apache-2.0) runs on your PC, Raspberry Pi, or Docker server. " +
                            "Android connects via Streamable HTTP `/mcp` with encrypted Bearer auth — no Chromium required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("MCP Server URL") },
                        placeholder = { Text("http://127.0.0.1:3000/mcp or https://...") },
                        singleLine = true,
                        colors = textFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("obscura_server_url_input"),
                    )
                    OutlinedTextField(
                        value = bearerToken,
                        onValueChange = { bearerToken = it },
                        label = { Text("Bearer Token (OBSCURA_MCP_TOKEN, encrypted)") },
                        singleLine = true,
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "Toggle token",
                                    tint = SteelSilver,
                                )
                            }
                        },
                        colors = textFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("obscura_token_input"),
                    )
                    ToggleRow("Prefer Obscura MCP when reachable", config.autoPreferObscura) {
                        onSaveConfig(config.copy(autoPreferObscura = it))
                    }
                    ToggleRow("Auto-save rendered PDF via browser_pdf", config.capturePdf) {
                        onSaveConfig(config.copy(capturePdf = it))
                    }
                    ToggleRow("Auto-save PNG capture via browser_screenshot", config.captureScreenshot) {
                        onSaveConfig(config.copy(captureScreenshot = it))
                    }
                    ToggleRow("Auto-pull open PDF/PNG/DBC links to Vault", config.pullDiscoveredAssets) {
                        onSaveConfig(config.copy(pullDiscoveredAssets = it))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                onSaveConfig(config.copy(serverUrl = serverUrl, bearerToken = bearerToken))
                            },
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                            modifier = Modifier.weight(1f).testTag("obscura_save_config_button"),
                        ) {
                            Text("Save", color = OfficialCyan, maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                onSaveConfig(config.copy(serverUrl = serverUrl, bearerToken = bearerToken))
                                onProbeServer()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                            modifier = Modifier.weight(1.3f).testTag("obscura_probe_button"),
                        ) {
                            Text("Test Connection", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }

                    if (uiState.serverStatus.connected) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill("${uiState.serverStatus.serverName} ${uiState.serverStatus.serverVersion}".trim(), TelemetryEmerald, dot = false)
                            StatusPill("${uiState.serverStatus.latencyMs} ms", OfficialCyan, dot = false)
                            StatusPill("${uiState.serverStatus.tools.size} tools", OfficialCyan, dot = false)
                            if (uiState.serverStatus.hasPdfTool) StatusPill("PDF", TelemetryEmerald, dot = false)
                            if (uiState.serverStatus.hasScreenshotTool) StatusPill("PNG", TelemetryEmerald, dot = false)
                            if (uiState.serverStatus.hasWebSearchTool) StatusPill("web_search", TelemetryEmerald, dot = false)
                        }
                    } else if (!uiState.serverStatus.error.isNullOrBlank()) {
                        Text(uiState.serverStatus.error, style = MaterialTheme.typography.bodySmall, color = AmberWarning)
                    }
                }
            }
        }

        item { SectionHeader(title = "Companion Setup Snippets (Standard Compliant Mode)") }
        item { SnippetCard("Docker (with 32-byte token)", ObscuraSetupSnippets.DOCKER_CMD, onCopy) }
        item { SnippetCard("USB ADB Reverse (Android ↔ PC)", ObscuraSetupSnippets.ADB_REVERSE_CMD, onCopy) }
        item { SnippetCard("Windows PowerShell (loopback)", ObscuraSetupSnippets.WINDOWS_CMD, onCopy) }
        item { SnippetCard("Linux / macOS CLI (loopback)", ObscuraSetupSnippets.LINUX_MAC_CMD, onCopy) }
        item { SnippetCard("HTTPS Reverse Proxy (Caddy)", ObscuraSetupSnippets.CADDY_HTTPS_SNIPPET, onCopy) }
        item {
            OutlinedButton(
                onClick = { onOpenExternalUrl(ObscuraSetupSnippets.REPO_URL) },
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Open h4ckf0r0day/obscura on GitHub", color = OfficialCyan)
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = SteelSilver, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = PureWhite, checkedTrackColor = TelemetryEmerald),
        )
    }
}

@Composable
private fun SnippetCard(title: String, snippet: String, onCopy: (String, String) -> Unit) {
    Surface(color = CarbonSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, HairlineDivider)) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = OfficialCyan, fontWeight = FontWeight.Bold)
                IconButton(onClick = { onCopy(title, snippet) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy", tint = SteelSilver, modifier = Modifier.size(16.dp))
                }
            }
            Text(
                text = snippet,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                color = PureWhite,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBlack, RoundedCornerShape(8.dp))
                    .padding(8.dp),
            )
        }
    }
}

@Composable
private fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = OfficialCyan,
    unfocusedBorderColor = HairlineDivider,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedLabelColor = OfficialCyan,
    unfocusedLabelColor = GunmetalMuted,
    focusedContainerColor = ObsidianBlack,
    unfocusedContainerColor = ObsidianBlack,
)
