package com.example.openobd.domain.display

/**
 * Pure-Kotlin state definitions and hold-to-unlock logic for OpenOBD AI's
 * One-Screen Performance Hub, Immersive Full-Screen Mode, and Touch Lock overlay.
 */
enum class PerformanceHubMode(val label: String) {
    ALL("ALL"),
    DYNO_G("DYNO + G"),
    THERM_NVH("EGT + NVH"),
    VITALS("VITALS"),
}

enum class HoldToUnlockPreset(val durationMs: Int, val label: String) {
    FAST(1000, "1.0s"),
    NORMAL(1500, "1.5s"),
    SAFE(2500, "2.5s");

    companion object {
        fun fromMs(ms: Int): HoldToUnlockPreset = when {
            ms <= 1200 -> FAST
            ms >= 2100 -> SAFE
            else -> NORMAL
        }
    }
}

/**
 * Deterministic tracker for Hold-to-Unlock progress. Guarantees stray taps or
 * brief road-bump touches reset cleanly to 0f instead of unlocking accidentally.
 */
data class TouchLockHoldState(
    val isHolding: Boolean = false,
    val holdElapsedMs: Long = 0L,
    val requiredHoldMs: Long = 1500L,
    val isUnlockedTriggered: Boolean = false,
) {
    val progress: Float
        get() = if (requiredHoldMs <= 0L) 1f else (holdElapsedMs.toFloat() / requiredHoldMs.toFloat()).coerceIn(0f, 1f)

    fun onPressStart(): TouchLockHoldState =
        copy(isHolding = true, holdElapsedMs = 0L, isUnlockedTriggered = false)

    fun onTick(deltaMs: Long): TouchLockHoldState {
        if (!isHolding || isUnlockedTriggered) return this
        val next = (holdElapsedMs + deltaMs.coerceAtLeast(0L)).coerceAtMost(requiredHoldMs)
        return copy(
            holdElapsedMs = next,
            isUnlockedTriggered = next >= requiredHoldMs,
        )
    }

    fun onPressEnd(): TouchLockHoldState =
        copy(isHolding = false, holdElapsedMs = 0L, isUnlockedTriggered = false)
}
