package com.example.openobd.domain.manual

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.Charset
import java.util.Locale

data class ImportedManualPayload(
    val title: String,
    val fileName: String,
    val mimeType: String,
    val pageCount: Int,
    val sizeBytes: Long,
    val chunks: List<ManualChunkItem>,
    val truncatedFromPages: Int? = null,
)

/**
 * Extracts page-numbered text from user-selected PDF, TXT, MD, or CSV technical manuals
 * via Android Storage Access Framework (zero broad storage permissions).
 */
class ManualImporter(private val context: Context) {

    companion object {
        private const val MAX_PDF_PAGES = 250
        private const val MAX_PLAIN_BYTES = 12 * 1024 * 1024 // 12 MB safety cap
        private val pdfBoxLock = Any()
        @Volatile private var pdfBoxInitialized = false
    }

    suspend fun importDocument(
        uri: Uri,
        onProgress: (String) -> Unit = {},
    ): ImportedManualPayload = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val (fileName, sizeBytes) = queryMeta(uri)
        val mimeType = runCatching { resolver.getType(uri) }.getOrNull() ?: guessMime(fileName)
        val title = fileName.substringBeforeLast('.').ifBlank { "Technical Manual" }

        onProgress("Reading $fileName…")
        val isPdf = mimeType.contains("pdf", ignoreCase = true) || fileName.endsWith(".pdf", ignoreCase = true)

        val (pageTexts, truncatedFromPages) = if (isPdf) {
            extractPdfPages(uri, fileName, onProgress)
        } else {
            extractPlainTextPages(uri, fileName) to null
        }

        onProgress("Indexing ${pageTexts.size} pages for instant search…")
        val chunks = mutableListOf<ManualChunkItem>()
        for ((pageNum, rawText) in pageTexts) {
            val cleaned = rawText
                .replace("\uFEFF", "")
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .replace(Regex("[ \t]+"), " ")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
            if (cleaned.length < 15) continue
            splitIntoOverlappingChunks(cleaned, maxChars = 950, overlap = 140).forEach { chunkText ->
                chunks.add(
                    ManualChunkItem(
                        documentId = 0,
                        documentTitle = title,
                        pageNumber = pageNum,
                        text = chunkText,
                    )
                )
            }
        }

        if (chunks.isEmpty()) {
            throw IllegalStateException(
                "No selectable text found in $fileName. Scanned image-only PDFs should be photographed or OCR-processed first."
            )
        }

        ImportedManualPayload(
            title = title,
            fileName = fileName,
            mimeType = mimeType,
            pageCount = pageTexts.size.coerceAtLeast(1),
            sizeBytes = sizeBytes,
            chunks = chunks,
            truncatedFromPages = truncatedFromPages,
        )
    }

    private fun extractPdfPages(
        uri: Uri,
        fileName: String,
        onProgress: (String) -> Unit,
    ): Pair<List<Pair<Int, String>>, Int?> {
        synchronized(pdfBoxLock) {
            if (!pdfBoxInitialized) {
                PDFBoxResourceLoader.init(context.applicationContext)
                pdfBoxInitialized = true
            }
        }
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open $fileName.")
        val result = mutableListOf<Pair<Int, String>>()
        var truncatedFrom: Int? = null
        try {
            input.use { stream ->
                PDDocument.load(stream).use { doc ->
                    val realTotal = doc.numberOfPages
                    if (realTotal > MAX_PDF_PAGES) {
                        truncatedFrom = realTotal
                    }
                    val total = realTotal.coerceAtMost(MAX_PDF_PAGES)
                    val stripper = PDFTextStripper()
                    for (page in 1..total) {
                        if (page == 1 || page % 10 == 0 || page == total) {
                            onProgress("Extracting PDF page $page / $total…")
                        }
                        stripper.startPage = page
                        stripper.endPage = page
                        val text = runCatching { stripper.getText(doc) }.getOrDefault("")
                        if (text.isNotBlank()) {
                            result.add(page to text)
                        }
                    }
                }
            }
        } catch (_: InvalidPasswordException) {
            throw IllegalStateException("$fileName is password-protected. Unlock the PDF before importing.")
        }
        return result to truncatedFrom
    }

    private fun extractPlainTextPages(uri: Uri, fileName: String): List<Pair<Int, String>> {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open $fileName.")
        val rawBytes = input.use { stream ->
            val buf = java.io.ByteArrayOutputStream()
            val tmp = ByteArray(8192)
            var total = 0
            while (true) {
                val n = stream.read(tmp)
                if (n <= 0) break
                total += n
                if (total > MAX_PLAIN_BYTES) {
                    throw IllegalStateException("$fileName exceeds the 12 MB text manual limit.")
                }
                buf.write(tmp, 0, n)
            }
            buf.toByteArray()
        }
        val content = decodeTextBytes(rawBytes)
        val sections = content.split("\u000C").filter { it.isNotBlank() }
        return if (sections.size > 1) {
            sections.mapIndexed { idx, s -> (idx + 1) to s }
        } else {
            // Paginate plain text every ~2800 chars so citations carry usable section/page numbers
            splitIntoOverlappingChunks(content, maxChars = 2800, overlap = 0)
                .mapIndexed { idx, s -> (idx + 1) to s }
        }
    }

    private fun decodeTextBytes(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16LE"))
            if (b0 == 0xFE && b1 == 0xFF) return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16BE"))
        }
        val startOffset = if (bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xEF &&
            (bytes[1].toInt() and 0xFF) == 0xBB &&
            (bytes[2].toInt() and 0xFF) == 0xBF
        ) 3 else 0
        val utf8 = String(bytes, startOffset, bytes.size - startOffset, Charsets.UTF_8)
        return if (utf8.count { it == '\uFFFD' } > utf8.length / 20 + 2) {
            String(bytes, startOffset, bytes.size - startOffset, Charsets.ISO_8859_1)
        } else {
            utf8
        }
    }

    private fun splitIntoOverlappingChunks(text: String, maxChars: Int, overlap: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val chunks = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            var end = (start + maxChars).coerceAtMost(text.length)
            if (end < text.length) {
                val breakIdx = text.lastIndexOf('\n', end).takeIf { it > start + maxChars / 2 }
                    ?: text.lastIndexOf(' ', end).takeIf { it > start + maxChars / 2 }
                if (breakIdx != null) end = breakIdx
            }
            val slice = text.substring(start, end).trim()
            if (slice.isNotEmpty()) chunks.add(slice)
            if (end >= text.length) break
            start = (end - overlap).coerceAtLeast(start + 1)
        }
        return chunks
    }

    private fun queryMeta(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "manual_document.pdf"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        }
        return name to size
    }

    private fun guessMime(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
        "pdf" -> "application/pdf"
        "md" -> "text/markdown"
        "csv" -> "text/csv"
        else -> "text/plain"
    }
}
