package com.example.openobd

import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dashboard.DashboardLayoutConfig
import com.example.openobd.domain.dashboard.TelemetryMetric
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import com.example.openobd.ui.cockpit.CockpitFormFactor
import com.example.openobd.ui.cockpit.CockpitLayoutOverride
import com.example.openobd.ui.cockpit.CockpitLayoutResolver
import com.example.openobd.ui.cockpit.CockpitMetricsFormatter
import com.example.openobd.ui.cockpit.CockpitTileTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveCockpitLayoutTest {

    @Test
    fun resolvesCorrectFormFactorAcrossOrientationsAndSizes() {
        // Compact phone portrait
        assertEquals(
            CockpitFormFactor.COMPACT_PORTRAIT,
            CockpitLayoutResolver.resolve(390f, 844f),
        )
        // Phone landscape dash mount
        assertEquals(
            CockpitFormFactor.COMPACT_LANDSCAPE,
            CockpitLayoutResolver.resolve(844f, 390f),
        )
        // Small split-screen pane
        assertEquals(
            CockpitFormFactor.COMPACT_PORTRAIT,
            CockpitLayoutResolver.resolve(360f, 440f),
        )
        // Foldable inner portrait
        assertEquals(
            CockpitFormFactor.MEDIUM_PORTRAIT,
            CockpitLayoutResolver.resolve(673f, 841f),
        )
        // Tablet / wide car head unit landscape
        assertEquals(
            CockpitFormFactor.EXPANDED_TABLET,
            CockpitLayoutResolver.resolve(1280f, 720f),
        )
        // Manual override always takes precedence
        assertEquals(
            CockpitFormFactor.COMPACT_LANDSCAPE,
            CockpitLayoutResolver.resolve(390f, 844f, CockpitLayoutOverride.LANDSCAPE),
        )
        assertEquals(
            CockpitFormFactor.EXPANDED_TABLET,
            CockpitLayoutResolver.resolve(390f, 844f, CockpitLayoutOverride.WIDE_RACE),
        )
    }

    @Test
    fun resolvesBalancedColumnsAndDockFitForTabletSizes() {
        assertEquals(2, CockpitLayoutResolver.dashboardGridColumns(390f))
        assertEquals(3, CockpitLayoutResolver.dashboardGridColumns(640f))
        assertEquals(4, CockpitLayoutResolver.dashboardGridColumns(1024f))

        assertEquals(3, CockpitLayoutResolver.gridColumns(CockpitFormFactor.MEDIUM_PORTRAIT, 6))
        assertEquals(4, CockpitLayoutResolver.gridColumns(CockpitFormFactor.MEDIUM_PORTRAIT, 12))
        assertEquals(4, CockpitLayoutResolver.gridColumns(CockpitFormFactor.MEDIUM_PORTRAIT, 16))

        assertEquals(2, CockpitLayoutResolver.landscapeLeftColumns(6))
        assertEquals(3, CockpitLayoutResolver.landscapeLeftColumns(10))
        assertEquals(3, CockpitLayoutResolver.landscapeLeftColumns(15))

        assertFalse(CockpitLayoutResolver.dockFitsWithoutScroll(390f))
        assertTrue(CockpitLayoutResolver.dockFitsWithoutScroll(600f))
        assertTrue(CockpitLayoutResolver.dockFitsWithoutScroll(1280f))
    }

    @Test
    fun mapsSelectedDashboardLayoutMetricsInExactUserOrder() {
        val layout = DashboardLayoutConfig(
            pinnedMetrics = listOf(
                TelemetryMetric.MAP,
                TelemetryMetric.COOLANT_TEMP,
                TelemetryMetric.BATTERY_VOLT,
                TelemetryMetric.FUEL_FLOW,
                TelemetryMetric.EFFICIENCY_SCORE,
            ),
        )
        val snap = VehicleHealthSnapshot(
            mapKpa = 140.0,
            coolantTempC = 92.0,
            voltageV = 14.1,
        )
        val cells = CockpitMetricsFormatter.fromDashboardLayout(
            layout = layout,
            snapshot = snap,
            fuel = FuelEconomySnapshot(),
            units = UnitSystem.METRIC,
            batterySohPct = 91.0,
            sessionPeaks = mapOf(TelemetryMetric.COOLANT_TEMP to 96.0),
        )
        assertEquals(5, cells.size)
        assertEquals(listOf("MAP", "COOLANT", "BATTERY", "BURN RATE", "ECO SCORE"), cells.map { it.label })
        assertEquals("Pk 96", cells[1].subText)
        assertEquals("SOH 91%", cells[2].subText)
        assertEquals(CockpitTileTone.GOOD, cells[2].tone)
    }

    @Test
    fun formatsTelemetryCellsWithProperAlertTones() {
        val hotSnap = VehicleHealthSnapshot(
            coolantTempC = 112.0,
            voltageV = 11.4,
            engineLoadPercent = 95.0,
            stftPercent = 12.0,
            ltftPercent = 8.0,
        )
        assertEquals(CockpitTileTone.CRITICAL, CockpitMetricsFormatter.coolant(hotSnap, UnitSystem.METRIC).tone)
        assertEquals(CockpitTileTone.CRITICAL, CockpitMetricsFormatter.voltage(hotSnap, 84.0).tone)
        assertEquals(CockpitTileTone.CRITICAL, CockpitMetricsFormatter.load(hotSnap).tone)
        assertEquals(CockpitTileTone.CRITICAL, CockpitMetricsFormatter.fuelTrim(hotSnap).tone)
        assertEquals("SOH 84%", CockpitMetricsFormatter.voltage(hotSnap, 84.0).subText)

        val healthySnap = VehicleHealthSnapshot(
            coolantTempC = 90.0,
            voltageV = 14.2,
            stftPercent = 1.5,
            ltftPercent = -0.5,
        )
        assertEquals(CockpitTileTone.GOOD, CockpitMetricsFormatter.coolant(healthySnap, UnitSystem.METRIC).tone)
        assertEquals(CockpitTileTone.GOOD, CockpitMetricsFormatter.voltage(healthySnap, null).tone)
        assertEquals(CockpitTileTone.GOOD, CockpitMetricsFormatter.fuelTrim(healthySnap).tone)
        assertEquals("194", CockpitMetricsFormatter.coolant(healthySnap, UnitSystem.IMPERIAL).value)
    }
}
