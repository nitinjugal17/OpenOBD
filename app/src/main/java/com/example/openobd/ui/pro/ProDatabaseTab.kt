package com.example.openobd.ui.pro

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.pro.EcuDbDocument
import com.example.openobd.domain.pro.ExtractedGraphicAsset
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald

@Composable
fun ProDatabaseTab(
    documents: List<EcuDbDocument>,
    graphics: List<ExtractedGraphicAsset>,
    statusText: String,
    importLabel: String,
    onPickArchiveOrXml: () -> Unit,
    onLoadSampleEcuZip: () -> Unit,
    onRunDbRequest: (String) -> Unit,
) {
    var expandedEcu by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Import Controls
        Surface(
            color = ElevatedPanel,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.FolderZip, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(22.dp))
                    Column {
                        Text("ECU XML / ZIP DATABASE (ecu.zip)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        Text("Parses XML → internal JSON + extracts embedded graphics", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onPickArchiveOrXml,
                        colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                        modifier = Modifier.weight(1.1f).testTag("pro_import_ecu_zip_button"),
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(importLabel, color = ObsidianBlack, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onLoadSampleEcuZip,
                        modifier = Modifier.weight(1f).testTag("pro_load_sample_zip_button"),
                    ) {
                        Text("Load Sample ZIP", maxLines = 1)
                    }
                }
                if (statusText.isNotBlank()) {
                    Text(statusText, style = MaterialTheme.typography.labelSmall, color = TelemetryEmerald)
                }
            }
        }

        // Extracted Graphics Preview
        if (graphics.isNotEmpty()) {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Image, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                        Text("Extracted Graphics (${graphics.size})", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    }
                    graphics.forEach { asset ->
                        val bmp = remember(asset.absolutePath) {
                            runCatching { BitmapFactory.decodeFile(asset.absolutePath)?.asImageBitmap() }.getOrNull()
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = asset.fileName,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(ObsidianBlack, RoundedCornerShape(6.dp)),
                                )
                            }
                            Column {
                                Text(asset.fileName, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = SteelSilver)
                                Text("${asset.sizeBytes} bytes extracted", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                            }
                        }
                    }
                }
            }
        }

        // Converted Internal JSON ECU Documents
        if (documents.isEmpty()) {
            Text(
                text = "No ECU definitions loaded yet. Import an ecu.zip / .xml file or tap Load Sample ZIP to inspect XML→JSON conversion.",
                style = MaterialTheme.typography.bodySmall,
                color = GunmetalMuted,
            )
        } else {
            documents.forEach { doc ->
                val isOpen = expandedEcu == doc.ecuName
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.ecuName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                                Text("${doc.protocol} · ${doc.requests.size} req · ${doc.fields.size} fields", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                            }
                            OutlinedButton(onClick = { expandedEcu = if (isOpen) null else doc.ecuName }) {
                                Text(if (isOpen) "Hide" else "JSON / Req")
                            }
                        }
                        if (isOpen) {
                            doc.requests.forEach { req ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(req.name, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = SteelSilver)
                                        Text("TX ${req.sentHex} → ${req.replyPrefix}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = OfficialCyan)
                                    }
                                    OutlinedButton(onClick = { onRunDbRequest(req.sentHex) }) {
                                        Text("Send")
                                    }
                                }
                            }
                            Text(
                                text = doc.toJson().take(600),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = GunmetalMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}
