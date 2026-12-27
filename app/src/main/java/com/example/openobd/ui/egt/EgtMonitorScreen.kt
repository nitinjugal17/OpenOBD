package com.example.openobd.ui.egt

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.egt.EgtAlertZone
import com.example.openobd.domain.egt.EgtDataSource
import com.example.openobd.domain.egt.EgtFuelType
import com.example.openobd.domain.egt.EgtMonitorUiState
import com.example.openobd.domain.egt.TurbineCalculatorConfig
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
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
import com.example.ui.theme.RedlineGlow
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

@Composable
fun EgtMonitorScreen(
    uiState: EgtMonitorUiState,
    unitSystem: UnitSystem,
    onSelectFuelType: (EgtFuelType) -> Unit,
    onUpdateTurbineConfig: (TurbineCalculatorConfig) -> Unit,
    onToggleSimulation: () -> Unit,
    onResetPeaks: () -> Unit,
    onExportSession: (com.example.openobd.domain.export.SessionExportFormat) -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val latest = uiState.latest
    val isMetric = unitSystem == UnitSystem.METRIC
    val tempUnit = if (isMetric) "°C" else "°F"
    val pressUnit = if (isMetric) "bar" else "psi"

    fun fmtTemp(c: Double?): String = c?.let {
        val v = if (isMetric) it else it * 9.0 / 5.0 + 32.0
        String.format(Locale.US, "%.0f %s", v, tempUnit)
    } ?: "--"

    fun fmtBoost(psi: Double?): String = psi?.let {
        if (isMetric) String.format(Locale.US, "%+.2f bar", it * 0.0689476)
        else String.format(Locale.US, "%+.1f psi", it)
    } ?: "--"

    val pillColor = when {
        uiState.isSimulating -> AmberWarning
        latest?.source == EgtDataSource.OBD_DIRECT_0178 -> TelemetryEmerald
        uiState.isObdConnected && latest != null -> OfficialCyan
        uiState.isObdConnected -> AmberWarning
        else -> GunmetalMuted
    }
    val pillLabel = when {
        uiState.isSimulating -> "SIM MODE"
        latest?.source == EgtDataSource.OBD_DIRECT_0178 -> "ECU 0178"
        uiState.isObdConnected && latest != null -> "MODEL LIVE"
        uiState.isObdConnected -> "WAITING PID"
        else -> "STANDBY"
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("egt_monitor_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("egt_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to dashboard",
                            tint = PureWhite,
                        )
                    }
                    Column {
                        Text(
                            text = "EGT & TURBINE",
                            style = MaterialTheme.typography.headlineMedium,
                            color = PureWhite,
                        )
                        Text(
                            text = "Airflow + AFR pyrometer · Turbo efficiency",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                }
                StatusPill(label = pillLabel, color = pillColor, dot = true)
            }
        }

        // Safety Simulation Banner
        item {
            AnimatedVisibility(visible = uiState.isSimulating) {
                Surface(
                    color = AmberContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("egt_sim_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = AmberWarning,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Safety Simulation Mode active — sweeping synthetic boost, airflow, AFR & exhaust temperatures.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberOnContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Fuel Profile Selector
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EgtFuelType.entries.forEach { fuel ->
                    FilterChip(
                        selected = uiState.fuelType == fuel,
                        onClick = { onSelectFuelType(fuel) },
                        label = { Text("${fuel.label} (${fuel.stoichAfr})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonRedline,
                            selectedLabelColor = PureWhite,
                        ),
                        modifier = Modifier.testTag("egt_fuel_${fuel.name.lowercase()}"),
                    )
                }
            }
        }

        // Hero Pyrometer Gauge + Core Sensor Grid
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EgtThermalArcGauge(
                        egtC = latest?.egtC,
                        peakEgtC = uiState.peaks.maxEgtC,
                        fuelType = uiState.fuelType,
                        source = latest?.source ?: EgtDataSource.NONE,
                        alertZone = latest?.alertZone ?: EgtAlertZone.COOL,
                        unitSystem = unitSystem,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TelemetryReadoutCell(
                            label = if (latest?.isLambdaEstimated == false) "AFR (0144)" else "AFR (EST)",
                            value = latest?.let { String.format(Locale.US, "%.1f", it.afr) } ?: "--",
                            sub = latest?.let { String.format(Locale.US, "λ %.2f", it.lambda) } ?: "λ --",
                            accent = OfficialCyan,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryReadoutCell(
                            label = if (latest?.isAirflowEstimated == false) "MAF (0110)" else "MAF (SD)",
                            value = latest?.let { String.format(Locale.US, "%.1f", it.airflowGps) } ?: "--",
                            sub = latest?.let { String.format(Locale.US, "EXH %.1f g/s", it.exhaustMassFlowGps) } ?: "g/s",
                            accent = TelemetryEmerald,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryReadoutCell(
                            label = "BOOST",
                            value = latest?.let {
                                if (isMetric) String.format(Locale.US, "%+.2f", it.boostPsi * 0.0689476)
                                else String.format(Locale.US, "%+.1f", it.boostPsi)
                            } ?: "--",
                            sub = latest?.let { String.format(Locale.US, "%s · PR %.2f", pressUnit, it.pressureRatio) } ?: pressUnit,
                            accent = AmberWarning,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Action Buttons (Safety Sim + Reset Peaks)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onToggleSimulation,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.isSimulating) CrimsonRedline else OfficialCyan,
                        contentColor = if (uiState.isSimulating) PureWhite else ObsidianBlack,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("egt_sim_button"),
                ) {
                    Icon(
                        imageVector = if (uiState.isSimulating) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = if (uiState.isSimulating) "Stop Safety Sim" else "Run Safety Sim",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                OutlinedButton(
                    onClick = onResetPeaks,
                    border = BorderStroke(1.dp, HairlineDivider),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("egt_reset_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        tint = PureWhite,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    Text("Reset Peaks", color = PureWhite, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Export EGT & Turbine CSV / JSON
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onExportSession(com.example.openobd.domain.export.SessionExportFormat.CSV) },
                    enabled = uiState.history.isNotEmpty(),
                    border = BorderStroke(1.dp, if (uiState.history.isNotEmpty()) OfficialCyan.copy(alpha = 0.6f) else HairlineDivider),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("egt_export_csv_button"),
                ) {
                    Text(
                        text = "Export EGT CSV (${uiState.history.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (uiState.history.isNotEmpty()) OfficialCyan else GunmetalMuted,
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = { onExportSession(com.example.openobd.domain.export.SessionExportFormat.JSON) },
                    enabled = uiState.history.isNotEmpty(),
                    border = BorderStroke(1.dp, if (uiState.history.isNotEmpty()) AmberWarning.copy(alpha = 0.6f) else HairlineDivider),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("egt_export_json_button"),
                ) {
                    Text(
                        text = "Export JSON",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (uiState.history.isNotEmpty()) AmberWarning else GunmetalMuted,
                        maxLines = 1,
                    )
                }
            }
        }

        // Turbine Efficiency Calculator Card
        item {
            val cfg = uiState.turbineConfig
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "TURBINE EFFICIENCY CALCULATOR",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            Text(
                                text = "Isentropic compressor work vs exhaust enthalpy",
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalMuted,
                            )
                        }
                        StatusPill(
                            label = latest?.turbineEfficiencyPct?.let {
                                String.format(Locale.US, "η %.0f%%", it)
                            } ?: "OFF BOOST",
                            color = when {
                                latest?.turbineEfficiencyPct == null -> GunmetalMuted
                                latest.turbineEfficiencyPct >= 62.0 -> TelemetryEmerald
                                latest.turbineEfficiencyPct >= 45.0 -> AmberWarning
                                else -> RedlineGlow
                            },
                            dot = true,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TelemetryReadoutCell(
                            label = "COMP WORK",
                            value = latest?.let { String.format(Locale.US, "%.1f", it.compressorWorkKw) } ?: "--",
                            sub = "kW req",
                            accent = OfficialCyan,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryReadoutCell(
                            label = "TURB IDEAL",
                            value = latest?.let { String.format(Locale.US, "%.1f", it.turbineIdealPowerKw) } ?: "--",
                            sub = "kW avail",
                            accent = TelemetryEmerald,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryReadoutCell(
                            label = "TURB ΔT",
                            value = latest?.let { String.format(Locale.US, "%.0f", it.turbineDeltaTC) } ?: "--",
                            sub = "°C drop",
                            accent = AmberWarning,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TelemetryReadoutCell(
                            label = "COMP OUTLET",
                            value = fmtTemp(latest?.compressorOutletTempC),
                            sub = "Pre-IC air",
                            accent = PureWhite,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryReadoutCell(
                            label = "FUEL FLOW",
                            value = latest?.let { String.format(Locale.US, "%.2f", it.fuelFlowGps) } ?: "--",
                            sub = "g/s",
                            accent = PureWhite,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryReadoutCell(
                            label = "AVG η TURB",
                            value = uiState.peaks.avgTurbineEffPct?.let { String.format(Locale.US, "%.0f%%", it) } ?: "--",
                            sub = "On-boost avg",
                            accent = OfficialCyan,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Tunable Engine & Compressor Sliders
                    ConfigSliderRow(
                        label = "Compressor Efficiency (ηc)",
                        valueText = String.format(Locale.US, "%.0f%%", cfg.compressorEfficiencyPct),
                        value = cfg.compressorEfficiencyPct.toFloat(),
                        valueRange = 50f..85f,
                        onValueChange = { onUpdateTurbineConfig(cfg.copy(compressorEfficiencyPct = it.toDouble())) },
                    )
                    ConfigSliderRow(
                        label = "Engine Displacement",
                        valueText = String.format(Locale.US, "%.1f L", cfg.displacementL),
                        value = cfg.displacementL.toFloat(),
                        valueRange = 0.8f..6.5f,
                        onValueChange = { onUpdateTurbineConfig(cfg.copy(displacementL = it.toDouble())) },
                    )
                    ConfigSliderRow(
                        label = "Volumetric Efficiency (SD fallback)",
                        valueText = String.format(Locale.US, "%.0f%%", cfg.volumetricEfficiencyPct),
                        value = cfg.volumetricEfficiencyPct.toFloat(),
                        valueRange = 60f..115f,
                        onValueChange = { onUpdateTurbineConfig(cfg.copy(volumetricEfficiencyPct = it.toDouble())) },
                    )
                }
            }
        }

        // Peak Telemetry Strip
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PeakStat("PEAK EGT", fmtTemp(uiState.peaks.maxEgtC.takeIf { it > 0.0 }), RedlineGlow, Modifier.weight(1f))
                    PeakStat("PEAK FLOW", String.format(Locale.US, "%.1f g/s", uiState.peaks.maxExhaustFlowGps), OfficialCyan, Modifier.weight(1f))
                    PeakStat("PEAK BOOST", fmtBoost(uiState.peaks.maxBoostPsi.takeIf { it > 0.0 }), AmberWarning, Modifier.weight(1f))
                    PeakStat("PEAK COMP", String.format(Locale.US, "%.1f kW", uiState.peaks.maxCompressorWorkKw), TelemetryEmerald, Modifier.weight(1f))
                }
            }
        }

        // Live Dual-Trace Oscilloscope
        item {
            EgtTrendOscilloscope(
                samples = uiState.history,
                fuelType = uiState.fuelType,
                unitSystem = unitSystem,
            )
        }

        // Status / Hint Card
        item {
            Text(
                text = uiState.statusHint,
                style = MaterialTheme.typography.bodySmall,
                color = GunmetalDim,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun TelemetryReadoutCell(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted, maxLines = 1)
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
                text = sub,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = GunmetalDim,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PeakStat(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted, maxLines = 1)
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            ),
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun ConfigSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = GunmetalMuted)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                color = PureWhite,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = OfficialCyan,
                activeTrackColor = OfficialCyan,
                inactiveTrackColor = HairlineDivider,
            ),
        )
    }
}
