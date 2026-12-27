package com.example.openobd.ui.caruspex

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.data.caruspex.CaruspexRepository
import com.example.openobd.domain.caruspex.CaruspexEcuAddress
import com.example.openobd.domain.caruspex.CaruspexPidPack
import com.example.openobd.domain.caruspex.CaruspexRecall
import com.example.openobd.domain.caruspex.CaruspexServiceGuide
import com.example.openobd.domain.caruspex.CaruspexStats
import com.example.openobd.domain.caruspex.TorqueExpressionEvaluator
import com.example.openobd.domain.honda.HondaSignalDecoder
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CaruspexRecallsTab(
    repository: CaruspexRepository,
    initialBrand: String,
    initialModel: String,
    fetchedDate: String,
    onOpenUrl: (String) -> Unit,
) {
    var brands by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedBrand by remember(initialBrand) { mutableStateOf(initialBrand) }
    var modelQuery by remember(initialModel) { mutableStateOf(initialModel) }
    var recalls by remember { mutableStateOf<List<Pair<String, CaruspexRecall>>>(emptyList()) }

    LaunchedEffect(Unit) {
        brands = repository.loadRecallBrands()
        if (brands.isNotEmpty() && selectedBrand.isNotBlank() && brands.none { it.equals(selectedBrand, ignoreCase = true) }) {
            selectedBrand = brands.firstOrNull { it.contains(selectedBrand, ignoreCase = true) } ?: brands.first()
        } else if (selectedBrand.isBlank() && brands.isNotEmpty()) {
            selectedBrand = brands.first()
        }
    }
    LaunchedEffect(selectedBrand, modelQuery) {
        recalls = repository.loadRecallsForBrand(selectedBrand, modelFilter = modelQuery, limit = 50)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("caruspex_recalls_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("OFFICIAL SAFETY RECALLS (RDW + NHTSA)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Text(
                        text = "Snapshot $fetchedDate · ${brands.size} brands · RDW (CC0 1.0) & NHTSA (public domain). Always verify by VIN with the manufacturer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                    val orderedBrands = remember(brands, selectedBrand) {
                        val active = brands.firstOrNull { it.equals(selectedBrand, ignoreCase = true) }
                        if (active != null) listOf(active) + brands.filterNot { it.equals(active, ignoreCase = true) } else brands
                    }
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        orderedBrands.forEach { b ->
                            FilterChip(
                                selected = selectedBrand.equals(b, ignoreCase = true),
                                onClick = { selectedBrand = b },
                                label = { Text(b, maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = modelQuery,
                        onValueChange = { modelQuery = it },
                        placeholder = { Text("Filter model (Civic, Golf, Model 3…)", color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = CrimsonRedline) },
                        trailingIcon = {
                            if (modelQuery.isNotEmpty()) {
                                IconButton(onClick = { modelQuery = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear", tint = SteelSilver) }
                            }
                        },
                        singleLine = true,
                        colors = cpxFieldColors(CrimsonRedline),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (recalls.isEmpty()) {
            item {
                Text("No recalls matched '$selectedBrand' ${if (modelQuery.isNotBlank()) "($modelQuery)" else ""}.", color = GunmetalMuted, modifier = Modifier.padding(8.dp))
            }
        }

        itemsIndexed(recalls, key = { idx, (mg, r) -> "${r.number}_${mg}_$idx" }) { _, (modelGen, rec) ->
            val accent = when {
                rec.doNotDrive -> CrimsonRedline
                rec.parkOutside -> AmberWarning
                else -> OfficialCyan
            }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$selectedBrand $modelGen",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        CpxBadge(rec.authorityLabel, accent)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        CpxBadge("${rec.number} · ${rec.date.ifBlank { "—" }}", SteelSilver)
                        CpxBadge("${rec.yearFrom}–${rec.yearTo}", TelemetryEmerald)
                        if (rec.doNotDrive) CpxBadge("DO NOT DRIVE", CrimsonRedline)
                        if (rec.parkOutside) CpxBadge("PARK OUTSIDE", AmberWarning)
                    }
                    if (rec.partsText.isNotBlank()) Text("Parts: ${rec.partsText}", style = MaterialTheme.typography.labelSmall, color = OfficialCyan)
                    if (rec.riskText.isNotBlank()) Text("Risk: ${rec.riskText}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = AmberWarning)
                    Text(rec.text, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                    OutlinedButton(onClick = { onOpenUrl(rec.url) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Official Record", maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CaruspexEvAndEcusTab(
    repository: CaruspexRepository,
    initialBrand: String,
    onOpenCanSniffer: () -> Unit,
    onOpenOpendbc: (String) -> Unit,
    onOpenHondaSuite: () -> Unit,
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = EV/Brand PID packs, 1 = ECU maps
    var pidQuery by remember { mutableStateOf("") }
    var packs by remember { mutableStateOf<List<CaruspexPidPack>>(emptyList()) }
    var expandedPackId by remember { mutableStateOf<String?>(null) }
    var hexInput by remember { mutableStateOf("01 90 12 34 56 78 9A BC 00 10 20 30 40 50 60 70") }

    var ecuBrands by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedEcuBrand by remember(initialBrand) { mutableStateOf(initialBrand.uppercase(Locale.US)) }
    var ecus by remember { mutableStateOf<List<CaruspexEcuAddress>>(emptyList()) }

    LaunchedEffect(pidQuery) {
        packs = repository.searchPidPacks(pidQuery)
        if (expandedPackId == null) expandedPackId = packs.firstOrNull { it.id.contains("ioniq") || it.id.contains("tesla") }?.id ?: packs.firstOrNull()?.id
    }
    LaunchedEffect(Unit) {
        ecuBrands = repository.loadEcuBrands()
        if (selectedEcuBrand.isBlank() && ecuBrands.isNotEmpty()) {
            selectedEcuBrand = ecuBrands.first()
        }
    }
    LaunchedEffect(selectedEcuBrand) {
        ecus = repository.loadEcusForBrand(selectedEcuBrand)
    }

    val payloadBytes = remember(hexInput) { HondaSignalDecoder.parseHexBytes(hexInput) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("caruspex_ev_ecus_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = mode == 0,
                    onClick = { mode = 0 },
                    label = { Text("EV & PID Packs (${packs.size})", maxLines = 1, softWrap = false) },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = mode == 1,
                    onClick = { mode = 1 },
                    label = { Text("ECU Maps (${ecuBrands.size})", maxLines = 1, softWrap = false) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (mode == 0) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pidQuery,
                        onValueChange = { pidQuery = it },
                        placeholder = { Text("Search Ioniq, EV6, Tesla, Leaf, Zoe, MG4, i4…", color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TelemetryEmerald) },
                        singleLine = true,
                        colors = cpxFieldColors(TelemetryEmerald),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { hexInput = it },
                        label = { Text("Offline Response Payload Hex (${payloadBytes.size} bytes)") },
                        singleLine = true,
                        colors = cpxFieldColors(OfficialCyan),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            itemsIndexed(packs, key = { idx, p -> "${p.id}_$idx" }) { _, pack ->
                val expanded = expandedPackId == pack.id
                Surface(
                    onClick = { expandedPackId = if (expanded) null else pack.id },
                    color = CarbonSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (expanded) TelemetryEmerald.copy(alpha = 0.7f) else HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(pack.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
                            CpxBadge(pack.license, AmberWarning)
                        }
                        Text("${pack.pids.size} Torque PIDs · ${pack.id}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        AnimatedVisibility(visible = expanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))
                                if (pack.source.isNotBlank()) {
                                    Text(pack.source, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                pack.pids.take(24).forEach { pid ->
                                    val evaluated = remember(pid.equation, payloadBytes) {
                                        TorqueExpressionEvaluator.evaluate(pid.equation, payloadBytes).getOrNull()
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                            Text(pid.shortName.ifBlank { pid.name }, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${pid.header}→${pid.response} · ${pid.modePid} · ${pid.equation}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFamily = FontFamily.Monospace), color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        CpxBadge(evaluated?.let { TorqueExpressionEvaluator.formatValue(it, pid.unit) } ?: "err", TelemetryEmerald)
                                    }
                                }
                                if (pack.pids.size > 24) {
                                    Text("+${pack.pids.size - 24} more PIDs", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ecuBrands.forEach { b ->
                            FilterChip(
                                selected = selectedEcuBrand.equals(b, ignoreCase = true),
                                onClick = { selectedEcuBrand = b },
                                label = { Text(b, maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenCanSniffer, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Text("CAN Sniffer", maxLines = 1, softWrap = false, fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { onOpenOpendbc(selectedEcuBrand) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Text("opendbc", maxLines = 1, softWrap = false, fontSize = 12.sp)
                        }
                        if (selectedEcuBrand == "HONDA") {
                            OutlinedButton(onClick = onOpenHondaSuite, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                Text("Honda HDS", maxLines = 1, softWrap = false, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            itemsIndexed(ecus, key = { idx, e -> "${e.brand}_${e.requestHex}_$idx" }) { _, ecu ->
                Surface(color = CarbonSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, HairlineDivider), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(ecu.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
                            CpxBadge("${ecu.bits}-BIT", if (ecu.bits == 29) AmberWarning else OfficialCyan)
                        }
                        Text("TX ${ecu.requestHex}  →  RX ${ecu.responseHex}  ·  ${ecu.kind.uppercase(Locale.US)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = TelemetryEmerald)
                        if (ecu.note.isNotBlank()) Text(ecu.note, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CaruspexServiceTab(
    repository: CaruspexRepository,
    stats: CaruspexStats,
    initialBrand: String,
    initialQuery: String,
    onOpenHondaSuite: () -> Unit,
    onOpenObdbBrowser: () -> Unit,
    onOpenOpendbc: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var brandFilter by remember(initialBrand) { mutableStateOf(initialBrand.ifBlank { "ALL" }) }
    var guides by remember { mutableStateOf<List<CaruspexServiceGuide>>(emptyList()) }
    var expandedKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query, brandFilter) {
        guides = repository.searchServiceGuides(query, brandFilter)
        if (guides.isEmpty() && brandFilter != "ALL") {
            guides = repository.searchServiceGuides(query, "ALL")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("caruspex_service_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(color = CarbonSurface, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SERVICE REMINDER RESET GUIDES", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Text("${stats.serviceGuides} button-sequence guides + ${stats.workshopOnlyGuides} workshop-only notices. Read-only: zero writes sent to the vehicle.", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search Golf, Civic, Corolla, Focus, 3er…", color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan) },
                        singleLine = true,
                        colors = cpxFieldColors(OfficialCyan),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = onOpenHondaSuite, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Text("Honda HDS", maxLines = 1, softWrap = false, fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = onOpenObdbBrowser, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Text("OBDb Sync", maxLines = 1, softWrap = false, fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = onOpenOpendbc, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Text("opendbc DBCs", maxLines = 1, softWrap = false, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        itemsIndexed(guides, key = { idx, g -> "${g.brand}_${g.model}_${g.generation}_$idx" }) { idx, g ->
            val key = "${g.brand}_${g.model}_${g.generation}_$idx"
            val expanded = expandedKey == key
            Surface(
                onClick = { expandedKey = if (expanded) null else key },
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (g.workshopOnly) AmberWarning.copy(alpha = 0.45f) else HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${g.brand} ${g.model} (${g.generation})", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
                        CpxBadge(if (g.workshopOnly) "WORKSHOP" else g.resets.uppercase(Locale.US), if (g.workshopOnly) AmberWarning else TelemetryEmerald)
                    }
                    Text("${g.yearSummary} · ${g.market}" + if (g.look.isNotBlank()) " · ${g.look}" else "", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))
                            g.steps.forEachIndexed { stepIdx, step ->
                                Text("${stepIdx + 1}. $step", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                            }
                            g.notes.forEach { n ->
                                Text("Note: $n", style = MaterialTheme.typography.labelSmall, color = AmberWarning)
                            }
                            g.sources.firstOrNull()?.let { url ->
                                OutlinedButton(onClick = { onOpenUrl(url) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Source Document", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // License & provenance card
        item {
            Surface(color = ElevatedPanel, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, HairlineDivider), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                        Text("LICENSE & PROVENANCE (CARUSPEX)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = OfficialCyan)
                    }
                    Text(
                        text = "Integrated offline from SenseiIssei/Caruspex (commit ef87c27, MIT License). Datasets keep upstream licenses: Recalls (RDW CC0 1.0 + NHTSA Public Domain), EV PID packs (per-pack MIT / Apache-2.0 / CC BY 4.0 / CC BY-SA 4.0), Vehicle catalog/WMIs/engines (CC BY-SA 4.0 / CC BY 4.0 / CC0 1.0 / Japan PDL 1.0).",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    Text("Full attribution & source commit URLs are in THIRD_PARTY_NOTICES.md.", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                }
            }
        }
    }
}
