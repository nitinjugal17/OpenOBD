package com.example.openobd.domain.manual

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class ImportedManualPayload(
    val title: String,
    val fileName: String,
    val mimeType: String,
    val pageCount: Int,
    val sizeBytes: Long,
    val chunks: List<ManualChunkItem>,
)

/**
 * Extracts page-numbered text from user-selected PDF, TXT, MD, or CSV technical manuals
 * via Android Storage Access Framework (zero broad storage permissions).
 */
class ManualImporter(private val context: Context) {

    @Volatile
    private var pdfBoxInitialized = false

    suspend fun importDocument(
        uri: Uri,
        onProgress: (String) -> Unit = {},
    ): ImportedManualPayload = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val (fileName, sizeBytes) = queryMeta(uri)
        val mimeType = resolver.getType(uri) ?: guessMime(fileName)
        val title = fileName.substringBeforeLast('.').ifBlank { "Technical Manual" }

        onProgress("Reading $fileName…")
        val isPdf = mimeType.contains("pdf", ignoreCase = true) || fileName.endsWith(".pdf", ignoreCase = true)

        val pageTexts: List<Pair<Int, String>> = if (isPdf) {
            extractPdfPages(uri, onProgress)
        } else {
            extractPlainTextPages(uri)
        }

        onProgress("Indexing ${pageTexts.size} pages for instant search…")
        val chunks = mutableListOf<ManualChunkItem>()
        for ((pageNum, rawText) in pageTexts) {
            val cleaned = rawText
                .replace("\r\n", "\n")
                .replace(Regex("[ \t]+"), " ")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
            if (cleaned.length < 20) continue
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
        )
    }

    private fun extractPdfPages(uri: Uri, onProgress: (String) -> Unit): List<Pair<Int, String>> {
        if (!pdfBoxInitialized) {
            PDFBoxResourceLoader.init(context.applicationContext)
            pdfBoxInitialized = true
        }
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open selected document.")
        val result = mutableListOf<Pair<Int, String>>()
        input.use { stream ->
            PDDocument.load(stream).use { doc ->
                val total = doc.numberOfPages.coerceAtMost(250) // Safe cap for mobile RAM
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
        return result
    }

    private fun extractPlainTextPages(uri: Uri): List<Pair<Int, String>> {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open selected document.")
        val content = input.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
        }
        val sections = content.split("\u000C").filter { it.isNotBlank() }
        return if (sections.size > 1) {
            sections.mapIndexed { idx, s -> (idx + 1) to s }
        } else {
            // Paginate plain text every ~2800 chars so citations carry usable section/page numbers
            splitIntoOverlappingChunks(content, maxChars = 2800, overlap = 0)
                .mapIndexed { idx, s -> (idx + 1) to s }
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
        var name = "manual_document.pdf"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    private fun guessMime(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "md" -> "text/markdown"
        "csv" -> "text/csv"
        else -> "text/plain"
    }
}
