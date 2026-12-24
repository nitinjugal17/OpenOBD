package com.example.openobd.ui.export

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.export.SessionExportFormat
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald

/**
 * Unified desktop track-analysis export bottom sheet for CSV/JSON export of
 * Live Dyno, Drag/Telemetry Runs, G-Force Sessions, EGT/Turbine data, and a Combined JSON Bundle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackExportSheet(
    dynoSampleCount: Int,
    dragRunCount: Int,
    gForceSampleCount: Int,
    egtSampleCount: Int,
    onExportDyno: (SessionExportFormat) -> Unit,
    onExportDragRuns: (SessionExportFormat) -> Unit,
    onExportGForce: (SessionExportFormat) -> Unit,
    onExportEgt: (SessionExportFormat) -> Unit,
    onExportCombinedBundle: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CarbonSurface,
        contentColor = PureWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "TRACK DATA EXPORT HUB",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = PureWhite,
            )
            Text(
                text = "Export CSV spreadsheets (Excel, Sheets, pandas) or structured JSON logs for desktop track analysis.",
                style = MaterialTheme.typography.bodySmall,
                color = GunmetalMuted,
            )

            Spacer(Modifier.height(4.dp))

            DatasetExportRow(
                title = "Live Dyno Session",
                subtitle = "$dynoSampleCount samples · WHP, torque, aero & MAF",
                icon = Icons.Filled.Speed,
                accent = CrimsonRedline,
                enabled = dynoSampleCount > 0,
                testTagPrefix = "export_sheet_dyno",
                onExportCsv = { onExportDyno(SessionExportFormat.CSV) },
                onExportJson = { onExportDyno(SessionExportFormat.JSON) },
            )

            DatasetExportRow(
                title = "Drag & Telemetry Runs",
                subtitle = "$dragRunCount logged runs · splits & sensor traces",
                icon = Icons.Filled.Timer,
                accent = TelemetryEmerald,
                enabled = dragRunCount > 0,
                testTagPrefix = "export_sheet_runs",
                onExportCsv = { onExportDragRuns(SessionExportFormat.CSV) },
                onExportJson = { onExportDragRuns(SessionExportFormat.JSON) },
            )

            DatasetExportRow(
                title = "G-Force Session",
                subtitle = "$gForceSampleCount samples · lateral, brake & accel G",
                icon = Icons.Filled.TrackChanges,
                accent = OfficialCyan,
                enabled = gForceSampleCount > 0,
                testTagPrefix = "export_sheet_gforce",
                onExportCsv = { onExportGForce(SessionExportFormat.CSV) },
                onExportJson = { onExportGForce(SessionExportFormat.JSON) },
            )

            DatasetExportRow(
                title = "EGT & Turbine Session",
                subtitle = "$egtSampleCount samples · EGT, AFR, boost & η turb",
                icon = Icons.Filled.Whatshot,
                accent = AmberWarning,
                enabled = egtSampleCount > 0,
                testTagPrefix = "export_sheet_egt",
                onExportCsv = { onExportEgt(SessionExportFormat.CSV) },
                onExportJson = { onExportEgt(SessionExportFormat.JSON) },
            )

            val hasAnyData = dynoSampleCount > 0 || dragRunCount > 0 || gForceSampleCount > 0 || egtSampleCount > 0
            Button(
                onClick = onExportCombinedBundle,
                enabled = hasAnyData,
                colors = ButtonDefaults.buttonColors(
                    containerColor = OfficialCyan,
                    contentColor = ObsidianBlack,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .testTag("export_sheet_combined_json"),
            ) {
                Icon(
                    imageVector = Icons.Filled.FolderZip,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = "Export Combined Track Bundle (JSON)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

@Composable
private fun DatasetExportRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean,
    testTagPrefix: String,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) accent else GunmetalMuted,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (enabled) PureWhite else GunmetalMuted,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onExportCsv,
                    enabled = enabled,
                    border = BorderStroke(1.dp, if (enabled) accent.copy(alpha = 0.65f) else HairlineDivider),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_csv"),
                ) {
                    Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("CSV", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onExportJson,
                    enabled = enabled,
                    border = BorderStroke(1.dp, if (enabled) accent.copy(alpha = 0.65f) else HairlineDivider),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_json"),
                ) {
                    Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("JSON", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
