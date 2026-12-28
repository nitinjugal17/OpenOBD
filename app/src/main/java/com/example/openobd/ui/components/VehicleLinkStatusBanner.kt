package com.example.openobd.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.transport.VehicleLinkHealth
import com.example.openobd.domain.transport.VehicleLinkStatus
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald

/**
 * Consistent dark-obsidian status banner communicating actual vehicle link health:
 * Live Vehicle, Connecting, Vehicle Unavailable (ECU not responding), Discovery Failed,
 * Connection Failed, Disconnected (Link Lost), Disconnected, or Simulator Mode.
 */
@Composable
fun VehicleLinkStatusBanner(
    health: VehicleLinkHealth,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onActionClick: (() -> Unit)? = null,
    actionLabel: String = "Scanner",
) {
    val accent = when (health.status) {
        VehicleLinkStatus.LIVE_VEHICLE -> TelemetryEmerald
        VehicleLinkStatus.CONNECTING -> OfficialCyan
        VehicleLinkStatus.VEHICLE_UNAVAILABLE -> AmberWarning
        VehicleLinkStatus.DISCOVERY_FAILED,
        VehicleLinkStatus.CONNECTION_FAILED,
        VehicleLinkStatus.CONNECTION_LOST,
        -> CrimsonRedline
        VehicleLinkStatus.DISCONNECTED -> GunmetalMuted
        VehicleLinkStatus.SIMULATOR_MODE -> OfficialCyan
    }
    val icon = when (health.status) {
        VehicleLinkStatus.LIVE_VEHICLE -> Icons.Filled.DirectionsCar
        VehicleLinkStatus.CONNECTING -> Icons.Filled.Refresh
        VehicleLinkStatus.VEHICLE_UNAVAILABLE -> Icons.Filled.Warning
        VehicleLinkStatus.DISCOVERY_FAILED,
        VehicleLinkStatus.CONNECTION_FAILED,
        -> Icons.Filled.Error
        VehicleLinkStatus.CONNECTION_LOST,
        VehicleLinkStatus.DISCONNECTED,
        -> Icons.Filled.LinkOff
        VehicleLinkStatus.SIMULATOR_MODE -> Icons.Filled.DirectionsCar
    }

    Surface(
        color = if (health.status.isErrorState) accent.copy(alpha = 0.12f) else CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = if (health.status.isErrorState) 0.7f else 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("vehicle_link_health_banner"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compact) 7.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = health.badgeLabel,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = health.badgeLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp,
                        color = accent,
                    )
                    if (health.blocksSimulations) {
                        Text(
                            text = "· SIM OFF",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = TelemetryEmerald,
                        )
                    }
                }
                Text(
                    text = health.headline,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PureWhite,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!compact && health.detail.isNotBlank()) {
                    Text(
                        text = health.detail,
                        fontSize = 10.5.sp,
                        color = SteelSilver,
                        lineHeight = 14.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onActionClick != null &&
                (health.showRetryAction || !health.isRealVehicleConnected || health.status == VehicleLinkStatus.CONNECTING)
            ) {
                OutlinedButton(
                    onClick = onActionClick,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(actionLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accent)
                }
            }
        }
    }
}
