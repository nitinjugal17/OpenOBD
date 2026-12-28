package com.example.openobd.data.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import com.example.BuildConfig
import com.example.openobd.domain.security.AppBrand
import com.example.openobd.domain.security.IntegrityReport
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Runtime APK integrity, anti-repack, anti-debug, and anti-hook guard for **OpenOBD AI**.
 * Read-only defensive verification — zero external network calls, zero bypasses.
 */
object AppIntegrityGuard {

    fun inspect(context: Context): IntegrityReport {
        val app = context.applicationContext
        val pm = app.packageManager
        val pkgName = app.packageName
        val appInfo = app.applicationInfo
        val isDebuggable = (appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val debuggerAttached = Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        val tracerPid = runCatching {
            val f = File("/proc/self/status")
            if (f.canRead()) AppBrand.parseTracerPid(f.readText(Charsets.UTF_8)) else 0
        }.getOrDefault(0)

        val hooks = detectHooks()
        val root = detectRootIndicators()
        val certSha = readSigningCertSha256(pm, pkgName)
        val installer = readInstallerPackage(pm, pkgName)
        val expectedPin = BuildConfig.EXPECTED_CERT_SHA256

        return AppBrand.evaluateIntegrity(
            isBuildConfigDebug = BuildConfig.DEBUG,
            expectedAppId = BuildConfig.APPLICATION_ID,
            actualPackageName = pkgName,
            certSha256Hex = certSha,
            expectedCertSha256Hex = expectedPin,
            isDebuggableFlag = isDebuggable,
            isDebuggerAttached = debuggerAttached,
            tracerPid = tracerPid,
            hookIndicators = hooks,
            rootIndicators = root,
            installerPackage = installer,
        )
    }

    private fun readSigningCertSha256(pm: PackageManager, pkgName: String): String = runCatching {
        val sigBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val pi = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = pi.signingInfo
            val certs = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
            certs?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val pi = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            pi.signatures?.firstOrNull()?.toByteArray()
        }
        if (sigBytes == null) "" else {
            MessageDigest.getInstance("SHA-256")
                .digest(sigBytes)
                .joinToString("") { "%02x".format(Locale.US, it) }
        }
    }.getOrDefault("")

    private fun readInstallerPackage(pm: PackageManager, pkgName: String): String = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(pkgName).installingPackageName.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(pkgName).orEmpty()
        }
    }.getOrDefault("")

    private fun detectHooks(): List<String> {
        val found = LinkedHashSet<String>()
        runCatching {
            val maps = File("/proc/self/maps")
            if (maps.canRead()) {
                found.addAll(AppBrand.detectHookArtifacts(maps.readText(Charsets.UTF_8).take(512_000)))
            }
        }
        if (runCatching { Class.forName("de.robv.android.xposed.XposedBridge") }.isSuccess) {
            found.add("Xposed")
        }
        return found.toList()
    }

    private fun detectRootIndicators(): List<String> {
        val found = mutableListOf<String>()
        if (Build.TAGS?.contains("test-keys") == true) found.add("test-keys")
        val suPaths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/system/app/Superuser.apk",
            "/data/local/su",
        )
        if (suPaths.any { runCatching { File(it).exists() }.getOrDefault(false) }) {
            found.add("su-binary")
        }
        return found
    }
}
