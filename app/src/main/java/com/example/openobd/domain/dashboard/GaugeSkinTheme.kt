package com.example.openobd.domain.dashboard

import kotlinx.serialization.Serializable

/**
 * Visual skin themes for the Live Telemetry Dashboard gauges, shift lights,
 * fuel economy card, and rolling trend charts.
 */
@Serializable
enum class GaugeSkinTheme(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val subtitle: String,
) {
    MOTORSPORT(
        id = "motorsport",
        displayName = "Motorsport",
        shortLabel = "Sport",
        subtitle = "Obsidian & crimson redline",
    ),
    CARBON_FIBER(
        id = "carbon_fiber",
        displayName = "Carbon Fiber",
        shortLabel = "Carbon",
        subtitle = "Woven twill & gunmetal bezel",
    ),
    RETRO_ANALOG(
        id = "retro_analog",
        displayName = "Retro Analog",
        shortLabel = "Retro",
        subtitle = "Warm amber dial & sweeping needle",
    ),
    NEON_CYBERPUNK(
        id = "neon_cyberpunk",
        displayName = "Neon Cyberpunk",
        shortLabel = "Neon",
        subtitle = "Cyan-magenta glow & scanlines",
    ),
    ;

    companion object {
        fun fromId(id: String?): GaugeSkinTheme =
            entries.firstOrNull { it.id == id } ?: MOTORSPORT
    }
}
