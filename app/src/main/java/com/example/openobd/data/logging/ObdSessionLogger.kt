package com.example.openobd.data.logging

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persistent rolling diagnostic session logger (`filesDir/logs/obd_session.log`, 512 KB cap).
 * Captures adapter connect/disconnect events, errors, TX/RX commands, DTC clears, and lock actions
 * so real-vehicle issues survive Android's short `logcat` main ring-buffer rotation.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObdSessionLogger(context: Context) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "logs")
    private val logFile = File(dir, "obd_session.log")
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val lock = Any()
    private val maxBytes = 512L * 1024L
    private val dateFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }

    private val _logSizeBytes = MutableStateFlow(0L)
    val logSizeBytes: StateFlow<Long> = _logSizeBytes.asStateFlow()

    init {
        ioScope.launch {
            synchronized(lock) {
                runCatching {
                    dir.mkdirs()
                    _logSizeBytes.value = if (logFile.exists()) logFile.length() else 0L
                }
            }
        }
    }

    fun log(tag: String, message: String) {
        val sanitized = message.replace('\r', ' ').replace('\n', ' ').take(400)
        val ts = dateFmt.get()?.format(Date()) ?: System.currentTimeMillis().toString()
        val line = "$ts [$tag] $sanitized\n"
        // Mirror to logcat (JVM-safe for unit tests) with tag + content severity classification.
        runCatching {
            val u = tag.uppercase(Locale.US)
            val m = sanitized.uppercase(Locale.US)
            when {
                "ERR" in u || "FAIL" in u || "BROWN_RESET" in u || "IO_ERR" in u ||
                    "FATAL" in m || "EXCEPTION" in m || "DISCONNECTED" in m ->
                    android.util.Log.e("OpenOBD", "[$tag] $sanitized")
                "WARN" in u || "BLOCK" in u || "DROP" in u || "TIMEOUT" in u ||
                    "TIMEOUT" in m || "NO DATA" in m || "BUS INIT" in m || "LV RESET" in m ->
                    android.util.Log.w("OpenOBD", "[$tag] $sanitized")
                else -> android.util.Log.i("OpenOBD", "[$tag] $sanitized")
            }
        }
        ioScope.launch {
            synchronized(lock) {
                runCatching {
                    if (!dir.exists()) dir.mkdirs()
                    if (logFile.exists() && logFile.length() > maxBytes) {
                        val bytes = logFile.readBytes()
                        val keepFrom = (bytes.size - (maxBytes / 2).toInt()).coerceAtLeast(0)
                        var cut = keepFrom
                        while (cut < bytes.size && bytes[cut] != '\n'.code.toByte()) cut++
                        val start = if (cut < bytes.size) cut + 1 else keepFrom
                        val tmp = File(dir, "obd_session.log.tmp")
                        tmp.writeBytes(bytes.copyOfRange(start, bytes.size))
                        if (!tmp.renameTo(logFile)) {
                            logFile.writeBytes(bytes.copyOfRange(start, bytes.size))
                            runCatching { tmp.delete() }
                        }
                    }
                    logFile.appendText(line, Charsets.UTF_8)
                    _logSizeBytes.value = logFile.length()
                }
            }
        }
    }

    /** Waits for pending queued log writes to finish before exporting or inspecting tail. */
    suspend fun flush() {
        val done = kotlinx.coroutines.CompletableDeferred<Unit>()
        ioScope.launch { done.complete(Unit) }
        done.await()
    }

    fun readTail(maxChars: Int = 16_000): String = synchronized(lock) {
        if (!logFile.exists()) return ""
        runCatching { logFile.readText(Charsets.UTF_8).takeLast(maxChars) }.getOrDefault("")
    }

    /** Returns cached log size without performing blocking filesystem I/O on the caller thread. */
    fun sizeBytes(): Long = _logSizeBytes.value

    fun clear() {
        ioScope.launch {
            synchronized(lock) {
                runCatching { if (logFile.exists()) logFile.delete() }
                _logSizeBytes.value = 0L
            }
        }
    }

    fun exportToCacheUri(): Pair<Uri, String>? = synchronized(lock) {
        runCatching {
            val exportDir = File(appContext.cacheDir, "telemetry_exports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "openobd_diag_log_$stamp.log"
            val outFile = File(exportDir, fileName)
            val body = if (logFile.exists() && logFile.length() > 0L) {
                logFile.readText(Charsets.UTF_8)
            } else {
                "No OBD diagnostic log entries recorded yet.\n"
            }
            outFile.writeText(body, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", outFile)
            uri to fileName
        }.getOrNull()
    }
}
