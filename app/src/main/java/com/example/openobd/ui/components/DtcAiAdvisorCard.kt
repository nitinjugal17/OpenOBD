package com.example.openobd.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.ai.DtcAiAdvisorState
import com.example.openobd.domain.ai.DtcUrgencyLevel
import com.example.ui.theme.AmberWarning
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
fun DtcAiAdvisorCard(
    code: String,
    state: DtcAiAdvisorState,
    activeBackend: ActiveAiBackend,
    onRequestAdvice: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = when (state) {
        is DtcAiAdvisorState.Success -> OfficialCyan.copy(alpha = 0.65f)
        is DtcAiAdvisorState.SetupRequired -> AmberWarning.copy(alpha = 0.65f)
        is DtcAiAdvisorState.Error -> CrimsonRedline.copy(alpha = 0.6f)
        else -> OfficialCyan.copy(alpha = 0.38f)
    }

    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("dtc_ai_advisor_card_${code.lowercase()}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (state) {
                is DtcAiAdvisorState.Idle -> {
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
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = OfficialCyan,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "GEMINI REPAIR & COST GUIDE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = OfficialCyan,
                            )
                        }
                        AdvisorPill(
                            text = if (activeBackend == ActiveAiBackend.UNAVAILABLE) "Setup Key" else activeBackend.badgeLabel,
                            accent = if (activeBackend == ActiveAiBackend.UNAVAILABLE) AmberWarning else TelemetryEmerald,
                        )
                    }
                    Text(
                        text = "Get a plain-English explanation, step-by-step fix ideas, and estimated DIY vs. shop repair costs tailored to your vehicle.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    Button(
                        onClick = onRequestAdvice,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OfficialCyan,
                            contentColor = ObsidianBlack,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dtc_ai_fetch_${code.lowercase()}"),
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Explain Fix & Estimate Costs", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                is DtcAiAdvisorState.Loading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = OfficialCyan,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = state.statusText.ifBlank { "Analyzing $code…" },
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = PureWhite,
                        )
                    }
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = OfficialCyan,
                        trackColor = HairlineDivider,
                    )
                }

                is DtcAiAdvisorState.Success -> {
                    val advice = state.advice
                    val urgencyColor = when (advice.urgencyLevel) {
                        DtcUrgencyLevel.URGENT -> CrimsonRedline
                        DtcUrgencyLevel.MODERATE -> AmberWarning
                        DtcUrgencyLevel.LOW -> TelemetryEmerald
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            AdvisorPill(advice.backend.badgeLabel, OfficialCyan)
                            AdvisorPill(advice.urgencyLabel, urgencyColor)
                        }
                        IconButton(
                            onClick = onRequestAdvice,
                            modifier = Modifier.testTag("dtc_ai_refresh_${code.lowercase()}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh AI estimate",
                                tint = SteelSilver,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Text(
                        text = advice.plainEnglishSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite,
                    )

                    // Cost Estimate Comparison Tiles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CostEstimateTile(
                            label = "DIY PARTS",
                            rangeText = advice.costEstimate.formatDiyRange(),
                            subtext = "Parts only",
                            accent = TelemetryEmerald,
                            modifier = Modifier.weight(1f),
                        )
                        CostEstimateTile(
                            label = "SHOP EST.",
                            rangeText = advice.costEstimate.formatShopRange(),
                            subtext = advice.costEstimate.laborHours,
                            accent = AmberWarning,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (advice.costEstimate.partsBreakdown.isNotBlank()) {
                        Text(
                            text = "Typical parts: ${advice.costEstimate.partsBreakdown}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SteelSilver,
                        )
                    }

                    if (advice.repairSuggestions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "PLAIN-ENGLISH REPAIR SUGGESTIONS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = OfficialCyan,
                            )
                            advice.repairSuggestions.forEachIndexed { idx, step ->
                                Text(
                                    text = "${idx + 1}. $step",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureWhite,
                                )
                            }
                        }
                    }

                    if (advice.diyTip.isNotBlank()) {
                        Surface(
                            color = TelemetryEmerald.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Build,
                                    contentDescription = null,
                                    tint = TelemetryEmerald,
                                    modifier = Modifier.size(16.dp).padding(top = 2.dp),
                                )
                                Text(
                                    text = "DIY tip: ${advice.diyTip}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureWhite,
                                )
                            }
                        }
                    }

                    Text(
                        text = advice.disclaimer,
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                }

                is DtcAiAdvisorState.SetupRequired -> {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = AmberWarning,
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    OutlinedButton(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dtc_ai_open_settings_${code.lowercase()}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            tint = AmberWarning,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Open AI Settings", color = AmberWarning, fontWeight = FontWeight.Bold)
                    }
                }

                is DtcAiAdvisorState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonRedline,
                    )
                    OutlinedButton(
                        onClick = onRequestAdvice,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dtc_ai_retry_${code.lowercase()}"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry", color = PureWhite)
                    }
                }
            }
        }
    }
}

@Composable
private fun CostEstimateTile(
    label: String,
    rangeText: String,
    subtext: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = accent.copy(alpha = 0.1f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.AttachMoney,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    ),
                    color = accent,
                )
            }
            Text(
                text = rangeText,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                ),
                color = PureWhite,
                maxLines = 1,
            )
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall,
                color = GunmetalMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AdvisorPill(text: String, accent: Color) {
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
