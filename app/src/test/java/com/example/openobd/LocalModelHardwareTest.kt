package com.example.openobd

import com.example.openobd.domain.ai.DeviceAiHardwareProbe
import com.example.openobd.domain.ai.DeviceAiTier
import com.example.openobd.domain.ai.LocalLlmBackend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelHardwareTest {

    @Test
    fun classifyCapabilities_flags32BitAsInsufficient() {
        val caps = DeviceAiHardwareProbe.classifyCapabilities(
            totalRamMb = 8_192L,
            availRamMb = 4_000L,
            freeStorageMb = 10_000L,
            cpuCores = 8,
            primaryAbi = "armeabi-v7a",
            is64Bit = false,
            isLowRamDevice = false,
            apiLevel = 33,
        )
        assertEquals(DeviceAiTier.INSUFFICIENT, caps.recommendedTier)
        assertEquals(LocalLlmBackend.CPU, caps.recommendedBackend)
        assertEquals(512, caps.recommendedMaxTokens)
    }

    @Test
    fun classifyCapabilities_scalesByRamTier() {
        val low = DeviceAiHardwareProbe.classifyCapabilities(
            totalRamMb = 4_096L,
            availRamMb = 2_000L,
            freeStorageMb = 8_000L,
            cpuCores = 8,
            primaryAbi = "arm64-v8a",
            is64Bit = true,
            isLowRamDevice = false,
            apiLevel = 34,
        )
        assertEquals(DeviceAiTier.LOW_MEM, low.recommendedTier)
        assertEquals(LocalLlmBackend.CPU, low.recommendedBackend)
        assertEquals(512, low.recommendedMaxTokens)

        val mid = DeviceAiHardwareProbe.classifyCapabilities(
            totalRamMb = 7_500L,
            availRamMb = 3_600L,
            freeStorageMb = 16_000L,
            cpuCores = 8,
            primaryAbi = "arm64-v8a",
            is64Bit = true,
            isLowRamDevice = false,
            apiLevel = 34,
        )
        assertEquals(DeviceAiTier.MID_RANGE, mid.recommendedTier)
        assertEquals(LocalLlmBackend.AUTO, mid.recommendedBackend)
        assertEquals(1024, mid.recommendedMaxTokens)

        val high = DeviceAiHardwareProbe.classifyCapabilities(
            totalRamMb = 12_288L,
            availRamMb = 6_400L,
            freeStorageMb = 40_000L,
            cpuCores = 8,
            primaryAbi = "arm64-v8a",
            is64Bit = true,
            isLowRamDevice = false,
            apiLevel = 35,
        )
        assertEquals(DeviceAiTier.HIGH_PERF, high.recommendedTier)
        assertEquals(LocalLlmBackend.AUTO, high.recommendedBackend)
        assertEquals(2048, high.recommendedMaxTokens)
    }

    @Test
    fun preloadSafety_blocksSevereLowMemoryAndWarnsWhenTight() {
        val modelBytes = 1_000L * 1024L * 1024L // 1000 MB -> est ~1770 MB RAM
        val estRam = DeviceAiHardwareProbe.estimateRequiredRamMb(modelBytes)
        assertTrue(estRam >= 1_700L)

        val starved = DeviceAiHardwareProbe.classifyCapabilities(
            totalRamMb = 6_000L,
            availRamMb = 600L,
            freeStorageMb = 10_000L,
            cpuCores = 8,
            primaryAbi = "arm64-v8a",
            is64Bit = true,
            isLowRamDevice = false,
            apiLevel = 34,
        )
        val blocked = DeviceAiHardwareProbe.checkPreloadSafety(starved, modelBytes)
        assertFalse(blocked.canLoad)
        assertNotNull(blocked.blockingReason)

        val tight = starved.copy(availRamMb = 1_200L)
        val warned = DeviceAiHardwareProbe.checkPreloadSafety(tight, modelBytes)
        assertTrue(warned.canLoad)
        assertNotNull(warned.warningMessage)

        val healthy = starved.copy(availRamMb = 3_500L)
        val clean = DeviceAiHardwareProbe.checkPreloadSafety(healthy, modelBytes)
        assertTrue(clean.canLoad)
        assertNull(clean.warningMessage)
    }

    @Test
    fun importStorageSafety_enforcesSafetyBuffer() {
        val oneGb = 1024L * 1024L * 1024L
        val fail = DeviceAiHardwareProbe.checkImportStorageSafety(freeStorageMb = 1_200L, fileSizeBytes = oneGb)
        assertFalse(fail.canImport)
        assertNotNull(fail.reason)

        val pass = DeviceAiHardwareProbe.checkImportStorageSafety(freeStorageMb = 2_000L, fileSizeBytes = oneGb)
        assertTrue(pass.canImport)
        assertNull(pass.reason)
    }

    @Test
    fun backendAttemptOrder_andExtensions_andBudget() {
        assertEquals(
            listOf(LocalLlmBackend.GPU, LocalLlmBackend.CPU),
            DeviceAiHardwareProbe.buildBackendAttemptOrder(
                preferred = LocalLlmBackend.AUTO,
                recommended = LocalLlmBackend.AUTO,
                isLowRamDevice = false,
            ),
        )
        assertEquals(
            listOf(LocalLlmBackend.CPU),
            DeviceAiHardwareProbe.buildBackendAttemptOrder(
                preferred = LocalLlmBackend.AUTO,
                recommended = LocalLlmBackend.CPU,
                isLowRamDevice = false,
            ),
        )
        assertEquals(
            listOf(LocalLlmBackend.GPU, LocalLlmBackend.CPU),
            DeviceAiHardwareProbe.buildBackendAttemptOrder(
                preferred = LocalLlmBackend.GPU,
                recommended = LocalLlmBackend.CPU,
                isLowRamDevice = false,
            ),
        )
        assertEquals(
            listOf(LocalLlmBackend.CPU),
            DeviceAiHardwareProbe.buildBackendAttemptOrder(
                preferred = LocalLlmBackend.CPU,
                recommended = LocalLlmBackend.AUTO,
                isLowRamDevice = false,
            ),
        )

        assertTrue(DeviceAiHardwareProbe.isValidModelExtension("gemma3-1b-it-int4.task"))
        assertTrue(DeviceAiHardwareProbe.isValidModelExtension("gemma-2b-it-gpu-int4.BIN"))
        assertFalse(DeviceAiHardwareProbe.isValidModelExtension("weights.gguf"))

        assertTrue(DeviceAiHardwareProbe.resolvePromptCharBudget(512) < DeviceAiHardwareProbe.resolvePromptCharBudget(1024))
        assertTrue(DeviceAiHardwareProbe.resolvePromptCharBudget(1024) < DeviceAiHardwareProbe.resolvePromptCharBudget(2048))
    }
}
