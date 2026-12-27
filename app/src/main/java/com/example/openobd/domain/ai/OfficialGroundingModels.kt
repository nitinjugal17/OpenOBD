package com.example.openobd.domain.ai

import com.example.openobd.domain.manual.OfficialWebCitation
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.util.Locale

enum class GroundingVerificationMode(val label: String) {
    DTC("DTC Verification"),
    TECH_SPEC("Technical Spec"),
}

enum class VerificationVerdict(val label: String) {
    VERIFIED_OFFICIAL("Official Portal Verified"),
    WEB_VERIFIED("Web Verified"),
    UNVERIFIED("Needs Manual Check"),
}

data class VerifiedSpecItem(
    val label: String,
    val value: String,
)

data class OfficialVerificationReport(
    val query: String,
    val mode: GroundingVerificationMode,
    val verdict: VerificationVerdict,
    val summary: String,
    val verifiedSpecs: List<VerifiedSpecItem>,
    val tsbsAndRecalls: List<String>,
    val citations: List<OfficialWebCitation>,
    val searchQueriesUsed: List<String>,
    val verifiedAtMs: Long = System.currentTimeMillis(),
) {
    val officialPortalCount: Int
        get() = citations.count { it.isOfficialPortal }

    fun formatShareText(): String = buildString {
        appendLine("OpenOBD AI — Grounded Verification (${mode.label})")
        appendLine("Query: $query")
        appendLine("Status: ${verdict.label} (${officialPortalCount} official / ${citations.size} total source(s))")
        if (summary.isNotBlank()) {
            appendLine()
            appendLine(summary)
        }
        if (verifiedSpecs.isNotEmpty()) {
            appendLine()
            appendLine("Verified Specifications:")
            verifiedSpecs.forEach { appendLine("• ${it.label}: ${it.value}") }
        }
        if (tsbsAndRecalls.isNotEmpty()) {
            appendLine()
            appendLine("TSBs & Recalls:")
            tsbsAndRecalls.forEach { appendLine("• $it") }
        }
        if (citations.isNotEmpty()) {
            appendLine()
            appendLine("Cited Sources:")
            citations.forEach { c ->
                val tag = if (c.isOfficialPortal && c.portalType.isNotBlank()) "[${c.portalType}] " else ""
                appendLine("• $tag${c.title}: ${c.url}")
            }
        }
    }.trimEnd()
}

sealed interface OfficialVerificationState {
    data object Idle : OfficialVerificationState
    data class Loading(val statusText: String) : OfficialVerificationState
    data class Success(val report: OfficialVerificationReport) : OfficialVerificationState
    data class SetupRequired(val title: String, val message: String) : OfficialVerificationState
    data class Error(val message: String) : OfficialVerificationState
}

data class PortalClassification(
    val domain: String,
    val isOfficialPortal: Boolean,
    val portalType: String,
)

/**
 * Classifies grounded web URLs so official OEM portals, government recall/safety databases,
 * and automotive standards bodies are clearly highlighted and sorted first.
 */
object OfficialPortalClassifier {

    private val governmentSuffixes = listOf(
        ".gov",
        ".gov.uk",
        ".gc.ca",
        ".gov.au",
        ".europa.eu",
    )

    private val governmentDomains = listOf(
        "nhtsa.gov",
        "epa.gov",
        "fueleconomy.gov",
        "safercar.gov",
        "check-mot.service.gov.uk",
        "tc.canada.ca",
        "vicroads.vic.gov.au",
        "kba.de",
    )

    private val standardsDomains = listOf(
        "sae.org",
        "iso.org",
        "astm.org",
        "carb.ca.gov",
        "ww2.arb.ca.gov",
        "alldata.com",
        "mitchell1.com",
        "identifix.com",
        "oemdtc.com",
        "tsbsearch.com",
        "repairpal.com",
    )

    private val oemPortalDomains = listOf(
        "toyota.com",
        "techinfo.toyota.com",
        "lexus.com",
        "honda.com",
        "techinfo.honda.com",
        "acura.com",
        "ford.com",
        "motorcraftservice.com",
        "lincoln.com",
        "gm.com",
        "acdelcotds.com",
        "chevrolet.com",
        "gmc.com",
        "cadillac.com",
        "buick.com",
        "vw.com",
        "volkswagen.com",
        "erwin.volkswagen.de",
        "erwin.audi.com",
        "audi.com",
        "audiusa.com",
        "bmw.com",
        "bmwusa.com",
        "bmwtechinfo.com",
        "miniusa.com",
        "mercedes-benz.com",
        "mbusa.com",
        "startekinfo.com",
        "subaru.com",
        "techinfo.subaru.com",
        "mazda.com",
        "mazdausa.com",
        "mazdaserviceinfo.com",
        "hyundai.com",
        "hyundaitechinfo.com",
        "kia.com",
        "kiatechinfo.com",
        "genesis.com",
        "nissan.com",
        "nissanusa.com",
        "nissan-techinfo.com",
        "infinitiusa.com",
        "stellantis.com",
        "techauthority.com",
        "mopar.com",
        "jeep.com",
        "dodge.com",
        "ramtrucks.com",
        "chrysler.com",
        "porsche.com",
        "volvocars.com",
        "tesla.com",
        "service.tesla.com",
        "rivian.com",
        "jlr.com",
        "topix.jaguar.jlrext.com",
        "mitsubishitechinfo.com",
        "suzuki.com",
        "globalsuzuki.com",
        "marutisuzuki.com",
        "tatamotors.com",
        "mahindra.com",
        "mgmotor.co.in",
        "skoda-auto.com",
        "renault.com",
        "morth.nic.in",
        "vahan.parivahan.gov.in",
        "isuzu.com",
        "bosch.com",
        "boschaftermarket.com",
        "denso.com",
        "densoautoparts.com",
        "ngk.com",
        "ngkntk.com",
        "delphi.com",
        "continental.com",
        "mahle.com",
        "zf.com",
        "valeo.com",
        "acdelco.com",
    )

    fun extractHost(url: String, fallbackTitle: String = ""): String {
        val fromUrl = runCatching {
            URI(url.trim()).host?.lowercase(Locale.US)?.removePrefix("www.")
        }.getOrNull().orEmpty()
        // Gemini grounding sometimes wraps links via vertexaisearch.cloud.google.com redirect URLs
        // while placing the true publisher domain in the `title` field.
        val fromTitle = fallbackTitle.trim().lowercase(Locale.US).removePrefix("www.")
        val looksLikeDomain = fromTitle.contains('.') && !fromTitle.contains(' ') && fromTitle.length <= 80
        return if (fromUrl.contains("vertexaisearch.cloud.google.com") && looksLikeDomain) {
            fromTitle
        } else {
            fromUrl.ifBlank { if (looksLikeDomain) fromTitle else "" }
        }
    }

    fun classify(url: String, title: String = ""): PortalClassification {
        val host = extractHost(url, title)
        if (host.isBlank()) {
            return PortalClassification(domain = "", isOfficialPortal = false, portalType = "")
        }

        if (governmentDomains.any { host == it || host.endsWith(".$it") } ||
            governmentSuffixes.any { host.endsWith(it) }
        ) {
            return PortalClassification(domain = host, isOfficialPortal = true, portalType = "GOV / SAFETY")
        }

        if (oemPortalDomains.any { host == it || host.endsWith(".$it") }) {
            return PortalClassification(domain = host, isOfficialPortal = true, portalType = "OFFICIAL OEM")
        }

        if (standardsDomains.any { host == it || host.endsWith(".$it") }) {
            return PortalClassification(domain = host, isOfficialPortal = true, portalType = "STANDARDS / TSB")
        }

        return PortalClassification(domain = host, isOfficialPortal = false, portalType = "WEB")
    }
}

/**
 * Parses Gemini `groundingMetadata` (`groundingChunks`, `groundingSupports`, `webSearchQueries`)
 * and structured plain-text verification reports returned alongside Google Search grounding.
 * Note: Gemini REST forbids `responseMimeType = application/json` when `google_search` is enabled,
 * so structured section labels are parsed safely here.
 */
object GeminiGroundingParser {

    fun parseCitations(candidate: JsonObject?, maxCitations: Int = 10): List<OfficialWebCitation> {
        val metadata = candidate?.get("groundingMetadata")?.jsonObject ?: return emptyList()
        val groundingChunks = metadata["groundingChunks"]?.jsonArray ?: return emptyList()

        // Map chunkIndex -> concise grounded text snippet from groundingSupports
        val snippetByChunk = mutableMapOf<Int, String>()
        metadata["groundingSupports"]?.jsonArray?.forEach { supportEl ->
            val support = runCatching { supportEl.jsonObject }.getOrNull() ?: return@forEach
            val segmentText = support["segment"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                ?.take(180)
                .orEmpty()
            if (segmentText.isBlank()) return@forEach
            support["groundingChunkIndices"]?.jsonArray?.forEach { idxEl ->
                val idx = idxEl.jsonPrimitive.contentOrNull?.toIntOrNull() ?: return@forEach
                snippetByChunk.putIfAbsent(idx, segmentText)
            }
        }

        val parsed = groundingChunks.mapIndexedNotNull { index, element ->
            val web = runCatching { element.jsonObject["web"]?.jsonObject }.getOrNull() ?: return@mapIndexedNotNull null
            val uri = web["uri"]?.jsonPrimitive?.contentOrNull
                ?.trim()
                ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                ?: return@mapIndexedNotNull null
            val rawTitle = web["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val title = rawTitle.ifBlank { uri }
            val classification = OfficialPortalClassifier.classify(uri, rawTitle)
            OfficialWebCitation(
                title = title,
                url = uri,
                domain = classification.domain,
                isOfficialPortal = classification.isOfficialPortal,
                portalType = classification.portalType,
                snippet = snippetByChunk[index].orEmpty(),
            )
        }

        return parsed
            .distinctBy { it.url }
            .sortedByDescending { it.isOfficialPortal }
            .take(maxCitations)
    }

    fun parseWebSearchQueries(candidate: JsonObject?): List<String> {
        val queries = candidate
            ?.get("groundingMetadata")?.jsonObject
            ?.get("webSearchQueries")?.jsonArray
            ?: return emptyList()
        return queries.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(6)
    }

    fun buildVerificationSystemInstruction(mode: GroundingVerificationMode): String {
        val focus = when (mode) {
            GroundingVerificationMode.DTC ->
                "verify diagnostic trouble codes (DTCs) against official automaker service portals, NHTSA recalls/TSBs, EPA/SAE J2012 definitions, and manufacturer-specific revisions."
            GroundingVerificationMode.TECH_SPEC ->
                "verify automotive technical specifications (torque values, fluid types/capacities, spark plug gaps, OEM part numbers, resistance/voltage specs, and service intervals) against official automaker service portals and tier-1 OEM supplier catalogs."
        }
        return """
You are a senior automotive technical reference verifier. Use Google Search grounding to $focus

Prioritize authoritative domains first: official automaker portals (e.g., techinfo.toyota.com, motorcraftservice.com, acdelcotds.com, techinfo.honda.com, bmwtechinfo.com, erwin.volkswagen.de, techinfo.subaru.com, techauthority.com, nissan-techinfo.com), government safety databases (nhtsa.gov, epa.gov, fueleconomy.gov), SAE/ISO standards, and OEM suppliers (Bosch, Denso, NGK).

Format your response strictly with these plain-text section headings (no markdown tables, no extra preamble):
VERDICT: [OFFICIAL | WEB | UNVERIFIED]
SUMMARY: 2-3 clear sentences confirming or clarifying the exact DTC definition or spec, noting vehicle/engine applicability and any discrepancies.
SPECS:
- Label: Value
(Include up to 6 key verified numbers, OEM part numbers, definitions, or torque/fluid/voltage specs.)
TSBS:
- Relevant recall, TSB, or service bulletin summary (or "- None found for this query" if none).

Never fabricate URLs, TSB numbers, or torque specs. If an official portal figure is paywalled or varies by engine trim, say so explicitly.
""".trimIndent()
    }

    fun buildVerificationPrompt(
        query: String,
        mode: GroundingVerificationMode,
        vehicleLabel: String,
        extraContext: String = "",
    ): String = buildString {
        appendLine("Verification Mode: ${mode.label}")
        appendLine("Target Query: $query")
        if (vehicleLabel.isNotBlank() && vehicleLabel != "Vehicle not set") {
            appendLine("Vehicle: $vehicleLabel")
        }
        if (extraContext.isNotBlank()) {
            appendLine("Local / OBD Context: $extraContext")
        }
        append("Search official manufacturer portals, NHTSA/EPA databases, and SAE standards to verify this and cite your grounded sources.")
    }

    fun parseReport(
        responseText: String,
        query: String,
        mode: GroundingVerificationMode,
        citations: List<OfficialWebCitation>,
        searchQueriesUsed: List<String>,
    ): OfficialVerificationReport {
        val lines = responseText.lines().map { it.trim() }
        var verdictLine = ""
        val summaryLines = mutableListOf<String>()
        val specItems = mutableListOf<VerifiedSpecItem>()
        val tsbItems = mutableListOf<String>()

        var section = ""
        for (raw in lines) {
            if (raw.isBlank()) continue
            val clean = raw.removePrefix("**").removeSuffix("**").trim()
            val upper = clean.uppercase(Locale.US)
            when {
                upper.startsWith("VERDICT:") -> {
                    verdictLine = clean.substringAfter(":").trim().uppercase(Locale.US)
                    section = "VERDICT"
                }
                upper.startsWith("SUMMARY:") -> {
                    val rest = clean.substringAfter(":").trim()
                    if (rest.isNotBlank()) summaryLines.add(rest)
                    section = "SUMMARY"
                }
                upper.startsWith("SPECS:") || upper.startsWith("SPECIFICATIONS:") || upper.startsWith("VERIFIED SPECS:") -> {
                    section = "SPECS"
                }
                upper.startsWith("TSBS:") || upper.startsWith("TSB:") || upper.startsWith("RECALLS:") || upper.startsWith("TSBS & RECALLS:") -> {
                    section = "TSBS"
                }
                else -> {
                    val bullet = clean.replace(Regex("^([-•*]|\\d+[.)])\\s*"), "").trim()
                    when (section) {
                        "SUMMARY" -> summaryLines.add(clean)
                        "SPECS" -> {
                            val colonIdx = bullet.indexOf(':')
                            if (colonIdx in 1..48) {
                                specItems.add(
                                    VerifiedSpecItem(
                                        label = bullet.substring(0, colonIdx).trim().removeSurrounding("**"),
                                        value = bullet.substring(colonIdx + 1).trim(),
                                    )
                                )
                            } else if (bullet.isNotBlank()) {
                                specItems.add(VerifiedSpecItem(label = "Spec", value = bullet))
                            }
                        }
                        "TSBS" -> {
                            if (bullet.isNotBlank()) tsbItems.add(bullet)
                        }
                        else -> if (summaryLines.size < 3) summaryLines.add(clean)
                    }
                }
            }
        }

        val hasOfficialCitation = citations.any { it.isOfficialPortal }
        val verdict = when {
            verdictLine.contains("OFFICIAL") && hasOfficialCitation -> VerificationVerdict.VERIFIED_OFFICIAL
            hasOfficialCitation -> VerificationVerdict.VERIFIED_OFFICIAL
            verdictLine.contains("UNVERIFIED") || citations.isEmpty() -> VerificationVerdict.UNVERIFIED
            else -> VerificationVerdict.WEB_VERIFIED
        }

        val summary = summaryLines.joinToString(" ").trim()
            .ifBlank { responseText.trim().take(480) }

        return OfficialVerificationReport(
            query = query,
            mode = mode,
            verdict = verdict,
            summary = summary,
            verifiedSpecs = specItems.take(8),
            tsbsAndRecalls = tsbItems.take(6),
            citations = citations,
            searchQueriesUsed = searchQueriesUsed,
        )
    }
}
