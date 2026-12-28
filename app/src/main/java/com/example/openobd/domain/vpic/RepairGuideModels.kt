package com.example.openobd.domain.vpic

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

@Serializable
data class RepairGuideSummary(
    val guideId: Long,
    val title: String,
    val summary: String = "",
    val category: String = "",
    val subject: String = "",
    val difficulty: String = "",
    val timeRequired: String = "",
    val url: String = "",
    val guideType: String = "",
    val thumbnailUrl: String = "",
    val sourceLabel: String = "iFixit API 2.0",
)

@Serializable
data class RepairGuideStep(
    val orderBy: Int,
    val title: String = "",
    val lines: List<String> = emptyList(),
    val imageUrls: List<String> = emptyList(),
)

@Serializable
data class RepairGuideDetail(
    val summary: RepairGuideSummary,
    val introduction: String = "",
    val conclusion: String = "",
    val tools: List<String> = emptyList(),
    val parts: List<String> = emptyList(),
    val steps: List<RepairGuideStep> = emptyList(),
    val fetchedAtMs: Long = 0L,
    val isFromCache: Boolean = false,
)

object RepairGuideParser {
    private val json = Json { ignoreUnknownKeys = true }
    const val DEFAULT_IFIXIT_BASE_URL = "https://www.ifixit.com/api/2.0"

    private fun JsonObject.str(key: String): String {
        val v = this[key]?.jsonPrimitive?.content.orEmpty().trim()
        return if (v.equals("null", ignoreCase = true)) "" else v
    }

    fun formatDurationSeconds(seconds: Int?): String {
        if (seconds == null || seconds <= 0) return ""
        val mins = (seconds + 59) / 60
        return when {
            mins < 60 -> "$mins min"
            mins % 60 == 0 -> "${mins / 60} hr"
            else -> "${mins / 60} hr ${mins % 60} min"
        }
    }

    private fun stripHtmlTags(raw: String): String =
        raw.replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun parseSuggestResults(
        rawJson: String,
        sourceLabel: String = "iFixit API 2.0",
    ): Result<List<RepairGuideSummary>> = runCatching {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val arr = root["results"]?.jsonArray ?: return@runCatching emptyList()
        arr.mapNotNull { elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
            val dataType = obj.str("dataType")
            if (dataType.isNotEmpty() && !dataType.equals("guide", ignoreCase = true)) return@mapNotNull null
            val id = obj["guideid"]?.jsonPrimitive?.content?.toLongOrNull() ?: return@mapNotNull null
            val title = obj.str("title").ifBlank { return@mapNotNull null }
            val thumb = runCatching {
                obj["image"]?.jsonObject?.let { img ->
                    img.str("medium").ifBlank { img.str("standard").ifBlank { img.str("thumbnail") } }
                }.orEmpty()
            }.getOrDefault("")
            val maxSec = obj["time_required_max"]?.jsonPrimitive?.intOrNull
            RepairGuideSummary(
                guideId = id,
                title = title,
                summary = obj.str("summary"),
                category = obj.str("category"),
                subject = obj.str("subject"),
                difficulty = obj.str("difficulty"),
                timeRequired = formatDurationSeconds(maxSec),
                url = obj.str("url"),
                guideType = obj.str("type"),
                thumbnailUrl = thumb,
                sourceLabel = sourceLabel,
            )
        }
    }

    fun parseGuideDetail(
        rawJson: String,
        nowMs: Long = System.currentTimeMillis(),
        sourceLabel: String = "iFixit API 2.0",
    ): Result<RepairGuideDetail> = runCatching {
        val obj = json.parseToJsonElement(rawJson).jsonObject
        val id = obj["guideid"]?.jsonPrimitive?.content?.toLongOrNull()
            ?: error("Missing guideid in repair guide response")
        val title = obj.str("title").ifBlank { "Guide #$id" }
        val timeText = obj.str("time_required")
            .ifBlank { formatDurationSeconds(obj["time_required_max"]?.jsonPrimitive?.intOrNull) }
        val thumb = runCatching {
            obj["image"]?.jsonObject?.let { img ->
                img.str("medium").ifBlank { img.str("standard") }
            }.orEmpty()
        }.getOrDefault("")
        val summary = RepairGuideSummary(
            guideId = id,
            title = title,
            summary = stripHtmlTags(obj.str("summary")),
            category = obj.str("category"),
            subject = obj.str("subject"),
            difficulty = obj.str("difficulty"),
            timeRequired = timeText,
            url = obj.str("url"),
            guideType = obj.str("type"),
            thumbnailUrl = thumb,
            sourceLabel = sourceLabel,
        )

        val tools = obj["tools"]?.jsonArray?.mapNotNull { el ->
            val t = runCatching { el.jsonObject.str("text") }.getOrDefault("")
            t.ifBlank { null }
        }.orEmpty()

        val parts = obj["parts"]?.jsonArray?.mapNotNull { el ->
            val p = runCatching { el.jsonObject.str("text") }.getOrDefault("")
            p.ifBlank { null }
        }.orEmpty()

        val steps = obj["steps"]?.jsonArray?.mapIndexedNotNull { idx, el ->
            val st = runCatching { el.jsonObject }.getOrNull() ?: return@mapIndexedNotNull null
            val order = st["orderby"]?.jsonPrimitive?.intOrNull ?: (idx + 1)
            val lines = st["lines"]?.jsonArray?.mapNotNull { ln ->
                val lObj = runCatching { ln.jsonObject }.getOrNull() ?: return@mapNotNull null
                val txt = lObj.str("text_raw").ifBlank { stripHtmlTags(lObj.str("text_rendered")) }
                txt.ifBlank { null }
            }.orEmpty()
            val imgs = runCatching {
                st["media"]?.jsonObject?.get("data")?.jsonArray?.mapNotNull { m ->
                    val mo = runCatching { m.jsonObject }.getOrNull() ?: return@mapNotNull null
                    mo.str("medium").ifBlank { mo.str("standard") }.ifBlank { null }
                }.orEmpty()
            }.getOrDefault(emptyList())
            if (lines.isEmpty() && imgs.isEmpty()) return@mapIndexedNotNull null
            RepairGuideStep(
                orderBy = order,
                title = st.str("title"),
                lines = lines,
                imageUrls = imgs,
            )
        }.orEmpty()

        RepairGuideDetail(
            summary = summary,
            introduction = stripHtmlTags(obj.str("introduction_raw").ifBlank { obj.str("introduction_rendered") }),
            conclusion = stripHtmlTags(obj.str("conclusion_raw").ifBlank { obj.str("conclusion_rendered") }),
            tools = tools,
            parts = parts,
            steps = steps,
            fetchedAtMs = nowMs,
            isFromCache = false,
        )
    }

    /** Validates HTTPS-only base URL with a non-blank host, compatible with `usesCleartextTraffic="false"`. */
    fun sanitizeBaseUrl(raw: String): String {
        val clean = raw.trim().trimEnd('/')
        if (!clean.startsWith("https://", ignoreCase = true)) return DEFAULT_IFIXIT_BASE_URL
        val host = runCatching { java.net.URI(clean).host }.getOrNull()
        return if (!host.isNullOrBlank()) clean else DEFAULT_IFIXIT_BASE_URL
    }

    fun buildQuickRepairQueries(vehicleLabel: String): List<String> {
        val prefix = vehicleLabel.trim().takeUnless {
            it.isBlank() || it.equals("Undetected Vehicle", ignoreCase = true) || it.equals("Vehicle", ignoreCase = true)
        }.orEmpty()
        val topics = listOf("oil change", "car battery", "brake pads", "spark plugs", "air filter", "serpentine belt", "alternator")
        return topics.map { topic ->
            if (prefix.isNotEmpty()) "$prefix $topic" else topic
        }
    }

    fun formatTopicLabel(query: String): String {
        val lower = query.lowercase(Locale.US)
        return when {
            lower.endsWith("oil change") -> "Oil Change"
            lower.endsWith("car battery") -> "Battery"
            lower.endsWith("brake pads") -> "Brake Pads"
            lower.endsWith("spark plugs") -> "Spark Plugs"
            lower.endsWith("air filter") -> "Air Filter"
            lower.endsWith("serpentine belt") -> "Serpentine Belt"
            lower.endsWith("alternator") -> "Alternator"
            else -> query.split(" ").lastOrNull()?.replaceFirstChar { it.uppercase(Locale.US) } ?: query
        }
    }
}
