package com.example.openobd.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.openobd.domain.ai.PartImageAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Handles broken-part camera & Photo Picker images with zero broad storage permissions.
 * Resizes images to <= 1280px max edge and stores a private JPEG copy for history thumbnails.
 */
class PartImageProcessor(private val context: Context) {

    fun createTempCameraUri(): Uri {
        val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
        val file = File(dir, "part_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun prepareAttachment(uri: Uri, displayName: String = "Part Photo"): PartImageAttachment =
        withContext(Dispatchers.IO) {
            val bitmap = decodeScaledBitmap(uri, maxEdge = 1280)
                ?: throw IllegalStateException("Could not decode the selected image.")

            val outDir = File(context.filesDir, "part_photos").apply { mkdirs() }
            val savedFile = File(outDir, "part_${UUID.randomUUID()}.jpg")

            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 84, baos)
            val jpegBytes = baos.toByteArray()

            FileOutputStream(savedFile).use { it.write(jpegBytes) }
            bitmap.recycle()

            PartImageAttachment(
                localPath = savedFile.absolutePath,
                base64Jpeg = Base64.encodeToString(jpegBytes, Base64.NO_WRAP),
                mimeType = "image/jpeg",
                displayName = displayName,
            )
        }

    suspend fun copyModelToPrivateStorage(uri: Uri, fileName: String, onProgress: (String) -> Unit): String =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "llm_models").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dest = File(dir, safeName)
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open selected model file.")
            var copied = 0L
            var lastMb = -1L
            input.use { src ->
                FileOutputStream(dest).use { dst ->
                    val buffer = ByteArray(1024 * 64)
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        dst.write(buffer, 0, read)
                        copied += read
                        val mb = copied / (1024L * 1024L)
                        if (mb != lastMb && mb % 25L == 0L) {
                            lastMb = mb
                            onProgress("Importing model… ${mb} MB")
                        }
                    }
                }
            }
            dest.absolutePath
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
        val scaled = Bitmap.createScaledBitmap(decoded, scaledW, scaledH, true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }
}
