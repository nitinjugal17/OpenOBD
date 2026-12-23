package com.example.openobd.domain.manual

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
    )

    fun retrieve(
        query: String,
        dtcCodes: List<String>,
        anomalyTitles: List<String>,
        chunks: List<ManualChunkItem>,
        maxResults: Int = 5,
    ): List<ManualCitation> {
        if (chunks.isEmpty()) return emptyList()

        val upperDtcs = dtcCodes.map { it.trim().uppercase() }.filter { it.isNotEmpty() }.toSet()
        val tokens = tokenize("$query ${anomalyTitles.joinToString(" ")}")

        val scored = chunks.mapNotNull { chunk ->
            val upperText = chunk.text.uppercase()
            val lowerText = chunk.text.lowercase()
            var score = 0

            // Strong boost for exact DTC code hits (e.g., P0171, P0300)
            for (dtc in upperDtcs) {
                if (upperText.contains(dtc)) score += 18
            }

            // Token matches with spec boosts
            for (token in tokens) {
                if (lowerText.contains(token)) {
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
            .lowercase()
            .split(Regex("[^a-z0-9-]+"))
            .map { it.trim('-') }
            .filter { it.length >= 3 && it !in stopWords }
            .toSet()
    }
}
