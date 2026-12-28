package com.example.openobd

import com.example.openobd.domain.security.AppBrand
import com.example.openobd.domain.security.IntegrityLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppBrandAndIntegrityTest {

    @Test
    fun brandConstants_matchAppNameAndDeveloperSignature() {
        assertEquals("OpenOBD AI", AppBrand.APP_NAME)
        assertEquals("Jugal Kishore", AppBrand.DEVELOPER_NAME)
        assertEquals("@nitinjugal17", AppBrand.DEVELOPER_HANDLE)
        assertTrue(AppBrand.DEVELOPER_SIGNATURE.contains("Jugal Kishore"))
        assertTrue(AppBrand.MADE_IN_BHARAT.contains("Bharat"))
        assertEquals("https://github.com/nitinjugal17/OpenOBD", AppBrand.GITHUB_REPO_URL)
    }

    @Test
    fun evaluateIntegrity_verifiesPinnedReleaseAndFlagsTampering() {
        val goodPin = "a".repeat(64)
        val badPin = "b".repeat(64)

        val verified = AppBrand.evaluateIntegrity(
            isBuildConfigDebug = false,
            expectedAppId = "com.openobd.ai",
            actualPackageName = "com.openobd.ai",
            certSha256Hex = goodPin,
            expectedCertSha256Hex = goodPin,
            isDebuggableFlag = false,
            isDebuggerAttached = false,
            tracerPid = 0,
            hookIndicators = emptyList(),
            rootIndicators = emptyList(),
            installerPackage = "com.android.vending",
        )
        assertEquals(IntegrityLevel.VERIFIED, verified.level)
        assertFalse(verified.shouldLockSensitiveActions)
        assertEquals(true, verified.certMatchesPin)

        val recompiled = AppBrand.evaluateIntegrity(
            isBuildConfigDebug = false,
            expectedAppId = "com.openobd.ai",
            actualPackageName = "com.openobd.ai",
            certSha256Hex = badPin,
            expectedCertSha256Hex = goodPin,
            isDebuggableFlag = true,
            isDebuggerAttached = true,
            tracerPid = 1234,
            hookIndicators = listOf("Frida"),
            rootIndicators = emptyList(),
            installerPackage = "",
        )
        assertEquals(IntegrityLevel.COMPROMISED, recompiled.level)
        assertTrue(recompiled.shouldLockSensitiveActions)
        assertEquals(false, recompiled.certMatchesPin)
        assertTrue(recompiled.findings.size >= 4)

        val cloned = AppBrand.evaluateIntegrity(
            isBuildConfigDebug = false,
            expectedAppId = "com.openobd.ai",
            actualPackageName = "com.clone.openobd",
            certSha256Hex = goodPin,
            expectedCertSha256Hex = "",
            isDebuggableFlag = false,
            isDebuggerAttached = false,
            tracerPid = 0,
            hookIndicators = emptyList(),
            rootIndicators = emptyList(),
            installerPackage = "",
        )
        assertEquals(IntegrityLevel.COMPROMISED, cloned.level)
        assertFalse(cloned.isPackageMatch)
    }

    @Test
    fun parseTracerPidAndHookDetection_workAccurately() {
        val statusAttached = "Name:\tcom.openobd.ai\nState:\tR (running)\nTracerPid:\t4821\n"
        val statusClean = "Name:\tcom.openobd.ai\nTracerPid:\t0\n"
        assertEquals(4821, AppBrand.parseTracerPid(statusAttached))
        assertEquals(0, AppBrand.parseTracerPid(statusClean))

        val mapsHooked = "7f0000-7f1000 r-xp 00000000 00:00 0 /data/local/tmp/frida-agent-64.so\n/system/lib/libxposed.so"
        val hooks = AppBrand.detectHookArtifacts(mapsHooked)
        assertTrue("Frida" in hooks)
        assertTrue("Xposed" in hooks)
        assertTrue(AppBrand.detectHookArtifacts("/system/lib64/libc.so").isEmpty())
    }
}
