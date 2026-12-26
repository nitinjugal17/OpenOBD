package com.example.openobd.ui.wiring

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.wiring.CircuitFaultCheck
import com.example.openobd.domain.wiring.ContinuityTestScenario
import com.example.openobd.domain.wiring.DmmCheckStep
import com.example.openobd.domain.wiring.OpenDiagramSource
import com.example.openobd.domain.wiring.WiringCheckReport
import com.example.openobd.domain.wiring.WiringCircuitTag
import com.example.openobd.domain.wiring.WiringDiagramItem
import com.example.openobd.domain.wiring.WiringSearchResult
import com.example.openobd.domain.wiring.WiringUiState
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
import com.example.ui.theme.TelemetryEmerald
import java.util.UUID

private data class ViewerPayload(
    val title: String,
    val imageModel: String,
    val subtitle: String?,
    val sourceUrl: String?,
)

@Composable
fun WiringDiagramsScreen(
    report: WiringCheckReport,
    uiState: WiringUiState,
    vehicleTitle: String,
    snapshot: VehicleHealthSnapshot? = null,
    isConnected: Boolean = false,
    dtcs: List<DtcRecord> = emptyList(),
    onSearchDiagrams: (String) -> Unit,
    onSaveSearchResult: (WiringSearchResult, WiringCircuitTag) -> Unit,
    onImportLocalImages: (List<Uri>, WiringCircuitTag) -> Unit,
    onRemoveDiagram: (String) -> Unit,
    onSaveDmmValue: (String, Double?) -> Unit,
    onSelectContinuityScenario: (ContinuityTestScenario) -> Unit = {},
    onSaveContinuityStep: (String, Double?) -> Unit = { _, _ -> },
    onSaveContinuityBranch: (String, Double?) -> Unit = { _, _ -> },
    onResetContinuityScenario: (ContinuityTestScenario) -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedPin by remember { mutableIntStateOf(16) }
    var selectedNodeId by remember { mutableStateOf("dlc") }
    var queryDraft by remember(report.suggestedSearchQuery) {
        mutableStateOf(uiState.searchQuery.ifBlank { report.suggestedSearchQuery })
    }
    var selectedTagForImport by remember { mutableStateOf(WiringCircuitTag.DLC) }
    var activeViewer by remember { mutableStateOf<ViewerPayload?>(null) }

    BackHandler {
        if (activeViewer != null) {
            activeViewer = null
        } else {
            onClose()
        }
    }

    // Zero-permission Android Photo Picker (Play Policy compliant — no READ_MEDIA_IMAGES)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12),
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportLocalImages(uris, selectedTagForImport)
        }
    }

    val openUrl: (String) -> Unit = { url ->
        if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                context.startActivity(intent)
            }
        }
    }

    // Auto-run one real Wikimedia Commons search when user opens Library tab first time
    LaunchedEffect(selectedTab) {
        if (selectedTab == 3 && uiState.searchResults.isEmpty() && !uiState.isSearching && uiState.searchError == null) {
            onSearchDiagrams(queryDraft)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("wiring_diagrams_screen"),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CarbonSurface)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("wiring_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to dashboard",
                        tint = PureWhite,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "WIRING CHECK & DIAGRAMS",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$vehicleTitle · ${report.activeProtocolLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    color = wireStatusColor(report.overallStatus).copy(alpha = 0.2f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.padding(end = 10.dp),
                ) {
                    Text(
                        text = if (report.healthScore > 0) "${report.healthScore}%" else wireStatusLabel(report.overallStatus),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = wireStatusColor(report.overallStatus),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            val tabs = listOf("CHECK", "TEST", "PINOUT", "LIBRARY", "COLLAGE (${uiState.savedDiagrams.size})")
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = CarbonSurface,
                contentColor = OfficialCyan,
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        modifier = Modifier.testTag("wiring_tab_$idx"),
                    )
                }
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isWideTablet = maxWidth >= 760.dp
                when (selectedTab) {
                    0 -> WiringCheckTab(
                        report = report,
                        onSaveDmmValue = onSaveDmmValue,
                        onJumpToPin = { pin ->
                            selectedPin = pin
                            selectedTab = 2
                        },
                        onSearchCircuit = { q ->
                            queryDraft = q
                            onSearchDiagrams(q)
                            selectedTab = 3
                        },
                        onLaunchGuidedTest = { scenario ->
                            onSelectContinuityScenario(scenario)
                            selectedTab = 1
                        },
                    )
                    1 -> GuidedContinuityTab(
                        continuityState = uiState.continuity,
                        snapshot = snapshot,
                        isConnected = isConnected,
                        dtcs = dtcs,
                        vehicleTitle = vehicleTitle,
                        isWideTablet = isWideTablet,
                        onSelectScenario = onSelectContinuityScenario,
                        onSaveStepReading = onSaveContinuityStep,
                        onSaveBranchReading = onSaveContinuityBranch,
                        onResetScenario = onResetContinuityScenario,
                        onShareReport = { reportText ->
                            runCatching {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Continuity Test Report")
                                    putExtra(Intent.EXTRA_TEXT, reportText)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share continuity report"))
                            }
                        },
                    )
                    2 -> WiringPinoutTab(
                        report = report,
                        isWideTablet = isWideTablet,
                        selectedPinNumber = selectedPin,
                        selectedNodeId = selectedNodeId,
                        onSelectPin = { selectedPin = it },
                        onSelectNode = { selectedNodeId = it },
                    )
                    3 -> WiringLibraryTab(
                        queryDraft = queryDraft,
                        onQueryChange = { queryDraft = it },
                        uiState = uiState,
                        openSources = report.openSourceLinks,
                        savedUrls = uiState.savedDiagrams.map { it.uriOrUrl }.toSet(),
                        onSearch = { onSearchDiagrams(queryDraft) },
                        onSaveResult = { res -> onSaveSearchResult(res, selectedTagForImport) },
                        onPreview = { res ->
                            activeViewer = ViewerPayload(
                                title = res.title,
                                imageModel = res.imageUrl,
                                subtitle = "${res.license} · ${res.author}",
                                sourceUrl = res.sourcePageUrl,
                            )
                        },
                        onOpenUrl = openUrl,
                        isWideTablet = isWideTablet,
                    )
                    else -> WiringCollageTab(
                        diagrams = uiState.savedDiagrams,
                        selectedTag = selectedTagForImport,
                        onSelectTag = { selectedTagForImport = it },
                        onPickPhotos = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onOpenLibrary = { selectedTab = 3 },
                        onRemove = onRemoveDiagram,
                        onPreview = { item ->
                            activeViewer = ViewerPayload(
                                title = item.title,
                                imageModel = item.uriOrUrl,
                                subtitle = listOfNotNull(item.circuitTag.label, item.license, item.sourceName).joinToString(" · "),
                                sourceUrl = if (item.isRemote) item.uriOrUrl else null,
                            )
                        },
                        isWideTablet = isWideTablet,
                    )
                }
            }
        }

        activeViewer?.let { viewer ->
            FullscreenDiagramViewer(
                title = viewer.title,
                imageModel = viewer.imageModel,
                subtitle = viewer.subtitle,
                sourceUrl = viewer.sourceUrl,
                onOpenInBrowser = openUrl,
                onClose = { activeViewer = null },
            )
        }
    }
}

@Composable
private fun WiringCheckTab(
    report: WiringCheckReport,
    onSaveDmmValue: (String, Double?) -> Unit,
    onJumpToPin: (Int) -> Unit,
    onSearchCircuit: (String) -> Unit,
    onLaunchGuidedTest: (ContinuityTestScenario) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            val statusColor = wireStatusColor(report.overallStatus)
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, statusColor.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Cable,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(28.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = report.summaryHeadline,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        Text(
                            text = "Real-time check from live OBD voltage, RPM, protocol & DTCs",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = { onLaunchGuidedTest(ContinuityTestScenario.SENSOR_REF_5V) },
                colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("wiring_launch_guided_continuity_button"),
            ) {
                Icon(Icons.Filled.Cable, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Start Guided 5V Ref & Continuity Test",
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        items(report.circuitChecks, key = { it.id }) { check ->
            CircuitCheckCard(
                check = check,
                onInspectPin = { check.relatedPins.firstOrNull()?.let(onJumpToPin) },
                onFindDiagram = { onSearchCircuit("${check.circuitTag.label} wiring diagram") },
                onRunGuidedTest = when (check.id) {
                    "sensor_ref_5v" -> ({ onLaunchGuidedTest(ContinuityTestScenario.SENSOR_REF_5V) })
                    "ground_bus" -> ({ onLaunchGuidedTest(ContinuityTestScenario.SENSOR_GROUND_RETURN) })
                    "power_bplus", "charging_loop" -> ({ onLaunchGuidedTest(ContinuityTestScenario.POWER_FEED_DROP) })
                    "can_hs_bus" -> ({ onLaunchGuidedTest(ContinuityTestScenario.CAN_CONTINUITY) })
                    else -> null
                },
            )
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "MULTIMETER (DMM) CONTINUITY & VOLTAGE LOG",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = OfficialCyan,
            )
            Text(
                text = "Enter actual readings to pin-color your DLC schematic accurately",
                style = MaterialTheme.typography.labelSmall,
                color = GunmetalMuted,
            )
        }

        items(report.dmmSteps, key = { it.id }) { step ->
            DmmStepCard(step = step, onSave = { onSaveDmmValue(step.id, it) })
        }
    }
}

@Composable
private fun CircuitCheckCard(
    check: CircuitFaultCheck,
    onInspectPin: () -> Unit,
    onFindDiagram: () -> Unit,
    onRunGuidedTest: (() -> Unit)? = null,
) {
    val accent = wireStatusColor(check.status)
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().testTag("wiring_check_${check.id}"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = check.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = wireStatusLabel(check.status),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                    color = accent,
                )
            }
            Text(
                text = "Measured: ${check.measuredText}  ·  Spec: ${check.expectedText}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = OfficialCyan,
            )
            Text(
                text = check.diagnosisHint,
                style = MaterialTheme.typography.bodySmall,
                color = GunmetalMuted,
            )
            if (check.relatedDtcs.isNotEmpty()) {
                Text(
                    text = "DTCs: ${check.relatedDtcs.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = AmberWarning,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                if (onRunGuidedTest != null) {
                    OutlinedButton(
                        onClick = onRunGuidedTest,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Guided Test", fontSize = 11.sp, color = OfficialCyan, fontWeight = FontWeight.Bold)
                    }
                }
                if (check.relatedPins.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onInspectPin,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Pins ${check.relatedPins.joinToString("/")}", fontSize = 11.sp)
                    }
                }
                OutlinedButton(
                    onClick = onFindDiagram,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Find Diagram", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun DmmStepCard(
    step: DmmCheckStep,
    onSave: (Double?) -> Unit,
) {
    var draft by remember(step.measuredValue) {
        mutableStateOf(step.measuredValue?.toString().orEmpty())
    }
    val status = step.evaluate()
    val accent = wireStatusColor(status)

    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().testTag("wiring_dmm_${step.id}"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(step.title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Text("${step.probePoints} · ${step.modeLabel} · ${step.keyHint}", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                }
                Text(
                    text = wireStatusLabel(status),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                    color = accent,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Value (${step.unit})") },
                    placeholder = { Text("${step.minPass}–${step.maxPass}") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OfficialCyan,
                        unfocusedBorderColor = HairlineDivider,
                        focusedTextColor = PureWhite,
                        unfocusedTextColor = PureWhite,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { onSave(draft.trim().toDoubleOrNull()) },
                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun WiringPinoutTab(
    report: WiringCheckReport,
    isWideTablet: Boolean,
    selectedPinNumber: Int,
    selectedNodeId: String,
    onSelectPin: (Int) -> Unit,
    onSelectNode: (String) -> Unit,
) {
    val activePin = report.pinStates.firstOrNull { it.definition.number == selectedPinNumber } ?: report.pinStates.first()
    val activeNode = report.topologyNodes.firstOrNull { it.id == selectedNodeId } ?: report.topologyNodes.first()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (isWideTablet) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ObdDlcPinoutCard(
                        pinStates = report.pinStates,
                        selectedPinNumber = selectedPinNumber,
                        onSelectPin = onSelectPin,
                        modifier = Modifier.weight(1f),
                    )
                    VehicleBusTopologyCard(
                        nodes = report.topologyNodes,
                        selectedNodeId = selectedNodeId,
                        onSelectNode = onSelectNode,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            item {
                ObdDlcPinoutCard(
                    pinStates = report.pinStates,
                    selectedPinNumber = selectedPinNumber,
                    onSelectPin = onSelectPin,
                )
            }
            item {
                VehicleBusTopologyCard(
                    nodes = report.topologyNodes,
                    selectedNodeId = selectedNodeId,
                    onSelectNode = onSelectNode,
                )
            }
        }

        // Selected pin detail card
        item {
            val pinColor = wireStatusColor(activePin.status)
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, pinColor.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth().testTag("wiring_pin_detail_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "PIN ${activePin.definition.number} — ${activePin.definition.signalName}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                            color = PureWhite,
                            modifier = Modifier.weight(1f),
                        )
                        Text(wireStatusLabel(activePin.status), color = pinColor, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    }
                    Text("Wire color: ${activePin.definition.typicalWireColor} · Protocol: ${activePin.definition.protocolGroup}", style = MaterialTheme.typography.labelSmall, color = OfficialCyan)
                    Text("Expected: ${activePin.definition.expectedSpec}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = AmberWarning)
                    Text("Live: ${activePin.liveNote}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Text(activePin.definition.description, style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                    if (activePin.relatedDtcs.isNotEmpty()) {
                        Text("Related DTCs: ${activePin.relatedDtcs.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = CrimsonRedline)
                    }
                }
            }
        }

        // Selected topology node detail card
        item {
            val nodeColor = wireStatusColor(activeNode.status)
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, nodeColor.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().testTag("wiring_node_detail_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${activeNode.label} (${activeNode.shortTag}) · ${activeNode.protocolLabel}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text("Status: ${wireStatusLabel(activeNode.status)} — ${activeNode.summary}", style = MaterialTheme.typography.bodySmall, color = nodeColor)
                    if (activeNode.relatedDtcs.isNotEmpty()) {
                        Text("Flagged DTCs: ${activeNode.relatedDtcs.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = CrimsonRedline)
                    }
                }
            }
        }
    }
}

@Composable
private fun WiringLibraryTab(
    queryDraft: String,
    onQueryChange: (String) -> Unit,
    uiState: WiringUiState,
    openSources: List<OpenDiagramSource>,
    savedUrls: Set<String>,
    onSearch: () -> Unit,
    onSaveResult: (WiringSearchResult) -> Unit,
    onPreview: (WiringSearchResult) -> Unit,
    onOpenUrl: (String) -> Unit,
    isWideTablet: Boolean,
) {
    val quickQueries = listOf(
        "OBD2 pinout",
        "CAN bus schematic",
        "Alternator wiring diagram",
        "Car fuse box diagram",
        "Relay wiring diagram",
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                text = "OPEN-SOURCE DIAGRAM SEARCH (WIKIMEDIA COMMONS)",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = OfficialCyan,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = queryDraft,
                    onValueChange = onQueryChange,
                    label = { Text("Search schematics / pinouts") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OfficialCyan,
                        unfocusedBorderColor = HairlineDivider,
                        focusedTextColor = PureWhite,
                        unfocusedTextColor = PureWhite,
                    ),
                    modifier = Modifier.weight(1f).testTag("wiring_search_input"),
                )
                Button(
                    onClick = onSearch,
                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                    modifier = Modifier.heightIn(min = 52.dp).testTag("wiring_search_button"),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = "Search diagrams")
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                quickQueries.forEach { preset ->
                    FilterChip(
                        selected = queryDraft.equals(preset, ignoreCase = true),
                        onClick = {
                            onQueryChange(preset)
                            onSearch()
                        },
                        label = { Text(preset, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OfficialCyan.copy(alpha = 0.25f),
                            selectedLabelColor = PureWhite,
                            containerColor = CarbonSurface,
                            labelColor = GunmetalMuted,
                        ),
                    )
                }
            }
        }

        if (uiState.isSearching) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = OfficialCyan)
                }
            }
        } else if (uiState.searchError != null) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Live search offline: ${uiState.searchError}. Use the verified open-source databases below or import photos in Collage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberWarning,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        if (uiState.searchResults.isNotEmpty()) {
            val cols = if (isWideTablet) 3 else 2
            val rows = uiState.searchResults.chunked(cols)
            items(rows.indices.toList()) { rowIdx ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rows[rowIdx].forEach { res ->
                        val isSaved = res.imageUrl in savedUrls
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (isSaved) TelemetryEmerald.copy(alpha = 0.6f) else HairlineDivider),
                            modifier = Modifier.weight(1f).clickable { onPreview(res) },
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                AsyncImage(
                                    model = res.thumbnailUrl,
                                    contentDescription = res.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(PureWhite.copy(alpha = 0.92f)),
                                )
                                Text(res.title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(res.license, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalDim, maxLines = 1)
                                OutlinedButton(
                                    onClick = { onSaveResult(res) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isSaved) Icons.Filled.CheckCircle else Icons.Filled.BookmarkAdd,
                                        contentDescription = null,
                                        tint = if (isSaved) TelemetryEmerald else OfficialCyan,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isSaved) "Saved" else "Collate", fontSize = 11.sp, color = if (isSaved) TelemetryEmerald else PureWhite)
                                }
                            }
                        }
                    }
                    repeat(cols - rows[rowIdx].size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "VERIFIED OPEN-SOURCE & OEM DIAGRAM DATABASES",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = OfficialCyan,
            )
        }

        items(openSources, key = { it.id }) { src ->
            Surface(
                onClick = { onOpenUrl(src.url) },
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth().testTag("wiring_source_${src.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.LibraryBooks, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(src.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        Text(src.subtitle, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                    }
                    Surface(color = OfficialCyan.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                        Text(src.badge, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = OfficialCyan, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                    }
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = "Open ${src.name}", tint = GunmetalMuted)
                }
            }
        }
    }
}

@Composable
private fun WiringCollageTab(
    diagrams: List<WiringDiagramItem>,
    selectedTag: WiringCircuitTag,
    onSelectTag: (WiringCircuitTag) -> Unit,
    onPickPhotos: () -> Unit,
    onOpenLibrary: () -> Unit,
    onRemove: (String) -> Unit,
    onPreview: (WiringDiagramItem) -> Unit,
    isWideTablet: Boolean,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Tag for newly added diagrams:", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                WiringCircuitTag.entries.forEach { tag ->
                    FilterChip(
                        selected = selectedTag == tag,
                        onClick = { onSelectTag(tag) },
                        label = { Text(tag.label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OfficialCyan.copy(alpha = 0.25f),
                            selectedLabelColor = PureWhite,
                            containerColor = CarbonSurface,
                            labelColor = GunmetalMuted,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPickPhotos,
                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wiring_pick_images_button"),
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Photos / Diagrams", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onOpenLibrary,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open DB", maxLines = 1)
                }
            }
        }

        if (diagrams.isEmpty()) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = GunmetalMuted, modifier = Modifier.size(36.dp))
                        Text("Your Diagram Collage Board is empty", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                        Text(
                            "Save open-source diagrams from Library or attach screenshots/manual photos using the zero-permission Photo Picker.",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }
                }
            }
        } else {
            val cols = if (isWideTablet) 3 else 2
            val rows = diagrams.chunked(cols)
            items(rows.indices.toList()) { rowIdx ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rows[rowIdx].forEach { item ->
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            modifier = Modifier.weight(1f).clickable { onPreview(item) },
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                AsyncImage(
                                    model = item.thumbnailUrl ?: item.uriOrUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(PureWhite.copy(alpha = 0.9f)),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = item.circuitTag.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                        color = OfficialCyan,
                                        maxLines = 1,
                                    )
                                    IconButton(
                                        onClick = { onRemove(item.id) },
                                        modifier = Modifier.testTag("wiring_remove_${item.id}"),
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove diagram", tint = GunmetalMuted, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Text(item.title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(item.sourceName, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalDim, maxLines = 1)
                            }
                        }
                    }
                    repeat(cols - rows[rowIdx].size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
