package com.example.openobd.ui.electrical

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.electrical.AlternatorHealthState
import com.example.openobd.domain.electrical.AmpMeasurementBasis
import com.example.openobd.domain.electrical.ElectricalPowerAndCrankEngine
import com.example.openobd.domain.electrical.LiveElectricalSnapshot
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

/**
 * Compact always-on electrical balance bar showing live amps drawn/used, alternator/DC-DC amps
 * generated, net battery charge/discharge balance, bus voltage, and crank-breakout watch status.
 * Tapping opens [CrankAndAmpsScreen].
 */
@Composable
fun LiveElectricalPowerBar(
    snapshot: LiveElectricalSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = when {
        !snapshot.hasLiveVehicle -> GunmetalDim
        snapshot.crankWatchStatus == "BROWNOUT" -> CrimsonRedline
        snapshot.altState == AlternatorHealthState.OVER_VOLTAGE ||
            snapshot.altState == AlternatorHealthState.LOW_OUTPUT -> CrimsonRedline
        snapshot.altState == AlternatorHealthState.IDLE_DEFICIT ||
            snapshot.altState == AlternatorHealthState.CRANKING ||
            snapshot.altState == AlternatorHealthState.CHARGING_HIGH_LOAD -> AmberWarning
        snapshot.altState == AlternatorHealthState.CHARGING_HEALTHY -> TelemetryEmerald
        else -> OfficialCyan
    }
    val net = snapshot.netBatteryCurrentA
    val netColor = when {
        net == null -> GunmetalDim
        net >= 0.3 -> TelemetryEmerald
        net <= -0.5 -> CrimsonRedline
        else -> AmberWarning
    }
    val basisColor = when (snapshot.basis) {
        AmpMeasurementBasis.MEASURED -> TelemetryEmerald
        AmpMeasurementBasis.ESTIMATED -> OfficialCyan
        AmpMeasurementBasis.SIMULATED -> AmberWarning
        AmpMeasurementBasis.OFFLINE -> GunmetalDim
    }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("live_electrical_power_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    imageVector = if (snapshot.crankWatchStatus == "BROWNOUT") Icons.Filled.Warning else Icons.Filled.Bolt,
                    contentDescription = "Live electrical power",
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
                Surface(
                    color = basisColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(4.dp),
                    border = BorderStroke(1.dp, basisColor.copy(alpha = 0.6f)),
                ) {
                    Text(
                        text = snapshot.basis.badge,
                        color = basisColor,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }

            BarStat("USED", ElectricalPowerAndCrankEngine.formatAmps(snapshot.ampsUsedA), AmberWarning)
            BarStat("ALT GEN", ElectricalPowerAndCrankEngine.formatAmps(snapshot.ampsGeneratedA), TelemetryEmerald)
            BarStat("NET", ElectricalPowerAndCrankEngine.formatSignedAmps(net), netColor)
            BarStat(
                "VOLT",
                snapshot.busVoltageV?.let { String.format(Locale.US, "%.2fV", it) } ?: "--",
                accent,
            )
            BarStat(
                "TRIP Ah",
                String.format(Locale.US, "%.2f/%.2f", snapshot.tripAhUsed, snapshot.tripAhGenerated),
                OfficialCyan,
            )

            Spacer(Modifier.width(2.dp))
            Surface(
                color = if (snapshot.crankWatchStatus == "BROWNOUT") CrimsonRedline.copy(alpha = 0.18f) else ElevatedPanel,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(
                    1.dp,
                    when (snapshot.crankWatchStatus) {
                        "BROWNOUT" -> CrimsonRedline
                        "CRANKING", "RECOVERING" -> AmberWarning
                        "RECOVERED" -> TelemetryEmerald
                        else -> OfficialCyan.copy(alpha = 0.5f)
                    },
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        Icons.Filled.ElectricBolt,
                        contentDescription = null,
                        tint = when (snapshot.crankWatchStatus) {
                            "BROWNOUT" -> CrimsonRedline
                            "CRANKING", "RECOVERING" -> AmberWarning
                            "RECOVERED" -> TelemetryEmerald
                            else -> OfficialCyan
                        },
                        modifier = Modifier.size(11.dp),
                    )
                    val watchText = when {
                        snapshot.lastCrankMinV != null && snapshot.crankWatchStatus in setOf("BROWNOUT", "RECOVERED") ->
                            "${snapshot.crankWatchStatus} ${String.format(Locale.US, "%.1fV", snapshot.lastCrankMinV)}"
                        else -> "CRANK ${snapshot.crankWatchStatus}"
                    }
                    Text(
                        text = watchText,
                        color = PureWhite,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun BarStat(label: String, value: String, valueColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text(
            text = label,
            color = GunmetalMuted,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}
