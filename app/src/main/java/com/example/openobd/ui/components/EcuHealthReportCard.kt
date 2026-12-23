package com.example.openobd.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.example.openobd.domain.obd.ActionPriority
import com.example.openobd.domain.obd.EcuHealthDimension
import com.example.openobd.domain.obd.EcuHealthReport
import com.example.openobd.domain.obd.HealthDimensionStatus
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
fun EcuHealthReportCard(
    report: EcuHealthReport,
    onAskAiForPlan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gradeColor = when (report.grade) {
        "A" -> TelemetryEmerald
        "B" -> OfficialCyan
        "C" -> AmberWarning
        else -> CrimsonRedline
    }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, gradeColor.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ecu_health_report_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header + Overall Grade Score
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
                    Icon(
                        imageVector = Icons.Filled.HealthAndSafety,
                        contentDescription = null,
                        tint = gradeColor,
                        modifier = Modifier.size(22.dp),
                    )
                    Column {
                        Text(
                            text = "ECU HEALTH & RELIABILITY",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        Text(
                            text = report.reliabilityLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = gradeColor,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(gradeColor.copy(alpha = 0.16f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${report.overallScore} · ${report.grade}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = gradeColor,
                    )
                }
            }

            Text(
                text = report.summary,
                style = MaterialTheme.typography.bodySmall,
                color = SteelSilver,
            )

            // ECU Type, Vendor Family, and Regional Compliance
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("ECU TYPE & ARCHITECTURE", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        StatusPill(label = report.vendorHint.confidenceLabel, color = OfficialCyan, dot = false)
                    }
                    Text(
                        text = report.ecuType.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = report.ecuType.architectureSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    HorizontalDivider(color = HairlineDivider, modifier = Modifier.padding(vertical = 2.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SUPPLIER FAMILY", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalMuted)
                            Text(report.vendorHint.vendorName, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = OfficialCyan)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("COMPLIANCE", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalMuted)
                            Text(report.complianceLabel, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        }
                    }
                }
            }

            // Measured Bus Reliability Telemetry Strip
            val m = report.metrics
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianBlack)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BusMetricCell("AVG RTT", if (m.avgLatencyMs > 0) "${m.avgLatencyMs} ms" else "--", OfficialCyan)
                BusMetricCell("JITTER", if (m.probeTotalCount > 0) "${m.jitterMs} ms" else "--", SteelSilver)
                BusMetricCell("STABILITY", if (m.probeTotalCount > 0) "${m.responseConsistencyPct}%" else "--", if (m.responseConsistencyPct >= 95) TelemetryEmerald else AmberWarning)
                BusMetricCell(
                    "V-SWING",
                    m.voltageDeltaV?.let { String.format(Locale.US, "%.2f V", it) } ?: "--",
                    if ((m.voltageDeltaV ?: 0.0) <= 0.4) TelemetryEmerald else AmberWarning,
                )
            }

            // 5 Sub-Score Reliability Breakdown Bars
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                report.dimensions.forEach { dim ->
                    HealthDimensionRow(dim)
                }
            }

            // Actionable Playbook Based on ECU Type & Measured Health
            if (report.recommendedActions.isNotEmpty()) {
                HorizontalDivider(color = HairlineDivider)
                Text(
                    text = "WHAT TO CHECK / DO NEXT",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    report.recommendedActions.forEach { action ->
                        val (accent, icon) = when (action.priority) {
                            ActionPriority.HIGH -> CrimsonRedline to Icons.Filled.Warning
                            ActionPriority.MEDIUM -> AmberWarning to Icons.Filled.CheckCircle
                            ActionPriority.LOW -> OfficialCyan to Icons.Filled.Info
                        }
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = action.title,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = PureWhite,
                                            modifier = Modifier.weight(1f),
                                        )
                                        StatusPill(label = action.priority.label, color = accent, dot = false)
                                    }
                                    Text(
                                        text = action.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SteelSilver,
                                    )
                                    action.commandHint?.let { hint ->
                                        Text(
                                            text = "Check via Terminal: $hint",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                            ),
                                            color = OfficialCyan,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onAskAiForPlan,
                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ecu_health_ask_ai_button"),
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Ask AI Mechanic for Full ECU Action Plan", color = AmberWarning)
            }
        }
    }
}

@Composable
private fun HealthDimensionRow(dim: EcuHealthDimension) {
    val color = when (dim.status) {
        HealthDimensionStatus.OPTIMAL -> TelemetryEmerald
        HealthDimensionStatus.GOOD -> OfficialCyan
        HealthDimensionStatus.WARNING -> AmberWarning
        HealthDimensionStatus.CRITICAL -> CrimsonRedline
    }
    val fraction = if (dim.maxScore <= 0) 0f else (dim.score.toFloat() / dim.maxScore.toFloat()).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(dim.name, style = MaterialTheme.typography.labelMedium, color = PureWhite)
            Text(
                text = "${dim.score}/${dim.maxScore}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = color,
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            color = color,
            trackColor = HairlineDivider,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp)),
        )
        Text(dim.evidence, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalMuted)
    }
}

@Composable
private fun BusMetricCell(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold), color = GunmetalMuted)
        Text(value, style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold), color = color)
    }
}
