package com.example.openobd.domain.vpic

import com.example.openobd.domain.bridge.VehicleMakeNormalizer
import com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine
import java.net.URLEncoder

enum class ExternalManualDocType(val label: String, val querySuffix: String) {
    SERVICE_MANUAL("Service Manual", "service repair manual"),
    WIRING_DIAGRAM("Wiring Diagram", "wiring diagram"),
    PINOUT("ECM Pinout", "ECM pinout"),
    DTC_LOOKUP("DTC Guide", ""),
}

data class ExternalManualSearchLink(
    val docType: ExternalManualDocType,
    val label: String,
    val query: String,
    val cardiagnUrl: String,
    val googleSiteFallbackUrl: String,
)

/**
 * Pure-Kotlin builder for **user-initiated browser searches** on `cardiagn.com`
 * (`https://cardiagn.com/#gsc.tab=0&gsc.q=...`) and Google `site:cardiagn.com` fallback.
 *
 * Compliance note: `cardiagn.com` has no public API, protects documents against automated
 * harvesting, and hosts copyrighted OEM workshop manuals. OpenOBD AI never scrapes, mirrors,
 * bundles, or bypasses anti-bot gates — it opens the user's normal visible browser and lets the
 * user import any lawfully saved PDF/TXT directly into the offline PDFBox RAG index.
 */
object ExternalManualSearchBuilder {
    const val CARDIAGN_HOME_URL = "https://cardiagn.com/#gsc.tab=0"

    fun normalizeVehicleQuery(vehicleLabel: String): String {
        val clean = vehicleLabel.trim().takeUnless {
            it.isBlank() ||
                it.equals("Vehicle", ignoreCase = true) ||
                it.equals("Unidentified Vehicle", ignoreCase = true) ||
                it.equals("Undetected Vehicle", ignoreCase = true)
        }.orEmpty()
        if (clean.isEmpty()) return ""
        val year = VehicleMakeNormalizer.extractYear(clean)
        val (rawMake, rawModel) = VehicleMakeNormalizer.splitMakeAndModel(clean)
        val (normMake, normModel) = CollatedVehicleIntelligenceEngine.normalizeQueryMakeAndModel(rawMake, rawModel)
        return listOfNotNull(year?.toString(), normMake, normModel)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .trim()
    }

    fun buildSearchLink(
        vehicleLabel: String,
        docType: ExternalManualDocType,
        dtcCode: String = "",
    ): ExternalManualSearchLink {
        val veh = normalizeVehicleQuery(vehicleLabel)
        val cleanDtc = dtcCode.trim().uppercase(java.util.Locale.US)
        val q = buildList {
            if (veh.isNotBlank()) add(veh)
            if (cleanDtc.isNotBlank() && docType == ExternalManualDocType.DTC_LOOKUP) add(cleanDtc)
            else if (docType.querySuffix.isNotBlank()) add(docType.querySuffix)
        }.joinToString(" ").ifBlank {
            if (cleanDtc.isNotBlank()) cleanDtc else "service repair manual"
        }
        val encHash = URLEncoder.encode(q, "UTF-8").replace("+", "%20")
        val encGoogle = URLEncoder.encode("site:cardiagn.com $q", "UTF-8")
        return ExternalManualSearchLink(
            docType = docType,
            label = if (docType == ExternalManualDocType.DTC_LOOKUP && cleanDtc.isNotBlank()) {
                "DTC $cleanDtc"
            } else {
                docType.label
            },
            query = q,
            cardiagnUrl = "$CARDIAGN_HOME_URL&gsc.q=$encHash",
            googleSiteFallbackUrl = "https://www.google.com/search?q=$encGoogle",
        )
    }

    fun buildQuickLinks(vehicleLabel: String, topDtcCode: String = ""): List<ExternalManualSearchLink> = buildList {
        add(buildSearchLink(vehicleLabel, ExternalManualDocType.SERVICE_MANUAL))
        add(buildSearchLink(vehicleLabel, ExternalManualDocType.WIRING_DIAGRAM))
        add(buildSearchLink(vehicleLabel, ExternalManualDocType.PINOUT))
        if (topDtcCode.isNotBlank()) {
            add(buildSearchLink(vehicleLabel, ExternalManualDocType.DTC_LOOKUP, topDtcCode))
        }
    }
}
