package com.example.openobd.ui.acoustics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.acoustics.AcousticBand
import com.example.openobd.domain.acoustics.AcousticFrame
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

/**
 * Live 7-band automotive FFT spectrum bar equalizer with SPL, Dominant Hz, and Crest Factor readouts.
 */
@Composable
fun AcousticSpectrumCard(
    frame: AcousticFrame?,
    modifier: Modifier = Modifier,
) {
    val bands = frame?.bandLevels ?: List(AcousticBand.entries.size) { 0.0 }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = modifier.fillMaxWidth(),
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
                        text = "LIVE FREQUENCY SPECTRUM (FFT)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = frame?.let {
                            String.format(Locale.US, "%s · %.1f dB · Dom %.0f Hz", it.deviceName, it.estimatedSplDb, it.dominantFreqHz)
                        } ?: "Waiting for microphone audio…",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                        maxLines = 1,
                    )
                }
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                ) {
                    Text(
                        text = frame?.let { String.format(Locale.US, "CREST %.1f dB", it.crestFactorDb) } ?: "-- dB",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = if ((frame?.crestFactorDb ?: 0.0) >= 13.0) AmberWarning else OfficialCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                AcousticBand.entries.forEachIndexed { idx, band ->
                    val level = bands.getOrElse(idx) { 0.0 }.coerceIn(0.04, 1.0).toFloat()
                    val topColor = when {
                        level >= 0.72f -> CrimsonRedline
                        level >= 0.48f -> AmberWarning
                        else -> TelemetryEmerald
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(0.76f),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(level)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(topColor, OfficialCyan.copy(alpha = 0.65f)),
                                        ),
                                    ),
                            )
                        }
                        Text(
                            text = band.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = GunmetalDim,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Sub/Exhaust", style = MaterialTheme.typography.labelSmall, color = GunmetalDim)
                Text("Bearing/Valve", style = MaterialTheme.typography.labelSmall, color = GunmetalDim)
                Text("Belt/Turbo/Hiss", style = MaterialTheme.typography.labelSmall, color = GunmetalDim)
            }
        }
    }
}
