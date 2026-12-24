package com.example.openobd.data.wiring

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.openobd.domain.wiring.PersistedContinuityState
import com.example.openobd.domain.wiring.PersistedWiringBoard
import com.example.openobd.domain.wiring.WiringCircuitTag
import com.example.openobd.domain.wiring.WiringDiagramItem
import com.example.openobd.domain.wiring.WiringSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Fetches real open-source automotive wiring diagrams from Wikimedia Commons API
 * (CC / Public Domain, no API key required) and persists the user's collated
 * diagram board and multimeter readings in private app storage.
 */
class WiringDiagramRepository(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    private val boardFile: File
        get() = File(context.filesDir, "wiring_diagram_board.json")

    suspend fun loadBoard(): PersistedWiringBoard = withContext(Dispatchers.IO) {
        runCatching {
            if (!boardFile.exists()) return@runCatching PersistedWiringBoard()
            json.decodeFromString<PersistedWiringBoard>(boardFile.readText())
        }.getOrDefault(PersistedWiringBoard())
    }

    suspend fun saveBoard(board: PersistedWiringBoard) = withContext(Dispatchers.IO) {
        runCatching {
            boardFile.writeText(json.encodeToString(board))
        }
    }

    suspend fun saveDiagram(item: WiringDiagramItem): List<WiringDiagramItem> {
        val current = loadBoard()
        val updated = (listOf(item) + current.savedDiagrams.filterNot { it.uriOrUrl == item.uriOrUrl })
            .take(60)
        saveBoard(current.copy(savedDiagrams = updated))
        return updated
    }

    private val imagesDir: File
        get() = File(context.filesDir, "wiring_images").apply { mkdirs() }

    suspend fun importLocalImages(
        uris: List<Uri>,
        tag: WiringCircuitTag,
    ): List<WiringDiagramItem> = withContext(Dispatchers.IO) {
        val current = loadBoard()
        val imported = mutableListOf<WiringDiagramItem>()
        for (uri in uris) {
            val displayName = resolveDisplayName(uri) ?: "Wiring Photo ${tag.label}"
            val id = UUID.randomUUID().toString()
            val storedPath = runCatching {
                val ext = resolveExtension(uri)
                val dest = File(imagesDir, "diag_${id.take(12)}.$ext")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (dest.exists() && dest.length() > 0L) Uri.fromFile(dest).toString() else null
            }.getOrNull() ?: uri.toString()

            imported.add(
                WiringDiagramItem(
                    id = id,
                    title = displayName.substringBeforeLast('.').replace('_', ' ').ifBlank { "Wiring Photo" },
                    uriOrUrl = storedPath,
                    thumbnailUrl = storedPath,
                    sourceName = "Device Photo",
                    circuitTag = tag,
                    isRemote = false,
                )
            )
        }
        val updated = (imported + current.savedDiagrams).take(60)
        saveBoard(current.copy(savedDiagrams = updated))
        updated
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun resolveExtension(uri: Uri): String {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        return when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            else -> "jpg"
        }
    }

    suspend fun removeDiagram(id: String): List<WiringDiagramItem> = withContext(Dispatchers.IO) {
        val current = loadBoard()
        val removed = current.savedDiagrams.firstOrNull { it.id == id }
        if (removed != null && !removed.isRemote && removed.uriOrUrl.startsWith("file://")) {
            runCatching {
                val path = Uri.parse(removed.uriOrUrl).path
                if (path != null) {
                    val file = File(path)
                    if (file.canonicalPath.startsWith(imagesDir.canonicalPath + File.separator)) {
                        file.delete()
                    }
                }
            }
        }
        val updated = current.savedDiagrams.filterNot { it.id == id }
        saveBoard(current.copy(savedDiagrams = updated))
        updated
    }

    suspend fun saveDmmValue(stepId: String, value: Double?): Map<String, Double> {
        val current = loadBoard()
        val updated = current.dmmValues.toMutableMap().apply {
            if (value == null) remove(stepId) else put(stepId, value)
        }
        saveBoard(current.copy(dmmValues = updated))
        return updated
    }

    suspend fun saveContinuityState(state: PersistedContinuityState): PersistedContinuityState {
        val current = loadBoard()
        saveBoard(current.copy(continuity = state))
        return state
    }

    /**
     * Searches Wikimedia Commons MediaWiki API for real open-source CC / Public Domain
     * automotive wiring schematics, pinouts, CAN bus topologies, and electrical diagrams.
     */
    suspend fun searchOpenSourceDiagrams(query: String): Result<List<WiringSearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleaned = query.trim().ifBlank { "OBD2 pinout diagram" }
                val enriched = if (
                    cleaned.contains("diagram", ignoreCase = true) ||
                    cleaned.contains("pinout", ignoreCase = true) ||
                    cleaned.contains("schematic", ignoreCase = true) ||
                    cleaned.contains("wiring", ignoreCase = true)
                ) {
                    cleaned
                } else {
                    "$cleaned wiring diagram"
                }
                val encoded = URLEncoder.encode(enriched, "UTF-8")
                val url = "https://commons.wikimedia.org/w/api.php" +
                    "?action=query&format=json&generator=search" +
                    "&gsrnamespace=6&gsrlimit=20&gsrsearch=$encoded" +
                    "&prop=imageinfo&iiprop=url|mime|extmetadata&iiurlwidth=960"

                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "OpenOBD-AI-Android/1.0 (https://github.com/nitinjugal17/OpenOBD; diagnostic wiring helper)")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("Commons search failed (HTTP ${response.code})")
                    }
                    val body = response.body?.string().orEmpty()
                    parseCommonsResponse(body)
                }
            }
        }

    companion object {
        private val parserJson = Json {
            ignoreUnknownKeys = true
            prettyPrint = false
        }

        internal fun parseCommonsResponse(rawJson: String): List<WiringSearchResult> {
            val root = parserJson.parseToJsonElement(rawJson).jsonObject
            val pages = root["query"]?.jsonObject?.get("pages")?.jsonObject ?: return emptyList()
            val results = mutableListOf<WiringSearchResult>()

            for ((_, pageEl) in pages) {
                val pageObj = pageEl.jsonObject
                val rawTitle = pageObj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val cleanTitle = rawTitle.removePrefix("File:").substringBeforeLast('.').replace('_', ' ').trim()
                val infoArr = pageObj["imageinfo"] ?: continue
                val infoObj = (infoArr as? kotlinx.serialization.json.JsonArray)
                    ?.firstOrNull()?.jsonObject ?: continue

                val mime = infoObj["mime"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val fullUrl = infoObj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val thumbUrl = infoObj["thumburl"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val pageUrl = infoObj["descriptionurl"]?.jsonPrimitive?.contentOrNull
                    ?: "https://commons.wikimedia.org/wiki/${URLEncoder.encode(rawTitle, "UTF-8")}"

                // Coil renders PNG/JPEG/WEBP cleanly; Wikimedia also serves PNG thumbnails for SVGs
                val displayThumb = thumbUrl.ifBlank {
                    if (mime == "image/png" || mime == "image/jpeg" || mime == "image/webp") fullUrl else ""
                }
                if (displayThumb.isBlank()) continue
                val displayFull = if (mime == "image/svg+xml" && thumbUrl.isNotBlank()) thumbUrl else fullUrl.ifBlank { displayThumb }

                val ext = infoObj["extmetadata"]?.jsonObject
                val license = ext?.get("LicenseShortName")?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull
                    ?.let(::stripHtml)
                    ?.takeIf { it.isNotBlank() } ?: "Wikimedia CC"
                val author = ext?.get("Artist")?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull
                    ?.let(::stripHtml)
                    ?.take(60)
                    ?.takeIf { it.isNotBlank() } ?: "Open Contributor"
                val desc = ext?.get("ImageDescription")?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull
                    ?.let(::stripHtml)
                    ?.take(140)
                    .orEmpty()

                results.add(
                    WiringSearchResult(
                        title = cleanTitle.ifBlank { "Wiring Diagram" },
                        imageUrl = displayFull,
                        thumbnailUrl = displayThumb,
                        sourcePageUrl = pageUrl,
                        license = license,
                        author = author,
                        description = desc,
                    )
                )
            }
            return results
        }

        private fun stripHtml(input: String): String =
            input.replace(Regex("<[^>]*>"), " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#039;", "'")
                .replace(Regex("\\s+"), " ")
                .trim()
    }
}
