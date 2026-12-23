package com.example.openobd

import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dashboard.DashboardLayoutCodec
import com.example.openobd.domain.dashboard.DashboardLayoutConfig
import com.example.openobd.domain.dashboard.DashboardPreset
import com.example.openobd.domain.dashboard.GaugeSkinTheme
import com.example.openobd.domain.dashboard.GaugeTileStyle
import com.example.openobd.domain.dashboard.TelemetryMetric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardLayoutTest {

    @Test
    fun codecRoundTripsAndRecoversFromCorruptJson() {
        val original = DashboardPreset.TRACK_ATTACK.config.copy(
            redlineRpm = 6800,
            maxRpm = 9000,
            tileStyle = GaugeTileStyle.MINI_ARC,
            showShiftLights = true,
        )
        val encoded = DashboardLayoutCodec.encode(original)
        val decoded = DashboardLayoutCodec.decode(encoded)
        assertEquals(original.normalized(), decoded)

        assertEquals(DashboardLayoutConfig.DEFAULT, DashboardLayoutCodec.decode("{invalid json"))
        assertEquals(DashboardLayoutConfig.DEFAULT, DashboardLayoutCodec.decode(null))
    }

    @Test
    fun movePinnedReordersMetricsAndClearsPreset() {
        val initial = DashboardLayoutConfig(
            pinnedMetrics = listOf(TelemetryMetric.COOLANT_TEMP, TelemetryMetric.THROTTLE, TelemetryMetric.MAP),
            activePresetId = "track",
        )
        val moved = initial.movePinned(fromIndex = 2, toIndex = 0)
        assertEquals(
            listOf(TelemetryMetric.MAP, TelemetryMetric.COOLANT_TEMP, TelemetryMetric.THROTTLE),
            moved.pinnedMetrics,
        )
        assertNull(moved.activePresetId)
    }

    @Test
    fun togglePinnedPreventsRemovingLastMetric() {
        val single = DashboardLayoutConfig(pinnedMetrics = listOf(TelemetryMetric.RPM))
        assertEquals(listOf(TelemetryMetric.RPM), single.togglePinned(TelemetryMetric.RPM).pinnedMetrics)

        val added = single.togglePinned(TelemetryMetric.MAP)
        assertEquals(listOf(TelemetryMetric.RPM, TelemetryMetric.MAP), added.pinnedMetrics)

        val removed = added.togglePinned(TelemetryMetric.RPM)
        assertEquals(listOf(TelemetryMetric.MAP), removed.pinnedMetrics)
    }

    @Test
    fun promoteToHeroSwapsWithPinnedSlot() {
        val initial = DashboardLayoutConfig(
            heroMetric = TelemetryMetric.RPM,
            pinnedMetrics = listOf(TelemetryMetric.COOLANT_TEMP, TelemetryMetric.THROTTLE, TelemetryMetric.MAP),
        )
        val swapped = initial.promoteToHero(TelemetryMetric.THROTTLE)
        assertEquals(TelemetryMetric.THROTTLE, swapped.heroMetric)
        assertEquals(
            listOf(TelemetryMetric.COOLANT_TEMP, TelemetryMetric.RPM, TelemetryMetric.MAP),
            swapped.pinnedMetrics,
        )
    }

    @Test
    fun normalizeClampsRedlineAndDeduplicates() {
        val dirty = DashboardLayoutConfig(
            pinnedMetrics = listOf(TelemetryMetric.MAP, TelemetryMetric.MAP, TelemetryMetric.MAF),
            maxRpm = 7000,
            redlineRpm = 7500,
        )
        val clean = dirty.normalized()
        assertEquals(listOf(TelemetryMetric.MAP, TelemetryMetric.MAF), clean.pinnedMetrics)
        assertEquals(6500, clean.redlineRpm)
    }

    @Test
    fun metricFormattingAndPeakTrackingRespectUnitsAndBipolarTrims() {
        val snap = VehicleHealthSnapshot(
            rpm = 6400.0,
            speedKmh = 100.0,
            coolantTempC = 108.0,
            stftPercent = -18.5,
            ltftPercent = 4.0,
            voltageV = 12.6,
        )
        val speedImperial = TelemetryMetric.SPEED.formatMetric(snap, UnitSystem.IMPERIAL)
        assertEquals("mph", speedImperial.unitText)
        assertEquals("62", speedImperial.valueText)

        val coolant = TelemetryMetric.COOLANT_TEMP.formatMetric(snap, UnitSystem.METRIC)
        assertTrue(coolant.isAlert)

        val rpmAtCustomRedline = TelemetryMetric.RPM.formatMetric(
            snap,
            UnitSystem.METRIC,
            maxRpmOverride = 9000,
            redlineRpmOverride = 7000,
        )
        assertFalse(rpmAtCustomRedline.isAlert)
        assertTrue(rpmAtCustomRedline.isWarning)

        // Bipolar peak picks largest absolute magnitude
        assertEquals(-18.5, TelemetryMetric.STFT.mergePeak(6.0, -18.5), 0.001)
        assertEquals(-18.5, TelemetryMetric.STFT.mergePeak(-18.5, 11.0), 0.001)

        // Monotonic peak picks highest observed
        assertEquals(6400.0, TelemetryMetric.RPM.mergePeak(5200.0, 6400.0), 0.001)
        assertEquals(6400.0, TelemetryMetric.RPM.mergePeak(6400.0, 3100.0), 0.001)
    }

    @Test
    fun skinThemeRoundTripsAndDefaultsSafelyOnLegacyJson() {
        for (skin in GaugeSkinTheme.entries) {
            val encoded = DashboardLayoutCodec.encode(DashboardLayoutConfig(skinTheme = skin))
            val decoded = DashboardLayoutCodec.decode(encoded)
            assertEquals(skin, decoded.skinTheme)
            assertEquals(skin, GaugeSkinTheme.fromId(skin.id))
        }

        // Legacy saved config without skinTheme defaults to MOTORSPORT
        val legacyJson = """{"heroMetric":"RPM","tileStyle":"MINI_ARC","maxRpm":8000,"redlineRpm":6200}"""
        val decodedLegacy = DashboardLayoutCodec.decode(legacyJson)
        assertEquals(GaugeSkinTheme.MOTORSPORT, decodedLegacy.skinTheme)
        assertEquals(GaugeTileStyle.MINI_ARC, decodedLegacy.tileStyle)

        assertEquals(GaugeSkinTheme.MOTORSPORT, GaugeSkinTheme.fromId("unknown_skin"))
    }
}
