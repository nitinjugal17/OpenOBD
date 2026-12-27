package com.example.openobd.ui.tpms

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.tpms.TpmsDebugPacket
import com.example.openobd.domain.tpms.TpmsPressureUnit
import com.example.openobd.domain.tpms.TpmsProtocolParser
import com.example.openobd.domain.tpms.TpmsTempUnit
import com.example.openobd.domain.tpms.TpmsUnitConverter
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val HudTimeFormat = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
}

internal const val MAX_TPMS_CLIPBOARD_CHARS = 64_000

internal fun copyTpmsTextSafely(
    clipboard: androidx.compose.ui.platform.ClipboardManager,
    text: String,
): Boolean = runCatching {
    clipboard.setText(AnnotatedString(text.take(MAX_TPMS_CLIPBOARD_CHARS)))
}.isSuccess

/**
 * Full-screen high-contrast telemetry debugging HUD displaying raw BLE advertising
 * and GATT hex packets side-by-side with their decoded PSI/temperature values.
 */
@Composable
fun TpmsDebugHudOverlay(
    visible: Boolean,
    packets: List<TpmsDebugPacket>,
    pressureUnit: TpmsPressureUnit,
    tempUnit: TpmsTempUnit,
    isScanning: Boolean,
    onStartScan: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    gattServices: List<com.example.openobd.domain.tpms.GattServiceSnapshot> = emptyList(),
    usbBtState: com.example.openobd.domain.transport.UsbBtAdapterState = com.example.openobd.domain.transport.UsbBtAdapterState(),
    liveTestState: com.example.openobd.domain.tpms.TpmsLiveTestState = com.example.openobd.domain.tpms.TpmsLiveTestState(),
    initialMode: Int = 0,
    onUsbBtAction: (String) -> Unit = {},
) {
    BackHandler(enabled = visible) { onDismiss() }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
        modifier = modifier,
    ) {
        val clipboard = LocalClipboardManager.current
        var paused by remember { mutableStateOf(false) }
        var snapshot by remember { mutableStateOf(packets) }
        var filterIndex by remember { mutableIntStateOf(0) }
        var hudMode by remember { mutableIntStateOf(initialMode) } // 0 = Packets, 1 = Live Test, 2 = GATT Table, 3 = Guide & USB BT
        LaunchedEffect(visible, initialMode) {
            if (visible) hudMode = initialMode
        }
        var selectedDurationSec by remember { mutableIntStateOf(60) }
        var selectedRefreshSec by remember { mutableIntStateOf(0) }
        var showAllInLiveTest by remember { mutableStateOf(false) }
        var baselineMap by remember { mutableStateOf<Map<String, TpmsDebugPacket>>(emptyMap()) }
        var deltas by remember { mutableStateOf<List<com.example.openobd.domain.tpms.TpmsByteDelta>>(emptyList()) }
        var showFullAd by remember { mutableStateOf(false) }
        var copiedToast by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(packets, paused) {
            if (!paused) snapshot = packets
        }
        LaunchedEffect(copiedToast) {
            if (copiedToast != null) {
                kotlinx.coroutines.delay(1_800L)
                copiedToast = null
            }
        }

        val activeList = if (paused) snapshot else packets
        val mappedCount = remember(activeList) { activeList.count { it.mappedPosition != null } }
        val decodedCount = remember(activeList) { activeList.count { it.decodedOk } }
        val undecodedCount = remember(activeList) { activeList.count { !it.decodedOk } }
        val gattCount = remember(activeList) { activeList.count { it.sourceType.startsWith("GATT") } }
        val encTpmsCount = remember(activeList) {
            activeList.count {
                it.note.contains("Encrypted", ignoreCase = true) ||
                    it.note.contains("AES", ignoreCase = true) ||
                    it.note.contains("Known TPMS", ignoreCase = true)
            }
        }

        val filtered = remember(activeList, filterIndex) {
            val base = when (filterIndex) {
                1 -> activeList.filter { it.mappedPosition != null }
                2 -> activeList.filter { it.decodedOk }
                3 -> activeList.filter { !it.decodedOk }
                4 -> activeList.filter { it.sourceType.startsWith("GATT") }
                5 -> activeList.filter {
                    it.note.contains("Encrypted", ignoreCase = true) ||
                        it.note.contains("AES", ignoreCase = true) ||
                        it.note.contains("Known TPMS", ignoreCase = true)
                }
                else -> activeList
            }
            base.asReversed()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            ObsidianBlack.copy(alpha = 0.96f),
                            CarbonSurface.copy(alpha = 0.98f),
                            ObsidianBlack.copy(alpha = 0.99f),
                        ),
                    ),
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .navigationBarsPadding()
                .testTag("tpms_debug_hud_overlay"),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
            ) {
                // Header bar
                Surface(
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(
                                    color = when {
                                        paused -> AmberWarning
                                        isScanning -> TelemetryEmerald
                                        else -> GunmetalMuted
                                    },
                                    shape = CircleShape,
                                ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "BLE ADV DEBUG HUD",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                ),
                                color = OfficialCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = copiedToast ?: when {
                                    paused -> "FROZEN · ${activeList.size} captured"
                                    isScanning -> "LIVE CAPTURE · ${activeList.size} frames"
                                    else -> "SCAN PAUSED · ${activeList.size} frames"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = if (copiedToast != null) TelemetryEmerald else if (paused) AmberWarning else GunmetalMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = {
                                if (!paused) snapshot = packets
                                paused = !paused
                            },
                            modifier = Modifier.testTag("tpms_hud_pause_button"),
                        ) {
                            Icon(
                                if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                if (paused) "Resume capture" else "Freeze capture",
                                tint = if (paused) TelemetryEmerald else AmberWarning,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                val text = filtered.joinToString("\n") { formatDebugPacketLine(it, pressureUnit, tempUnit) }
                                if (text.isNotBlank()) {
                                    val ok = copyTpmsTextSafely(clipboard, text)
                                    copiedToast = if (ok) "Copied ${filtered.size} packet(s)" else "Copy failed"
                                }
                            },
                            modifier = Modifier.testTag("tpms_hud_copy_all_button"),
                        ) {
                            Icon(Icons.Filled.ContentCopy, "Copy visible packets", tint = OfficialCyan, modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = {
                                snapshot = emptyList()
                                onClear()
                            },
                            modifier = Modifier.testTag("tpms_hud_clear_button"),
                        ) {
                            Icon(Icons.Filled.DeleteSweep, "Clear debug HUD", tint = SteelSilver, modifier = Modifier.size(22.dp))
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("tpms_hud_close_button"),
                        ) {
                            Icon(Icons.Filled.Close, "Close debug HUD", tint = PureWhite, modifier = Modifier.size(22.dp))
                        }
                    }
                }

                // Live KPI strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianBlack)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HudMetricChip("TOTAL", activeList.size.toString(), PureWhite, Modifier.weight(1f))
                    HudMetricChip("DECODED", decodedCount.toString(), TelemetryEmerald, Modifier.weight(1f))
                    HudMetricChip("RAW/FAIL", undecodedCount.toString(), AmberWarning, Modifier.weight(1f))
                    HudMetricChip("MAPPED", mappedCount.toString(), OfficialCyan, Modifier.weight(1f))
                }

                // 4-Mode Selector: Packets | Live Test | GATT Table | Guide & USB BT
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CarbonSurface)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val modes = listOf(
                        "Live Packets (${activeList.size})",
                        if (liveTestState.running) "Live Test (${liveTestState.elapsedSec}s)" else "Live Test",
                        "GATT Table (${gattServices.size})",
                        "Guide & USB BT",
                    )
                    modes.forEachIndexed { idx, label ->
                        FilterChip(
                            selected = hudMode == idx,
                            onClick = { hudMode = idx },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = if (hudMode == idx) FontWeight.Bold else FontWeight.Normal) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                                selectedLabelColor = TelemetryEmerald,
                            ),
                            modifier = Modifier.testTag("tpms_hud_mode_$idx"),
                        )
                    }
                }

                if (hudMode == 0) {
                    // Guided Baseline / Wheel Delta Proof bar (prompts user to do their physical wheel step!)
                    Surface(
                        color = ElevatedPanel,
                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = when {
                                    baselineMap.isEmpty() -> "WHEEL PROOF: 1) Keep scanning, tap Mark Baseline. 2) Deflate ONE tire 2–3 PSI (or roll 15 m). 3) Tap Check Delta."
                                    deltas.isEmpty() -> "BASELINE SET (${baselineMap.size} sensors). Now deflate/wake ONE tire, then tap Check Delta!"
                                    else -> "FOUND ${deltas.size} CHANGED SENSOR(S): ${deltas.take(2).joinToString(" · ") { "${it.deviceAddress} bytes ${it.changedByteIndices}" }}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (deltas.isNotEmpty()) TelemetryEmerald else SteelSilver,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        baselineMap = com.example.openobd.domain.tpms.TpmsDeltaDiffEngine.captureBaseline(activeList)
                                        deltas = emptyList()
                                        copiedToast = "Baseline saved (${baselineMap.size} sensors)"
                                    },
                                    enabled = activeList.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("Mark Baseline", fontSize = 11.sp, color = OfficialCyan)
                                }
                                OutlinedButton(
                                    onClick = {
                                        deltas = com.example.openobd.domain.tpms.TpmsDeltaDiffEngine.computeDeltas(baselineMap, activeList)
                                        copiedToast = if (deltas.isEmpty()) "No byte changes yet — wake/deflate 1 tire" else "${deltas.size} sensor delta(s) found!"
                                    },
                                    enabled = baselineMap.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("Check Delta", fontSize = 11.sp, color = TelemetryEmerald)
                                }
                            }
                        }
                    }
                }

                if (hudMode == 1) {
                    val testStats = remember(activeList, liveTestState.startedAtMs, showAllInLiveTest) {
                        com.example.openobd.domain.tpms.TpmsLiveTestAnalyzer.computeStats(
                            packets = activeList,
                            windowStartMs = liveTestState.startedAtMs,
                            tpmsOnly = !showAllInLiveTest,
                        )
                    }
                    val ubNeedsFw = usbBtState.detected && usbBtState.driverMode == com.example.openobd.domain.transport.UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("tpms_hud_live_test"),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item {
                            Surface(
                                color = ElevatedPanel,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (liveTestState.running) TelemetryEmerald else OfficialCyan.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("BUILT-IN ADAPTER LIVE TEST & OPTIONS", fontWeight = FontWeight.Bold, color = PureWhite, fontSize = 12.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                        FilterChip(
                                            selected = liveTestState.radioMode == com.example.openobd.domain.tpms.TpmsRadioMode.BUILTIN_BLE,
                                            onClick = { onUsbBtAction("radio:builtin") },
                                            label = { Text("Built-in BLE (Recommended)", style = MaterialTheme.typography.labelSmall) },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f), selectedLabelColor = TelemetryEmerald),
                                        )
                                        FilterChip(
                                            selected = liveTestState.radioMode == com.example.openobd.domain.tpms.TpmsRadioMode.USB_BT_OTG,
                                            onClick = { onUsbBtAction("radio:usb") },
                                            label = { Text(if (ubNeedsFw) "USB BT (UB500 Needs FW)" else "USB BT OTG", style = MaterialTheme.typography.labelSmall) },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AmberWarning.copy(alpha = 0.22f), selectedLabelColor = AmberWarning),
                                        )
                                    }
                                    if (ubNeedsFw) {
                                        Text(
                                            "${usbBtState.deviceName} (${usbBtState.vidPidHex}) needs ${usbBtState.requiredFirmwareFile ?: "firmware"} on cold boot — Built-in Android BLE captures sensors with zero extra driver.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AmberWarning,
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                        listOf(30 to "30s", 60 to "60s", 90 to "90s", 0 to "Continuous").forEach { (sec, lbl) ->
                                            FilterChip(
                                                selected = selectedDurationSec == sec,
                                                onClick = { selectedDurationSec = sec },
                                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OfficialCyan.copy(alpha = 0.2f), selectedLabelColor = OfficialCyan),
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                        listOf(0 to "Low-Lat Cont.", 15 to "Refresh 15s", 30 to "Refresh 30s", 60 to "Refresh 60s").forEach { (sec, lbl) ->
                                            FilterChip(
                                                selected = selectedRefreshSec == sec,
                                                onClick = { selectedRefreshSec = sec },
                                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OfficialCyan.copy(alpha = 0.2f), selectedLabelColor = OfficialCyan),
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                        if (liveTestState.running) {
                                            OutlinedButton(
                                                onClick = { onUsbBtAction("live_test_stop") },
                                                border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.8f)),
                                                modifier = Modifier.height(48.dp).testTag("tpms_live_test_stop"),
                                            ) { Text("Stop Test (${liveTestState.elapsedSec}s)", color = CrimsonRedline, fontWeight = FontWeight.Bold) }
                                        } else {
                                            OutlinedButton(
                                                onClick = { onUsbBtAction("live_test_start:$selectedDurationSec:$selectedRefreshSec") },
                                                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.8f)),
                                                modifier = Modifier.height(48.dp).testTag("tpms_live_test_start"),
                                            ) { Text("Start Live Test", color = TelemetryEmerald, fontWeight = FontWeight.Bold) }
                                        }
                                        OutlinedButton(
                                            onClick = { showAllInLiveTest = !showAllInLiveTest },
                                            modifier = Modifier.height(48.dp),
                                        ) { Text(if (showAllInLiveTest) "TPMS/Enc Only" else "Show All BLE", color = OfficialCyan, fontSize = 11.sp) }
                                        OutlinedButton(
                                            onClick = {
                                                val report = com.example.openobd.domain.tpms.TpmsLiveTestAnalyzer.buildLiveTestReport(
                                                    radioLabel = liveTestState.radioMode.label,
                                                    durationSec = liveTestState.durationSec,
                                                    refreshIntervalSec = liveTestState.refreshIntervalSec,
                                                    elapsedSec = liveTestState.elapsedSec,
                                                    usbBtSummary = if (usbBtState.detected) "${usbBtState.deviceName} (${usbBtState.vidPidHex}) · ${usbBtState.driverMode.badge}" else "None",
                                                    stats = testStats,
                                                    gattServices = gattServices,
                                                )
                                                val ok = copyTpmsTextSafely(clipboard, report)
                                                copiedToast = if (ok) "Copied live test report" else "Copy failed"
                                            },
                                            modifier = Modifier.height(48.dp),
                                        ) { Text("Copy Report", color = PureWhite, fontSize = 11.sp) }
                                    }
                                    val statusText = when {
                                        liveTestState.running && liveTestState.durationSec > 0 ->
                                            "LIVE: ${liveTestState.elapsedSec}s / ${liveTestState.durationSec}s · ${testStats.size} sensor(s) heard · ${if (liveTestState.refreshIntervalSec > 0) "refresh every ${liveTestState.refreshIntervalSec}s" else "low-latency continuous"}"
                                        liveTestState.running ->
                                            "LIVE (Continuous): ${liveTestState.elapsedSec}s · ${testStats.size} sensor(s) heard"
                                        liveTestState.completed ->
                                            "TEST COMPLETE (${liveTestState.elapsedSec}s): ${testStats.size} sensor(s) verified via Built-in BLE."
                                        else ->
                                            "Ready. Parked JK Tyre sensors transmit roughly every 30–60s — use 60s or 90s for best coverage."
                                    }
                                    Text(statusText, style = MaterialTheme.typography.labelSmall, color = if (liveTestState.running || liveTestState.completed) TelemetryEmerald else SteelSilver)
                                    liveTestState.gattProbeMessage?.let { gMsg ->
                                        Text("GATT: $gMsg", style = MaterialTheme.typography.labelSmall, color = OfficialCyan)
                                    }
                                }
                            }
                        }
                        if (testStats.isEmpty()) {
                            item {
                                Surface(
                                    color = CarbonSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, HairlineDivider),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        "No TPMS/encrypted sensors recorded in this test window yet.\nTap Start Live Test and wake/deflate a tire (or wait ~30–60s for parked broadcasts).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SteelSilver,
                                        modifier = Modifier.padding(14.dp),
                                    )
                                }
                            }
                        } else {
                            items(testStats, key = { it.deviceAddress }) { stat ->
                                Surface(
                                    color = CarbonSurface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            stat.statusLabel == "DECODED" -> TelemetryEmerald.copy(alpha = 0.7f)
                                            stat.statusLabel == "ENC 0xFFE0" -> AmberWarning.copy(alpha = 0.65f)
                                            else -> OfficialCyan.copy(alpha = 0.4f)
                                        },
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                "${stat.deviceName} · ${stat.deviceAddress} · [${stat.statusLabel}]",
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = if (stat.statusLabel == "DECODED") TelemetryEmerald else if (stat.statusLabel == "ENC 0xFFE0") AmberWarning else PureWhite,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val avgStr = stat.avgIntervalSec?.let { "avg ${"%.1f".format(Locale.US, it)}s" } ?: "avg — (wait 2nd pkt)"
                                            val lastStr = stat.lastIntervalSec?.let { "last ${"%.1f".format(Locale.US, it)}s" } ?: ""
                                            val psiStr = stat.decodedPsi?.let { " · ${"%.1f".format(Locale.US, it)} PSI" }.orEmpty()
                                            Text(
                                                "pkts=${stat.packetCount} · $avgStr${if (lastStr.isNotEmpty()) " ($lastStr)" else ""} · ${stat.latestRssi ?: "—"} dBm · ${if (stat.payloadChanged) "CHANGED" else "STATIC"}$psiStr",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                color = if (stat.payloadChanged) TelemetryEmerald else SteelSilver,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                stat.latestHex,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 9.sp,
                                                color = GunmetalMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onUsbBtAction("gatt_probe:${stat.deviceAddress}")
                                                hudMode = 2
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.height(48.dp),
                                        ) {
                                            Text("Probe GATT", fontSize = 10.sp, color = OfficialCyan, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (hudMode == 2) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("tpms_hud_gatt_table"),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        liveTestState.gattProbeMessage?.let { gMsg ->
                            item {
                                Surface(
                                    color = ElevatedPanel,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(gMsg, style = MaterialTheme.typography.labelSmall, color = OfficialCyan, modifier = Modifier.padding(10.dp))
                                }
                            }
                        }
                        if (gattServices.isEmpty()) {
                            item {
                                Surface(
                                    color = ElevatedPanel,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, HairlineDivider),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "No active GATT table yet.\n\n• Passive valve sensors (JK Treel / Jansite / Sensy / iBeacon) broadcast via ADV packets — use Live Packets.\n• Dedicated BLE receivers (FBB0 / FFE0 / FFF0 / Nordic UART) populate this GATT Table when you tap Connect Receiver on the TPMS screen.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SteelSilver,
                                        modifier = Modifier.padding(14.dp),
                                    )
                                }
                            }
                        } else {
                            items(gattServices, key = { it.serviceUuid }) { svc ->
                                Surface(
                                    color = ElevatedPanel,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("SVC ${svc.serviceUuid}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = OfficialCyan, fontSize = 12.sp)
                                        svc.characteristics.forEach { ch ->
                                            Text(
                                                text = "  • ${ch.uuid} [${ch.propsLabel}] CCCD=${if (ch.cccdEnabled) "ON" else "OFF"} · rd=${ch.readCount} ntf=${ch.notifyCount}${if (ch.lastHex.isNotBlank()) "\n    HEX: ${ch.lastHex}" else ""}",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                color = if (ch.notifyCount > 0 || ch.readCount > 0) TelemetryEmerald else SteelSilver,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (hudMode == 3) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("tpms_hud_usb_bt_guide"),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item {
                            Surface(
                                color = ElevatedPanel,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (usbBtState.hciProbeOk) TelemetryEmerald else AmberWarning.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("TP-LINK / OPEN USB BT OTG ADAPTER", fontWeight = FontWeight.Bold, color = PureWhite, fontSize = 12.sp)
                                    Text(
                                        text = if (usbBtState.detected) {
                                            "${usbBtState.deviceName} (${usbBtState.vidPidHex})\nChip: ${usbBtState.chipset} · ${usbBtState.driverMode.badge}\nHCI: ${usbBtState.hciVersionLabel} · Mfg: ${usbBtState.manufacturerName} · BD_ADDR: ${usbBtState.bdAddress}\nLE Adv Reports: ${usbBtState.advReportsCount}"
                                        } else {
                                            usbBtState.statusMessage
                                        },
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = if (usbBtState.hciProbeOk) TelemetryEmerald else SteelSilver,
                                    )
                                    if (usbBtState.detected) {
                                        Text(usbBtState.statusMessage, style = MaterialTheme.typography.labelSmall, color = AmberWarning)
                                    }
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        OutlinedButton(onClick = { onUsbBtAction("detect") }) { Text("Detect USB BT", fontSize = 11.sp, color = OfficialCyan) }
                                        OutlinedButton(onClick = { onUsbBtAction("probe") }) { Text("Probe & Scan LE", fontSize = 11.sp, color = TelemetryEmerald) }
                                        if (usbBtState.isScanningLe) {
                                            OutlinedButton(onClick = { onUsbBtAction("stop") }) { Text("Stop", fontSize = 11.sp, color = CrimsonRedline) }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val text = com.example.openobd.domain.tpms.TpmsDeltaDiffEngine.buildGuidedCaptureReport(
                                                    usbBtSummary = if (usbBtState.detected) "${usbBtState.deviceName} (${usbBtState.vidPidHex}) · ${usbBtState.driverMode.badge} · ${usbBtState.hciVersionLabel}" else "Built-in Android BLE",
                                                    gattServices = gattServices,
                                                    deltas = deltas,
                                                    packets = activeList,
                                                )
                                                val ok = copyTpmsTextSafely(clipboard, text)
                                                copiedToast = if (ok) "Copied full TPMS capture bundle" else "Copy failed"
                                            },
                                        ) {
                                            Text("Copy Bundle", fontSize = 11.sp, color = PureWhite)
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("YOUR PART — 5 STEPS FOR ACCURATE TPMS DATA", fontWeight = FontWeight.Bold, color = OfficialCyan, fontSize = 12.sp)
                                    Text("1. Radio: Use built-in Android BLE (zero driver needed!), OR plug a ROM-ready USB BT dongle (TP-Link UB400 / CSR8510, Barrot BR8551, Actions ATS2851) via data OTG.", fontSize = 11.sp, color = SteelSilver)
                                    Text("2. Note on TP-Link UB500 / Realtek RTL8761BU: Unrooted Android cannot load Linux btusb/.ko kernel modules or rtl8761bu_fw.bin. Use built-in Android BLE here, or Linux/Kali btmon.", fontSize = 11.sp, color = AmberWarning)
                                    Text("3. Wake sensors: Turn ignition ON. Roll the car 10–20 m OR gently deflate one valve 2–3 PSI for 2 seconds to trigger burst transmission.", fontSize = 11.sp, color = SteelSilver)
                                    Text("4. Prove the wheel: Tap Live Packets → Mark Baseline → wake/deflate ONE tire → Check Delta to confirm exact MAC + byte offsets before mapping FL/FR/RL/RR/SP.", fontSize = 11.sp, color = SteelSilver)
                                    Text("5. Export: Tap Copy Bundle above if a sensor uses encrypted/custom bytes so we can add a dedicated decoder rule.", fontSize = 11.sp, color = SteelSilver)
                                }
                            }
                        }
                        item {
                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, HairlineDivider),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("SUPPORTED OPEN & TP-LINK USB BT ADAPTERS", fontWeight = FontWeight.Bold, color = PureWhite, fontSize = 12.sp)
                                    com.example.openobd.domain.transport.UsbBluetoothAdapterCatalog.allProfiles().forEach { p ->
                                        Text(
                                            text = "• ${p.displayName} (${p.vidPidHex}) — ${p.chipset} [${p.driverMode.badge}]${p.requiredFirmwareFile?.let { " · FW: $it" }.orEmpty()}",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 9.5.sp,
                                            color = if (p.driverMode == com.example.openobd.domain.transport.UsbBtDriverMode.ROM_READY_USER_SPACE_HCI) TelemetryEmerald else SteelSilver,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                // Filter chips + Full AD toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val filters = listOf(
                        "All (${activeList.size})",
                        "Mapped ($mappedCount)",
                        "Decoded ($decodedCount)",
                        "Raw ($undecodedCount)",
                        "GATT ($gattCount)",
                        "Enc/TPMS ($encTpmsCount)",
                    )
                    filters.forEachIndexed { idx, label ->
                        FilterChip(
                            selected = filterIndex == idx,
                            onClick = { filterIndex = idx },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.2f),
                                selectedLabelColor = OfficialCyan,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("tpms_hud_filter_$idx"),
                        )
                    }
                    FilterChip(
                        selected = showFullAd,
                        onClick = { showFullAd = !showFullAd },
                        label = { Text("Full AD", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TelemetryEmerald.copy(alpha = 0.2f),
                            selectedLabelColor = TelemetryEmerald,
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("tpms_hud_full_ad_toggle"),
                    )
                }

                Spacer(Modifier.height(4.dp))

                // Packet list or empty state
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Filled.Sensors,
                                contentDescription = null,
                                tint = OfficialCyan.copy(alpha = 0.6f),
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = if (activeList.isEmpty()) "Waiting for live BLE packets…" else "No packets match this filter",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            Text(
                                text = "Keep Scan BLE running to inspect raw advertising hex alongside decoded PSI and temperature in real time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = GunmetalMuted,
                            )
                            if (!isScanning && activeList.isEmpty()) {
                                OutlinedButton(
                                    onClick = onStartScan,
                                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("tpms_hud_start_scan_button"),
                                ) {
                                    Icon(Icons.Filled.Terminal, null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Start BLE Scan", color = OfficialCyan, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("tpms_hud_packet_list"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filtered, key = { it.id }) { pkt ->
                            DebugPacketCard(
                                packet = pkt,
                                pressureUnit = pressureUnit,
                                tempUnit = tempUnit,
                                showFullAd = showFullAd,
                                onCopy = {
                                    val ok = copyTpmsTextSafely(clipboard, formatDebugPacketLine(pkt, pressureUnit, tempUnit))
                                    copiedToast = if (ok) "Copied ${pkt.deviceAddress} packet" else "Copy failed"
                                },
                            )
                        }
                    }
                }
                } // end hudMode == 0
            }
        }
    }
}

@Composable
private fun HudMetricChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                color = accent,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    letterSpacing = 0.5.sp,
                ),
                color = GunmetalMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DebugPacketCard(
    packet: TpmsDebugPacket,
    pressureUnit: TpmsPressureUnit,
    tempUnit: TpmsTempUnit,
    showFullAd: Boolean,
    onCopy: () -> Unit,
) {
    val accentColor = when {
        packet.decodedOk && packet.isLeaking -> CrimsonRedline
        packet.decodedOk && packet.mappedPosition != null -> TelemetryEmerald
        packet.decodedOk -> OfficialCyan
        else -> AmberWarning
    }
    var showAlignment by remember(packet.id) { mutableStateOf(false) }
    val payloadBytes = remember(packet.payloadHex) {
        Regex("[0-9a-fA-F]{2}")
            .findAll(packet.payloadHex)
            .map { it.value.toInt(16).toByte() }
            .toList()
            .toByteArray()
    }
    val encryptedFrame = remember(payloadBytes, packet.companyId, packet.deviceAddress, packet.serviceUuids, packet.rawAdHex) {
        TpmsProtocolParser.detectEncryptedFfe0MacFrame(
            bytes = payloadBytes,
            companyId = packet.companyId,
            deviceAddress = packet.deviceAddress,
            serviceUuids = packet.serviceUuids,
            rawAdHex = packet.rawAdHex,
        )
    }
    val inspection = remember(payloadBytes, packet.companyId, packet.deviceAddress, packet.serviceUuids, packet.rawAdHex, encryptedFrame) {
        if (encryptedFrame == null && payloadBytes.size >= 16) {
            TpmsProtocolParser.inspectTreelAlignment(
                bytes = payloadBytes,
                companyId = packet.companyId,
                deviceAddress = packet.deviceAddress,
                serviceUuids = packet.serviceUuids,
                rawAdHex = packet.rawAdHex,
            )
        } else {
            null
        }
    }
    val timeStr = remember(packet.timestampMs) {
        HudTimeFormat.get()?.format(Date(packet.timestampMs)).orEmpty()
    }
    val cidStr = packet.companyId?.let { "0x%04X".format(Locale.US, it) }
    val uuidShort = remember(packet.serviceUuids) {
        packet.serviceUuids.take(3).joinToString(",") { u ->
            val low = u.lowercase(Locale.US)
            if (low.startsWith("0000") && low.endsWith("-0000-1000-8000-00805f9b34fb")) {
                low.substring(4, 8).uppercase(Locale.US)
            } else {
                low.take(8).uppercase(Locale.US)
            }
        }
    }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Top meta row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(5.dp),
                ) {
                    Text(
                        text = packet.sourceType,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                        ),
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
                packet.mappedPosition?.let { pos ->
                    Surface(
                        color = TelemetryEmerald.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(5.dp),
                    ) {
                        Text(
                            text = pos.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            ),
                            color = TelemetryEmerald,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = packet.deviceName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                    color = GunmetalMuted,
                )
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.testTag("tpms_hud_copy_pkt_${packet.id}"),
                ) {
                    Icon(Icons.Filled.ContentCopy, "Copy packet hex", tint = SteelSilver, modifier = Modifier.size(16.dp))
                }
            }

            // Address / RSSI / CID / UUID row
            Text(
                text = buildString {
                    append(packet.deviceAddress)
                    packet.rssi?.let { append(" · ").append(it).append(" dBm") }
                    append(" · ").append(packet.byteCount).append("B")
                    cidStr?.let { append(" · CID ").append(it) }
                    if (uuidShort.isNotEmpty()) append(" · UUID ").append(uuidShort)
                },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                color = GunmetalMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 6.dp),
            )

            // Side-by-side Decoded Values vs Raw Payload Hex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                // Left column: Decoded telemetry
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
                    modifier = Modifier.weight(0.95f),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (packet.decodedOk && packet.rawPsi != null && packet.rawTempC != null) {
                            val shownPsi = packet.calibratedPsi ?: packet.rawPsi
                            val shownTempC = packet.calibratedTempC ?: packet.rawTempC
                            Text(
                                text = TpmsUnitConverter.formatPressure(shownPsi, pressureUnit),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = if (packet.isLeaking) CrimsonRedline else TelemetryEmerald,
                                maxLines = 1,
                            )
                            Text(
                                text = TpmsUnitConverter.formatTemp(shownTempC, tempUnit, decimals = 1) +
                                    (packet.batteryPct?.let { " · $it%" }.orEmpty()),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = PureWhite,
                                maxLines = 1,
                            )
                            if (packet.calibratedPsi != null && packet.calibratedPsi != packet.rawPsi) {
                                Text(
                                    text = "raw ${TpmsUnitConverter.formatPressure(packet.rawPsi, pressureUnit)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                    ),
                                    color = GunmetalMuted,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = buildString {
                                    append(packet.decoderUsed.ifBlank { packet.profileUsed.name })
                                    if (packet.sensorId.isNotBlank()) append(" · ").append(packet.sensorId)
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                ),
                                color = OfficialCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else if (encryptedFrame != null) {
                            Text(
                                text = "ENCRYPTED 16B",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = AmberWarning,
                                maxLines = 1,
                            )
                            Text(
                                text = if (packet.note.startsWith("AES plaintext")) {
                                    packet.note
                                } else {
                                    "0xFFE0 MAC+16B AES-128 block · key required"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = SteelSilver,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "CIPHER: ${encryptedFrame.cipherBlockHex}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    lineHeight = 12.sp,
                                ),
                                color = GunmetalMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Text(
                                text = "UNDECODED",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = AmberWarning,
                                maxLines = 1,
                            )
                            Text(
                                text = packet.note.ifBlank { "No matching decoder" },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = SteelSilver,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Right column: Raw BLE hex bytes
                Surface(
                    color = ObsidianBlack,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.weight(1.25f),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    ) {
                        Text(
                            text = "RAW PAYLOAD HEX",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                letterSpacing = 0.5.sp,
                            ),
                            color = GunmetalMuted,
                        )
                        Text(
                            text = packet.payloadHex.ifBlank { "—" },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                            ),
                            color = PureWhite,
                        )
                        if (showFullAd && packet.rawAdHex.isNotBlank()) {
                            Text(
                                text = "AD: ${packet.rawAdHex}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    lineHeight = 12.sp,
                                ),
                                color = SteelSilver,
                            )
                        }
                    }
                }
            }

            // Optional expandable Treel byte-alignment & pressure-scaling inspector
            if (inspection != null) {
                Surface(
                    onClick = { showAlignment = !showAlignment },
                    color = ElevatedPanel.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(end = 6.dp)
                        .testTag("tpms_hud_align_toggle_${packet.id}"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${inspection.frameLayout} · BYTE ALIGNMENT & SCALING",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                ),
                                color = OfficialCyan,
                            )
                            Text(
                                text = if (showAlignment) "HIDE" else "INSPECT",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                ),
                                color = TelemetryEmerald,
                            )
                        }
                        if (showAlignment) {
                            Text(
                                text = "base=${inspection.baseOffset} · " +
                                    "idx=0x%02X".format(Locale.US, inspection.idxByte) +
                                    " · ID=${inspection.sensorIdHex} · batt=${inspection.battRaw}% · " +
                                    "flags=0x%02X".format(Locale.US, inspection.flagsRaw),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                color = PureWhite,
                            )
                            Text(
                                text = "p[${inspection.pRawHex}] LE=${inspection.pLeU32} · BE=${inspection.pBeU32}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                color = SteelSilver,
                            )
                            Text(
                                text = "LE PSI: Pa(÷1000)=${"%.2f".format(Locale.US, inspection.lePaPsi)} · 10Pa(÷100)=${"%.2f".format(Locale.US, inspection.le10PaPsi)} · 100Pa(÷10)=${"%.2f".format(Locale.US, inspection.le100PaPsi)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                color = TelemetryEmerald,
                            )
                            Text(
                                text = "BE PSI: Pa=${"%.2f".format(Locale.US, inspection.bePaPsi)} · 10Pa=${"%.2f".format(Locale.US, inspection.be10PaPsi)} | t[${inspection.tRawHex}] LE=${"%.2f°C".format(Locale.US, inspection.leTempC)} BE=${"%.2f°C".format(Locale.US, inspection.beTempC)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                color = GunmetalMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatDebugPacketLine(
    pkt: TpmsDebugPacket,
    pressureUnit: TpmsPressureUnit,
    tempUnit: TpmsTempUnit,
): String {
    val time = HudTimeFormat.get()?.format(Date(pkt.timestampMs)).orEmpty()
    val cid = pkt.companyId?.let { "CID=0x%04X".format(Locale.US, it) } ?: "CID=none"
    val pos = pkt.mappedPosition?.shortLabel ?: "UNMAPPED"
    val decodedPart = if (pkt.decodedOk && pkt.rawPsi != null && pkt.rawTempC != null) {
        val shownPsi = pkt.calibratedPsi ?: pkt.rawPsi
        val shownTemp = pkt.calibratedTempC ?: pkt.rawTempC
        "OK[${pkt.decoderUsed}] ${TpmsUnitConverter.formatPressure(shownPsi, pressureUnit)} ${TpmsUnitConverter.formatTemp(shownTemp, tempUnit, decimals = 1)}" +
            (pkt.batteryPct?.let { " ${it}%" }.orEmpty()) +
            (if (pkt.sensorId.isNotBlank()) " ID=${pkt.sensorId}" else "")
    } else {
        "RAW(${pkt.note})"
    }
    return "$time [${pkt.sourceType}/$pos] ${pkt.deviceAddress} (${pkt.deviceName}) rssi=${pkt.rssi ?: "?"} $cid ${pkt.byteCount}B $decodedPart HEX=${pkt.payloadHex}" +
        (if (pkt.rawAdHex.isNotBlank()) " AD=${pkt.rawAdHex}" else "")
}
