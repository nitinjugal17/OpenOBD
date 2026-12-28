package com.example.openobd.domain.opendbc

import java.util.Locale
import kotlin.math.sqrt

data class OpendbcFingerprintMatch(
    val entry: DbcIndexEntry,
    val score: Double,
    val confidencePct: Int,
    val matchedArbIds: Int,
    val uniqueHits: Int,
    val observedArbIds: Int,
    val summary: String,
)

/**
 * Passive CAN-bus arbitration-ID fingerprinter across all bundled/synced `commaai/opendbc` DBCs.
 *
 * Uses inverse-document-frequency (rarity-weighted) overlap over `BO_` message IDs so
 * vehicle-specific IDs distinguish Honda, Toyota, Hyundai/Kia, VW/Skoda, Ford, Nissan, Tesla, etc.
 * Non-vehicle radar/sensor DBCs (e.g., `ESR`, `comma_body`) are excluded from vehicle matching.
 */
object OpendbcFingerprinter {

    private val NON_VEHICLE_PREFIXES = listOf("esr", "radar", "comma_body", "bosch_radar_only", "lux")
    private val GENERIC_DIAG_IDS = setOf(
        0x7DF, 0x7E0, 0x7E1, 0x7E2, 0x7E3, 0x7E4, 0x7E5, 0x7E6, 0x7E7,
        0x7E8, 0x7E9, 0x7EA, 0x7EB, 0x7EC, 0x7ED, 0x7EE, 0x7EF,
        0x18DB33F1, 0x18DAF110, 0x18DAF118,
    )
    private val BO_LINE_REGEX = Regex("""^\s*BO_\s+(\d+)\s+(\S+)""")

    /** Extracts standard (11-bit) or extended (29-bit masked) arbitration IDs from raw DBC text. */
    fun extractArbIdsFromDbcText(dbcText: String): Set<Int> {
        val out = HashSet<Int>(64)
        dbcText.lineSequence().forEach { line ->
            val m = BO_LINE_REGEX.find(line) ?: return@forEach
            val rawLong = m.groupValues[1].toLongOrNull() ?: return@forEach
            val arbId = (rawLong and 0x1FFFFFFFL).toInt()
            if (arbId > 0 && arbId !in GENERIC_DIAG_IDS) {
                out.add(arbId)
            }
        }
        return out
    }

    /** Parses hex arbitration ID strings like `"0x17C"`, `"17C"`, `"18DAF110"` into integers. */
    fun parseHexArbIds(rawIds: Iterable<String>): Set<Int> {
        val out = HashSet<Int>()
        for (raw in rawIds) {
            val clean = raw.trim().uppercase(Locale.US).removePrefix("0X").replace(Regex("[^0-9A-F]"), "")
            val parsed = clean.toLongOrNull(16) ?: continue
            val masked = (parsed and 0x1FFFFFFFL).toInt()
            if (masked > 0 && masked !in GENERIC_DIAG_IDS) out.add(masked)
        }
        return out
    }

    fun isVehicleDbc(entry: DbcIndexEntry): Boolean {
        val n = entry.name.lowercase(Locale.US)
        val mk = entry.make.lowercase(Locale.US)
        if (mk.contains("adas") || mk.contains("radar")) return false
        return NON_VEHICLE_PREFIXES.none { n == it || n.startsWith("${it}_") }
    }

    /**
     * Ranks candidate vehicle DBCs from live/captured CAN arbitration IDs.
     * Optionally boosts entries whose make/title matches [makeHint] (e.g. from VIN/Caruspex).
     */
    fun match(
        observedIds: Set<Int>,
        entries: List<DbcIndexEntry>,
        dbcArbIdMap: Map<String, Set<Int>>,
        makeHint: String = "",
        fuelHintTokens: Set<String> = emptySet(),
        limit: Int = 5,
    ): List<OpendbcFingerprintMatch> {
        val filteredObserved = observedIds.filterNot { it in GENERIC_DIAG_IDS }.toSet()
        if (filteredObserved.isEmpty() || dbcArbIdMap.isEmpty()) return emptyList()

        // Compute inverse-frequency weight for every arbitration ID across all vehicle DBCs
        val vehicleEntries = entries.filter { isVehicleDbc(it) && dbcArbIdMap.containsKey(it.name) }
        val docFreq = HashMap<Int, Int>(2048)
        for (entry in vehicleEntries) {
            val ids = dbcArbIdMap[entry.name] ?: continue
            for (id in ids) {
                docFreq[id] = (docFreq[id] ?: 0) + 1
            }
        }
        val totalDocs = vehicleEntries.size.coerceAtLeast(1).toDouble()
        fun weight(id: Int): Double {
            val df = docFreq[id] ?: 1
            return 1.0 + kotlin.math.ln(totalDocs / df.toDouble())
        }

        val normMake = makeHint.trim().lowercase(Locale.US)
        val matches = mutableListOf<OpendbcFingerprintMatch>()
        for (entry in vehicleEntries) {
            val dbcIds = dbcArbIdMap[entry.name] ?: continue
            if (dbcIds.isEmpty()) continue
            var hits = 0
            var uniqueHits = 0
            var weightedHit = 0.0
            for (id in filteredObserved) {
                if (id in dbcIds) {
                    hits++
                    val df = docFreq[id] ?: 1
                    if (df == 1) uniqueHits++
                    weightedHit += weight(id)
                }
            }
            if (hits == 0) continue
            // Require either >=2 matched IDs or 1 unique ID to prevent single-ID false positives
            if (hits < 2 && uniqueHits == 0) continue

            val observedWeight = filteredObserved.sumOf { weight(it) }.coerceAtLeast(1.0)
            val overlapRatio = (weightedHit / observedWeight).coerceIn(0.0, 1.0)
            val coverageRatio = (hits.toDouble() / dbcIds.size.coerceAtLeast(1).toDouble()).coerceIn(0.0, 1.0)
            val hay = "${entry.make} ${entry.title} ${entry.name}".lowercase(Locale.US)
            val makeBonus = if (normMake.length >= 2 && hay.contains(normMake)) 0.16 else 0.0
            val fuelBonus = if (fuelHintTokens.isNotEmpty() && fuelHintTokens.any { hay.contains(it) }) 0.06 else 0.0
            val uniqueBonus = (uniqueHits * 0.09).coerceAtMost(0.28)
            val score = overlapRatio * 0.65 + sqrt(coverageRatio) * 0.25 + uniqueBonus + makeBonus + fuelBonus
            val confidence = ((score / 1.15) * 100.0).toInt().coerceIn(15, 99)

            val summary = buildString {
                append("$hits/${filteredObserved.size} IDs matched")
                if (uniqueHits > 0) append(" ($uniqueHits unique)")
                if (makeBonus > 0.0) append(" · make match")
            }
            matches.add(
                OpendbcFingerprintMatch(
                    entry = entry,
                    score = score,
                    confidencePct = confidence,
                    matchedArbIds = hits,
                    uniqueHits = uniqueHits,
                    observedArbIds = filteredObserved.size,
                    summary = summary,
                )
            )
        }
        return matches
            .sortedWith(compareByDescending<OpendbcFingerprintMatch> { it.score }.thenByDescending { it.uniqueHits }.thenByDescending { it.matchedArbIds })
            .take(limit)
    }
}
