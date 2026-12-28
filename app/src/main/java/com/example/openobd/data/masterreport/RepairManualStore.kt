package com.example.openobd.data.masterreport

import android.content.Context
import com.example.openobd.domain.masterreport.SavedRepairManualFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Atomic offline store saving generated Markdown **DIY Repair Manuals** to
 * `filesDir/repair_manuals/` so users can browse, re-open, share, and delete them anytime offline.
 */
class RepairManualStore(
    private val dirProvider: () -> File,
) {
    constructor(context: Context) : this({ File(context.applicationContext.filesDir, "repair_manuals") })

    suspend fun saveManual(vehicleLabel: String, markdown: String, nowMs: Long = System.currentTimeMillis()): Result<SavedRepairManualFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = dirProvider()
                if (!dir.exists()) dir.mkdirs()
                val slug = vehicleLabel.trim().lowercase(Locale.US)
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_')
                    .take(32)
                    .ifBlank { "vehicle" }
                val fileName = "manual_${slug}_${nowMs}.md"
                val tmp = File(dir, "$fileName.tmp")
                val target = File(dir, fileName)
                tmp.writeText(markdown, Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    target.writeText(markdown, Charsets.UTF_8)
                    tmp.delete()
                }
                SavedRepairManualFile(
                    fileName = target.name,
                    absolutePath = target.absolutePath,
                    sizeBytes = target.length(),
                    lastModifiedMs = target.lastModified(),
                )
            }
        }

    suspend fun listManuals(): List<SavedRepairManualFile> = withContext(Dispatchers.IO) {
        val dir = dirProvider()
        if (!dir.exists()) return@withContext emptyList()
        dir.listFiles { f -> f.isFile && f.name.endsWith(".md") }
            ?.sortedByDescending { it.lastModified() }
            ?.map {
                SavedRepairManualFile(
                    fileName = it.name,
                    absolutePath = it.absolutePath,
                    sizeBytes = it.length(),
                    lastModifiedMs = it.lastModified(),
                )
            }.orEmpty()
    }

    suspend fun readManual(path: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = dirProvider().canonicalFile
            val f = File(path).canonicalFile
            val prefix = if (dir.path.endsWith(File.separator)) dir.path else dir.path + File.separator
            require(f.path.startsWith(prefix)) { "Invalid manual path" }
            f.readText(Charsets.UTF_8)
        }
    }

    suspend fun deleteManual(path: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dir = dirProvider().canonicalFile
            val f = File(path).canonicalFile
            val prefix = if (dir.path.endsWith(File.separator)) dir.path else dir.path + File.separator
            if (f.path.startsWith(prefix) && f.exists()) f.delete() else false
        }.getOrDefault(false)
    }
}
