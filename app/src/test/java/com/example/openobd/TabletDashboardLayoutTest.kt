package com.example.openobd

import com.example.openobd.ui.TabletDashboardLayoutResolver
import com.example.openobd.ui.TabletDashboardMode
import com.example.openobd.ui.compactUnitLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabletDashboardLayoutTest {

    @Test
    fun resolvesAllModesAcrossPhonesTabletsFoldablesAndHeadUnits() {
        // Phone portrait & narrow split-screen remain scrollable feed
        assertEquals(TabletDashboardMode.PHONE_FEED, TabletDashboardLayoutResolver.resolveMode(390f, 844f))
        assertEquals(TabletDashboardMode.PHONE_FEED, TabletDashboardLayoutResolver.resolveMode(412f, 915f))
        assertEquals(TabletDashboardMode.PHONE_FEED, TabletDashboardLayoutResolver.resolveMode(460f, 700f))

        // Wide short screens (landscape phones, car head units, half-height tablet split-screens)
        assertEquals(TabletDashboardMode.COMPACT_LANDSCAPE_ONE_SCREEN, TabletDashboardLayoutResolver.resolveMode(844f, 390f))
        assertEquals(TabletDashboardMode.COMPACT_LANDSCAPE_ONE_SCREEN, TabletDashboardLayoutResolver.resolveMode(1280f, 400f))
        assertEquals(TabletDashboardMode.COMPACT_LANDSCAPE_ONE_SCREEN, TabletDashboardLayoutResolver.resolveMode(1024f, 440f))

        // Tablet portrait & foldable inner (including 600dp tablet after 80dp NavigationRail -> 520dp content)
        assertEquals(TabletDashboardMode.TABLET_PORTRAIT_ONE_SCREEN, TabletDashboardLayoutResolver.resolveMode(520f, 960f))
        assertEquals(TabletDashboardMode.TABLET_PORTRAIT_ONE_SCREEN, TabletDashboardLayoutResolver.resolveMode(600f, 960f))
        assertEquals(TabletDashboardMode.TABLET_PORTRAIT_ONE_SCREEN, TabletDashboardLayoutResolver.resolveMode(673f, 841f))
        assertEquals(TabletDashboardMode.TABLET_PORTRAIT_ONE_SCREEN, TabletDashboardLayoutResolver.resolveMode(800f, 1280f))

        // Tablet landscape
        assertEquals(TabletDashboardMode.TABLET_LANDSCAPE_ONE_SCREEN, TabletDashboardLayoutResolver.resolveMode(1024f, 600f))
        assertEquals(TabletDashboardMode.TABLET_LANDSCAPE_ONE_SCREEN, TabletDashboardLayoutResolver.resolveMode(1280f, 720f))
        assertEquals(TabletDashboardMode.TABLET_LANDSCAPE_ONE_SCREEN, TabletDashboardLayoutResolver.resolveMode(1280f, 800f))
        assertEquals(TabletDashboardMode.TABLET_LANDSCAPE_ONE_SCREEN, TabletDashboardLayoutResolver.resolveMode(960f, 540f))
    }

    @Test
    fun selectsBalancedPidColumnsDockDensityAndCompactUnits() {
        assertEquals(3, TabletDashboardLayoutResolver.pinnedGridColumns(TabletDashboardMode.COMPACT_LANDSCAPE_ONE_SCREEN, 10, 1024f))
        assertEquals(2, TabletDashboardLayoutResolver.pinnedGridColumns(TabletDashboardMode.TABLET_LANDSCAPE_ONE_SCREEN, 10, 1280f))
        assertEquals(3, TabletDashboardLayoutResolver.pinnedGridColumns(TabletDashboardMode.TABLET_LANDSCAPE_ONE_SCREEN, 12, 1280f))
        assertEquals(3, TabletDashboardLayoutResolver.pinnedGridColumns(TabletDashboardMode.TABLET_LANDSCAPE_ONE_SCREEN, 15, 1024f))

        assertEquals(3, TabletDashboardLayoutResolver.pinnedGridColumns(TabletDashboardMode.TABLET_PORTRAIT_ONE_SCREEN, 10, 520f))
        assertEquals(3, TabletDashboardLayoutResolver.pinnedGridColumns(TabletDashboardMode.TABLET_PORTRAIT_ONE_SCREEN, 6, 800f))
        assertEquals(5, TabletDashboardLayoutResolver.pinnedGridColumns(TabletDashboardMode.TABLET_PORTRAIT_ONE_SCREEN, 10, 720f))
        assertEquals(3, TabletDashboardLayoutResolver.pinnedGridColumns(TabletDashboardMode.TABLET_PORTRAIT_ONE_SCREEN, 9, 720f))
        assertEquals(5, TabletDashboardLayoutResolver.pinnedGridColumns(TabletDashboardMode.TABLET_PORTRAIT_ONE_SCREEN, 15, 720f))

        assertTrue(TabletDashboardLayoutResolver.splitDockIntoTwoRows(520f))
        assertTrue(TabletDashboardLayoutResolver.splitDockIntoTwoRows(720f))
        assertFalse(TabletDashboardLayoutResolver.splitDockIntoTwoRows(800f))
        assertTrue(TabletDashboardLayoutResolver.useTightDockLabels(880f))
        assertFalse(TabletDashboardLayoutResolver.useTightDockLabels(1024f))

        assertEquals("L/100", compactUnitLabel("L/100km", 100f))
        assertEquals("L/100km", compactUnitLabel("L/100km", 140f))
        assertEquals("g/h", compactUnitLabel("gal/h", 95f))
    }
}
