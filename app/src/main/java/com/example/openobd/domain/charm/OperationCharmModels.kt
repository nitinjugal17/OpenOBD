package com.example.openobd.domain.charm

import kotlinx.serialization.Serializable
import java.net.URLDecoder
import java.util.Locale

@Serializable
data class CharmLinkEntry(
    val title: String,
    val absoluteUrl: String,
    val categoryPath: String = "",
)

@Serializable
data class CharmDocumentDetail(
    val title: String,
    val absoluteUrl: String,
    val vehicleLabel: String = "",
    val textContent: String = "",
    val subLinks: List<CharmLinkEntry> = emptyList(),
    val hasDiagrams: Boolean = false,
    val diagramImageUrls: List<String> = emptyList(),
    val localDiagramPaths: List<String> = emptyList(),
    val fetchedAtMs: Long = 0L,
    val isFromCache: Boolean = false,
)

@Serializable
enum class ManualArchiveSource(val label: String, val baseUrl: String) {
    AUTO("Auto (Best Year)", OperationCharmParser.LEMON_BASE_URL),
    LEMON("LEMON (1960–2025)", OperationCharmParser.LEMON_BASE_URL),
    CHARM("CHARM (1982–2014)", OperationCharmParser.BASE_URL),
}

@Serializable
data class CharmAutoMatchResult(
    val requestedLabel: String,
    val sourceSite: String = "charm.li",
    val sourceBaseUrl: String = OperationCharmParser.BASE_URL,
    val matchedMake: String = "",
    val matchedYear: Int? = null,
    val isExactYear: Boolean = false,
    val matchedTrimTitle: String = "",
    val matchedTrimUrl: String = "",
    val availableMakes: List<CharmLinkEntry> = emptyList(),
    val availableYears: List<Int> = emptyList(),
    val availableTrims: List<CharmLinkEntry> = emptyList(),
    val repairEntries: List<CharmLinkEntry> = emptyList(),
    val partsAndLaborUrl: String = "",
    val coverageNote: String = "",
    val lemonSuccessorUrl: String = OperationCharmParser.LEMON_URL,
    val isFromCache: Boolean = false,
)

data class CharmUiState(
    val isLoading: Boolean = false,
    val isLoadingDoc: Boolean = false,
    val archiveSource: ManualArchiveSource = ManualArchiveSource.AUTO,
    val statusText: String = "",
    val match: CharmAutoMatchResult? = null,
    val selectedDoc: CharmDocumentDetail? = null,
    val cachedDocs: List<CharmDocumentDetail> = emptyList(),
    val error: String? = null,
    val lastHttpBlocked: Boolean = false,
)

/**
 * Pure-Kotlin parser & matcher for **Operation CHARM** (`https://charm.li/`) and **LEMON Manuals**
 * (`https://lemon-manuals.la/`, 1960–2025) static HTML directory trees and repair manual pages.
 * Zero Android imports — 100% JVM unit-testable.
 */
object OperationCharmParser {
    const val BASE_URL = "https://charm.li"
    const val LEMON_BASE_URL = "https://lemon-manuals.la"
    const val LEMON_URL = "https://lemon-manuals.la/"

    private val ANCHOR_REGEX = Regex(
        """<a\s+[^>]*href\s*=\s*['"]([^'"#]+)['"][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val STRIP_SCRIPT_STYLE = Regex(
        """<(script|style|noscript)[^>]*>.*?</\1>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val STRIP_LEMON_BANNER = Regex(
        """<div\s+class=["'][^"']*lemon-message[^"']*["'][^>]*>.*?</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val STRIP_BREADCRUMBS = Regex(
        """<div\s+class=["']?[^"'>]*breadcrumbs[^"'>]*["']?[^>]*>.*?</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val STRIP_FOOTER = Regex(
        """<div\s+class=["'][^"']*footer[^"']*["'][^>]*>.*?</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val BLOCK_BREAKS = Regex("""<(br|/p|/div|/li|/tr|/h[1-6])\s*/?>""", RegexOption.IGNORE_CASE)
    private val ANY_TAG = Regex("""<[^>]+>""")
    private val IMG_TAG = Regex("""<img\s+[^>]*src\s*=\s*["'](?!/?icons/)[^"']+["']""", RegexOption.IGNORE_CASE)
    private val IMG_SRC_REGEX = Regex("""<img\s+[^>]*src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val MULTI_NL = Regex("""\n{3,}""")
    private val MULTI_SPACE = Regex("""[ \t\u00A0]+""")

    private val IGNORE_LABELS = setOf("home", "about operation charm", "back", "up")

    fun originOf(url: String): String =
        if (url.startsWith(LEMON_BASE_URL, ignoreCase = true)) LEMON_BASE_URL else BASE_URL

    fun hostOf(url: String): String =
        if (url.startsWith(LEMON_BASE_URL, ignoreCase = true)) "lemon-manuals.la" else "charm.li"

    fun resolveUrl(baseUrl: String, href: String): String {
        val h = decodeHtmlEntities(href.trim())
        val origin = originOf(baseUrl)
        val raw = when {
            h.startsWith("https://", ignoreCase = true) || h.startsWith("http://", ignoreCase = true) -> h
            h.startsWith("//") -> "https:$h"
            h.startsWith("/") -> "$origin$h"
            else -> baseUrl.trimEnd('/') + "/" + h.trimStart('/')
        }
        return if (raw.contains("/../") || raw.endsWith("/..")) {
            runCatching { java.net.URI(raw).normalize().toString() }.getOrDefault(raw)
        } else {
            raw
        }
    }

    fun isSameOriginCharmUrl(url: String): Boolean =
        url.startsWith("$BASE_URL/", ignoreCase = true) ||
            url.equals(BASE_URL, ignoreCase = true)

    fun isSameOriginLemonUrl(url: String): Boolean =
        url.startsWith("$LEMON_BASE_URL/", ignoreCase = true) ||
            url.equals(LEMON_BASE_URL, ignoreCase = true)

    fun isAllowedArchiveUrl(url: String): Boolean =
        isSameOriginCharmUrl(url) || isSameOriginLemonUrl(url)

    fun isSameOriginAs(url: String, originBase: String): Boolean =
        if (originBase.equals(LEMON_BASE_URL, ignoreCase = true)) isSameOriginLemonUrl(url) else isSameOriginCharmUrl(url)

    fun decodeHtmlEntities(s: String): String =
        s.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&nbsp;", " ")
            .replace("&middot;", "·")
            .replace("&deg;", "°")

    fun cleanText(raw: String): String =
        decodeHtmlEntities(raw.replace(ANY_TAG, " "))
            .replace(MULTI_SPACE, " ")
            .trim()

    /** Parses `<a href="...">Label</a>` links from a CHARM or LEMON index/directory HTML page safely. */
    fun parseDirectoryLinks(
        html: String,
        pageUrl: String,
        maxLinks: Int = 2500,
        onlyChildren: Boolean = true,
    ): List<CharmLinkEntry> {
        val origin = originOf(pageUrl)
        val cleaned = html
            .replace(STRIP_BREADCRUMBS, "")
            .replace(STRIP_LEMON_BANNER, "")
            .replace(STRIP_FOOTER, "")
        val normalizedBase = pageUrl.trimEnd('/') + "/"
        val out = ArrayList<CharmLinkEntry>(minOf(maxLinks, 256))
        val seen = HashSet<String>(minOf(maxLinks, 256))
        for (m in ANCHOR_REGEX.findAll(cleaned)) {
            val href = decodeHtmlEntities(m.groupValues[1].trim())
            if (href.isEmpty() || href.startsWith("javascript:", ignoreCase = true) || href.startsWith("mailto:", ignoreCase = true)) continue
            if (href.endsWith(".css", true) || href.endsWith(".js", true) || href == "/about.html" || href == "/") continue
            if (href.contains("/bundle/", ignoreCase = true)) continue
            val label = cleanText(m.groupValues[2])
            if (label.isEmpty() || label.lowercase(Locale.US) in IGNORE_LABELS) continue
            val abs = resolveUrl(pageUrl, href)
            if (!isSameOriginAs(abs, origin)) continue
            if (abs == pageUrl || abs == normalizedBase || abs == "$origin/") continue
            if (onlyChildren && !abs.startsWith(normalizedBase, ignoreCase = true)) continue
            if (!seen.add(abs)) continue
            val cat = runCatching {
                val rel = abs.removePrefix(pageUrl.trimEnd('/')).trimStart('/')
                val decoded = URLDecoder.decode(rel, "UTF-8")
                decoded.substringBeforeLast('/', "").trim('/')
                    .replace("/", " › ")
            }.getOrDefault("")
            out.add(CharmLinkEntry(title = label, absoluteUrl = abs, categoryPath = cat))
            if (out.size >= maxLinks) break
        }
        return out
    }

    /** Extracts trims from `<origin>/<Make>/<Year>/` using full folder names for nested models. */
    fun parseTrims(yearHtml: String, yearUrl: String, maxLinks: Int = 200): List<CharmLinkEntry> =
        parseDirectoryLinks(yearHtml, yearUrl, maxLinks = maxLinks, onlyChildren = true).map { entry ->
            val seg = runCatching {
                val rel = entry.absoluteUrl.removePrefix(yearUrl.trimEnd('/')).trim('/')
                URLDecoder.decode(rel.substringBefore('/'), "UTF-8").trim()
            }.getOrDefault("")
            val label = if (seg.length > entry.title.length && seg.contains(entry.title, ignoreCase = true)) seg else entry.title
            entry.copy(title = label)
        }

    /** Extracts clean make links from `https://charm.li/` or `https://lemon-manuals.la/`. */
    fun parseMakes(rootHtml: String, originBase: String = BASE_URL): List<CharmLinkEntry> =
        parseDirectoryLinks(rootHtml, "${originBase.trimEnd('/')}/", maxLinks = 120)
            .filter { e ->
                val path = e.absoluteUrl.removePrefix("${originBase.trimEnd('/')}/").trim('/')
                path.isNotEmpty() && !path.contains('/') && !path.endsWith(".html", true)
            }

    /** Extracts sorted model years (e.g. `1982..2014`) from `https://charm.li/<Make>/`. */
    fun parseYears(makeHtml: String, makeUrl: String): List<Int> =
        parseDirectoryLinks(makeHtml, makeUrl, maxLinks = 120)
            .mapNotNull { it.title.trim().toIntOrNull()?.takeIf { y -> y in 1960..2030 } }
            .distinct()
            .sortedDescending()

    /** Matches a vehicle make label onto CHARM's canonical folder names. */
    fun pickBestMake(makeHint: String, makes: List<CharmLinkEntry>): CharmLinkEntry? {
        val clean = makeHint.trim().lowercase(Locale.US)
        if (clean.isEmpty() || makes.isEmpty()) return null
        val alias = when {
            clean.contains("dodge") || clean.contains("ram") -> "dodge and ram"
            clean.contains("nissan") || clean.contains("datsun") -> "nissan-datsun"
            clean.contains("mercedes") -> "mercedes benz"
            clean.contains("maruti") -> "suzuki"
            clean == "vw" -> "volkswagen"
            clean.contains("chevy") -> "chevrolet"
            clean.contains("land rover") || clean.contains("range rover") -> "land rover"
            else -> clean
        }
        return makes.firstOrNull { it.title.equals(alias, ignoreCase = true) }
            ?: makes.firstOrNull { it.title.lowercase(Locale.US).contains(alias) }
            ?: makes.firstOrNull { alias.contains(it.title.lowercase(Locale.US)) }
    }

    /** Selects exact model year if available, otherwise the closest available year. */
    fun pickBestYear(targetYear: Int?, years: List<Int>): Pair<Int, Boolean>? {
        if (years.isEmpty()) return null
        if (targetYear == null || targetYear <= 0) return years.first() to false
        if (targetYear in years) return targetYear to true
        val closest = years.minByOrNull { kotlin.math.abs(it - targetYear) } ?: return null
        return closest to false
    }

    /** Ranks trims from `https://charm.li/<Make>/<Year>/` by model & engine token overlap. */
    fun rankTrims(modelHint: String, engineHint: String, trims: List<CharmLinkEntry>): List<CharmLinkEntry> {
        val modelTokens = modelHint.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
        val engTokens = engineHint.lowercase(Locale.US)
            .split(Regex("[^a-z0-9.]+")).filter { it.length >= 2 }
        return trims.sortedByDescending { t ->
            val decoded = runCatching { URLDecoder.decode(t.absoluteUrl, "UTF-8") }.getOrDefault(t.absoluteUrl)
            val hay = "${t.title} $decoded".lowercase(Locale.US)
            var score = 0
            for (tok in modelTokens) if (hay.contains(tok)) score += 30
            for (tok in engTokens) if (hay.contains(tok)) score += 10
            score
        }
    }

    /** Parses a leaf CHARM repair/manual/DTC HTML page into clean offline-readable text + sub-links. */
    fun parseDocumentDetail(
        html: String,
        pageUrl: String,
        fallbackTitle: String,
        vehicleLabel: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): CharmDocumentDetail {
        val bodyForImgs = html
            .replace(STRIP_BREADCRUMBS, "")
            .replace(STRIP_LEMON_BANNER, "")
            .replace(STRIP_FOOTER, "")
        val diagramUrls = extractDiagramImageUrls(bodyForImgs, pageUrl)
        val hasDiagrams = diagramUrls.isNotEmpty() || IMG_TAG.containsMatchIn(html)
        val subLinks = parseDirectoryLinks(html, pageUrl, maxLinks = 80)
        val bodyOnly = bodyForImgs
            .replace(STRIP_SCRIPT_STYLE, "")
            .replace(BLOCK_BREAKS, "\n")
        val text = decodeHtmlEntities(bodyOnly.replace(ANY_TAG, " "))
            .lines()
            .map { it.replace(MULTI_SPACE, " ").trim() }
            .filter { it.isNotEmpty() && !it.startsWith("pro multis") }
            .joinToString("\n")
            .replace(MULTI_NL, "\n\n")
            .trim()
            .take(40_000)

        return CharmDocumentDetail(
            title = fallbackTitle.ifBlank { "Operation CHARM Document" },
            absoluteUrl = pageUrl,
            vehicleLabel = vehicleLabel,
            textContent = text,
            subLinks = subLinks,
            hasDiagrams = hasDiagrams,
            diagramImageUrls = diagramUrls,
            fetchedAtMs = nowMs,
            isFromCache = false,
        )
    }

    /** Extracts real same-origin wiring/component diagram image URLs (excluding `/icons/` folder SVGs). */
    fun extractDiagramImageUrls(html: String, pageUrl: String, maxImages: Int = 40): List<String> {
        val origin = originOf(pageUrl)
        val out = ArrayList<String>(minOf(maxImages, 16))
        val seen = HashSet<String>()
        for (m in IMG_SRC_REGEX.findAll(html)) {
            val rawSrc = decodeHtmlEntities(m.groupValues[1].trim())
            if (rawSrc.isEmpty() || rawSrc.startsWith("data:", true)) continue
            if (rawSrc.startsWith("/icons/", true) || rawSrc.startsWith("icons/", true)) continue
            val abs = resolveUrl(pageUrl, rawSrc)
            if (!isSameOriginAs(abs, origin)) continue
            if (seen.add(abs)) {
                out.add(abs)
                if (out.size >= maxImages) break
            }
        }
        return out
    }

    /** Filters huge Repair & Diagnosis indexes fast without allocating megabytes of UI rows. */
    fun filterRepairEntries(
        entries: List<CharmLinkEntry>,
        query: String,
        limit: Int = 80,
    ): List<CharmLinkEntry> {
        val tokens = query.trim().lowercase(Locale.US).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            // Prioritize key top-level hubs (DTCs, Wiring, Engine, Charging, Brakes, HVAC, Torque)
            val priority = listOf("diagnostic trouble", "dtc", "wiring", "diagram", "electrical", "engine", "starting and charging", "brakes", "torque", "service", "maintenance")
            val pinned = entries.filter { e ->
                val h = "${e.title} ${e.categoryPath}".lowercase(Locale.US)
                priority.any { h.contains(it) }
            }
            return (pinned + entries).distinctBy { it.absoluteUrl }.take(limit)
        }
        return entries.asSequence()
            .filter { e ->
                val hay = "${e.title} ${e.categoryPath}".lowercase(Locale.US)
                tokens.all { hay.contains(it) }
            }
            .take(limit)
            .toList()
    }
}
