package com.example.openobd.ui.vpic

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.vpic.NhtsaModelEntry
import com.example.openobd.domain.vpic.NhtsaOfflineDbStatus
import com.example.openobd.domain.vpic.NhtsaVpicVinResult
import com.example.openobd.domain.vpic.NhtsaWmiResult
import com.example.openobd.domain.vpic.RepairGuideDetail
import com.example.openobd.domain.vpic.RepairGuideParser
import com.example.openobd.domain.vpic.RepairGuideSummary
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

private enum class VpicTab(val label: String) {
    VPIC("VIN & WMI"),
    GUIDES("Repair Guides"),
    SETTINGS("API & Offline"),
}

data class VpicAndGuidesUiState(
    val isLoadingVin: Boolean = false,
    val vinError: String? = null,
    val vinResult: NhtsaVpicVinResult? = null,
    val wmiResults: List<NhtsaWmiResult> = emptyList(),
    val modelResults: List<NhtsaModelEntry> = emptyList(),
    val cachedVins: List<NhtsaVpicVinResult> = emptyList(),
    val offlineDbStatus: NhtsaOfflineDbStatus = NhtsaOfflineDbStatus(),
    val isLoadingGuides: Boolean = false,
    val guideError: String? = null,
    val guideResults: List<RepairGuideSummary> = emptyList(),
    val selectedGuide: RepairGuideDetail? = null,
    val isLoadingGuideDetail: Boolean = false,
    val cachedGuides: List<RepairGuideDetail> = emptyList(),
)

/**
 * Unified screen for:
 * 1. **NHTSA vPIC API** (free government REST API, no key required) + persistent offline cache
 *    + optional standalone SQLite `.db` import.
 * 2. **Repair Guides via iFixit API 2.0** (free public step-by-step automotive guides + offline
 *    cache + optional Bearer key / custom HTTPS base URL — includes honest clarification regarding
 *    Pidilite's "Dr. Fixit" construction brand).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VpicAndRepairGuidesScreen(
    uiState: VpicAndGuidesUiState,
    defaultVin: String,
    defaultVehicleLabel: String,
    defaultMake: String,
    defaultYear: String,
    apiKey: String,
    baseUrl: String,
    onDecodeVin: (String, Boolean) -> Unit,
    onDecodeWmi: (String) -> Unit,
    onGetModels: (String, Int) -> Unit,
    onApplyToProfile: (NhtsaVpicVinResult) -> Unit,
    onImportOfflineDb: (Uri) -> Unit,
    onRemoveOfflineDb: () -> Unit,
    onClearVpicCache: () -> Unit,
    onSearchGuides: (String, Boolean) -> Unit,
    onOpenGuide: (Long, Boolean) -> Unit,
    onCloseGuide: () -> Unit,
    onClearGuidesCache: () -> Unit,
    onSaveApiConfig: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onImportManualPdf: () -> Unit = {},
    topDtcCode: String = "",
    onOpenCharm: () -> Unit = {},
) {
    var activeTab by remember { mutableStateOf(VpicTab.VPIC) }
    BackHandler {
        if (activeTab == VpicTab.GUIDES && uiState.selectedGuide != null) onCloseGuide() else onClose()
    }
    var vinInput by remember(defaultVin) { mutableStateOf(defaultVin) }
    var makeInput by remember(defaultMake) { mutableStateOf(defaultMake.ifBlank { "Honda" }) }
    var yearInput by remember(defaultYear) { mutableStateOf(defaultYear.ifBlank { "2003" }) }
    var guideQuery by remember(defaultVehicleLabel) {
        mutableStateOf(
            if (defaultVehicleLabel.isNotBlank() && defaultVehicleLabel != "Undetected Vehicle") {
                "$defaultVehicleLabel oil change"
            } else {
                "Honda Accord oil change"
            },
        )
    }
    var keyDraft by remember(apiKey) { mutableStateOf(apiKey) }
    var urlDraft by remember(baseUrl) { mutableStateOf(baseUrl.ifBlank { RepairGuideParser.DEFAULT_IFIXIT_BASE_URL }) }

    val dbPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportOfflineDb(uri)
    }

    Surface(modifier = modifier.fillMaxSize().testTag("vpic_guides_screen"), color = ObsidianBlack) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Surface(color = CarbonSurface, tonalElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = { if (activeTab == VpicTab.GUIDES && uiState.selectedGuide != null) onCloseGuide() else onClose() },
                            modifier = Modifier.testTag("vpic_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("NHTSA vPIC & Repair Guides", color = PureWhite, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Free VIN/WMI Gov API · Step-by-step iFixit API 2.0 · Offline cache", color = OfficialCyan, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        BadgePill("NO KEY", TelemetryEmerald)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        VpicTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Surface(
                                color = if (selected) OfficialCyan else ElevatedPanel,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) OfficialCyan else HairlineDivider),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { activeTab = tab }
                                    .testTag("vpic_tab_${tab.name.lowercase(Locale.US)}"),
                            ) {
                                Text(
                                    text = tab.label,
                                    color = if (selected) Color(0xFF041016) else PureWhite,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            when (activeTab) {
                VpicTab.VPIC -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        CardBox("Decode 17-Digit VIN or 3-Char WMI") {
                            OutlinedTextField(
                                value = vinInput,
                                onValueChange = { vinInput = it.uppercase(Locale.US) },
                                label = { Text("17-Digit VIN or 3-Char WMI (e.g. 1HGCM82633A004352)") },
                                singleLine = true,
                                trailingIcon = {
                                    if (vinInput.isNotEmpty()) {
                                        IconButton(onClick = { vinInput = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear", tint = SteelSilver, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                },
                                colors = inputColors(),
                                modifier = Modifier.fillMaxWidth().testTag("vpic_vin_input"),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onDecodeVin(vinInput, false) },
                                    enabled = !uiState.isLoadingVin,
                                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).testTag("vpic_decode_button"),
                                ) {
                                    if (uiState.isLoadingVin) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF041016))
                                    else Text("Decode VIN", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { onDecodeWmi(vinInput.take(3)) },
                                    enabled = !uiState.isLoadingVin,
                                    border = BorderStroke(1.dp, TelemetryEmerald),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("vpic_wmi_button"),
                                ) {
                                    Text("Lookup WMI", color = TelemetryEmerald, fontSize = 12.sp)
                                }
                            }
                            Text(
                                "Note: NHTSA vPIC is strongest for North American / global VINs. Indian-market models not sold in the US (e.g. MA*/MB*/MC*/MD*/ME*/MZ*) may lack trim detail; Caruspex offline VIN complements it.",
                                color = GunmetalMuted,
                                fontSize = 10.sp,
                            )
                        }
                    }

                    uiState.vinError?.let { err ->
                        item {
                            Surface(color = CrimsonRedline.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth()) {
                                Text(err, color = CrimsonRedline, fontSize = 11.sp, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }

                    uiState.vinResult?.let { res ->
                        item {
                            CardBox(res.displayTitle) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    BadgePill(res.sourceLabel, if (res.sourceLabel.contains("REST")) TelemetryEmerald else AmberWarning)
                                    BadgePill(if (res.isCheckDigitClean) "CHECK DIGIT OK" else "CHECK CODE ${res.errorCode}", if (res.isCheckDigitClean) TelemetryEmerald else AmberWarning)
                                    if (res.isLikelyNonUsMarketVin) BadgePill("NON-US / INDIA WMI", AmberWarning)
                                }
                                if (res.errorText.isNotBlank() && !res.isCheckDigitClean) {
                                    Text(res.errorText, color = AmberWarning, fontSize = 10.sp)
                                }
                                SpecRow("VIN", res.vin, mono = true)
                                if (res.vehicleType.isNotBlank()) SpecRow("Vehicle Type", res.vehicleType)
                                if (res.bodyClass.isNotBlank()) SpecRow("Body / Doors", "${res.bodyClass}${if (res.doors.isNotBlank()) " · ${res.doors} doors" else ""}")
                                if (res.engineSummary.isNotBlank()) SpecRow("Engine", res.engineSummary)
                                if (res.valveTrainDesign.isNotBlank()) SpecRow("Valvetrain", res.valveTrainDesign)
                                if (res.transmissionSummary.isNotBlank()) SpecRow("Transmission", res.transmissionSummary)
                                if (res.driveType.isNotBlank()) SpecRow("Drive Type", res.driveType)
                                if (res.electrificationLevel.isNotBlank()) SpecRow("Electrification", res.electrificationLevel)
                                if (res.gvwr.isNotBlank()) SpecRow("GVWR", res.gvwr)
                                if (res.manufacturer.isNotBlank()) SpecRow("Manufacturer", res.manufacturer)
                                if (res.plantSummary.isNotBlank()) SpecRow("Assembly Plant", res.plantSummary)
                                if (res.airBagFront.isNotBlank() || res.airBagSide.isNotBlank() || res.airBagCurtain.isNotBlank()) {
                                    SpecRow("Airbags", listOf(res.airBagFront, res.airBagSide, res.airBagCurtain).filter { it.isNotBlank() }.joinToString(" | "))
                                }
                                if (res.abs.isNotBlank() || res.esc.isNotBlank() || res.tpms.isNotBlank()) {
                                    SpecRow("Safety Systems", listOf("ABS:${res.abs}", "ESC:${res.esc}", "TPMS:${res.tpms}").filter { !it.endsWith(":") }.joinToString(" · "))
                                }
                                if (res.note.isNotBlank()) Text(res.note, color = GunmetalMuted, fontSize = 10.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val hasDecodableFields = res.make.isNotBlank() || res.model.isNotBlank() || res.modelYear.isNotBlank()
                                    Button(
                                        onClick = { onApplyToProfile(res) },
                                        enabled = hasDecodableFields,
                                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF04140D)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Apply to Vehicle Profile", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                    OutlinedButton(onClick = { onDecodeVin(res.vin, true) }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(10.dp)) {
                                        Text("Refresh", color = OfficialCyan, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.wmiResults.isNotEmpty()) {
                        item {
                            CardBox("WMI Lookup Results (${uiState.wmiResults.first().wmi})") {
                                uiState.wmiResults.forEach { w ->
                                    Column(modifier = Modifier.padding(vertical = 3.dp)) {
                                        Text("${w.manufacturerName.ifBlank { w.commonName }} (${w.make})", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text("${w.vehicleType} · ${w.sourceLabel}", color = SteelSilver, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Models for Make & Year lookup
                    item {
                        CardBox("Vehicle Models by Make & Year") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = makeInput,
                                    onValueChange = { makeInput = it },
                                    label = { Text("Make") },
                                    singleLine = true,
                                    colors = inputColors(),
                                    modifier = Modifier.weight(1.4f),
                                )
                                OutlinedTextField(
                                    value = yearInput,
                                    onValueChange = { yearInput = it.filter { ch -> ch.isDigit() }.take(4) },
                                    label = { Text("Year") },
                                    singleLine = true,
                                    colors = inputColors(),
                                    modifier = Modifier.weight(0.7f),
                                )
                                Button(
                                    onClick = { onGetModels(makeInput, yearInput.toIntOrNull() ?: 2003) },
                                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("List", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                            if (uiState.modelResults.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    uiState.modelResults.take(24).forEach { m ->
                                        BadgePill(m.modelName, SteelSilver)
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.cachedVins.isNotEmpty()) {
                        item {
                            CardBox("Offline Cached VINs (${uiState.cachedVins.size})") {
                                uiState.cachedVins.take(10).forEach { cv ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            vinInput = cv.vin
                                            onDecodeVin(cv.vin, false)
                                        }.padding(vertical = 5.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(cv.displayTitle, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            Text(cv.vin, color = GunmetalMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }
                                        BadgePill("CACHED", AmberWarning)
                                    }
                                }
                            }
                        }
                    }
                }

                VpicTab.GUIDES -> {
                    val selected = uiState.selectedGuide
                    if (selected != null) {
                        GuideDetailReader(
                            detail = selected,
                            onOpenWeb = { if (selected.summary.url.isNotBlank()) onOpenUrl(selected.summary.url) },
                            onRefresh = { onOpenGuide(selected.summary.guideId, true) },
                            onBack = onCloseGuide,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item {
                                Surface(
                                    color = CarbonSurface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Info, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                                        Text(
                                            "Note: \"Dr. Fixit\" is a construction waterproofing brand with no public auto API. This module uses iFixit API 2.0 (free automotive step-by-step guides) + offline caching. You can configure a custom HTTPS FixIt-compatible URL in the API tab.",
                                            color = SteelSilver,
                                            fontSize = 10.sp,
                                        )
                                    }
                                }
                            }
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = guideQuery,
                                        onValueChange = { guideQuery = it },
                                        placeholder = { Text("Search car repair guide (e.g. Honda Accord oil change)…", fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp)) },
                                        singleLine = true,
                                        colors = inputColors(),
                                        modifier = Modifier.weight(1f).testTag("guide_search_input"),
                                    )
                                    Button(
                                        onClick = { onSearchGuides(guideQuery, false) },
                                        enabled = !uiState.isLoadingGuides,
                                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF04140D)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("guide_search_button"),
                                    ) {
                                        if (uiState.isLoadingGuides) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF04140D))
                                        else Text("Search", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                            item {
                                val quick = remember(defaultVehicleLabel) { RepairGuideParser.buildQuickRepairQueries(defaultVehicleLabel) }
                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    quick.forEach { q ->
                                        FilterChip(
                                            selected = guideQuery.equals(q, ignoreCase = true),
                                            onClick = {
                                                guideQuery = q
                                                onSearchGuides(q, false)
                                            },
                                            label = { Text(RepairGuideParser.formatTopicLabel(q), fontSize = 10.sp) },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OfficialCyan.copy(alpha = 0.2f), selectedLabelColor = OfficialCyan),
                                        )
                                    }
                                }
                            }
                            item {
                                val extLinks = remember(defaultVehicleLabel, topDtcCode) {
                                    com.example.openobd.domain.vpic.ExternalManualSearchBuilder.buildQuickLinks(defaultVehicleLabel, topDtcCode)
                                }
                                Surface(
                                    color = CarbonSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("External Workshop Manuals (cardiagn.com)", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                            BadgePill("BROWSER", AmberWarning)
                                        }
                                        Text(
                                            "No public API — opens cardiagn.com search in your visible browser (never scrapes or bypasses site checks). Import any PDF/TXT you lawfully saved to index pages offline.",
                                            color = GunmetalMuted,
                                            fontSize = 10.sp,
                                        )
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            extLinks.forEach { link ->
                                                OutlinedButton(
                                                    onClick = { onOpenUrl(link.cardiagnUrl) },
                                                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                                                    shape = RoundedCornerShape(8.dp),
                                                ) {
                                                    Text(link.label, color = OfficialCyan, fontSize = 10.sp)
                                                }
                                            }
                                            extLinks.firstOrNull()?.let { first ->
                                                OutlinedButton(
                                                    onClick = { onOpenUrl(first.googleSiteFallbackUrl) },
                                                    border = BorderStroke(1.dp, SteelSilver),
                                                    shape = RoundedCornerShape(8.dp),
                                                ) {
                                                    Text("Google Fallback", color = PureWhite, fontSize = 10.sp)
                                                }
                                            }
                                            Button(
                                                onClick = onImportManualPdf,
                                                colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF04140D)),
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Text("Import PDF/TXT", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = onOpenCharm,
                                                border = BorderStroke(1.dp, AmberWarning),
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Text("CHARM Auto-Fetch", color = AmberWarning, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                            uiState.guideError?.let { err ->
                                item {
                                    Surface(color = CrimsonRedline.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth()) {
                                        Text(err, color = CrimsonRedline, fontSize = 11.sp, modifier = Modifier.padding(10.dp))
                                    }
                                }
                            }
                            if (uiState.isLoadingGuideDetail) {
                                item {
                                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = OfficialCyan)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Loading step-by-step repair guide…", color = SteelSilver, fontSize = 12.sp)
                                    }
                                }
                            }
                            items(uiState.guideResults, key = { it.guideId }) { g ->
                                Surface(
                                    color = CarbonSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, HairlineDivider),
                                    modifier = Modifier.fillMaxWidth().clickable { onOpenGuide(g.guideId, false) },
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Filled.Build, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                                            Text(g.title, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            BadgePill(g.sourceLabel, if (g.sourceLabel.contains("CACHE")) AmberWarning else TelemetryEmerald)
                                            if (g.difficulty.isNotBlank()) BadgePill(g.difficulty, OfficialCyan)
                                            if (g.timeRequired.isNotBlank()) BadgePill(g.timeRequired, SteelSilver)
                                            if (g.category.isNotBlank()) BadgePill(g.category, GunmetalMuted)
                                        }
                                        if (g.summary.isNotBlank()) Text(g.summary, color = SteelSilver, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            if (uiState.cachedGuides.isNotEmpty()) {
                                item {
                                    Text("SAVED OFFLINE GUIDES (${uiState.cachedGuides.size})", color = TelemetryEmerald, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 0.6.sp)
                                }
                                items(uiState.cachedGuides, key = { "cached_${it.summary.guideId}" }) { d ->
                                    Surface(
                                        color = ElevatedPanel,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth().clickable { onOpenGuide(d.summary.guideId, false) },
                                    ) {
                                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(d.summary.title, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${d.steps.size} steps · ${d.tools.size} tools · offline ready", color = SteelSilver, fontSize = 10.sp)
                                            }
                                            BadgePill("OFFLINE", TelemetryEmerald)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                VpicTab.SETTINGS -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        CardBox("Repair Guide API Configuration (HTTPS)") {
                            OutlinedTextField(
                                value = urlDraft,
                                onValueChange = { urlDraft = it },
                                label = { Text("Base URL (default: iFixit API 2.0)") },
                                singleLine = true,
                                colors = inputColors(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = keyDraft,
                                onValueChange = { keyDraft = it },
                                label = { Text("Optional Bearer API Key (encrypted on device)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                colors = inputColors(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = { onSaveApiConfig(keyDraft, urlDraft) },
                                colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text("Save API Config", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    item {
                        CardBox("Standalone Offline NHTSA vPIC SQLite (.db)") {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Storage, contentDescription = null, tint = if (uiState.offlineDbStatus.isInstalled) TelemetryEmerald else AmberWarning, modifier = Modifier.size(18.dp))
                                Text(
                                    if (uiState.offlineDbStatus.isInstalled) {
                                        "Installed: ${uiState.offlineDbStatus.fileName} (${uiState.offlineDbStatus.sizeBytes / 1024} KB · ${uiState.offlineDbStatus.detectedTables.size} tables)"
                                    } else {
                                        "Not installed (using free REST API + offline cache + Caruspex 1,279 WMIs)."
                                    },
                                    color = PureWhite,
                                    fontSize = 11.sp,
                                )
                            }
                            Text(
                                "NHTSA publishes official monthly MS SQL (.bak) & PostgreSQL standalone dumps at vpic.nhtsa.dot.gov/api/. Converting to SQLite (~60 MB via tools like vpic-dl) and importing it here enables local WMI fallback without bloating the APK.",
                                color = GunmetalMuted,
                                fontSize = 10.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { dbPicker.launch(arrayOf("*/*")) },
                                    border = BorderStroke(1.dp, OfficialCyan),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("Import vPIC .db", color = OfficialCyan, fontSize = 11.sp)
                                }
                                if (uiState.offlineDbStatus.isInstalled) {
                                    OutlinedButton(onClick = onRemoveOfflineDb, border = BorderStroke(1.dp, CrimsonRedline), shape = RoundedCornerShape(10.dp)) {
                                        Text("Remove DB", color = CrimsonRedline, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        CardBox("Offline Caches") {
                            Text("Cached VIN decodes: ${uiState.cachedVins.size} · Cached repair guides: ${uiState.cachedGuides.size}", color = SteelSilver, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onClearVpicCache, border = BorderStroke(1.dp, HairlineDivider), shape = RoundedCornerShape(10.dp)) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Clear VIN Cache", color = PureWhite, fontSize = 11.sp)
                                }
                                OutlinedButton(onClick = onClearGuidesCache, border = BorderStroke(1.dp, HairlineDivider), shape = RoundedCornerShape(10.dp)) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Clear Guides", color = PureWhite, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuideDetailReader(
    detail: RepairGuideDetail,
    onOpenWeb: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            CardBox(detail.summary.title) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BadgePill(if (detail.isFromCache) "OFFLINE CACHED" else detail.summary.sourceLabel, if (detail.isFromCache) AmberWarning else TelemetryEmerald)
                    if (detail.summary.difficulty.isNotBlank()) BadgePill(detail.summary.difficulty, OfficialCyan)
                    if (detail.summary.timeRequired.isNotBlank()) BadgePill(detail.summary.timeRequired, SteelSilver)
                }
                if (detail.introduction.isNotBlank()) Text(detail.introduction, color = SteelSilver, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onBack, border = BorderStroke(1.dp, HairlineDivider), shape = RoundedCornerShape(8.dp)) {
                        Text("Back to List", color = PureWhite, fontSize = 11.sp)
                    }
                    if (detail.summary.url.isNotBlank()) {
                        OutlinedButton(onClick = onOpenWeb, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open Web", color = OfficialCyan, fontSize = 11.sp)
                        }
                    }
                    OutlinedButton(onClick = onRefresh, border = BorderStroke(1.dp, TelemetryEmerald), shape = RoundedCornerShape(8.dp)) {
                        Text("Refresh", color = TelemetryEmerald, fontSize = 11.sp)
                    }
                }
            }
        }
        if (detail.tools.isNotEmpty()) {
            item {
                CardBox("Tools Required (${detail.tools.size})") {
                    detail.tools.forEach { t -> Text("• $t", color = PureWhite, fontSize = 11.sp) }
                }
            }
        }
        if (detail.parts.isNotEmpty()) {
            item {
                CardBox("Parts Required (${detail.parts.size})") {
                    detail.parts.forEach { p -> Text("• $p", color = PureWhite, fontSize = 11.sp) }
                }
            }
        }
        if (detail.steps.isEmpty()) {
            item {
                CardBox("Incomplete Upstream Guide") {
                    Text("This community guide stub lists tools/parts but has no inline steps on iFixit API. Tap 'Open Web' to view the full page.", color = AmberWarning, fontSize = 11.sp)
                }
            }
        } else {
            items(detail.steps, key = { it.orderBy }) { st ->
                CardBox("Step ${st.orderBy}${if (st.title.isNotBlank()) ": ${st.title}" else ""}") {
                    st.lines.forEach { ln -> Text("• $ln", color = PureWhite, fontSize = 12.sp) }
                }
            }
        }
        if (detail.conclusion.isNotBlank()) {
            item {
                CardBox("Conclusion") {
                    Text(detail.conclusion, color = SteelSilver, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun CardBox(title: String, content: @Composable () -> Unit) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            content()
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String, mono: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = GunmetalMuted, fontSize = 11.sp, modifier = Modifier.weight(0.36f))
        Text(
            value,
            color = PureWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            modifier = Modifier.weight(0.64f),
        )
    }
}

@Composable
private fun BadgePill(label: String, tint: Color) {
    Surface(
        color = tint.copy(alpha = 0.16f),
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
    ) {
        Text(label, color = tint, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
    }
}

@Composable
private fun inputColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = OfficialCyan,
    unfocusedBorderColor = HairlineDivider,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedContainerColor = ElevatedPanel,
    unfocusedContainerColor = ElevatedPanel,
)
