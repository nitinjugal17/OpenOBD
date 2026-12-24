package com.example.openobd.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.openobd.domain.ai.PartCondition
import com.example.openobd.domain.ai.PartIdentificationResult
import com.example.openobd.domain.ai.ReplacementPartSuggestion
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

@Composable
fun PartScanResultCard(
    result: PartIdentificationResult,
    backend: ActiveAiBackend,
    manualCount: Int,
    onCopyText: (String, String) -> Unit,
    onOpenSearchUrl: (ReplacementPartSuggestion) -> Unit,
    onOpenFullManualGuide: () -> Unit,
    onShareReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val condColor = when (result.condition) {
        PartCondition.CRITICAL_REPLACE -> CrimsonRedline
        PartCondition.WORN_SERVICE -> AmberWarning
        PartCondition.SUSPECT_CHECK -> OfficialCyan
        PartCondition.NORMAL -> TelemetryEmerald
    }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, condColor.copy(alpha = 0.65f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("part_scan_result_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Badges row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PartMiniBadge(backend.badgeLabel, OfficialCyan)
                PartMiniBadge(result.condition.label.uppercase(), condColor)
                PartMiniBadge("${result.confidence} conf.", SteelSilver)
            }

            // Identified Component Name + Subsystem
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = result.partName,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                )
                Text(
                    text = result.subsystem,
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                )
            }

            // Stamped Part Number + Estimated Cost strip
            if (result.partNumberMarking.isNotBlank() || result.estimatedPartCostUsd.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (result.partNumberMarking.isNotBlank()) {
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1.2f),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "STAMPED PART #",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.5.sp),
                                        color = OfficialCyan,
                                    )
                                    Text(
                                        text = result.partNumberMarking,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = PureWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { onCopyText(result.partNumberMarking, "Copied part # ${result.partNumberMarking}") },
                                    modifier = Modifier.testTag("copy_stamped_part_number"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Copy stamped part number",
                                        tint = OfficialCyan,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (result.estimatedPartCostUsd.isNotBlank()) {
                        Surface(
                            color = TelemetryEmerald.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Icon(Icons.Filled.AttachMoney, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(13.dp))
                                    Text(
                                        text = "EST. PART",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.5.sp),
                                        color = TelemetryEmerald,
                                    )
                                }
                                Text(
                                    text = result.estimatedPartCostUsd,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                    color = PureWhite,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Visible Damage Assessment
            if (result.visibleDamage.isNotBlank() || result.damageDetails.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = condColor, modifier = Modifier.size(16.dp))
                        Text(
                            text = "DAMAGE & CONDITION",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                            ),
                            color = condColor,
                        )
                    }
                    if (result.visibleDamage.isNotBlank()) {
                        Text(
                            text = result.visibleDamage,
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite,
                        )
                    }
                    result.damageDetails.forEach { bullet ->
                        Text(
                            text = "• $bullet",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSilver,
                        )
                    }
                }
            }

            if (result.likelyCauses.isNotBlank()) {
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(Icons.Filled.Build, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                        Text(
                            text = "Likely cause: ${result.likelyCauses}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSilver,
                        )
                    }
                }
            }

            // Suggested Replacement Part Numbers
            if (result.suggestedReplacements.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(HairlineDivider),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Verified, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(16.dp))
                        Text(
                            text = "SUGGESTED REPLACEMENT PART NUMBERS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                            ),
                            color = TelemetryEmerald,
                        )
                    }
                    result.suggestedReplacements.forEachIndexed { idx, suggestion ->
                        ReplacementPartRow(
                            suggestion = suggestion,
                            testTagSuffix = idx.toString(),
                            onCopy = {
                                val text = "${suggestion.brand} ${suggestion.partNumber}".trim()
                                onCopyText(text, "Copied $text")
                            },
                            onSearchOnline = { onOpenSearchUrl(suggestion) },
                        )
                    }
                    Text(
                        text = result.fitmentNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onShareReport,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag("part_scan_share_button"),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share", color = PureWhite, maxLines = 1)
                }
                Button(
                    onClick = onOpenFullManualGuide,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonRedline,
                        contentColor = PureWhite,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("part_scan_manual_guide_button"),
                ) {
                    Icon(
                        imageVector = if (manualCount > 0) Icons.AutoMirrored.Filled.MenuBook else Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (manualCount > 0) "Match Repair Manual" else "Full Repair Guide",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReplacementPartRow(
    suggestion: ReplacementPartSuggestion,
    testTagSuffix: String,
    onCopy: () -> Unit,
    onSearchOnline: () -> Unit,
) {
    val badgeColor = when {
        suggestion.type.equals("Stamped", ignoreCase = true) -> OfficialCyan
        suggestion.type.equals("OEM", ignoreCase = true) -> TelemetryEmerald
        else -> AmberWarning
    }

    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("replacement_part_row_$testTagSuffix"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PartMiniBadge(suggestion.type.uppercase(), badgeColor)
                    Text(
                        text = suggestion.brand,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = SteelSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = suggestion.partNumber,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (suggestion.notes.isNotBlank()) {
                    Text(
                        text = suggestion.notes,
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier.testTag("copy_replacement_part_$testTagSuffix"),
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "Copy ${suggestion.partNumber}",
                    tint = SteelSilver,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onSearchOnline,
                modifier = Modifier.testTag("search_replacement_part_$testTagSuffix"),
            ) {
                Icon(
                    imageVector = Icons.Filled.OpenInNew,
                    contentDescription = "Search ${suggestion.partNumber} online",
                    tint = OfficialCyan,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun PartMiniBadge(text: String, accent: Color) {
    Surface(
        color = accent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
