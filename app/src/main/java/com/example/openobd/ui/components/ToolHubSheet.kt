package com.example.openobd.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OilBarrel
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

data class ToolHubItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val onClick: () -> Unit,
    val keywords: String = "",
)

/**
 * Plain-English categorized Tool Hub keeping 100% of OpenOBD AI's everyday and Pro
 * features easy to discover without overwhelming the main dashboard header.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolHubScreen(
    simpleMode: Boolean,
    isMetric: Boolean,
    isFullScreen: Boolean,
    onToggleSimpleMode: () -> Unit,
    onToggleUnits: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onLockScreen: () -> Unit,
    onOpenCustomizer: () -> Unit,
    onShareReport: () -> Unit,
    onOpenOneClickDiag: () -> Unit,
    onOpenFaultCodes: () -> Unit,
    onOpenVehicle360: () -> Unit,
    onOpenCockpit: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenTpms: () -> Unit,
    onOpenWiring: () -> Unit,
    onOpenDpf: () -> Unit,
    onOpenPartCamera: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenPerfWall: () -> Unit,
    onOpenDyno: () -> Unit,
    onOpenDrag: () -> Unit,
    onOpenGForce: () -> Unit,
    onOpenEgt: () -> Unit,
    onOpenAcoustics: () -> Unit,
    onOpenHondaSuite: () -> Unit,
    onOpenObdb: () -> Unit,
    onOpenOpendbc: () -> Unit,
    onOpenCaruspex: () -> Unit,
    onOpenFullScan: () -> Unit,
    onOpenAllSensors: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenProSuite: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenCustomPids: () -> Unit = {},
    onOpenOilCheck: () -> Unit = {},
    onOpenTollCheck: () -> Unit = {},
    onOpenCaptureGuide: () -> Unit = {},
    onOpenEcuControls: () -> Unit = {},
    onOpenCarXRay: () -> Unit = {},
    onOpenFogVision: () -> Unit = {},
    onOpenAndroidAuto: () -> Unit = {},
    onOpenMechObdium: () -> Unit = {},
    onOpenVpicGuides: () -> Unit = {},
    onOpenCharm: () -> Unit = {},
    onOpenStackHub: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    onOpenObscura: () -> Unit = {},
    onOpenConnectorHub: () -> Unit = {},
    onOpenMasterReport: () -> Unit = {},
    onOpenAllLibsHub: () -> Unit = {},
) {
    BackHandler { onClose() }
    var search by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(!simpleMode) }

    val essential = remember(onOpenCarXRay, onOpenFogVision, onOpenAndroidAuto, onOpenMechObdium, onOpenVpicGuides, onOpenCharm, onOpenStackHub, onOpenVault, onOpenObscura, onOpenConnectorHub, onOpenMasterReport, onOpenAllLibsHub, onOpenOneClickDiag, onOpenEcuControls, onOpenCaptureGuide, onOpenOilCheck, onOpenTollCheck, onOpenFaultCodes, onOpenVehicle360, onOpenCockpit) {
        listOf(
            ToolHubItem("Obscura Web Automation Hub", "Auto-check & pull manuals/PDFs/PNGs/DBCs via Obscura MCP", Icons.Filled.Search, OfficialCyan, { onClose(); onOpenObscura() }, "obscura mcp headless browser auto pull check pdf png markdown vault search"),
            ToolHubItem("Offline Diagrams & Datasheets Vault", "Cached wiring PNGs, PubChem PNGs, PDF viewer & Share-Back", Icons.Filled.Build, TelemetryEmerald, { onClose(); onOpenVault() }, "vault cache offline diagram pdf datasheet png image share back dbc import"),
            ToolHubItem("Federated 4-Layer Vehicle Stack", "IN↔Global twins · boodmo · PCB ICs · PubChem · SQLite DDL", Icons.Filled.DirectionsCar, OfficialCyan, { onClose(); onOpenStackHub() }, "federated stack 4 layer twin maruti swift suzuki hyundai honda tata mahindra boodmo pubchem nexar digikey pcb ic datasheet"),
            ToolHubItem("All-Libs Hub, Cleanup & Help", "Select & run 18 libs · collated report · safe cleanup · help", Icons.Filled.Build, OfficialCyan, { onClose(); onOpenAllLibsHub() }, "all libs hub unified cleanup verify clear dtc help guide presets"),
            ToolHubItem("Master Regressive Report & Manual", "OBDex 9.5K CC0 · All 17 libs · trip drift · DIY manual", Icons.Filled.Build, TelemetryEmerald, { onClose(); onOpenMasterReport() }, "obdex master regressive report repair manual diy ifixit all libs 3d car live sync"),
            ToolHubItem("Collated Vehicle Report", "Wal33D · gor3a · MeterApp · Caruspex · OBDb · opendbc · HDS", Icons.Filled.DirectionsCar, OfficialCyan, { onClose(); onOpenConnectorHub() }, "collated report wal33d gor3a meterapp engine weight dyno benchmark dtc collision india global caruspex obdb opendbc"),
            ToolHubItem("NHTSA vPIC & Repair Guides", "Free VIN/WMI gov API + offline cache + iFixit 2.0 guides", Icons.Filled.Build, OfficialCyan, { onClose(); onOpenVpicGuides() }, "nhtsa vpic vin wmi sqlite drfixit ifixit repair guide diy steps"),
            ToolHubItem("LEMON & CHARM Manuals", "lemon-manuals.la (1960-2025) + charm.li · wiring PNGs & cache", Icons.Filled.Search, AmberWarning, { onClose(); onOpenCharm() }, "lemon operation charm charm.li repair manual wiring diagram dtc offline 2025"),
            ToolHubItem("Open-Mechanic & OBDium", "4,730 DTCs, 127 GME Mode-22 PIDs, 165 M01 refs & replay", Icons.Filled.Search, TelemetryEmerald, { onClose(); onOpenMechObdium() }, "open mechanic obdium dtc gme mode 22 replay offline pids j2012"),
            ToolHubItem("Android Auto Head Unit", "Crankshaft receiver · USB AOAP, Wireless :5277 & Reverse Cam", Icons.Filled.DirectionsCar, TelemetryEmerald, { onClose(); onOpenAndroidAuto() }, "android auto crankshaft openauto head unit aa projection usb aoap wireless 5277 reverse camera"),
            ToolHubItem("3D Live Car X-Ray", "Interactive inside/outside car, module power & noise map", Icons.Filled.DirectionsCar, OfficialCyan, { onClose(); onOpenCarXRay() }, "3d car xray model inside outside engine power voltage watts noise mic live"),
            ToolHubItem("Fog Vision (Internal GPU)", "Real-time fog dehazing, lane assist, night boost & cartoon shaders", Icons.Filled.Visibility, AmberWarning, { onClose(); onOpenFogVision() }, "fog vision dehaze haze mist night boost lane assist cartoon gpu glsl camera"),
            ToolHubItem("Full Health Check", "Checks all 14 car systems in one tap", Icons.Filled.VerifiedUser, TelemetryEmerald, { onClose(); onOpenOneClickDiag() }, "diagnose scan health all check one click"),
            ToolHubItem("Clear DTCs & ECU Locks", "Erase check-engine codes safely, unlock writes & VIN", Icons.Filled.Lock, CrimsonRedline, { onClose(); onOpenEcuControls() }, "clear dtc erase fault code check engine mil reset lock unlock ecu vin protocol"),
            ToolHubItem("Adapter Setup & Live Capture", "BLE/USB guide, protocol check & raw hex audit", Icons.Filled.Hub, OfficialCyan, { onClose(); onOpenCaptureGuide() }, "ble konnwei vgate veepeak obdlink gatt mtu capture protocol decode sensor hardware setup"),
            ToolHubItem("Safe Pace Guard (GPS)", "Live speed limits, road hazards & smart ETA", Icons.Filled.Shield, OfficialCyan, { onClose(); onOpenTollCheck() }, "toll pace guard gps maps gmap expressway speed limit bump camera signal route eta timing"),
            ToolHubItem("Engine Oil Check (Mobil)", "Sensor health, oil life & capacity for all cars", Icons.Filled.OilBarrel, AmberWarning, { onClose(); onOpenOilCheck() }, "oil mobil mobile change service capacity quantity liter quart filter grade viscosity"),
            ToolHubItem("Fault Codes & Fixes", "Plain-English warning light explanations", Icons.Filled.Warning, AmberWarning, { onClose(); onOpenFaultCodes() }, "dtc error engine light check code fix"),
            ToolHubItem("Car Overview & AI", "Ask ChatGPT, Gemini, Claude or Perplexity", Icons.Filled.AutoAwesome, OfficialCyan, { onClose(); onOpenVehicle360() }, "ai search help 360 recall summary"),
            ToolHubItem("Simple Driving View", "Big easy-to-read gauges while driving", Icons.Filled.Dashboard, TelemetryEmerald, { onClose(); onOpenCockpit() }, "hud cockpit drive speed rpm"),
        )
    }
    val hardware = remember(onOpenBattery, onOpenTpms, onOpenWiring, onOpenDpf, onOpenPartCamera, onOpenAlerts) {
        listOf(
            ToolHubItem("Battery & Charging", "Check battery health & alternator", Icons.Filled.BatteryChargingFull, TelemetryEmerald, { onClose(); onOpenBattery() }, "volt crank starter alternator"),
            ToolHubItem("Tire Pressure", "Live tire sensors & load target", Icons.Filled.TireRepair, OfficialCyan, { onClose(); onOpenTpms() }, "tpms tyre psi bar wheel leak"),
            ToolHubItem("Wiring & Plug Guide", "Connector pins & voltage drop tests", Icons.Filled.Cable, AmberWarning, { onClose(); onOpenWiring() }, "continuity multimeter fuse ground obd pin"),
            ToolHubItem("Diesel Filter (DPF)", "Soot, ash & filter blockage status", Icons.Filled.Whatshot, AmberWarning, { onClose(); onOpenDpf() }, "regen exhaust diesel particulate"),
            ToolHubItem("Scan a Part (Camera)", "Identify an engine part with a photo", Icons.Filled.CameraAlt, OfficialCyan, { onClose(); onOpenPartCamera() }, "photo identify part camera"),
            ToolHubItem("Warnings & Alerts", "Custom sound & vibration reminders", Icons.Filled.NotificationsActive, CrimsonRedline, { onClose(); onOpenAlerts() }, "alarm overheat sound buzzer"),
        )
    }
    val performance = remember(onOpenPerfWall, onOpenDyno, onOpenDrag, onOpenGForce, onOpenEgt, onOpenAcoustics) {
        listOf(
            ToolHubItem("All Gauges (1 Screen)", "Power, G-force, heat & noise together", Icons.Filled.Speed, OfficialCyan, { onClose(); onOpenPerfWall() }, "one screen dashboard wall"),
            ToolHubItem("Power / Dyno Test", "Estimated horsepower & torque curve", Icons.Filled.Speed, CrimsonRedline, { onClose(); onOpenDyno() }, "whp hp nm bhp torque"),
            ToolHubItem("0–100 & Drag Timer", "Acceleration & braking run timer", Icons.Filled.Timer, AmberWarning, { onClose(); onOpenDrag() }, "quarter mile speed test"),
            ToolHubItem("G-Force Meter", "Cornering, braking & acceleration grip", Icons.Filled.TrackChanges, OfficialCyan, { onClose(); onOpenGForce() }, "friction circle grip lat"),
            ToolHubItem("Exhaust Heat (EGT)", "Manifold heat & turbo load monitor", Icons.Filled.Whatshot, AmberWarning, { onClose(); onOpenEgt() }, "turbine boost temp"),
            ToolHubItem("Engine Noise Check", "Spot belt squeal, knocks & rattles", Icons.Filled.GraphicEq, OfficialCyan, { onClose(); onOpenAcoustics() }, "mic acoustic sound vibration nvh"),
        )
    }
    val advanced = remember(onOpenHondaSuite, onOpenObdb, onOpenOpendbc, onOpenCaruspex, onOpenFullScan, onOpenAllSensors, onOpenCustomPids, onOpenTerminal, onOpenProSuite) {
        listOf(
            ToolHubItem("Full Module Scan (UDS)", "Scan Engine, ABS, Airbag & Body computers", Icons.Filled.Memory, OfficialCyan, { onClose(); onOpenFullScan() }, "uds ecu suzuki hyundai kali caringcaribou"),
            ToolHubItem("Car Specs & Recalls", "Official recalls, oil reset & VIN (Caruspex)", Icons.Filled.DirectionsCar, AmberWarning, { onClose(); onOpenCaruspex() }, "caruspex vin recall service guide oil reset"),
            ToolHubItem("Honda Dealer Tools", "36,000 Honda/Acura codes & signals (HDS)", Icons.Filled.DirectionsCar, CrimsonRedline, { onClose(); onOpenHondaSuite() }, "hds honda acura vcan 29 bit"),
            ToolHubItem("Extra Sensor Library", "Community vehicle PID packs (OBDb)", Icons.Filled.Hub, TelemetryEmerald, { onClose(); onOpenObdb() }, "obdb signalset pid github"),
            ToolHubItem("CAN Bus Signal Maps", "Raw car network decoding (opendbc)", Icons.Filled.GraphicEq, AmberWarning, { onClose(); onOpenOpendbc() }, "dbc candump slcan tkd01 passive"),
            ToolHubItem("Custom PID Editor", "Add & poll proprietary Mode 21/22 PIDs", Icons.Filled.Tune, OfficialCyan, { onClose(); onOpenCustomPids() }, "custom pid manufacturer mode 22 21 header equation formula torque poll"),
            ToolHubItem("All Raw Sensors", "Every supported OBD-II sensor page", Icons.Filled.Sensors, SteelSilver, { onClose(); onOpenAllSensors() }, "pid hex did mode 01 22"),
            ToolHubItem("Command Terminal", "Direct ELM327 / AT commands", Icons.Filled.Terminal, SteelSilver, { onClose(); onOpenTerminal() }, "at command hex raw ecu"),
            ToolHubItem("Engineering Suite", "Custom screens, DoIP, KWP & scripting", Icons.Filled.Build, SteelSilver, { onClose(); onOpenProSuite() }, "pro doip kwp python script ecu zip"),
        )
    }

    val q = search.trim().lowercase(Locale.US)
    fun filterItems(list: List<ToolHubItem>): List<ToolHubItem> =
        if (q.isEmpty()) list else list.filter {
            it.title.lowercase(Locale.US).contains(q) ||
                it.subtitle.lowercase(Locale.US).contains(q) ||
                it.keywords.contains(q)
        }

    val fEss = filterItems(essential)
    val fHw = filterItems(hardware)
    val fPerf = filterItems(performance)
    val fAdv = filterItems(advanced)

    Surface(
        modifier = modifier.fillMaxSize().testTag("tool_hub_screen"),
        color = ObsidianBlack,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Surface(color = CarbonSurface) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("tool_hub_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("All Tools", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = PureWhite)
                        Text(
                            if (simpleMode) "Simple Mode · everyday tools first" else "Pro Mode · all engineering shortcuts visible",
                            style = MaterialTheme.typography.labelSmall,
                            color = OfficialCyan,
                        )
                    }
                    OutlinedButton(
                        onClick = onToggleSimpleMode,
                        border = BorderStroke(1.dp, (if (simpleMode) TelemetryEmerald else AmberWarning).copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("tool_hub_mode_toggle"),
                    ) {
                        Text(
                            text = if (simpleMode) "Switch to Pro" else "Switch to Simple",
                            color = if (simpleMode) TelemetryEmerald else AmberWarning,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Search bar
                item {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search tools (battery, tire, noise, recall...)") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan) },
                        trailingIcon = {
                            if (search.isNotEmpty()) {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear", tint = SteelSilver)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = OfficialCyan,
                            unfocusedBorderColor = HairlineDivider,
                            focusedTextColor = PureWhite,
                            unfocusedTextColor = PureWhite,
                            focusedContainerColor = CarbonSurface,
                            unfocusedContainerColor = CarbonSurface,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("tool_hub_search"),
                    )
                }

                // Quick display & utility controls
                if (q.isEmpty()) {
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QuickUtilityChip(if (isMetric) "Units: KM/H" else "Units: MPH", Icons.Filled.Tune, OfficialCyan, onToggleUnits)
                            QuickUtilityChip(if (isFullScreen) "Exit Full Screen" else "Full Screen", if (isFullScreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen, SteelSilver) { onClose(); onToggleFullScreen() }
                            QuickUtilityChip("Lock Touch", Icons.Filled.Lock, CrimsonRedline) { onClose(); onLockScreen() }
                            QuickUtilityChip("Customize Gauges", Icons.Filled.Dashboard, TelemetryEmerald) { onClose(); onOpenCustomizer() }
                            QuickUtilityChip("Share Report", Icons.Filled.Share, SteelSilver) { onClose(); onShareReport() }
                        }
                    }
                }

                if (fEss.isNotEmpty()) {
                    item { ToolSectionBlock("Everyday Checks", fEss) }
                }
                if (fHw.isNotEmpty()) {
                    item { ToolSectionBlock("Hardware & Maintenance", fHw) }
                }
                if (fPerf.isNotEmpty()) {
                    item { ToolSectionBlock("Driving, Power & Sound", fPerf) }
                }
                if (fAdv.isNotEmpty()) {
                    item {
                        val isOpen = showAdvanced || q.isNotEmpty()
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showAdvanced = !showAdvanced }
                                        .padding(vertical = 4.dp)
                                        .testTag("tool_hub_advanced_toggle"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Advanced / Pro Tools (${fAdv.size})", fontWeight = FontWeight.Bold, color = PureWhite, fontSize = 13.sp)
                                        Text("UDS, Honda HDS, OBDb, opendbc, Caruspex, Terminal", color = GunmetalMuted, fontSize = 11.sp)
                                    }
                                    Icon(if (isOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, tint = SteelSilver)
                                }
                                AnimatedVisibility(visible = isOpen) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        fAdv.forEach { item -> ToolHubRow(item) }
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun ToolSectionBlock(title: String, items: List<ToolHubItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(Locale.US),
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.8.sp,
            color = SteelSilver,
            modifier = Modifier.padding(start = 2.dp),
        )
        items.forEach { item -> ToolHubRow(item) }
    }
}

@Composable
private fun ToolHubRow(item: ToolHubItem) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, item.accent.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = item.onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(item.icon, contentDescription = null, tint = item.accent, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.subtitle, fontSize = 11.sp, color = SteelSilver, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun QuickUtilityChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = PureWhite)
        }
    }
}
