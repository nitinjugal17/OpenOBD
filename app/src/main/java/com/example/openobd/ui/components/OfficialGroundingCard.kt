package com.example.openobd.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.ai.OfficialVerificationReport
import com.example.openobd.domain.ai.OfficialVerificationState
import com.example.openobd.domain.ai.VerificationVerdict
import com.example.openobd.domain.manual.OfficialWebCitation
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfficialGroundingCard(
    tagKey: String,
    title: String,
    description: String,
    buttonLabel: String,
    state: OfficialVerificationState,
    activeBackend: ActiveAiBackend,
    onVerify: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onShareReport: (OfficialVerificationReport) -> Unit,
    onCopiedFeedback: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val normalizedTag = tagKey.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
    val borderColor = when (state) {
        is OfficialVerificationState.Success -> when (state.report.verdict) {
            VerificationVerdict.VERIFIED_OFFICIAL -> TelemetryEmerald.copy(alpha = 0.72f)
            VerificationVerdict.WEB_VERIFIED -> OfficialCyan.copy(alpha = 0.65f)
            VerificationVerdict.UNVERIFIED -> AmberWarning.copy(alpha = 0.65f)
        }
        is OfficialVerificationState.SetupRequired -> AmberWarning.copy(alpha = 0.65f)
        is OfficialVerificationState.Error -> CrimsonRedline.copy(alpha = 0.6f)
        else -> TelemetryEmerald.copy(alpha = 0.35f)
    }

    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("grounding_card_$normalizedTag"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (state) {
                is OfficialVerificationState.Idle -> {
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
                                imageVector = Icons.Filled.GppGood,
                                contentDescription = null,
                                tint = TelemetryEmerald,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = TelemetryEmerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val readyForGrounding = activeBackend == ActiveAiBackend.CLOUD_GEMINI
                        GroundingPill(
                            text = if (readyForGrounding) "Google Search" else "Needs Gemini",
                            accent = if (readyForGrounding) OfficialCyan else AmberWarning,
                        )
                    }
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    OutlinedButton(
                        onClick = onVerify,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.72f)),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("grounding_verify_button_$normalizedTag"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = null,
                            tint = TelemetryEmerald,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = buttonLabel,
                            color = TelemetryEmerald,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                is OfficialVerificationState.Loading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = null,
                            tint = OfficialCyan,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = state.statusText.ifBlank { "Verifying against official portals…" },
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = PureWhite,
                        )
                    }
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = TelemetryEmerald,
                        trackColor = HairlineDivider,
                    )
                }

                is OfficialVerificationState.Success -> {
                    val report = state.report
                    val verdictAccent = when (report.verdict) {
                        VerificationVerdict.VERIFIED_OFFICIAL -> TelemetryEmerald
                        VerificationVerdict.WEB_VERIFIED -> OfficialCyan
                        VerificationVerdict.UNVERIFIED -> AmberWarning
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = if (report.verdict == VerificationVerdict.UNVERIFIED) Icons.Filled.Warning else Icons.Filled.Verified,
                                contentDescription = null,
                                tint = verdictAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            GroundingPill(report.verdict.label.uppercase(), verdictAccent)
                            if (report.officialPortalCount > 0) {
                                GroundingPill("${report.officialPortalCount} Official", OfficialCyan)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onVerify,
                                modifier = Modifier.testTag("grounding_refresh_$normalizedTag"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Re-verify with Google Search",
                                    tint = SteelSilver,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { onShareReport(report) },
                                modifier = Modifier.testTag("grounding_share_$normalizedTag"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "Share verification report",
                                    tint = OfficialCyan,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    Text(
                        text = report.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite,
                    )

                    if (report.verifiedSpecs.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "VERIFIED SPECIFICATIONS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = OfficialCyan,
                            )
                            report.verifiedSpecs.forEach { spec ->
                                Surface(
                                    color = ObsidianBlack.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, HairlineDivider),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            text = spec.label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = SteelSilver,
                                            modifier = Modifier.weight(0.45f).padding(end = 8.dp),
                                        )
                                        Text(
                                            text = spec.value,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            color = PureWhite,
                                            modifier = Modifier.weight(0.55f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (report.tsbsAndRecalls.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "TSBS & RECALL CHECK",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = AmberWarning,
                            )
                            report.tsbsAndRecalls.forEach { note ->
                                Text(
                                    text = "• $note",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureWhite,
                                )
                            }
                        }
                    }

                    if (report.citations.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "CLICKABLE CITATION LINKS (${report.citations.size})",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = TelemetryEmerald,
                            )
                            report.citations.forEachIndexed { idx, citation ->
                                OfficialCitationLinkCard(
                                    citation = citation,
                                    testTag = "grounding_citation_${normalizedTag}_$idx",
                                    onOpenUrl = onOpenUrl,
                                    onCopyUrl = {
                                        clipboard.setText(AnnotatedString(citation.url))
                                        onCopiedFeedback("Copied source link")
                                    },
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "No clickable web citations returned by Search grounding for this query.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning,
                        )
                    }

                    if (report.searchQueriesUsed.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "GOOGLE SEARCH QUERIES",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp,
                                ),
                                color = GunmetalMuted,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                report.searchQueriesUsed.forEach { q ->
                                    GroundingPill(q, GunmetalMuted)
                                }
                            }
                        }
                    }
                }

                is OfficialVerificationState.SetupRequired -> {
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
                    Button(
                        onClick = onOpenSettings,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberWarning,
                            contentColor = ObsidianBlack,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("grounding_open_settings_$normalizedTag"),
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open AI Settings", fontWeight = FontWeight.Bold)
                    }
                }

                is OfficialVerificationState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonRedline,
                    )
                    OutlinedButton(
                        onClick = onVerify,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("grounding_retry_$normalizedTag"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry Verification", color = PureWhite)
                    }
                }
            }
        }
    }
}

@Composable
fun OfficialCitationLinkCard(
    citation: OfficialWebCitation,
    onOpenUrl: (String) -> Unit,
    onCopyUrl: (() -> Unit)? = null,
    testTag: String = "official_citation_link",
    modifier: Modifier = Modifier,
) {
    val accent = if (citation.isOfficialPortal) TelemetryEmerald else OfficialCyan
    val container = if (citation.isOfficialPortal) EmeraldContainer.copy(alpha = 0.45f) else CyanContainer.copy(alpha = 0.45f)
    val badgeText = when {
        citation.portalType.isNotBlank() -> citation.portalType
        citation.isOfficialPortal -> "OFFICIAL"
        else -> "WEB"
    }

    Surface(
        onClick = { onOpenUrl(citation.url) },
        color = container,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = if (onCopyUrl != null) 2.dp else 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (citation.isOfficialPortal) Icons.Filled.Verified else Icons.Filled.OpenInNew,
                contentDescription = if (citation.isOfficialPortal) "Official portal link" else "Open web source",
                tint = accent,
                modifier = Modifier.size(16.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GroundingPill(badgeText, accent)
                    if (citation.domain.isNotBlank()) {
                        Text(
                            text = citation.domain,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = SteelSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
                Text(
                    text = citation.title,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = PureWhite,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (citation.snippet.isNotBlank()) {
                    Text(
                        text = citation.snippet,
                        style = MaterialTheme.typography.labelSmall,
                        color = SteelSilver,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onCopyUrl != null) {
                IconButton(onClick = onCopyUrl) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy citation URL",
                        tint = SteelSilver,
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Filled.OpenInNew,
                    contentDescription = "Open link",
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun GroundingPill(text: String, accent: Color) {
    Surface(
        color = accent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
