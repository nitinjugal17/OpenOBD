package com.example.openobd

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.settings.SettingsRepository
import com.example.openobd.domain.display.HoldToUnlockPreset
import com.example.openobd.domain.display.PerformanceHubMode
import com.example.openobd.domain.display.TouchLockHoldState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DisplayAndPerfHubTest {

    @Test
    fun touchLockHoldState_resetsOnEarlyReleaseAndUnlocksOnlyOnFullHold() {
        var state = TouchLockHoldState(requiredHoldMs = 1500L)
        assertEquals(0f, state.progress, 1e-6f)
        assertFalse(state.isUnlockedTriggered)

        state = state.onPressStart()
        state = state.onTick(600L)
        assertEquals(0.4f, state.progress, 1e-4f)
        assertFalse(state.isUnlockedTriggered)

        // Early release resets progress cleanly
        state = state.onPressEnd()
        assertFalse(state.isHolding)
        assertEquals(0f, state.progress, 1e-6f)
        assertFalse(state.isUnlockedTriggered)

        // Full hold completes unlock
        state = state.onPressStart().onTick(1000L).onTick(500L)
        assertEquals(1f, state.progress, 1e-6f)
        assertTrue(state.isUnlockedTriggered)
    }

    @Test
    fun holdToUnlockPreset_mapsAndPersistsSettingsSafely() {
        assertEquals(HoldToUnlockPreset.FAST, HoldToUnlockPreset.fromMs(1000))
        assertEquals(HoldToUnlockPreset.NORMAL, HoldToUnlockPreset.fromMs(1500))
        assertEquals(HoldToUnlockPreset.SAFE, HoldToUnlockPreset.fromMs(2500))

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(ctx)
        repo.setImmersiveFullScreen(true)
        repo.setKeepScreenAwake(true)
        repo.setShowOverLockScreen(true)
        repo.setTouchLockHoldMs(9999) // should clamp to 3000

        val s = repo.settings.value
        assertTrue(s.immersiveFullScreen)
        assertTrue(s.keepScreenAwake)
        assertTrue(s.showOverLockScreen)
        assertEquals(3000, s.touchLockHoldMs)

        // Reset back cleanly
        repo.setImmersiveFullScreen(false)
        repo.setKeepScreenAwake(false)
        repo.setShowOverLockScreen(false)
        repo.setTouchLockHoldMs(1500)
    }

    @Test
    fun performanceHubMode_includesAllFourZeroScrollViews() {
        val modes = PerformanceHubMode.entries
        assertEquals(4, modes.size)
        assertTrue(modes.contains(PerformanceHubMode.ALL))
        assertTrue(modes.contains(PerformanceHubMode.DYNO_G))
        assertTrue(modes.contains(PerformanceHubMode.THERM_NVH))
        assertTrue(modes.contains(PerformanceHubMode.VITALS))
    }
}
