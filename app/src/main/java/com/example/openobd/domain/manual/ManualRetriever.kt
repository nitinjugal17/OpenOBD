package com.example.openobd.domain.manual

import java.util.Locale

/**
 * Deterministic local relevance scorer that retrieves top page-numbered excerpts from
 * uploaded technical manuals, strongly weighting exact DTC codes, torque specs, and OEM terms.
 */
object ManualRetriever {

    private val stopWords = setOf(
        "the", "and", "for", "with", "that", "this", "from", "your", "have", "what",
        "how", "can", "are", "was", "were", "into", "about", "check", "please", "find",
        "issue", "fix", "car", "vehicle", "does", "not", "when", "then", "also", "very",
    )

    private val specBoostTerms = setOf(
        "torque", "nm", "ft-lb", "ftlb", "spec", "specification", "part", "oem",
        "replace", "removal", "install", "procedure", "resistance", "ohm", "volt",
        "clearance", "gap", "fuse", "relay", "pinout", "diagram", "coolant", "psi",
        "o2", "ac", "ev", "at", "mt", "5w", "0w", "10",
    )

    private val shortAutomotiveTerms = setOf(
        "nm", "o2", "ac", "ev", "at", "mt", "v6", "v8", "i4", "hp", "kw", "tx", "rx", "5w", "0w",
    )

    private val dtcRegex = Regex("""\b[PBCU][0-9A-F]{4}\b""", RegexOption.IGNORE_CASE)

    fun extractDtcTokens(input: String): List<String> =
        dtcRegex.findAll(input).map { it.value.uppercase(Locale.US) }.distinct().toList()

    fun retrieve(
        query: String,
        dtcCodes: List<String>,
        anomalyTitles: List<String>,
        chunks: List<ManualChunkItem>,
        maxResults: Int = 5,
    ): List<ManualCitation> {
        if (chunks.isEmpty()) return emptyList()

        val upperDtcs = (dtcCodes + extractDtcTokens(query))
            .map { it.trim().uppercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toSet()
        val tokens = tokenize("$query ${anomalyTitles.joinToString(" ")}")

        val scored = chunks.mapNotNull { chunk ->
            val upperText = chunk.text.uppercase(Locale.US)
            val lowerText = chunk.text.lowercase(Locale.US)
            val chunkWords = tokenize(lowerText)
            var score = 0

            // Strong boost for exact DTC code hits (e.g., P0171, P0300)
            for (dtc in upperDtcs) {
                if (upperText.contains(dtc)) score += 18
            }

            // Token matches: exact word match for 2-char automotive terms (Nm, O2, AC, V6...)
            // to prevent false positives inside unrelated words like "name" or "number".
            for (token in tokens) {
                val matched = if (token.length == 2) {
                    token in chunkWords
                } else {
                    token in chunkWords || lowerText.contains(token)
                }
                if (matched) {
                    score += if (token in specBoostTerms) 4 else 2
                    if (token.length >= 6 && token.any { it.isDigit() }) {
                        // Part numbers or numeric codes
                        score += 5
                    }
                }
            }

            if (score <= 0) return@mapNotNull null
            ManualCitation(
                documentTitle = chunk.documentTitle,
                pageNumber = chunk.pageNumber,
                excerpt = chunk.text.take(620),
                matchScore = score,
            )
        }

        return scored
            .sortedByDescending { it.matchScore }
            .distinctBy { "${it.documentTitle}#${it.pageNumber}#${it.excerpt.take(40)}" }
            .take(maxResults)
    }

    private fun tokenize(input: String): Set<String> {
        return input
            .lowercase(Locale.US)
            .split(Regex("[^a-z0-9-]+"))
            .map { it.trim('-') }
            .filter { token ->
                (token.length >= 3 || token in shortAutomotiveTerms) && token !in stopWords
            }
            .toSet()
    }
}
