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

        val filtered = remember(activeList, filterIndex) {
            val base = when (filterIndex) {
                1 -> activeList.filter { it.mappedPosition != null }
                2 -> activeList.filter { it.decodedOk }
                3 -> activeList.filter { !it.decodedOk }
                4 -> activeList.filter { it.sourceType.startsWith("GATT") }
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
                        verticalArrangement = Arrangement.spacedBy(3.dp),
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
                        verticalArrangement = Arrangement.spacedBy(3.dp),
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
