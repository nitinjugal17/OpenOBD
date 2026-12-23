package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val OpenObdDarkColorScheme = darkColorScheme(
    primary = CrimsonRedline,
    onPrimary = PureWhite,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = CrimsonOnContainer,
    secondary = OfficialCyan,
    onSecondary = ObsidianBlack,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = CyanOnContainer,
    tertiary = AmberWarning,
    onTertiary = ObsidianBlack,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberOnContainer,
    background = ObsidianBlack,
    onBackground = SteelSilver,
    surface = CarbonSurface,
    onSurface = SteelSilver,
    surfaceVariant = ElevatedPanel,
    onSurfaceVariant = GunmetalMuted,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = ElevatedPanel,
    surfaceContainerHigh = HighPanel,
    surfaceContainerHighest = ColorShiftHighest,
    outline = HairlineDivider,
    outlineVariant = HairlineDivider,
    error = RedlineGlow,
    onError = PureWhite,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonOnContainer,
)

private val ColorShiftHighest get() = androidx.compose.ui.graphics.Color(0xFF2D2D38)

val OpenObdShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun OpenObdTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = OpenObdDarkColorScheme,
        typography = OpenObdTypography,
        shapes = OpenObdShapes,
        content = content
    )
}
