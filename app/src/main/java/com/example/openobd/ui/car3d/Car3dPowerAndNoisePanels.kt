package com.example.openobd.ui.car3d

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.acoustics.AcousticAnalyzerUiState
import com.example.openobd.domain.acoustics.AcousticBand
import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.car3d.Car3dSceneSnapshot
import com.example.openobd.domain.car3d.ValueBasis
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Car3dPowerBreakdownPanel(
    scene: Car3dSceneSnapshot,
    onSelectPart: (Car3dPartId) -> Unit,
    onOpenBatteryTester: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val power = scene.powerBreakdown
    val chargeColor = when {
        !power.hasLiveVehicle -> GunmetalDim
        power.chargingStatusLabel in setOf("LOW BATTERY", "OVER-VOLTAGE", "DISCHARGING") -> CrimsonRedline
        power.chargingStatusLabel == "HEAVY LOAD" -> AmberWarning
        else -> TelemetryEmerald
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Total Electrical Bus Summary Card
        Surface(
            color = ElevatedPanel,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, chargeColor.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth().testTag("car3d_power_summary"),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Bolt, null, tint = chargeColor, modifier = Modifier.size(16.dp))
                        Text("TOTAL BUS POWER", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = chargeColor)
                    }
                    Surface(
                        color = chargeColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, chargeColor.copy(alpha = 0.6f)),
                    ) {
                        Text(
                            text = "${power.chargingStatusLabel} · ${power.basis.badge}",
                            color = chargeColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    PowerStat("VOLTAGE", power.busVoltageV?.let { String.format(Locale.US, "%.2f", it) } ?: "--", "V", chargeColor)
                    PowerStat("TOTAL DRAW", power.totalCurrentA?.let { String.format(Locale.US, "%.1f", it) } ?: "--", "A", PureWhite)
                    PowerStat("TOTAL WATTS", power.totalPowerW?.let { String.format(Locale.US, "%.0f", it) } ?: "--", "W", AmberWarning)
                    PowerStat("ALT RESERVE", power.headroomPct?.let { String.format(Locale.US, "%.0f", it) } ?: "--", "%", OfficialCyan)
                }
                power.headroomPct?.let { pct ->
                    LinearProgressIndicator(
                        progress = { ((100.0 - pct) / 100.0).coerceIn(0.0, 1.0).toFloat() },
                        color = if (pct < 20.0) CrimsonRedline else if (pct < 40.0) AmberWarning else TelemetryEmerald,
                        trackColor = ObsidianBlack,
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    )
                }
                Text(
                    text = buildString {
                        append("Source: ${power.busVoltageSource}")
                        power.harnessDropV?.let { append(String.format(Locale.US, " · Harness ΔV %.2fV", it)) }
                        power.netBatteryCurrentA?.let { append(String.format(Locale.US, " · Clamp %.1fA", it)) }
                        append(" · Per-module A/W are modeled from live RPM, ECT, speed, load & G-force.")
                    },
                    fontSize = 9.5.sp,
                    color = GunmetalMuted,
                )
            }
        }

        // Per-Module Breakdown Rows
        Text(
            text = "MODULE CONSUMPTION BREAKDOWN (TAP TO LOCATE)",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
            color = OfficialCyan,
        )
        power.items.forEach { item ->
            val barColor = when {
                !power.hasLiveVehicle -> GunmetalDim
                item.sharePct >= 22.0 -> AmberWarning
                item.isActive -> TelemetryEmerald
                else -> OfficialCyan
            }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = item.partId != null) { item.partId?.let(onSelectPart) },
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PureWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.basis.badge,
                                    fontSize = 8.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (item.basis == ValueBasis.MEASURED) TelemetryEmerald else GunmetalDim,
                                )
                            }
                            Text(text = item.driverNote, fontSize = 9.5.sp, color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = item.powerW?.let { String.format(Locale.US, "%.0f W", it) } ?: "-- W",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp,
                                color = if (item.powerW != null) barColor else GunmetalDim,
                            )
                            Text(
                                text = item.currentA?.let {
                                    String.format(Locale.US, "%.1f A · %.0f%%", it, item.sharePct)
                                } ?: "-- A",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp,
                                color = GunmetalMuted,
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { (item.sharePct / 45.0).coerceIn(0.0, 1.0).toFloat() },
                        color = barColor,
                        trackColor = ObsidianBlack,
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onOpenBatteryTester,
            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.65f)),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Open Battery & Charging Tester", color = OfficialCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PowerStat(label: String, value: String, unit: String, color: Color) {
    Column {
        Text(label, fontSize = 8.5.sp, color = GunmetalMuted)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = 16.sp, color = color)
            Text(unit, fontSize = 9.5.sp, color = GunmetalMuted, modifier = Modifier.padding(bottom = 2.dp))
        }
    }
}

@Composable
fun Car3dNoiseMapPanel(
    scene: Car3dSceneSnapshot,
    acousticUiState: AcousticAnalyzerUiState,
    alwaysOnNoise: Boolean,
    isRealVehicleConnected: Boolean,
    onToggleAlwaysOnNoise: () -> Unit,
    onToggleSimNoise: () -> Unit,
    onClearNoiseLog: () -> Unit,
    onOpenFullAcoustics: () -> Unit,
    onFocusPart: (Car3dPartId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeFrame = acousticUiState.latestFrame
    val bandLevels = activeFrame?.bandLevels.orEmpty()
    val bands = AcousticBand.entries
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Control & Live SPL Card
        val liveColor = scene.activeNoiseSeverity?.let { noiseSeverityColor(it) } ?: OfficialCyan
        Surface(
            color = ElevatedPanel,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, (if (scene.isNoiseMappingOn || scene.isSimulatingNoise) liveColor else HairlineDivider).copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().testTag("car3d_noise_panel"),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Filled.GraphicEq, null, tint = liveColor, modifier = Modifier.size(16.dp))
                            Text("LIVE ACOUSTIC MAP", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = liveColor)
                        }
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = scene.activeNoiseDb?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                fontSize = 24.sp,
                                color = if (scene.activeNoiseDb != null) liveColor else GunmetalDim,
                            )
                            Text("dB", fontSize = 12.sp, color = GunmetalMuted, modifier = Modifier.padding(bottom = 3.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = activeFrame?.dominantFreqHz?.let { String.format(Locale.US, "%.0f Hz", it) } ?: "-- Hz",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = PureWhite,
                                modifier = Modifier.padding(bottom = 3.dp),
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${scene.micCount} mic(s) ready",
                            fontSize = 10.sp,
                            color = GunmetalMuted,
                            fontFamily = FontFamily.Monospace,
                        )
                        Text(
                            text = when {
                                scene.isNoiseMappingOn -> "MAPPING LIVE"
                                scene.isSimulatingNoise -> "DEMO SWEEP"
                                alwaysOnNoise -> "NEED MIC PERM"
                                else -> "IDLE (OFF)"
                            },
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (scene.isNoiseMappingOn || scene.isSimulatingNoise) TelemetryEmerald else GunmetalDim,
                        )
                    }
                }

                // Controls
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onToggleAlwaysOnNoise,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (alwaysOnNoise || scene.isNoiseMappingOn) CrimsonRedline else TelemetryEmerald,
                            contentColor = ObsidianBlack,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).testTag("car3d_mic_toggle_btn"),
                    ) {
                        Icon(if (alwaysOnNoise || scene.isNoiseMappingOn) Icons.Filled.MicOff else Icons.Filled.Mic, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (alwaysOnNoise || scene.isNoiseMappingOn) "Stop Noise Map" else "Always-On Mic Map",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!isRealVehicleConnected) {
                        OutlinedButton(
                            onClick = onToggleSimNoise,
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("car3d_noise_sim_btn"),
                        ) {
                            Icon(if (scene.isSimulatingNoise) Icons.Filled.Stop else Icons.Filled.PlayArrow, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(if (scene.isSimulatingNoise) "Stop" else "Demo", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 7-Band Live FFT Strip
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("SPECTRUM BANDS (FFT)", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = OfficialCyan)
                Row(
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    bands.forEachIndexed { idx, band ->
                        val level = bandLevels.getOrElse(idx) { 0.0 }.toFloat().coerceIn(0f, 1f)
                        val barCol = when {
                            level >= 0.78f -> CrimsonRedline
                            level >= 0.52f -> AmberWarning
                            else -> OfficialCyan
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((8f + level * 42f).dp)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(if (level > 0.01f) barCol else GunmetalDim.copy(alpha = 0.25f)),
                            )
                            Spacer(Modifier.height(3.dp))
                            val bandName = when (band) {
                                AcousticBand.SUB_EXHAUST -> "SUB"
                                AcousticBand.ENGINE_KNOCK -> "KNOCK"
                                AcousticBand.BEARING_DRIVE -> "BEAR"
                                AcousticBand.VALVE_INJECTOR -> "VALVE"
                                AcousticBand.BELT_SQUEAL -> "BELT"
                                AcousticBand.TURBO_WHINE -> "TURBO"
                                AcousticBand.AIR_HISS -> "HISS"
                            }
                            Text(bandName, fontSize = 8.sp, color = GunmetalMuted, maxLines = 1, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Active Fault Findings
        if (scene.noiseFindings.isNotEmpty()) {
            Text("DETECTED ACOUSTIC PATTERNS (${scene.noiseFindings.size})", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = AmberWarning)
            scene.noiseFindings.take(4).forEach { f ->
                Surface(
                    color = AmberWarning.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("[${f.severity.label}] ${f.title}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PureWhite)
                        Text("${f.zone.displayName} · ${f.confidencePct}% match — ${f.likelyCause}", fontSize = 9.5.sp, color = Color(0xFFC8D2E1))
                    }
                }
            }
        }

        // Rolling Noise Event Timeline
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("MAPPED NOISE TIMELINE (${scene.noiseEventLog.size})", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = OfficialCyan)
            if (scene.noiseEventLog.isNotEmpty()) {
                IconButton(onClick = onClearNoiseLog, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear noise log", tint = GunmetalMuted, modifier = Modifier.size(16.dp))
                }
            }
        }
        if (scene.noiseEventLog.isEmpty()) {
            Text(
                text = "No noise spikes logged yet. Enable Always-On Mic Map (or Demo on bench) to map live vehicle acoustics onto the 3D car.",
                style = MaterialTheme.typography.bodySmall,
                color = GunmetalMuted,
            )
        } else {
            scene.noiseEventLog.take(12).forEach { ev ->
                val ec = noiseSeverityColor(ev.severity)
                val mappedPart = scene.parts.firstOrNull { it.acousticZone == ev.zone }?.id
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ec.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = mappedPart != null) { mappedPart?.let(onFocusPart) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(ec))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${ev.zone.shortLabel} · ${ev.hint}",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append(timeFmt.format(Date(ev.timestampMs)))
                                    ev.rpm?.let { append(String.format(Locale.US, " · %.0f rpm", it)) }
                                    if (ev.isSimulated) append(" · SIM")
                                },
                                fontSize = 9.sp,
                                color = GunmetalMuted,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        Text(
                            text = String.format(Locale.US, "%.0f dB\n%.0f Hz", ev.splDb, ev.dominantHz),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = ec,
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onOpenFullAcoustics,
            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Open Multi-Mic Acoustic Analyzer", color = OfficialCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}
