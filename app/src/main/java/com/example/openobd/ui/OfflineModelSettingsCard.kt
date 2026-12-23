package com.example.openobd.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.openobd.data.settings.UserSettings
import com.example.openobd.domain.ai.DeviceAiCapabilities
import com.example.openobd.domain.ai.DeviceAiHardwareProbe
import com.example.openobd.domain.ai.DeviceAiTier
import com.example.openobd.domain.ai.LocalEnginePhase
import com.example.openobd.domain.ai.LocalLlmBackend
import com.example.openobd.domain.ai.LocalModelRuntimeStatus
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
import java.util.Locale

@Composable
fun OfflineModelSettingsCard(
    settings: UserSettings,
    capabilities: DeviceAiCapabilities,
    runtimeStatus: LocalModelRuntimeStatus,
    modelImportStatus: String?,
    onRefreshCapabilities: () -> Unit,
    onSelectBackend: (LocalLlmBackend) -> Unit,
    onSelectMaxTokens: (Int) -> Unit,
    onImportModel: () -> Unit,
    onWarmUpModel: () -> Unit,
    onUnloadModel: () -> Unit,
    onClearModel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasModel = settings.localModelPath.isNotBlank()
    val isBusy = modelImportStatus != null ||
        runtimeStatus.phase == LocalEnginePhase.LOADING ||
        runtimeStatus.phase == LocalEnginePhase.GENERATING
    val modelSizeBytes = runtimeStatus.fileSizeBytes.takeIf { it > 0L } ?: settings.localModelSizeBytes

    val phaseColor = when (runtimeStatus.phase) {
        LocalEnginePhase.READY -> TelemetryEmerald
        LocalEnginePhase.LOADING, LocalEnginePhase.GENERATING -> AmberWarning
        LocalEnginePhase.FAILED -> CrimsonRedline
        LocalEnginePhase.UNLOADED -> GunmetalMuted
    }
    val tierColor = when (capabilities.recommendedTier) {
        DeviceAiTier.HIGH_PERF -> TelemetryEmerald
        DeviceAiTier.MID_RANGE -> OfficialCyan
        DeviceAiTier.LOW_MEM -> AmberWarning
        DeviceAiTier.INSUFFICIENT -> CrimsonRedline
    }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header row + live runtime phase pill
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
                    Icon(Icons.Filled.Memory, contentDescription = null, tint = AmberWarning)
                    Text("OFFLINE MEDIAPIPE LLM", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                }
                StatusPill(
                    label = runtimeStatus.phase.label,
                    color = phaseColor,
                    dot = runtimeStatus.phase == LocalEnginePhase.READY || runtimeStatus.phase == LocalEnginePhase.GENERATING,
                )
            }

            // Hardware Readiness Panel
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineDivider),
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "HARDWARE READINESS",
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalMuted,
                            )
                            Text(
                                text = capabilities.recommendedTier.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = tierColor,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        IconButton(
                            onClick = onRefreshCapabilities,
                            modifier = Modifier.testTag("refresh_ai_hardware_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh device hardware metrics",
                                tint = OfficialCyan,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HardwareStatCell(
                            label = "RAM FREE / TOTAL",
                            value = "${DeviceAiHardwareProbe.formatMbAsGb(capabilities.availRamMb)} / ${DeviceAiHardwareProbe.formatMbAsGb(capabilities.totalRamMb)}",
                            accent = if (capabilities.isLowRamDevice) CrimsonRedline else PureWhite,
                            modifier = Modifier.weight(1f),
                        )
                        HardwareStatCell(
                            label = "STORAGE FREE",
                            value = DeviceAiHardwareProbe.formatMbAsGb(capabilities.freeStorageMb),
                            accent = if (capabilities.freeStorageMb in 1L..1500L) AmberWarning else PureWhite,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HardwareStatCell(
                            label = "CPU / ABI",
                            value = "${capabilities.cpuCores} cores • ${capabilities.primaryAbi}",
                            accent = if (capabilities.is64Bit) PureWhite else CrimsonRedline,
                            modifier = Modifier.weight(1f),
                        )
                        HardwareStatCell(
                            label = "THERMAL",
                            value = capabilities.thermalStatusLabel,
                            accent = if (capabilities.isThermallyThrottled) AmberWarning else TelemetryEmerald,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Text(
                        text = capabilities.guidanceMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                }
            }

            // Loaded model summary + live telemetry
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = if (!hasModel) {
                        "No quantized Gemma (.bin / .task) model imported yet."
                    } else {
                        val sizeText = if (modelSizeBytes > 0L) " (${DeviceAiHardwareProbe.formatBytes(modelSizeBytes)})" else ""
                        "Model: ${settings.localModelDisplayName}$sizeText"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!hasModel) GunmetalMuted else TelemetryEmerald,
                    fontWeight = if (hasModel) FontWeight.SemiBold else FontWeight.Normal,
                )
                if (hasModel) {
                    val estRamMb = DeviceAiHardwareProbe.estimateRequiredRamMb(modelSizeBytes)
                    val metaParts = buildList {
                        add("Runtime: ${runtimeStatus.activeBackendLabel}")
                        add("Est. RAM ~${DeviceAiHardwareProbe.formatMbAsGb(estRamMb)}")
                        runtimeStatus.lastLoadTimeMs?.let { add("Load ${it} ms") }
                        runtimeStatus.lastTokensPerSec?.let {
                            add(String.format(Locale.US, "%.1f tok/s", it))
                        }
                    }
                    Text(
                        text = metaParts.joinToString("  •  "),
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                }
            }

            // Notice / Error banners
            if (runtimeStatus.usedFallbackFromGpu || !runtimeStatus.lastNotice.isNullOrBlank()) {
                Surface(
                    color = AmberWarning.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = "Runtime notice",
                            tint = AmberWarning,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = runtimeStatus.lastNotice ?: "GPU delegate unavailable; fell back cleanly to CPU.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning,
                        )
                    }
                }
            }
            if (!runtimeStatus.lastError.isNullOrBlank()) {
                Surface(
                    color = CrimsonRedline.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = runtimeStatus.lastError,
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonRedline,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                    )
                }
            }

            HorizontalDivider(color = HairlineDivider)

            // Execution backend selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "EXECUTION BACKEND (recommended: ${capabilities.recommendedBackend.shortLabel})",
                    style = MaterialTheme.typography.labelSmall,
                    color = GunmetalMuted,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LocalLlmBackend.entries.forEach { backend ->
                        val selected = settings.localModelBackend == backend
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectBackend(backend) },
                            label = { Text(backend.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmberWarning,
                                selectedLabelColor = ObsidianBlack,
                                containerColor = ElevatedPanel,
                                labelColor = SteelSilver,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("llm_backend_chip_${backend.name.lowercase(Locale.US)}"),
                        )
                    }
                }
            }

            // Context window selector (maxTokens)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "CONTEXT WINDOW • MAX TOKENS (recommended: ${capabilities.recommendedMaxTokens})",
                    style = MaterialTheme.typography.labelSmall,
                    color = GunmetalMuted,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DeviceAiHardwareProbe.SUPPORTED_MAX_TOKENS.forEach { tokens ->
                        val selected = settings.localModelMaxTokens == tokens
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectMaxTokens(tokens) },
                            label = { Text("$tokens") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan,
                                selectedLabelColor = ObsidianBlack,
                                containerColor = ElevatedPanel,
                                labelColor = SteelSilver,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("llm_max_tokens_chip_$tokens"),
                        )
                    }
                }
            }

            // Primary import & remove buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onImportModel,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = ObsidianBlack),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("import_gemma_model_button"),
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import .bin / .task", fontWeight = FontWeight.Bold)
                }
                if (hasModel) {
                    OutlinedButton(
                        onClick = onClearModel,
                        enabled = !isBusy,
                        border = BorderStroke(1.dp, HairlineDivider),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("remove_gemma_model_button"),
                    ) {
                        Text("Remove", color = GunmetalMuted)
                    }
                }
            }

            // Runtime verification / memory release buttons when model imported
            if (hasModel) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onWarmUpModel,
                        enabled = !isBusy,
                        border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("warmup_gemma_model_button"),
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = TelemetryEmerald,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Verify / Load", color = TelemetryEmerald, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onUnloadModel,
                        enabled = runtimeStatus.phase == LocalEnginePhase.READY || runtimeStatus.phase == LocalEnginePhase.FAILED,
                        border = BorderStroke(1.dp, HairlineDivider),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("unload_gemma_model_button"),
                    ) {
                        Icon(
                            Icons.Filled.CleaningServices,
                            contentDescription = null,
                            tint = SteelSilver,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Unload RAM", color = SteelSilver)
                    }
                }
            }

            AnimatedVisibility(visible = modelImportStatus != null || runtimeStatus.phase == LocalEnginePhase.LOADING) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = modelImportStatus ?: "Loading model into device memory…",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberWarning,
                    )
                    LinearProgressIndicator(
                        color = AmberWarning,
                        trackColor = HairlineDivider,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun HardwareStatCell(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
        Text(value, style = MaterialTheme.typography.bodySmall, color = accent, fontWeight = FontWeight.SemiBold)
    }
}
