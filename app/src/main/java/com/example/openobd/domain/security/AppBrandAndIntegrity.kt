package com.example.openobd.domain.security

import java.util.Locale

enum class IntegrityLevel(val label: String) {
    VERIFIED("VERIFIED"),
    DEV_BUILD("DEV / R8TEST"),
    WARNING("WARNING"),
    COMPROMISED("TAMPER / DEBUG"),
}

data class IntegrityReport(
    val level: IntegrityLevel = IntegrityLevel.DEV_BUILD,
    val appName: String = AppBrand.APP_NAME,
    val packageName: String = "",
    val certSha256: String = "",
    val expectedCertConfigured: Boolean = false,
    val certMatchesPin: Boolean? = null,
    val isDebuggableFlag: Boolean = false,
    val isDebuggerAttached: Boolean = false,
    val tracerPid: Int = 0,
    val isPackageMatch: Boolean = true,
    val hookIndicators: List<String> = emptyList(),
    val rootIndicators: List<String> = emptyList(),
    val installerPackage: String = "",
    val findings: List<String> = emptyList(),
) {
    val shouldLockSensitiveActions: Boolean get() = level == IntegrityLevel.COMPROMISED
    val shortCertFingerprint: String
        get() = if (certSha256.length >= 16) {
            certSha256.take(16).uppercase(Locale.US).chunked(4).joinToString(":") + "…"
        } else {
            "UNAVAILABLE"
        }
}

/**
 * Canonical brand metadata, developer signature, and pure-Kotlin integrity evaluation logic
 * for **OpenOBD AI** — **Made with ♥ in Bharat**.
 */
object AppBrand {
    const val APP_NAME = "OpenOBD AI"
    const val APP_TAGLINE = "Multi-Protocol OBD-II, Wiring, DBC & AI Diagnostics"
    const val DEVELOPER_NAME = "Jugal Kishore"
    const val DEVELOPER_HANDLE = "@nitinjugal17"
    const val DEVELOPER_SIGNATURE = "Jugal Kishore (@nitinjugal17)"
    const val MADE_IN_BHARAT = "Made with ♥ in Bharat"
    const val GITHUB_REPO_URL = "https://github.com/nitinjugal17/OpenOBD"

    /** Evaluates collected runtime integrity signals without false-positives on normal dev builds. */
    fun evaluateIntegrity(
        isBuildConfigDebug: Boolean,
        expectedAppId: String,
        actualPackageName: String,
        certSha256Hex: String,
        expectedCertSha256Hex: String,
        isDebuggableFlag: Boolean,
        isDebuggerAttached: Boolean,
        tracerPid: Int,
        hookIndicators: List<String>,
        rootIndicators: List<String>,
        installerPackage: String,
    ): IntegrityReport {
        val normActualCert = certSha256Hex.replace(":", "").trim().lowercase(Locale.US)
        val normExpectedCert = expectedCertSha256Hex.replace(":", "").trim().lowercase(Locale.US)
        val pinConfigured = normExpectedCert.length == 64
        val certMatches = if (pinConfigured) normActualCert.isNotEmpty() && normActualCert == normExpectedCert else null
        val pkgMatch = actualPackageName == expectedAppId

        val critical = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!pkgMatch) {
            critical += "Package ID mismatch ($actualPackageName != $expectedAppId) — possible repackaged clone."
        }
        if (pinConfigured && certMatches == false) {
            critical += "APK signing certificate SHA-256 does not match pinned release signature."
        }
        if (!isBuildConfigDebug && isDebuggableFlag) {
            critical += "FLAG_DEBUGGABLE injected into a non-debug build (recompiled APK detected)."
        }
        if (!isBuildConfigDebug && isDebuggerAttached) {
            critical += "Active debugger attached to release runtime."
        }
        if (!isBuildConfigDebug && tracerPid != 0) {
            critical += "Process tracer attached (TracerPid=$tracerPid)."
        }
        if (hookIndicators.isNotEmpty()) {
            critical += "Instrumentation / hook framework detected (${hookIndicators.joinToString(", ")})."
        }
        if (rootIndicators.isNotEmpty()) {
            warnings += "Device root/test-keys indicator (${rootIndicators.joinToString(", ")})."
        }
        if (!pinConfigured && !isBuildConfigDebug) {
            warnings += "Release certificate pin not embedded (set EXPECTED_CERT_SHA256 at build time)."
        }

        val level = when {
            critical.isNotEmpty() -> IntegrityLevel.COMPROMISED
            isBuildConfigDebug -> IntegrityLevel.DEV_BUILD
            pinConfigured && certMatches == true && warnings.isEmpty() -> IntegrityLevel.VERIFIED
            warnings.isNotEmpty() -> IntegrityLevel.WARNING
            else -> IntegrityLevel.VERIFIED
        }

        return IntegrityReport(
            level = level,
            packageName = actualPackageName,
            certSha256 = normActualCert,
            expectedCertConfigured = pinConfigured,
            certMatchesPin = certMatches,
            isDebuggableFlag = isDebuggableFlag,
            isDebuggerAttached = isDebuggerAttached,
            tracerPid = tracerPid,
            isPackageMatch = pkgMatch,
            hookIndicators = hookIndicators,
            rootIndicators = rootIndicators,
            installerPackage = installerPackage,
            findings = critical + warnings,
        )
    }

    /** Parses `TracerPid:\t<num>` safely from Linux `/proc/self/status`. */
    fun parseTracerPid(procStatusText: String): Int {
        for (line in procStatusText.lineSequence()) {
            if (line.startsWith("TracerPid:", ignoreCase = true)) {
                return line.substringAfter(':').trim().toIntOrNull() ?: 0
            }
        }
        return 0
    }

    /** Checks `/proc/self/maps` text for common runtime hooking/tampering libraries. */
    fun detectHookArtifacts(procMapsText: String): List<String> {
        val low = procMapsText.lowercase(Locale.US)
        val markers = listOf(
            "frida-agent" to "Frida",
            "frida-gadget" to "Frida Gadget",
            "xposedbridge" to "Xposed",
            "libxposed" to "Xposed",
            "substrate" to "Cydia Substrate",
            "lsposed" to "LSPosed",
        )
        return markers.filter { (needle, _) -> low.contains(needle) }.map { it.second }.distinct()
    }
}
