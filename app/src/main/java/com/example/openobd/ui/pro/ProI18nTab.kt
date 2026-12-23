package com.example.openobd.ui.pro

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.pro.I18nCatalogEngine
import com.example.openobd.domain.pro.LanguageCatalog
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald

@Composable
fun ProI18nTab(
    activeCatalog: LanguageCatalog,
    catalogs: List<LanguageCatalog>,
    onSelectLanguage: (String) -> Unit,
    onImportPoFile: () -> Unit,
    onExportActivePo: () -> Unit,
) {
    val totalKeys = I18nCatalogEngine.SUPPORTED_KEYS.size
    val htmlPreview = remember(activeCatalog) {
        I18nCatalogEngine.htmlToAnnotatedString(activeCatalog.tr("status_ready_html"))
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Active Catalog Header & HTML-aware preview
        Surface(
            color = ElevatedPanel,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Language, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(22.dp))
                        Column {
                            Text("${activeCatalog.nativeName} (${activeCatalog.code.uppercase()})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                            Text("gettext/polib catalog · ${if (activeCatalog.isRtl) "RTL" else "LTR"} · HTML-aware", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        }
                    }
                    StatusPill(label = "${activeCatalog.completionPct(totalKeys)}%", color = TelemetryEmerald)
                }
                Text(text = htmlPreview, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onImportPoFile, modifier = Modifier.weight(1f).testTag("pro_import_po_button")) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import .po")
                    }
                    OutlinedButton(onClick = onExportActivePo, modifier = Modifier.weight(1f).testTag("pro_export_po_button")) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export .po")
                    }
                }
            }
        }

        Text("15 BUILT-IN LANGUAGE CATALOGS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = GunmetalMuted)

        catalogs.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { cat ->
                    val selected = cat.code.equals(activeCatalog.code, ignoreCase = true)
                    val pct = cat.completionPct(totalKeys)
                    Surface(
                        onClick = { onSelectLanguage(cat.code) },
                        color = if (selected) OfficialCyan.copy(alpha = 0.16f) else CarbonSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (selected) OfficialCyan else HairlineDivider),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pro_lang_${cat.code}"),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${cat.nativeName}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) OfficialCyan else PureWhite,
                                )
                                if (selected) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = "Active language", tint = OfficialCyan, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text("${cat.englishName} · ${cat.code.uppercase()}${if (cat.isRtl) " · RTL" else ""}", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                            LinearProgressIndicator(
                                progress = { pct / 100f },
                                color = if (selected) OfficialCyan else TelemetryEmerald,
                                trackColor = GunmetalDim,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
