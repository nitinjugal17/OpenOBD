package com.example.openobd.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.export.SessionExportFormat
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald

@Composable
fun ExportSessionDialog(
    sampleCount: Int,
    dtcCount: Int,
    anomalyCount: Int,
    unitSystem: UnitSystem,
    onExportFile: (SessionExportFormat) -> Unit,
    onSharePlainText: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        titleContentColor = PureWhite,
        textContentColor = SteelSilver,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Export Session Log",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                )
                Text(
                    text = "Share live telemetry & DTC logs with no storage permission needed",
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Included data summary strip
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        SummaryStat("Samples", "$sampleCount", OfficialCyan)
                        SummaryStat("DTCs", "$dtcCount", if (dtcCount > 0) CrimsonRedline else TelemetryEmerald)
                        SummaryStat("Alerts", "$anomalyCount", if (anomalyCount > 0) CrimsonRedline else GunmetalMuted)
                        SummaryStat("Units", if (unitSystem == UnitSystem.METRIC) "Metric" else "Imperial", SteelSilver)
                    }
                }

                ExportOptionRow(
                    icon = Icons.Filled.DataObject,
                    title = SessionExportFormat.JSON.label,
                    subtitle = SessionExportFormat.JSON.subtitle,
                    badge = ".JSON",
                    accent = OfficialCyan,
                    testTag = "export_session_json_button",
                    onClick = {
                        onDismiss()
                        onExportFile(SessionExportFormat.JSON)
                    },
                )
                ExportOptionRow(
                    icon = Icons.Filled.TableChart,
                    title = SessionExportFormat.CSV.label,
                    subtitle = SessionExportFormat.CSV.subtitle,
                    badge = ".CSV",
                    accent = TelemetryEmerald,
                    testTag = "export_session_csv_button",
                    onClick = {
                        onDismiss()
                        onExportFile(SessionExportFormat.CSV)
                    },
                )
                ExportOptionRow(
                    icon = Icons.Filled.Description,
                    title = "Text Diagnostic Report",
                    subtitle = "Human-readable summary for mechanics or messages",
                    badge = "TXT",
                    accent = SteelSilver,
                    testTag = "export_session_text_button",
                    onClick = {
                        onDismiss()
                        onSharePlainText()
                    },
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("export_session_cancel_button"),
            ) {
                Text("Close", color = GunmetalMuted)
            }
        },
    )
}

@Composable
private fun SummaryStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalMuted)
        Text(value, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = color)
    }
}

@Composable
private fun ExportOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = ElevatedPanel,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = GunmetalMuted,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(label = badge, color = accent, dot = false)
        }
    }
}
