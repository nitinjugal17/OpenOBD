package com.example.openobd.ui.pro

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.pro.CanCaptureStats
import com.example.openobd.domain.pro.CanFrame
import com.example.openobd.domain.pro.DoipProtocolHelper
import com.example.openobd.domain.pro.J2534CanProfile
import com.example.openobd.domain.pro.Kwp2000Helper
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

@Composable
fun ProNetworksTab(
    isConnected: Boolean,
    isSniffingCan: Boolean,
    canFrames: List<CanFrame>,
    canStats: CanCaptureStats,
    activeSnifferDbc: com.example.openobd.domain.opendbc.DbcFile? = null,
    onOpenOpendbcBrowser: () -> Unit = {},
    onOpenCaruspexEcus: () -> Unit = {},
    doipStatusText: String,
    kwpStatusText: String,
    onToggleCanSniffer: (filterId: String) -> Unit,
    onClearCanFrames: () -> Unit,
    onExportCanFrames: (asJson: Boolean) -> Unit,
    onProbeDoipUdp: (targetIp: String) -> Unit,
    onProbeDoipTcp: (targetIp: String, sourceAddrHex: String) -> Unit,
    onRunKwpInit: (Kwp2000Helper.InitMode, ecuAddr: String) -> Unit,
) {
    var filterId by remember { mutableStateOf("") }
    var doipIp by remember { mutableStateOf("255.255.255.255") }
    var doipSrcHex by remember { mutableStateOf("0E80") }
    var kwpMode by remember { mutableStateOf(Kwp2000Helper.InitMode.FAST_INIT) }
    var kwpEcuAddr by remember { mutableStateOf("10") }
    var j2534Profile by remember { mutableStateOf(J2534CanProfile()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Live Non-Blocking CAN Bus Sniffer
        Surface(
            color = ElevatedPanel,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, if (isSniffingCan) TelemetryEmerald.copy(alpha = 0.6f) else HairlineDivider),
            modifier = Modifier.fillMaxWidth().testTag("pro_can_sniffer_card"),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("LIVE CAN BUS SNIFFER", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                        Text(
                            text = "${canStats.totalFrames} frames · ${canStats.uniqueIds} IDs · ${String.format(Locale.US, "%.1f", canStats.framesPerSec)} fps",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSniffingCan) TelemetryEmerald else GunmetalMuted,
                        )
                    }
                    StatusPill(label = if (isSniffingCan) "LIVE" else "PAUSED", color = if (isSniffingCan) TelemetryEmerald else GunmetalMuted, dot = isSniffingCan)
                }
                OutlinedTextField(
                    value = filterId,
                    onValueChange = { filterId = it.uppercase().filter { c -> c in '0'..'9' || c in 'A'..'F' }.take(8) },
                    label = { Text("Arb ID Filter (optional, e.g. 7E8)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onToggleCanSniffer(filterId) },
                        enabled = isConnected,
                        colors = ButtonDefaults.buttonColors(containerColor = if (isSniffingCan) AmberWarning else TelemetryEmerald),
                        modifier = Modifier.weight(1f).testTag("pro_can_toggle_button"),
                    ) {
                        Icon(if (isSniffingCan) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSniffingCan) "Stop" else "Capture")
                    }
                    OutlinedButton(onClick = onClearCanFrames, modifier = Modifier.testTag("pro_can_clear_button")) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear CAN log", modifier = Modifier.size(16.dp))
                    }
                    OutlinedButton(
                        onClick = { onExportCanFrames(false) },
                        enabled = canFrames.isNotEmpty(),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Export CAN CSV", modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CSV")
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = activeSnifferDbc?.let { "DBC Active: ${it.name} (${it.messageCount} msgs)" }
                            ?: "No opendbc DBC attached — raw hex mode",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (activeSnifferDbc != null) TelemetryEmerald else GunmetalMuted,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = onOpenOpendbcBrowser, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(if (activeSnifferDbc != null) "Change DBC" else "Attach DBC", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(onClick = onOpenCaruspexEcus, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Text("ECUs", maxLines = 1, softWrap = false)
                        }
                    }
                }
                val visibleFrames = remember(canFrames, filterId) {
                    val f = filterId.trim().uppercase()
                    canFrames.filter { f.isEmpty() || it.arbId.contains(f) }.takeLast(12).reversed()
                }
                if (visibleFrames.isEmpty()) {
                    Text(
                        text = if (isConnected) "Tap Capture to start non-blocking CAN frame monitoring." else "Connect an adapter or Simulator to capture CAN frames.",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                } else {
                    visibleFrames.forEach { frame ->
                        val dbcDecoded = remember(activeSnifferDbc, frame.arbId, frame.dataHex) {
                            activeSnifferDbc?.let { com.example.openobd.domain.opendbc.OpendbcParser.decodeFrame(it, frame.arbId, frame.dataHex) }
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (dbcDecoded != null) "${frame.arbId} · ${dbcDecoded.messageName}" else frame.arbId,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                    color = if (dbcDecoded != null) TelemetryEmerald else OfficialCyan,
                                )
                                Text(
                                    text = "[${frame.dlc}] ${frame.dataHex}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = if (frame.deltaBytes.isNotEmpty()) AmberWarning else SteelSilver,
                                )
                            }
                            if (dbcDecoded != null && dbcDecoded.signals.isNotEmpty()) {
                                Text(
                                    text = dbcDecoded.compactSummary(maxSignals = 3),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = OfficialCyan,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. DoIP (ISO 13400) Real UDP/TCP Discovery
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Router, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                    Text("DoIP (ISO 13400 · TCP/UDP 13400)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = doipIp, onValueChange = { doipIp = it }, label = { Text("Gateway IP") }, singleLine = true, modifier = Modifier.weight(1.4f))
                    OutlinedTextField(value = doipSrcHex, onValueChange = { doipSrcHex = it }, label = { Text("SA Hex") }, singleLine = true, modifier = Modifier.weight(0.8f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { onProbeDoipUdp(doipIp) }, modifier = Modifier.weight(1f).testTag("pro_doip_udp_button")) {
                        Text("UDP Discover")
                    }
                    OutlinedButton(onClick = { onProbeDoipTcp(doipIp, doipSrcHex) }, modifier = Modifier.weight(1f).testTag("pro_doip_tcp_button")) {
                        Text("TCP Activate")
                    }
                }
                val preview = remember(doipSrcHex) {
                    val sa = doipSrcHex.toIntOrNull(16) ?: 0x0E80
                    DoipProtocolHelper.buildDiagnosticMessageHex(sa, 0x07E0, "22F190")
                }
                Text("Frame preview (Read VIN): $preview", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = GunmetalDim)
                if (doipStatusText.isNotBlank()) {
                    Text(doipStatusText, style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                }
            }
        }

        // 3. KWP2000 (ISO 14230) Init Helper
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("KWP2000 (ISO 14230)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kwp2000Helper.InitMode.entries.forEach { m ->
                        FilterChip(
                            selected = kwpMode == m,
                            onClick = { kwpMode = m },
                            label = { Text(if (m == Kwp2000Helper.InitMode.FAST_INIT) "Fast Init" else "5-Baud Init") },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = kwpEcuAddr, onValueChange = { kwpEcuAddr = it.take(2).uppercase() }, label = { Text("ECU Addr") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(
                        onClick = { onRunKwpInit(kwpMode, kwpEcuAddr) },
                        enabled = isConnected,
                        modifier = Modifier.weight(1.3f).testTag("pro_kwp_init_button"),
                    ) {
                        Text("Run KWP Init")
                    }
                }
                if (kwpStatusText.isNotBlank()) {
                    Text(kwpStatusText, style = MaterialTheme.typography.labelSmall, color = TelemetryEmerald)
                }
            }
        }

        // 4. J2534 PassThru (CAN-only) Profile & Honest Platform Note
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Cable, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(20.dp))
                    Text("J2534 PassThru (CAN only · Bridge)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                }
                Text(
                    text = "Native Windows J2534 DLL drivers cannot load directly on Android. Use this CAN-only ISO15765 profile to configure a LAN/USB-TCP PassThru bridge.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberWarning,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    J2534CanProfile.BAUD_OPTIONS.forEach { baud ->
                        FilterChip(
                            selected = j2534Profile.baudRate == baud,
                            onClick = { j2534Profile = j2534Profile.copy(baudRate = baud) },
                            label = { Text("${baud / 1000}k") },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = j2534Profile.flowControlTxId,
                        onValueChange = { j2534Profile = j2534Profile.copy(flowControlTxId = it.uppercase().take(8)) },
                        label = { Text("FC TX") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = j2534Profile.flowControlRxId,
                        onValueChange = { j2534Profile = j2534Profile.copy(flowControlRxId = it.uppercase().take(8)) },
                        label = { Text("FC RX") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(j2534Profile.buildInitSummary(), style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = SteelSilver)
            }
        }
    }
}
