package com.example.openobd.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.core.graphics.scale
import com.example.openobd.domain.ai.DeviceAiHardwareProbe
import com.example.openobd.domain.ai.PartImageAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Handles broken-part camera & Photo Picker images with zero broad storage permissions.
 * Resizes images to <= 1280px max edge, normalizes EXIF orientation for accurate part OCR,
 * stores a private JPEG copy for history thumbnails, and prunes stale camera cache files.
 */
class PartImageProcessor(private val context: Context) {

    fun createTempCameraUri(): Uri {
        val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
        pruneOldCacheFiles(dir)
        val file = File(dir, "part_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun prepareAttachment(uri: Uri, displayName: String = "Part Photo"): PartImageAttachment =
        withContext(Dispatchers.IO) {
            val bitmap = decodeScaledBitmap(uri, maxEdge = 1280)
                ?: throw IllegalStateException("Could not decode the selected image.")
            val oriented = applyExifRotation(uri, bitmap)

            val outDir = File(context.filesDir, "part_photos").apply { mkdirs() }
            val savedFile = File(outDir, "part_${UUID.randomUUID()}.jpg")

            val jpegBytes = try {
                val baos = ByteArrayOutputStream()
                oriented.compress(Bitmap.CompressFormat.JPEG, 84, baos)
                val bytes = baos.toByteArray()
                FileOutputStream(savedFile).use { it.write(bytes) }
                bytes
            } finally {
                oriented.recycle()
            }

            PartImageAttachment(
                localPath = savedFile.absolutePath,
                base64Jpeg = Base64.encodeToString(jpegBytes, Base64.NO_WRAP),
                mimeType = "image/jpeg",
                displayName = displayName,
            )
        }

    fun queryUriSizeBytes(uri: Uri): Long {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !c.isNull(idx)) {
                        val size = c.getLong(idx)
                        if (size > 0L) return size
                    }
                }
            }
        }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L).coerceAtLeast(0L)
    }

    suspend fun copyModelToPrivateStorage(
        uri: Uri,
        fileName: String,
        expectedSizeBytes: Long = 0L,
        onProgress: (String) -> Unit,
    ): Pair<String, Long> = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, MODELS_DIR).apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dest = File(dir, safeName)
        val tempFile = File(dir, "$safeName.importing")

        if (expectedSizeBytes > 0L) {
            val caps = DeviceAiHardwareProbe.probe(context)
            val storageCheck = DeviceAiHardwareProbe.checkImportStorageSafety(
                freeStorageMb = caps.freeStorageMb,
                fileSizeBytes = expectedSizeBytes,
            )
            if (!storageCheck.canImport) {
                throw IllegalStateException(
                    storageCheck.reason ?: "Not enough internal storage to import this model."
                )
            }
        }

        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open selected model file.")
        var copied = 0L
        var lastPercent = -1
        var lastMb = -1L
        try {
            input.use { src ->
                FileOutputStream(tempFile).use { dst ->
                    val buffer = ByteArray(1024 * 128)
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        dst.write(buffer, 0, read)
                        copied += read
                        if (expectedSizeBytes > 0L) {
                            val pct = ((copied * 100L) / expectedSizeBytes).toInt().coerceIn(0, 100)
                            if (pct != lastPercent && pct % 5 == 0) {
                                lastPercent = pct
                                onProgress("Importing model… $pct% (${DeviceAiHardwareProbe.formatBytes(copied)})")
                            }
                        } else {
                            val mb = copied / (1024L * 1024L)
                            if (mb != lastMb && mb % 25L == 0L) {
                                lastMb = mb
                                onProgress("Importing model… $mb MB")
                            }
                        }
                    }
                    dst.fd.sync()
                }
            }
            if (copied <= 0L) {
                throw IllegalStateException("Selected model file is empty (0 bytes).")
            }
            if (dest.exists()) dest.delete()
            if (!tempFile.renameTo(dest)) {
                tempFile.copyTo(dest, overwrite = true)
                tempFile.delete()
            }
            dest.absolutePath to copied
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            throw t
        }
    }

    fun deleteModelFile(path: String): Boolean {
        if (path.isBlank()) return false
        return runCatching {
            val modelsDir = File(context.filesDir, MODELS_DIR).canonicalFile
            val target = File(path).canonicalFile
            if (target.path.startsWith(modelsDir.path + File.separator) && target.exists()) {
                target.delete()
            } else {
                false
            }
        }.getOrDefault(false)
    }

    companion object {
        private const val MODELS_DIR = "llm_models"
    }

    private fun decodeScaledBitmap(uri: Uri, maxEdge: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sample = 1
        while (maxOf(origW, origH) / sample > maxEdge * 2) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val largest = maxOf(decoded.width, decoded.height)
        if (largest <= maxEdge) return decoded
        val scale = maxEdge.toFloat() / largest.toFloat()
        val scaledW = (decoded.width * scale).toInt().coerceAtLeast(1)
        val scaledH = (decoded.height * scale).toInt().coerceAtLeast(1)
        val scaled = decoded.scale(scaledW, scaledH)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun applyExifRotation(uri: Uri, bitmap: Bitmap): Bitmap {
        val degrees = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)

        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun pruneOldCacheFiles(dir: File) {
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        dir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) runCatching { file.delete() }
        }
    }
}
