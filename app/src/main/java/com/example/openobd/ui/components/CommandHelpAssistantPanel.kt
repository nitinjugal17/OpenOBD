package com.example.openobd.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.obd.CommandCategory
import com.example.openobd.domain.obd.CommandRiskLevel
import com.example.openobd.domain.obd.ObdCommandCatalog
import com.example.openobd.domain.obd.ObdCommandSpec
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

/**
 * Contextual ELM327 / OBD-II / UDS Command Help Assistant panel.
 * Automatically suggests relative commands based on the terminal input string,
 * while also letting users search by keyword (e.g., "coolant", "vin", "flash", "reset").
 */
@Composable
fun CommandHelpAssistantPanel(
    terminalInputQuery: String,
    isConnected: Boolean,
    onInsertCommand: (String) -> Unit,
    onQuickRunCommand: (String) -> Unit,
    onAskAiAboutCommand: (ObdCommandSpec) -> Unit,
    modifier: Modifier = Modifier,
) {
    var localSearch by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<CommandCategory?>(null) }

    val effectiveQuery = localSearch.ifBlank { terminalInputQuery }
    val matchingCommands = remember(effectiveQuery, selectedCategory) {
        ObdCommandCatalog.searchCommands(effectiveQuery, selectedCategory)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("command_help_assistant_panel"),
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.42f)),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MenuBook,
                        contentDescription = null,
                        tint = OfficialCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text(
                            text = "COMMAND HELP ASSISTANT",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        Text(
                            text = if (effectiveQuery.isNotBlank()) {
                                "Showing ${matchingCommands.size} matches for \"$effectiveQuery\""
                            } else {
                                "${matchingCommands.size} AT, OBD-II & UDS commands"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (effectiveQuery.isNotBlank()) OfficialCyan else GunmetalMuted,
                        )
                    }
                }
                StatusPill(label = "OFFLINE", color = TelemetryEmerald, dot = false)
            }

            OutlinedTextField(
                value = localSearch,
                onValueChange = { localSearch = it },
                singleLine = true,
                placeholder = { Text("Search e.g. coolant, vin, seed, 010C, flash…", color = GunmetalDim) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = GunmetalMuted, modifier = Modifier.size(18.dp)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OfficialCyan,
                    unfocusedBorderColor = HairlineDivider,
                    focusedTextColor = PureWhite,
                    unfocusedTextColor = PureWhite,
                    cursorColor = OfficialCyan,
                    focusedContainerColor = ObsidianBlack,
                    unfocusedContainerColor = ObsidianBlack,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("command_help_search_input"),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All", style = MaterialTheme.typography.labelSmall) },
                    colors = helpChipColors(),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedCategory == null,
                        borderColor = HairlineDivider,
                        selectedBorderColor = OfficialCyan,
                    ),
                )
                CommandCategory.entries.forEach { cat ->
                    val selected = selectedCategory == cat
                    FilterChip(
                        selected = selected,
                        onClick = { selectedCategory = if (selected) null else cat },
                        label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) },
                        colors = helpChipColors(),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = HairlineDivider,
                            selectedBorderColor = OfficialCyan,
                        ),
                    )
                }
            }

            if (matchingCommands.isEmpty()) {
                Text(
                    text = "No commands match \"$effectiveQuery\". Clear search or browse AT / Live PIDs / UDS Flash.",
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(matchingCommands, key = { "${it.category.name}_${it.command}" }) { spec ->
                        CommandHelpItemCard(
                            spec = spec,
                            isConnected = isConnected,
                            onInsert = { onInsertCommand(spec.command) },
                            onRun = { onQuickRunCommand(spec.command) },
                            onAskAi = { onAskAiAboutCommand(spec) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandHelpItemCard(
    spec: ObdCommandSpec,
    isConnected: Boolean,
    onInsert: () -> Unit,
    onRun: () -> Unit,
    onAskAi: () -> Unit,
) {
    val riskColor = riskColorFor(spec.risk)
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = spec.command,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = OfficialCyan,
                        modifier = Modifier
                            .background(ObsidianBlack, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Text(
                        text = spec.title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                }
                StatusPill(label = spec.risk.badge, color = riskColor, dot = false)
            }
            Text(
                text = spec.description,
                style = MaterialTheme.typography.bodySmall,
                color = SteelSilver,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "RX: ${spec.expectedResponse}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                    ),
                    color = GunmetalMuted,
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onInsert,
                        modifier = Modifier.testTag("help_insert_${spec.command}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentPasteGo,
                            contentDescription = "Insert ${spec.command} into terminal",
                            tint = OfficialCyan,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (spec.canQuickRun && isConnected) {
                        IconButton(
                            onClick = onRun,
                            modifier = Modifier.testTag("help_run_${spec.command}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Run ${spec.command} now",
                                tint = TelemetryEmerald,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onAskAi,
                        modifier = Modifier.testTag("help_ai_${spec.command}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Ask AI about ${spec.command}",
                            tint = AmberWarning,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

fun riskColorFor(risk: CommandRiskLevel): Color = when (risk) {
    CommandRiskLevel.SAFE_READ -> TelemetryEmerald
    CommandRiskLevel.CONFIG -> OfficialCyan
    CommandRiskLevel.WRITE_CAUTION -> AmberWarning
    CommandRiskLevel.FLASH_CRITICAL -> CrimsonRedline
}

@Composable
private fun helpChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
    selectedLabelColor = OfficialCyan,
    containerColor = ObsidianBlack,
    labelColor = SteelSilver,
)
