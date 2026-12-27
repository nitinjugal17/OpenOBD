package com.example.openobd.ui.caruspex

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.data.caruspex.CaruspexRepository
import com.example.openobd.domain.caruspex.CaruspexDtcEntry
import com.example.openobd.domain.caruspex.CaruspexDtcFamily
import com.example.openobd.domain.caruspex.CaruspexGeneration
import com.example.openobd.domain.caruspex.CaruspexStats
import com.example.openobd.domain.caruspex.CaruspexTriageItem
import com.example.openobd.domain.caruspex.CaruspexVinDecodeResult
import com.example.openobd.domain.caruspex.TriageBucket
import com.example.openobd.domain.obd.DtcRecord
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
import kotlinx.coroutines.launch
import java.util.Locale

enum class CaruspexTab(val label: String) {
    VEHICLES("Vehicles"),
    DTC_SAFETY("DTC Safety"),
    RECALLS("Recalls"),
    EV_ECUS("EV & ECUs"),
    SERVICE("Service"),
}

@Composable
fun CaruspexHubScreen(
    repository: CaruspexRepository,
    initialTab: CaruspexTab = CaruspexTab.VEHICLES,
    initialQuery: String = "",
    initialBrand: String = "",
    activeDtcs: List<DtcRecord> = emptyList(),
    onOpenHondaSuite: (query: String) -> Unit,
    onOpenObdbBrowser: () -> Unit,
    onOpenOpendbc: (makeFilter: String) -> Unit,
    onOpenCanSniffer: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onAskAi: (prompt: String, topic: String) -> Unit,
    onOpenRaceEngineer: (String) -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var stats by remember { mutableStateOf(CaruspexStats()) }
    var isLoading by remember { mutableStateOf(true) }
    var jumpBrand by remember(initialBrand) { mutableStateOf(initialBrand) }
    var jumpQuery by remember(initialQuery) { mutableStateOf(initialQuery) }

    LaunchedEffect(Unit) {
        stats = repository.loadStats()
        isLoading = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("caruspex_screen"),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("caruspex_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CARUSPEX INTELLIGENCE HUB",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "%,d Cars · %,d DTCs · %d Recall Brands · MIT",
                        stats.generations,
                        stats.totalDtcs,
                        stats.recallBrands,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                color = TelemetryEmerald.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.padding(end = 10.dp),
            ) {
                Text(
                    text = "OFFLINE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
                    color = TelemetryEmerald,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = OfficialCyan)
            }
            return@Column
        }

        // Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface.copy(alpha = 0.72f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CaruspexTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val icon = when (tab) {
                    CaruspexTab.VEHICLES -> Icons.Filled.DirectionsCar
                    CaruspexTab.DTC_SAFETY -> Icons.Filled.HealthAndSafety
                    CaruspexTab.RECALLS -> Icons.Filled.Shield
                    CaruspexTab.EV_ECUS -> Icons.Filled.ElectricBolt
                    CaruspexTab.SERVICE -> Icons.Filled.Build
                }
                FilterChip(
                    selected = selected,
                    onClick = { activeTab = tab },
                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(tab.label, maxLines = 1, softWrap = false) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                        selectedLabelColor = PureWhite,
                        selectedLeadingIconColor = OfficialCyan,
                        containerColor = ElevatedPanel,
                        labelColor = SteelSilver,
                        iconColor = GunmetalMuted,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = HairlineDivider,
                        selectedBorderColor = OfficialCyan.copy(alpha = 0.8f),
                    ),
                    modifier = Modifier.testTag("caruspex_tab_${tab.name.lowercase(Locale.US)}"),
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))

        when (activeTab) {
            CaruspexTab.VEHICLES -> CaruspexVehiclesTab(
                repository = repository,
                stats = stats,
                initialQuery = jumpQuery,
                initialBrand = jumpBrand,
                onJumpRecalls = { brand, model ->
                    jumpBrand = brand
                    jumpQuery = model
                    activeTab = CaruspexTab.RECALLS
                },
                onJumpEcus = { brand ->
                    jumpBrand = brand
                    activeTab = CaruspexTab.EV_ECUS
                },
                onJumpService = { brand, model ->
                    jumpBrand = brand
                    jumpQuery = model
                    activeTab = CaruspexTab.SERVICE
                },
                onOpenHondaSuite = onOpenHondaSuite,
                onOpenObdbBrowser = onOpenObdbBrowser,
                onOpenOpendbc = onOpenOpendbc,
            )

            CaruspexTab.DTC_SAFETY -> CaruspexDtcSafetyTab(
                repository = repository,
                initialQuery = jumpQuery,
                makeHint = jumpBrand,
                activeDtcs = activeDtcs,
                onOpenHondaSuite = onOpenHondaSuite,
                onAskAi = onAskAi,
                onOpenRaceEngineer = onOpenRaceEngineer,
            )

            CaruspexTab.RECALLS -> CaruspexRecallsTab(
                repository = repository,
                initialBrand = jumpBrand,
                initialModel = jumpQuery,
                fetchedDate = stats.recallsFetchedDate,
                onOpenUrl = onOpenUrl,
            )

            CaruspexTab.EV_ECUS -> CaruspexEvAndEcusTab(
                repository = repository,
                initialBrand = jumpBrand,
                onOpenCanSniffer = onOpenCanSniffer,
                onOpenOpendbc = onOpenOpendbc,
                onOpenHondaSuite = { onOpenHondaSuite("") },
            )

            CaruspexTab.SERVICE -> CaruspexServiceTab(
                repository = repository,
                stats = stats,
                initialBrand = jumpBrand,
                initialQuery = jumpQuery,
                onOpenHondaSuite = { onOpenHondaSuite("") },
                onOpenObdbBrowser = onOpenObdbBrowser,
                onOpenOpendbc = { onOpenOpendbc("") },
                onOpenUrl = onOpenUrl,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaruspexVehiclesTab(
    repository: CaruspexRepository,
    stats: CaruspexStats,
    initialQuery: String,
    initialBrand: String,
    onJumpRecalls: (brand: String, model: String) -> Unit,
    onJumpEcus: (brand: String) -> Unit,
    onJumpService: (brand: String, model: String) -> Unit,
    onOpenHondaSuite: (String) -> Unit,
    onOpenObdbBrowser: () -> Unit,
    onOpenOpendbc: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var vinInput by remember { mutableStateOf("") }
    var vinResult by remember { mutableStateOf<CaruspexVinDecodeResult?>(null) }
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var brandFilter by remember(initialBrand) { mutableStateOf(initialBrand.ifBlank { "ALL" }) }
    var results by remember { mutableStateOf<List<CaruspexGeneration>>(emptyList()) }
    var expandedKey by remember { mutableStateOf<String?>(null) }

    val quickBrands = listOf("ALL", "Honda", "Volkswagen", "Toyota", "BMW", "Ford", "Hyundai", "Kia", "Audi", "Mercedes-Benz", "Nissan", "Tesla")

    LaunchedEffect(query, brandFilter) {
        results = repository.searchGenerations(query, brandFilter, limit = 60)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("caruspex_vehicles_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Stats banner
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CpxStatTile("BRANDS", stats.brands.toString(), OfficialCyan, Modifier.weight(1f))
                    CpxStatTile("GENS", String.format(Locale.US, "%,d", stats.generations), TelemetryEmerald, Modifier.weight(1f))
                    CpxStatTile("DTCs", String.format(Locale.US, "%,d", stats.totalDtcs), AmberWarning, Modifier.weight(1f))
                    CpxStatTile("EV PACKS", stats.pidPacks.toString(), OfficialCyan, Modifier.weight(1f))
                }
            }
        }

        // Offline VIN & JDM Frame decoder card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("OFFLINE VIN & JDM FRAME DECODER", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Text(
                        text = String.format(Locale.US, "%,d WMIs · %,d model rules · %,d JDM frames", stats.wmis, stats.vinModelRules, stats.jdmFrameRules),
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                    OutlinedTextField(
                        value = vinInput,
                        onValueChange = { vinInput = it.uppercase(Locale.US).take(20) },
                        placeholder = { Text("Enter 17-char VIN or JDM frame (GK5, NHP10…)", color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        colors = cpxFieldColors(OfficialCyan),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("1HGCM82633A004352", "WVWZZZ1KZ8W000001", "GK5", "NHP10").forEach { sample ->
                            FilterChip(
                                selected = vinInput == sample,
                                onClick = {
                                    vinInput = sample
                                    scope.launch { vinResult = repository.decodeVin(sample) }
                                },
                                label = { Text(sample, fontFamily = FontFamily.Monospace, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                    Button(
                        onClick = { scope.launch { vinResult = repository.decodeVin(vinInput) } },
                        enabled = vinInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Decode Offline", color = ObsidianBlack, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }

                    vinResult?.let { res ->
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, (if (res.isValidFormat) TelemetryEmerald else AmberWarning).copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    CpxBadge(if (res.isJdmFrame) "JDM FRAME" else "ISO 3779 VIN", OfficialCyan)
                                    res.checkDigitValid?.let { valid ->
                                        CpxBadge(if (valid) "CHECK OK" else "CHECK MISMATCH", if (valid) TelemetryEmerald else AmberWarning)
                                    }
                                    res.modelYear?.let { CpxBadge("MY $it", TelemetryEmerald) }
                                }
                                if (res.manufacturer.isNotBlank() || res.country.isNotBlank()) {
                                    Text(
                                        "${res.manufacturer.ifBlank { res.brands }} · ${res.country}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = PureWhite,
                                    )
                                }
                                if (res.jdmMatches.isNotEmpty()) {
                                    Text(
                                        "JDM matches: " + res.jdmMatches.take(4).joinToString(" · ") { "${it.brand} ${it.model} (${it.generation})" },
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = TelemetryEmerald,
                                    )
                                }
                                res.matchedGeneration?.let { g ->
                                    Text("Catalog: ${g.displayTitle} · ${g.connectorLabel} · ${g.busLabel}", style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                                    g.socketSpot?.let { Text("DLC Socket: ${it.label}", style = MaterialTheme.typography.bodySmall, color = AmberWarning) }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Catalog Search
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search Golf, Civic, Corolla, Model 3, Ioniq…", color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear", tint = SteelSilver) }
                        }
                    },
                    singleLine = true,
                    colors = cpxFieldColors(OfficialCyan),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    quickBrands.forEach { mk ->
                        FilterChip(
                            selected = brandFilter.equals(mk, ignoreCase = true),
                            onClick = { brandFilter = mk },
                            label = { Text(mk, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                selectedLabelColor = OfficialCyan,
                                containerColor = ElevatedPanel,
                                labelColor = SteelSilver,
                            ),
                        )
                    }
                }
            }
        }

        itemsIndexed(results, key = { idx, g -> "${g.key}_$idx" }) { _, gen ->
            val expanded = expandedKey == gen.key
            Surface(
                onClick = { expandedKey = if (expanded) null else gen.key },
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (expanded) OfficialCyan.copy(alpha = 0.7f) else HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = gen.displayTitle,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        CpxBadge(gen.yearSpan, TelemetryEmerald)
                    }
                    Text(
                        text = "${gen.connectorLabel} · ${gen.busLabel} · ${gen.powertrainSummary}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = GunmetalMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))
                            Text("Recommended Tool: ${gen.toolHint}", style = MaterialTheme.typography.bodySmall, color = OfficialCyan)
                            gen.socketSpot?.let {
                                Text("OBD Socket: ${it.label}", style = MaterialTheme.typography.bodySmall, color = AmberWarning)
                            }
                            gen.dimensions?.let { d ->
                                val parts = buildList {
                                    if (d.lengthMm > 0) add("L ${d.lengthMm}mm")
                                    if (d.widthMm > 0) add("W ${d.widthMm}mm")
                                    if (d.heightMm > 0) add("H ${d.heightMm}mm")
                                    if (d.wheelbaseMm > 0) add("WB ${d.wheelbaseMm}mm")
                                    if (d.massKg > 0) add("${d.massKg}kg")
                                }
                                if (parts.isNotEmpty()) {
                                    Text("Dimensions: ${parts.joinToString(" · ")}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = SteelSilver)
                                }
                            }
                            gen.engines?.let { eng ->
                                if (eng.petrol.isNotBlank()) Text("Petrol codes: ${eng.petrol.take(110)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = SteelSilver)
                                if (eng.diesel.isNotBlank()) Text("Diesel codes: ${eng.diesel.take(110)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = SteelSilver)
                            }
                            if (gen.note.isNotBlank()) Text(gen.note, style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)

                            // 4-way cross-library jump row
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { onJumpRecalls(gen.brand, gen.model) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text("Recalls", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                                OutlinedButton(onClick = { onJumpEcus(gen.brand) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text("ECUs & EV", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                                OutlinedButton(onClick = { onJumpService(gen.brand, gen.model) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text("Service Reset", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                                OutlinedButton(onClick = onOpenObdbBrowser, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text("OBDb", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                                OutlinedButton(onClick = { onOpenOpendbc(gen.brand) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text("opendbc", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                                if (gen.brand.equals("Honda", ignoreCase = true) || gen.brand.equals("Acura", ignoreCase = true)) {
                                    OutlinedButton(onClick = { onOpenHondaSuite(gen.model) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                        Text("Honda HDS", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                    }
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
private fun CaruspexDtcSafetyTab(
    repository: CaruspexRepository,
    initialQuery: String,
    makeHint: String,
    activeDtcs: List<DtcRecord>,
    onOpenHondaSuite: (String) -> Unit,
    onAskAi: (String, String) -> Unit,
    onOpenRaceEngineer: (String) -> Unit,
) {
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var familyKey by remember { mutableStateOf("ALL") }
    var minSev by remember { mutableIntStateOf(0) }
    var milFlashing by remember { mutableStateOf(false) }
    var redWarning by remember { mutableStateOf(false) }
    var families by remember { mutableStateOf<List<CaruspexDtcFamily>>(emptyList()) }
    var entries by remember { mutableStateOf<List<CaruspexDtcEntry>>(emptyList()) }
    var triage by remember { mutableStateOf<List<CaruspexTriageItem>>(emptyList()) }
    var expandedCode by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        families = repository.loadDtcFamilies()
    }
    LaunchedEffect(query, familyKey, minSev) {
        entries = repository.searchDtcs(query, familyKey, minSev, limit = 60)
    }
    LaunchedEffect(activeDtcs, makeHint, milFlashing, redWarning) {
        triage = if (activeDtcs.isNotEmpty()) {
            repository.buildTriage(activeDtcs, makeHint, milFlashing, redWarning)
        } else emptyList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("caruspex_dtc_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Active DTC Triage Card
        if (triage.isNotEmpty()) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("WHAT SHOULD I DO NOW? (${triage.size} active)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            FilterChip(
                                selected = milFlashing,
                                onClick = { milFlashing = !milFlashing },
                                label = { Text("MIL flashing", maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonRedline.copy(alpha = 0.25f), selectedLabelColor = CrimsonRedline),
                            )
                            FilterChip(
                                selected = redWarning,
                                onClick = { redWarning = !redWarning },
                                label = { Text("Red warning lamp", maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonRedline.copy(alpha = 0.25f), selectedLabelColor = CrimsonRedline),
                            )
                        }
                        triage.take(6).forEach { item ->
                            val c = when (item.bucket) {
                                TriageBucket.STOP_NOW -> CrimsonRedline
                                TriageBucket.WORKSHOP_SOON -> AmberWarning
                                TriageBucket.CAN_WAIT -> TelemetryEmerald
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text("${item.code} · ${item.description}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.reason, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                CpxBadge(item.bucket.label, c)
                            }
                        }
                    }
                }
            }
        }

        // Search & filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search P0300, P0171, B0001, airbag, catalyst…", color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = AmberWarning) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear", tint = SteelSilver) }
                        }
                    },
                    singleLine = true,
                    colors = cpxFieldColors(AmberWarning),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Any sev", 2 to "Medium+", 3 to "High+", 4 to "Critical").forEach { (sev, lbl) ->
                        FilterChip(selected = minSev == sev, onClick = { minSev = sev }, label = { Text(lbl, maxLines = 1, softWrap = false) })
                    }
                }
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ALL" to "ALL", "GENERIC" to "Generic").forEach { (k, lbl) ->
                        FilterChip(selected = familyKey == k, onClick = { familyKey = k }, label = { Text(lbl, maxLines = 1, softWrap = false) })
                    }
                    families.filter { it.codeCount > 0 }.take(14).forEach { f ->
                        FilterChip(
                            selected = familyKey == f.key,
                            onClick = { familyKey = f.key },
                            label = { Text("${f.key} (${f.codeCount})", maxLines = 1, softWrap = false) },
                        )
                    }
                }
            }
        }

        itemsIndexed(entries, key = { idx, e -> "${e.familyKey}_${e.code}_$idx" }) { _, entry ->
            val key = "${entry.familyKey}_${entry.code}"
            val expanded = expandedCode == key
            val sevColor = cpxSeverityColor(entry.severity)
            Surface(
                onClick = { expandedCode = if (expanded) null else key },
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (expanded) sevColor.copy(alpha = 0.7f) else HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${entry.code} · ${entry.familyKey}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        CpxBadge(entry.severityLabel.uppercase(Locale.US), sevColor)
                    }
                    Text(entry.description, style = MaterialTheme.typography.bodySmall, color = SteelSilver, maxLines = if (expanded) 5 else 2, overflow = TextOverflow.Ellipsis)
                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))
                            Text("Can I keep driving? ${entry.driveAdvice}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = sevColor)
                            Text("System: ${entry.systemName}" + if (entry.zoneHint.isNotBlank()) " · Area: ${entry.zoneHint}" else "", style = MaterialTheme.typography.labelSmall, color = OfficialCyan)
                            entry.detail?.let { det ->
                                Text("Est. cost class: ${det.costLabel}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = AmberWarning)
                                if (det.warningNote.isNotBlank()) Text(det.warningNote, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                                if (det.causes.isNotEmpty()) {
                                    Text("Common causes: " + det.causes.joinToString("; "), style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                                }
                                if (det.checks.isNotEmpty()) {
                                    Text("Self-checks: " + det.checks.joinToString("; "), style = MaterialTheme.typography.bodySmall, color = TelemetryEmerald)
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { onAskAi("Explain DTC ${entry.code} (${entry.familyLabel}): ${entry.description}. Severity: ${entry.severityLabel}. ${entry.driveAdvice}", "DTC ${entry.code}") },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Explain with AI", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { onOpenRaceEngineer(entry.code) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text("Race Engineer", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                                if (entry.familyKey == "HONDA") {
                                    OutlinedButton(onClick = { onOpenHondaSuite(entry.code) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                        Text("Check Honda HDS", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun cpxSeverityColor(sev: Int): Color = when (sev) {
    4 -> CrimsonRedline
    3 -> AmberWarning
    2 -> OfficialCyan
    1 -> TelemetryEmerald
    else -> SteelSilver
}

@Composable
internal fun CpxStatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(color = ElevatedPanel, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, color.copy(alpha = 0.35f)), modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.3.sp), color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun CpxBadge(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp),
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
internal fun cpxFieldColors(accent: Color) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = accent,
    unfocusedBorderColor = HairlineDivider,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedLabelColor = accent,
    unfocusedLabelColor = GunmetalMuted,
    focusedContainerColor = ElevatedPanel,
    unfocusedContainerColor = ElevatedPanel,
)
