package com.example.openobd.ui.stack

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.stack.FederatedStackEngine
import com.example.openobd.domain.stack.IndianGlobalTwin
import com.example.openobd.domain.stack.StackUiState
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

private enum class StackTab(val label: String) {
    GRAPH("4-Layer Graph"),
    TWINS("IN↔Global Twins"),
    ICS("ICs & Parts"),
    MATERIALS("PubChem Fluids"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FederatedStackScreen(
    uiState: StackUiState,
    nexarTokenConfigured: Boolean,
    digikeyConfigured: Boolean,
    savedNexarToken: String,
    savedDigikeyClientId: String,
    savedDigikeyToken: String,
    onRefreshTrace: (String, String, String) -> Unit,
    onOpenCharmForTwin: (IndianGlobalTwin) -> Unit,
    onOpenCharm: () -> Unit,
    onOpenVpicGuides: () -> Unit,
    onOpenOpendbc: () -> Unit,
    onOpenObdb: () -> Unit,
    onOpenAllLibsHub: () -> Unit,
    onFetchMaterial: (String, Boolean) -> Unit,
    onClearCache: () -> Unit,
    onLookupNexar: (String) -> Unit,
    onLookupDigiKey: (String) -> Unit,
    onSaveApiKeys: (String, String, String) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenVault: () -> Unit = {},
    onOpenImageInVault: (String, String) -> Unit = { _, _ -> },
    onDownloadDatasheetPdf: (String, String) -> Unit = { _, _ -> },
    onPullOvcsDbc: () -> Unit = {},
    onSelectPriority: (com.example.openobd.domain.stack.SystemPriority) -> Unit = {},
    onSyncDb: () -> Unit = {},
    onExportDb: () -> Unit = {},
    onAddUserOemLink: (String, String, String, String, String, String) -> Unit = { _, _, _, _, _, _ -> },
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(StackTab.GRAPH) }
    var showKeysDialog by remember { mutableStateOf(false) }
    var showSchemaDialog by remember { mutableStateOf(false) }
    var showAddOemDialog by remember { mutableStateOf(false) }
    var partQuery by remember { mutableStateOf(uiState.customPartQuery) }
    var icQuery by remember { mutableStateOf(uiState.customIcQuery) }
    var matQuery by remember { mutableStateOf(uiState.customMaterialQuery) }
    var twinQuery by remember { mutableStateOf("") }

    BackHandler {
        when {
            showKeysDialog -> showKeysDialog = false
            showSchemaDialog -> showSchemaDialog = false
            showAddOemDialog -> showAddOemDialog = false
            else -> onClose()
        }
    }

    Surface(modifier = modifier.fillMaxSize().testTag("stack_screen"), color = ObsidianBlack) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = CarbonSurface, tonalElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(onClick = onClose, modifier = Modifier.testTag("stack_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Federated 4-Layer Vehicle Stack",
                                color = PureWhite,
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "Twins · Manuals/Wiring · CAN/OBD · boodmo OEM · PCB ICs · PubChem",
                                color = OfficialCyan,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { showKeysDialog = true }) {
                            Icon(
                                Icons.Filled.Key,
                                contentDescription = "API Keys",
                                tint = if (nexarTokenConfigured || digikeyConfigured) TelemetryEmerald else SteelSilver,
                            )
                        }
                        IconButton(onClick = { onRefreshTrace(partQuery, icQuery, matQuery) }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = OfficialCyan)
                        }
                    }
                    SecondaryTabRow(
                        selectedTabIndex = activeTab.ordinal,
                        containerColor = CarbonSurface,
                        contentColor = OfficialCyan,
                        indicator = {
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(activeTab.ordinal),
                                color = OfficialCyan,
                            )
                        },
                    ) {
                        StackTab.entries.forEach { tab ->
                            Tab(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                text = {
                                    Text(
                                        tab.label,
                                        fontSize = 10.sp,
                                        fontWeight = if (activeTab == tab) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                selectedContentColor = OfficialCyan,
                                unselectedContentColor = GunmetalMuted,
                            )
                        }
                    }
                    if (uiState.isLoadingTrace || uiState.isLoadingMaterial || uiState.isLoadingPartApi) {
                        LinearProgressIndicator(color = OfficialCyan, trackColor = HairlineDivider, modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            when (activeTab) {
                StackTab.GRAPH -> GraphTab(
                    uiState = uiState,
                    onOpenCharmForTwin = onOpenCharmForTwin,
                    onOpenCharm = onOpenCharm,
                    onOpenVpicGuides = onOpenVpicGuides,
                    onOpenOpendbc = onOpenOpendbc,
                    onOpenObdb = onOpenObdb,
                    onOpenAllLibsHub = onOpenAllLibsHub,
                    onOpenExternalUrl = onOpenExternalUrl,
                    onPullOvcsDbc = onPullOvcsDbc,
                    onOpenVault = onOpenVault,
                    onSelectPriority = onSelectPriority,
                    onSyncDb = onSyncDb,
                    onExportDb = onExportDb,
                    onShowSchema = { showSchemaDialog = true },
                    onCopyJson = {
                        val trace = uiState.trace ?: return@GraphTab
                        copyText(context, "OpenOBD Graph JSON", FederatedStackEngine.exportGraphJson(trace))
                        onShowMessage("Copied federated graph JSON.")
                    },
                    onJumpTab = { activeTab = it },
                )

                StackTab.TWINS -> TwinsTab(
                    query = twinQuery,
                    onQueryChange = { twinQuery = it },
                    onOpenCharmForTwin = onOpenCharmForTwin,
                    onOpenExternalUrl = onOpenExternalUrl,
                )

                StackTab.ICS -> IcsAndPartsTab(
                    uiState = uiState,
                    partQuery = partQuery,
                    onPartQueryChange = { partQuery = it },
                    icQuery = icQuery,
                    onIcQueryChange = { icQuery = it },
                    nexarConfigured = nexarTokenConfigured,
                    digikeyConfigured = digikeyConfigured,
                    onLookupNexar = { onLookupNexar(icQuery.ifBlank { partQuery }) },
                    onLookupDigiKey = { onLookupDigiKey(icQuery.ifBlank { partQuery }) },
                    onOpenKeysDialog = { showKeysDialog = true },
                    onOpenExternalUrl = onOpenExternalUrl,
                    onDownloadDatasheetPdf = onDownloadDatasheetPdf,
                    onOpenVault = onOpenVault,
                    onOpenAddOemDialog = { showAddOemDialog = true },
                    onCopy = { label, text ->
                        copyText(context, label, text)
                        onShowMessage("Copied $label.")
                    },
                )

                StackTab.MATERIALS -> MaterialsTab(
                    uiState = uiState,
                    matQuery = matQuery,
                    onMatQueryChange = { matQuery = it },
                    onFetchMaterial = onFetchMaterial,
                    onClearCache = onClearCache,
                    onOpenExternalUrl = onOpenExternalUrl,
                    onOpenImageInVault = onOpenImageInVault,
                    onOpenVault = onOpenVault,
                )
            }
        }
    }

    if (showKeysDialog) {
        var nexar by remember(savedNexarToken) { mutableStateOf(savedNexarToken) }
        var dkId by remember(savedDigikeyClientId) { mutableStateOf(savedDigikeyClientId) }
        var dkTok by remember(savedDigikeyToken) { mutableStateOf(savedDigikeyToken) }
        AlertDialog(
            onDismissRequest = { showKeysDialog = false },
            containerColor = CarbonSurface,
            titleContentColor = PureWhite,
            title = { Text("Optional Electronics API Keys", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Stored encrypted via AES-256-GCM (Keystore). PubChem needs NO key. Nexar (Octopart) and DigiKey v4 offer free developer tiers.",
                        color = GunmetalMuted,
                        fontSize = 11.sp,
                    )
                    OutlinedTextField(
                        value = nexar,
                        onValueChange = { nexar = it },
                        label = { Text("Nexar Bearer Token", fontSize = 10.sp) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = dkId,
                        onValueChange = { dkId = it },
                        label = { Text("DigiKey v4 Client ID", fontSize = 10.sp) },
                        singleLine = true,
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = dkTok,
                        onValueChange = { dkTok = it },
                        label = { Text("DigiKey v4 OAuth Token", fontSize = 10.sp) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveApiKeys(nexar, dkId, dkTok)
                        showKeysDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)),
                ) { Text("Save Encrypted", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showKeysDialog = false }) { Text("Cancel", color = SteelSilver) }
            },
        )
    }

    if (showSchemaDialog) {
        val ddl = remember { FederatedStackEngine.exportSqliteSchemaDdl() }
        AlertDialog(
            onDismissRequest = { showSchemaDialog = false },
            containerColor = CarbonSurface,
            titleContentColor = PureWhite,
            title = { Text("Unified SQLite Relational/Graph Schema", fontWeight = FontWeight.Bold, fontSize = 14.sp) },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    item {
                        Text(ddl, color = TelemetryEmerald, fontFamily = FontFamily.Monospace, fontSize = 9.sp, lineHeight = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        copyText(context, "OpenOBD SQLite Schema", ddl)
                        onShowMessage("Copied SQLite DDL schema.")
                        showSchemaDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF041016)),
                ) { Text("Copy DDL", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showSchemaDialog = false }) { Text("Close", color = SteelSilver) }
            },
        )
    }

    if (showAddOemDialog) {
        var oemNo by remember { mutableStateOf(partQuery) }
        var icMpn by remember { mutableStateOf(icQuery.ifBlank { "TJA1042" }) }
        var sysGrp by remember { mutableStateOf("ECU / Engine Management") }
        var oes by remember { mutableStateOf("Bosch") }
        var dtc by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddOemDialog = false },
            containerColor = CarbonSurface,
            titleContentColor = PureWhite,
            title = { Text("Add OEM Part ↔ IC Link (SQLite)", fontWeight = FontWeight.Bold, fontSize = 14.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(oemNo, { oemNo = it }, label = { Text("OEM Part No (e.g. Bosch 0281018...)", fontSize = 10.sp) }, singleLine = true, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(icMpn, { icMpn = it }, label = { Text("Internal IC MPN (e.g. TC1797, CJ125)", fontSize = 10.sp) }, singleLine = true, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(oes, { oes = it }, label = { Text("OES Supplier (Bosch / Denso / Keihin)", fontSize = 10.sp) }, singleLine = true, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(sysGrp, { sysGrp = it }, label = { Text("System Group", fontSize = 10.sp) }, singleLine = true, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(dtc, { dtc = it }, label = { Text("DTC Code (optional, e.g. P0135)", fontSize = 10.sp) }, singleLine = true, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(notes, { notes = it }, label = { Text("Pinout / Repair Note", fontSize = 10.sp) }, singleLine = true, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddUserOemLink(oemNo, sysGrp, oes, icMpn, dtc, notes)
                        showAddOemDialog = false
                    },
                    enabled = oemNo.isNotBlank() && icMpn.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF041016)),
                ) { Text("Save to DB", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showAddOemDialog = false }) { Text("Cancel", color = SteelSilver) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GraphTab(
    uiState: StackUiState,
    onOpenCharmForTwin: (IndianGlobalTwin) -> Unit,
    onOpenCharm: () -> Unit,
    onOpenVpicGuides: () -> Unit,
    onOpenOpendbc: () -> Unit,
    onOpenObdb: () -> Unit,
    onOpenAllLibsHub: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onPullOvcsDbc: () -> Unit,
    onOpenVault: () -> Unit,
    onSelectPriority: (com.example.openobd.domain.stack.SystemPriority) -> Unit,
    onSyncDb: () -> Unit,
    onExportDb: () -> Unit,
    onShowSchema: () -> Unit,
    onCopyJson: () -> Unit,
    onJumpTab: (StackTab) -> Unit,
) {
    val trace = uiState.trace
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (trace == null) {
            item {
                StackCard("Federated Stack Loading…") {
                    Text("Building 4-layer graph across manuals, CAN/OBD, OEM parts, PCB ICs, and PubChem materials.", color = GunmetalMuted, fontSize = 11.sp)
                }
            }
            return@LazyColumn
        }

        item {
            StackCard("Master Vehicle & Twin Key") {
                Text(trace.vehicleLabel, color = PureWhite, fontWeight = FontWeight.Black, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (trace.liveBus.isSimulator) StackPill("SIM", AmberWarning)
                    else if (trace.liveBus.isLiveConnected) StackPill("LIVE", TelemetryEmerald)
                    else StackPill("OFFLINE", SteelSilver)
                    if (trace.normalizedVin.isNotBlank()) StackPill("VIN ${trace.normalizedVin.take(10)}…", OfficialCyan)
                    trace.matchedTwin?.let { twin ->
                        StackPill("TWIN: ${twin.globalTwinMake} ${twin.globalTwinModel}", TelemetryEmerald)
                    }
                }
                trace.matchedTwin?.let { twin ->
                    Text(twin.architectureNotes, color = SteelSilver, fontSize = 10.sp)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onShowSchema,
                        colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("stack_schema_btn"),
                    ) { Text("SQLite DDL Schema", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(onClick = onCopyJson, border = BorderStroke(1.dp, TelemetryEmerald), shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy Graph JSON", color = TelemetryEmerald, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { onJumpTab(StackTab.TWINS) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                        Text("Browse Twins", color = PureWhite, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onOpenVault, border = BorderStroke(1.dp, AmberWarning), shape = RoundedCornerShape(8.dp)) {
                        Text("Asset Vault", color = AmberWarning, fontSize = 10.sp)
                    }
                }
            }
        }

        item {
            StackCard("System Priority & Offline SQLite DB") {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.example.openobd.domain.stack.SystemPriority.entries.forEach { pri ->
                        FilterChip(
                            selected = uiState.selectedPriority == pri,
                            onClick = { onSelectPriority(pri) },
                            label = { Text(pri.label, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.2f),
                                selectedLabelColor = OfficialCyan,
                                containerColor = ElevatedPanel,
                                labelColor = PureWhite,
                            ),
                        )
                    }
                }
                uiState.dbSummary?.let { db ->
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StackPill("${db.totalRows} ROWS", TelemetryEmerald)
                        StackPill(com.example.openobd.domain.vault.OfflineAssetVaultHelper.formatBytes(db.dbSizeBytes), OfficialCyan)
                        StackPill("Twins ${db.vehicleTwins}", SteelSilver)
                        StackPill("OEM ${db.oemParts}", SteelSilver)
                        StackPill("IC ${db.icComponents}", SteelSilver)
                        StackPill("Links ${db.partIcLinks}", SteelSilver)
                        StackPill("Manuals ${db.manualSources}", SteelSilver)
                        StackPill("Bus ${db.busSignalMaps}", SteelSilver)
                        StackPill("Mats ${db.materialSpecs}", SteelSilver)
                        StackPill("DTC ${db.dtcGraphEdges}", SteelSilver)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onSyncDb,
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF041016)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("stack_sync_db_btn"),
                    ) { Text("Sync SQLite DB", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(onClick = onExportDb, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                        Text("Export .db", color = OfficialCyan, fontSize = 10.sp)
                    }
                }
            }
        }

        if (uiState.collisions.isNotEmpty()) {
            item {
                StackCard("Collision & Mismatch Audit (${uiState.collisions.size})") {
                    uiState.collisions.forEach { f ->
                        val col = when (f.severity) {
                            com.example.openobd.domain.stack.StackCollisionSeverity.CRITICAL -> CrimsonRedline
                            com.example.openobd.domain.stack.StackCollisionSeverity.WARN -> AmberWarning
                            com.example.openobd.domain.stack.StackCollisionSeverity.INFO -> OfficialCyan
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StackPill(f.severity.label, col)
                                Text(f.title, color = PureWhite, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            }
                            Text(f.detail, color = SteelSilver, fontSize = 9.sp)
                            Text("Action: ${f.resolution}", color = GunmetalMuted, fontSize = 9.sp)
                        }
                    }
                }
            }
        }

        item {
            StackCard("Layer 1 · Factory Wiring & Workshop Manuals") {
                Text(trace.layer1ManualsSummary, color = SteelSilver, fontSize = 11.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = {
                            val twin = trace.matchedTwin
                            if (twin != null) onOpenCharmForTwin(twin) else onOpenCharm()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = Color(0xFF141004)),
                        shape = RoundedCornerShape(8.dp),
                    ) { Text(if (trace.matchedTwin != null) "CHARM Twin (${trace.matchedTwin.globalTwinMake})" else "Open CHARM", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(onClick = { onOpenExternalUrl(trace.externalLinks.cardiagnTwinUrl) }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                        Text("CardiagN (2014+)", color = OfficialCyan, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onOpenVpicGuides, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                        Text("vPIC & iFixit", color = PureWhite, fontSize = 10.sp)
                    }
                }
            }
        }

        item {
            StackCard("Layer 2 · Electrical Bus & Signal Decoding (CAN/OBD)") {
                Text(trace.layer2BusSummary, color = SteelSilver, fontSize = 11.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onOpenOpendbc, border = BorderStroke(1.dp, TelemetryEmerald), shape = RoundedCornerShape(8.dp)) {
                        Text("opendbc (${trace.liveBus.opendbcMatchedCount})", color = TelemetryEmerald, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onOpenObdb, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                        Text("OBDb (${trace.liveBus.obdbRepoCount})", color = OfficialCyan, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onOpenAllLibsHub, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                        Text("ALL-18 Hub", color = PureWhite, fontSize = 10.sp)
                    }
                    Button(
                        onClick = onPullOvcsDbc,
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF041016)),
                        shape = RoundedCornerShape(8.dp),
                    ) { Text("Pull OVCS iBooster DBC", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(onClick = { onOpenExternalUrl(trace.externalLinks.ovcsDbcUrl) }, border = BorderStroke(1.dp, HairlineDivider), shape = RoundedCornerShape(8.dp)) {
                        Text("OVCS DBC (MIT)", color = SteelSilver, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { onOpenExternalUrl(trace.externalLinks.bogGyverOpendbcUrl) }, border = BorderStroke(1.dp, HairlineDivider), shape = RoundedCornerShape(8.dp)) {
                        Text("BogGyver DBC", color = SteelSilver, fontSize = 10.sp)
                    }
                }
            }
        }

        item {
            StackCard("Layer 3 · Indian OEM Parts & OES Suppliers (boodmo)") {
                Text(trace.layer3PartsSummary, color = SteelSilver, fontSize = 11.sp)
                Text(
                    "Compliance: boodmo catalogs are copyrighted — opens your visible browser (never scraped or bundled).",
                    color = GunmetalMuted,
                    fontSize = 9.sp,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onOpenExternalUrl(trace.externalLinks.boodmoSearchUrl) },
                        colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)),
                        shape = RoundedCornerShape(8.dp),
                    ) { Text("Search boodmo", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(onClick = { onOpenExternalUrl(trace.externalLinks.boodmoVinUrl) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                        Text("boodmo VIN", color = PureWhite, fontSize = 10.sp)
                    }
                }
                trace.oesBySystem.entries.forEach { (sys, suppliers) ->
                    Text("$sys: ${suppliers.joinToString(", ")}", color = GunmetalMuted, fontSize = 10.sp)
                }
            }
        }

        item {
            StackCard("Layer 4 · Internal PCB ICs, Sensors & Fluid Materials") {
                Text(trace.layer4ElectronicsSummary, color = SteelSilver, fontSize = 11.sp)
                if (trace.dtcToIcChains.isNotEmpty()) {
                    Text("ACTIVE DTC → WIRING → OEM → PCB IC CHAINS", color = AmberWarning, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    trace.dtcToIcChains.forEach { chain ->
                        Text("• $chain", color = PureWhite, fontSize = 10.sp)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onJumpTab(StackTab.ICS) }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                        Text("IC Datasheets & APIs", color = OfficialCyan, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { onJumpTab(StackTab.MATERIALS) }, border = BorderStroke(1.dp, TelemetryEmerald), shape = RoundedCornerShape(8.dp)) {
                        Text("PubChem Fluids (Free)", color = TelemetryEmerald, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TwinsTab(
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenCharmForTwin: (IndianGlobalTwin) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
) {
    val twins = remember(query) {
        val q = query.trim().lowercase(java.util.Locale.US)
        if (q.isEmpty()) FederatedStackEngine.INDIAN_GLOBAL_TWINS
        else FederatedStackEngine.INDIAN_GLOBAL_TWINS.filter { t ->
            "${t.indianMake} ${t.indianModels.joinToString(" ")} ${t.engineCodes.joinToString(" ")} ${t.chassisHints.joinToString(" ")} ${t.globalTwinMake} ${t.globalTwinModel}"
                .lowercase(java.util.Locale.US)
                .contains(q)
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search Swift, K12M, D13A, mHawk, Revotron, Kappa, i-DTEC...", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("stack_twins_search"),
            )
        }
        items(twins, key = { it.id }) { t ->
            StackCard("${t.indianMake} ↔ ${t.globalTwinMake} ${t.globalTwinModel}") {
                Text("Models: ${t.indianModels.joinToString(", ")}", color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text("Engines: ${t.engineCodes.joinToString(", ")} · Chassis: ${t.chassisHints.joinToString(", ")}", color = OfficialCyan, fontSize = 10.sp)
                Text("ECUs: ${t.ecuFamilies.joinToString(", ")} · OES: ${t.oesSuppliers.joinToString(", ")}", color = SteelSilver, fontSize = 10.sp)
                Text(t.architectureNotes, color = GunmetalMuted, fontSize = 10.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onOpenCharmForTwin(t) },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = Color(0xFF141004)),
                        shape = RoundedCornerShape(8.dp),
                    ) { Text("Open CHARM (${t.globalTwinMake})", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = {
                            val links = FederatedStackEngine.buildExternalLinks("${t.indianMake} ${t.indianModels.firstOrNull().orEmpty()}", twin = t)
                            onOpenExternalUrl(links.boodmoSearchUrl)
                        },
                        border = BorderStroke(1.dp, OfficialCyan),
                        shape = RoundedCornerShape(8.dp),
                    ) { Text("boodmo Parts", color = OfficialCyan, fontSize = 10.sp) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IcsAndPartsTab(
    uiState: StackUiState,
    partQuery: String,
    onPartQueryChange: (String) -> Unit,
    icQuery: String,
    onIcQueryChange: (String) -> Unit,
    nexarConfigured: Boolean,
    digikeyConfigured: Boolean,
    onLookupNexar: () -> Unit,
    onLookupDigiKey: () -> Unit,
    onOpenKeysDialog: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onDownloadDatasheetPdf: (String, String) -> Unit,
    onOpenVault: () -> Unit,
    onOpenAddOemDialog: () -> Unit,
    onCopy: (String, String) -> Unit,
) {
    val activeDtcs = uiState.trace?.liveBus?.activeDtcs.orEmpty()
    val filteredIcs = remember(icQuery, activeDtcs) {
        FederatedStackEngine.findRelatedIcs(activeDtcs, icQuery)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            StackCard("OEM Part / PCB IC Lookup") {
                OutlinedTextField(
                    value = partQuery,
                    onValueChange = onPartQueryChange,
                    label = { Text("OEM Part No (e.g. Bosch 0281... / 33920-69L00)", fontSize = 10.sp) },
                    singleLine = true,
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = icQuery,
                    onValueChange = onIcQueryChange,
                    label = { Text("PCB IC / Sensor (e.g. TJA1042, L9958, CJ125, TC1797)", fontSize = 10.sp) },
                    singleLine = true,
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                val links = remember(partQuery, icQuery, uiState.trace?.vehicleLabel) {
                    FederatedStackEngine.buildExternalLinks(
                        vehicleLabel = uiState.trace?.vehicleLabel.orEmpty(),
                        twin = uiState.trace?.matchedTwin,
                        partNumber = partQuery,
                        icPartNumber = icQuery.ifBlank { filteredIcs.firstOrNull()?.partNumber ?: "TJA1042" },
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onLookupNexar,
                        enabled = !uiState.isLoadingPartApi,
                        colors = ButtonDefaults.buttonColors(containerColor = if (nexarConfigured) TelemetryEmerald else ElevatedPanel, contentColor = if (nexarConfigured) Color(0xFF041016) else PureWhite),
                        shape = RoundedCornerShape(8.dp),
                    ) { Text(if (nexarConfigured) "Nexar Live" else "Nexar (Set Key)", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = onLookupDigiKey,
                        enabled = !uiState.isLoadingPartApi,
                        colors = ButtonDefaults.buttonColors(containerColor = if (digikeyConfigured) OfficialCyan else ElevatedPanel, contentColor = if (digikeyConfigured) Color(0xFF041016) else PureWhite),
                        shape = RoundedCornerShape(8.dp),
                    ) { Text(if (digikeyConfigured) "DigiKey Live" else "DigiKey (Set Key)", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(onClick = { onOpenExternalUrl(links.allDataSheetUrl) }, border = BorderStroke(1.dp, AmberWarning), shape = RoundedCornerShape(8.dp)) {
                        Text("AllDataSheet", color = AmberWarning, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { onOpenExternalUrl(links.samacSysUrl) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                        Text("SamacSys PCB", color = PureWhite, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { onOpenExternalUrl(links.boodmoSearchUrl) }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                        Text("boodmo OEM", color = OfficialCyan, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onOpenKeysDialog, border = BorderStroke(1.dp, HairlineDivider), shape = RoundedCornerShape(8.dp)) {
                        Text("API Keys", color = SteelSilver, fontSize = 10.sp)
                    }
                    Button(
                        onClick = onOpenAddOemDialog,
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF041016)),
                        shape = RoundedCornerShape(8.dp),
                    ) { Text("+ Link OEM↔IC", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                }
                if (uiState.partApiStatus.isNotBlank()) {
                    Text(uiState.partApiStatus, color = AmberWarning, fontSize = 10.sp)
                }
            }
        }

        if (uiState.partQuotes.isNotEmpty()) {
            item { Text("LIVE API RESULTS (${uiState.partQuotes.size})", color = TelemetryEmerald, fontWeight = FontWeight.Bold, fontSize = 10.sp) }
            items(uiState.partQuotes, key = { "${it.source}_${it.mpn}" }) { q ->
                StackCard("${q.mpn} · ${q.manufacturer}") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StackPill(q.source, TelemetryEmerald)
                        if (q.lifecycleStatus.isNotBlank()) StackPill(q.lifecycleStatus, OfficialCyan)
                        if (q.rohsStatus.isNotBlank()) StackPill(q.rohsStatus, AmberWarning)
                    }
                    Text(q.description, color = PureWhite, fontSize = 11.sp)
                    q.keySpecs.forEach { sp -> Text("• $sp", color = SteelSilver, fontSize = 10.sp) }
                    if (q.datasheetUrl.isNotBlank()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { onDownloadDatasheetPdf(q.datasheetUrl, "${q.mpn} Datasheet") },
                                colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF041016)),
                                shape = RoundedCornerShape(8.dp),
                            ) { Text("Download & View PDF", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                            OutlinedButton(onClick = { onOpenExternalUrl(q.datasheetUrl) }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open Web", color = OfficialCyan, fontSize = 10.sp)
                            }
                            OutlinedButton(onClick = onOpenVault, border = BorderStroke(1.dp, AmberWarning), shape = RoundedCornerShape(8.dp)) {
                                Text("Vault", color = AmberWarning, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        if (uiState.oemPartRows.isNotEmpty()) {
            item {
                Text(
                    "SQLITE OEM PART ↔ INTERNAL IC LINKS (${uiState.oemPartRows.size} · ${uiState.selectedPriority.label})",
                    color = TelemetryEmerald,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                )
            }
            items(uiState.oemPartRows.take(12), key = { "oem_${it.oemPartNo}" }) { row ->
                StackCard(row.oemPartNo) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StackPill(row.systemGroup, OfficialCyan)
                        StackPill(row.oesSupplier, AmberWarning)
                    }
                    Text("Internal ICs: ${row.linkedIcMpns.joinToString(", ")}", color = TelemetryEmerald, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    if (row.notes.isNotBlank()) Text(row.notes, color = GunmetalMuted, fontSize = 9.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = { onOpenExternalUrl(row.boodmoUrl) }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                            Text("boodmo", color = OfficialCyan, fontSize = 10.sp)
                        }
                        row.linkedIcMpns.firstOrNull()?.let { firstIc ->
                            OutlinedButton(onClick = {
                                onIcQueryChange(firstIc)
                                onCopy("MPN", firstIc)
                            }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                                Text("Focus $firstIc", color = PureWhite, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                "REFERENCE AUTOMOTIVE ICs (${filteredIcs.size} / ${FederatedStackEngine.AUTOMOTIVE_IC_SPECS.size}) — VERIFY OFFICIAL PDF",
                color = OfficialCyan,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
            )
        }
        items(filteredIcs, key = { it.partNumber }) { ic ->
            StackCard("${ic.partNumber} · ${ic.manufacturer}") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StackPill(ic.category, OfficialCyan)
                    StackPill(ic.packageType, SteelSilver)
                    StackPill(ic.supplyVoltage, TelemetryEmerald)
                }
                Text("Pinout: ${ic.pinoutSummary}", color = PureWhite, fontSize = 10.sp)
                Text("Systems: ${ic.typicalSystems.joinToString(", ")}", color = SteelSilver, fontSize = 10.sp)
                Text("DTC links: ${ic.dtcPrefixes.joinToString(", ")} · ${ic.complianceNote}", color = GunmetalMuted, fontSize = 9.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        val u = FederatedStackEngine.buildExternalLinks("", icPartNumber = ic.partNumber).allDataSheetUrl
                        onOpenExternalUrl(u)
                    }, border = BorderStroke(1.dp, AmberWarning), shape = RoundedCornerShape(8.dp)) {
                        Text("AllDataSheet", color = AmberWarning, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = {
                        val u = FederatedStackEngine.buildExternalLinks("", icPartNumber = ic.partNumber).samacSysUrl
                        onOpenExternalUrl(u)
                    }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                        Text("SamacSys", color = PureWhite, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = {
                        onIcQueryChange(ic.partNumber)
                        onCopy("MPN", ic.partNumber)
                    }, border = BorderStroke(1.dp, HairlineDivider), shape = RoundedCornerShape(8.dp)) {
                        Text("Select / Copy", color = SteelSilver, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialsTab(
    uiState: StackUiState,
    matQuery: String,
    onMatQueryChange: (String) -> Unit,
    onFetchMaterial: (String, Boolean) -> Unit,
    onClearCache: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onOpenImageInVault: (String, String) -> Unit,
    onOpenVault: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            StackCard("PubChem PUG REST (Free · No API Key)") {
                Text(
                    "Official US NIH/NCBI REST API for coolant, refrigerant, brake fluid, AdBlue/DEF, fuel & wiring-insulation specs + GHS hazards. Cached offline.",
                    color = GunmetalMuted,
                    fontSize = 10.sp,
                )
                OutlinedTextField(
                    value = matQuery,
                    onValueChange = onMatQueryChange,
                    label = { Text("Compound / Chemical Name", fontSize = 10.sp) },
                    singleLine = true,
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("stack_material_input"),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onFetchMaterial(matQuery, false) },
                        enabled = !uiState.isLoadingMaterial,
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF041016)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("stack_pubchem_fetch_btn"),
                    ) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Fetch PubChem", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            val u = FederatedStackEngine.buildExternalLinks("", materialName = matQuery).matWebUrl
                            onOpenExternalUrl(u)
                        },
                        border = BorderStroke(1.dp, OfficialCyan),
                        shape = RoundedCornerShape(8.dp),
                    ) { Text("MatWeb Polymers/Alloys", color = OfficialCyan, fontSize = 10.sp) }
                    if (uiState.cachedMaterials.isNotEmpty()) {
                        OutlinedButton(onClick = onClearCache, border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.6f)), shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = CrimsonRedline, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear (${uiState.cachedMaterials.size})", color = CrimsonRedline, fontSize = 10.sp)
                        }
                    }
                }
                uiState.error?.let { err ->
                    Text(err, color = CrimsonRedline, fontSize = 10.sp)
                }
                Text("QUICK AUTOMOTIVE PRESETS", color = OfficialCyan, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FederatedStackEngine.MATERIAL_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = matQuery.equals(preset.pubChemName, ignoreCase = true),
                            onClick = {
                                onMatQueryChange(preset.pubChemName)
                                onFetchMaterial(preset.pubChemName, false)
                            },
                            label = { Text(preset.label, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TelemetryEmerald.copy(alpha = 0.2f),
                                selectedLabelColor = TelemetryEmerald,
                                containerColor = ElevatedPanel,
                                labelColor = PureWhite,
                            ),
                        )
                    }
                }
            }
        }

        uiState.materialResult?.let { m ->
            item {
                StackCard("${m.title} (${m.molecularFormula})") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StackPill(if (m.isFromCache) "OFFLINE CACHED" else "LIVE PUBCHEM", if (m.isFromCache) AmberWarning else TelemetryEmerald)
                        StackPill("CID ${m.cid}", OfficialCyan)
                        StackPill("MW ${m.molecularWeight} g/mol", SteelSilver)
                        if (m.xLogP.isNotBlank()) StackPill("XLogP ${m.xLogP}", SteelSilver)
                    }
                    if (m.localImagePath.isNotBlank()) {
                        val imgFile = remember(m.localImagePath) { java.io.File(m.localImagePath) }
                        com.example.openobd.ui.vault.InlineCachedImageCard(
                            title = "${m.title} 2D Structure (PubChem PNG · Offline Cached)",
                            file = imgFile,
                            onOpenFullscreen = { onOpenImageInVault(m.localImagePath, "${m.title} (${m.molecularFormula})") },
                        )
                    }
                    if (m.iupacName.isNotBlank()) Text("IUPAC: ${m.iupacName}", color = PureWhite, fontSize = 11.sp)
                    if (m.safetySummary.isNotBlank()) {
                        Text("GHS / Safety Summary: ${m.safetySummary}", color = AmberWarning, fontSize = 10.sp)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onOpenExternalUrl(m.pubChemUrl) }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open Full PubChem MSDS", color = OfficialCyan, fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = onOpenVault, border = BorderStroke(1.dp, AmberWarning), shape = RoundedCornerShape(8.dp)) {
                            Text("Open Asset Vault", color = AmberWarning, fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        if (uiState.cachedMaterials.isNotEmpty()) {
            item { Text("CACHED MATERIALS (${uiState.cachedMaterials.size})", color = AmberWarning, fontWeight = FontWeight.Bold, fontSize = 10.sp) }
            items(uiState.cachedMaterials.take(10), key = { "pc_${it.cid}" }) { cm ->
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth().clickable {
                        onMatQueryChange(cm.queryName)
                        onFetchMaterial(cm.queryName, false)
                    },
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${cm.title} (${cm.molecularFormula})", color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("CID ${cm.cid} · MW ${cm.molecularWeight} g/mol", color = GunmetalMuted, fontSize = 9.sp)
                        }
                        StackPill("CACHED", AmberWarning)
                    }
                }
            }
        }
    }
}

@Composable
private fun StackCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            content()
        }
    }
}

@Composable
private fun StackPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = OfficialCyan,
    unfocusedBorderColor = HairlineDivider,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    cursorColor = OfficialCyan,
)

private fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}
