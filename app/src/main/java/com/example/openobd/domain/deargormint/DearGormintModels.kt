package com.example.openobd.domain.deargormint

import com.example.openobd.domain.toll.RecordedMotionEvent
import com.example.openobd.domain.toll.RoadEventSeverity
import com.example.openobd.domain.toll.RoadEventType
import kotlinx.serialization.Serializable
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Pure Kotlin domain models & engines for the Dear Gormint ("Bump Bill") integration,
 * inspired by Pankaj Tanwar (@the2ndfloorguy, github.com/Pankajtanwarbanna/dear-gormint)
 * and compatible with the open-source MIT authority directory & API.md v1 contract from
 * aieduservices/dear-gormint-web (https://deargormint.com).
 *
 * Satire with a purpose: NOT affiliated with any government body. Amounts are humorous estimates.
 */
object DearGormintRates {
    const val MINOR_RS = 10
    const val MAJOR_RS = 50
    const val SEVERE_RS = 200
    const val BAD_STRETCH_SURCHARGE_RS = 250

    const val WEBSITE_URL = "https://deargormint.com"
    const val LIVE_MAP_URL = "https://deargormint.com/map"
    const val CITIZEN_FEED_URL = "https://deargormint.com/feed"
    const val ORIGINAL_GITHUB_URL = "https://github.com/Pankajtanwarbanna/dear-gormint"
    const val ORIGINAL_X_URL = "https://x.com/the2ndfloorguy"
    const val ANDROID_GITHUB_URL = "https://github.com/aieduservices/dear-gormint-android"
    const val WEB_GITHUB_URL = "https://github.com/aieduservices/dear-gormint-web"
}

enum class JoltSeverity(val label: String, val rateRs: Int) {
    MINOR("Minor", DearGormintRates.MINOR_RS),
    MAJOR("Major", DearGormintRates.MAJOR_RS),
    SEVERE("Severe", DearGormintRates.SEVERE_RS),
}

enum class IndianRoadType(val code: String, val label: String) {
    NH("NH", "National Highway / Expressway"),
    SH("SH", "State Highway"),
    MDR("MDR", "Major District Road"),
    URBAN("URBAN", "City / Municipal Road"),
    RURAL("RURAL", "Rural / Village Road"),
    UNKNOWN("UNKNOWN", "Unclassified Road"),
}

enum class PotholeMapStatus(val label: String) {
    ACTIVE("Active (<7d)"),
    STALE("Stale (7d+ · verify)"),
    FIXED("Verified Fixed"),
    CONFIRMED("Confirmed There"),
}

@Serializable
data class RoadAuthorityOffice(
    val name: String,
    val level: String = "central",
    val toEmails: List<String> = emptyList(),
    val ccEmails: List<String> = emptyList(),
    val portalUrl: String = "",
    val phone: String = "",
    val twitter: String = "",
    val sourceUrl: String = "",
)

data class ResolvedRoadAuthority(
    val roadType: IndianRoadType,
    val roadRefOrName: String,
    val placeLabel: String,
    val office: RoadAuthorityOffice,
    val defaultMoRth: RoadAuthorityOffice,
    val legalBasis: String,
    val allToEmails: List<String>,
    val allCcEmails: List<String>,
    val source: String = "deargormint-authorities-json (offline)",
)

@Serializable
data class ManualPotholeMark(
    val id: String,
    val timestampMs: Long,
    val lat: Double,
    val lon: Double,
    val roadName: String = "",
    val note: String = "",
    val photoPath: String? = null,
    val severity: JoltSeverity = JoltSeverity.MAJOR,
    val uploaded: Boolean = false,
)

@Serializable
data class DearGormintJoltSpot(
    val timestampMs: Long,
    val lat: Double?,
    val lon: Double?,
    val severity: JoltSeverity,
    val peakG: Float,
    val speedKmh: Double,
    val roadName: String = "",
    val note: String = "",
    val isManualMark: Boolean = false,
    val photoPath: String? = null,
)

@Serializable
data class DearGormintInvoice(
    val reportId: String,
    val createdAtMs: Long,
    val distanceKm: Double,
    val roadName: String,
    val areaLabel: String,
    val authorityName: String,
    val authorityLevel: String,
    val roadTypeCode: String,
    val toEmails: List<String> = emptyList(),
    val ccEmails: List<String> = emptyList(),
    val legalBasis: String = "",
    val minorCount: Int,
    val majorCount: Int,
    val severeCount: Int,
    val manualMarkCount: Int = 0,
    val minorSubtotalRs: Int,
    val majorSubtotalRs: Int,
    val severeSubtotalRs: Int,
    val badStretchSurchargeRs: Int,
    val totalBillRs: Int,
    val tollCorridorSummary: String = "",
    val worstSpots: List<DearGormintJoltSpot> = emptyList(),
)

@Serializable
data class DearGormintPotholePin(
    val id: String,
    val lat: Double,
    val lon: Double,
    val count: Int,
    val maxSeverity: JoltSeverity,
    val lastSeenMs: Long,
    val status: PotholeMapStatus,
    val road: String = "",
    val authority: String = "",
    val photoCount: Int = 0,
)

@Serializable
data class DearGormintStats(
    val jolts: Long = 0L,
    val potholes: Long = 0L,
    val devices: Long = 0L,
    val photos: Long = 0L,
    val rides: Long = 0L,
    val updatedAtMs: Long = 0L,
)

@Serializable
data class DearGormintConfig(
    val anonymousSharingEnabled: Boolean = false, // Privacy-first explicit opt-in
    val apiBaseUrl: String = "", // Optional API.md v1 server base URL (empty = local + deargormint.com/map handoff)
    val deviceId: String = "",
)

data class DearGormintUiState(
    val config: DearGormintConfig = DearGormintConfig(),
    val currentInvoice: DearGormintInvoice? = null,
    val currentAuthority: ResolvedRoadAuthority? = null,
    val rideSpots: List<DearGormintJoltSpot> = emptyList(),
    val manualMarks: List<ManualPotholeMark> = emptyList(),
    val savedInvoices: List<DearGormintInvoice> = emptyList(),
    val allTimeBillRs: Long = 0L,
    val allTimeJolts: Long = 0L,
    val remotePotholes: List<DearGormintPotholePin> = emptyList(),
    val remoteStats: DearGormintStats? = null,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val directoryVersion: String = "",
)

/** Computes Pankaj Tanwar's satirical Dear Gormint itemized "bump bill". */
object DearGormintBillingEngine {

    fun mapSeverity(severity: RoadEventSeverity): JoltSeverity = when (severity) {
        RoadEventSeverity.MILD -> JoltSeverity.MINOR
        RoadEventSeverity.MODERATE -> JoltSeverity.MAJOR
        RoadEventSeverity.SEVERE -> JoltSeverity.SEVERE
    }

    fun generateReportId(timestampMs: Long): String {
        val sdf = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Kolkata") }
        val day = sdf.format(Date(timestampMs))
        val suffix = (abs(timestampMs) % 10_000L).toString().padStart(4, '0')
        return "DG-$day-$suffix"
    }

    fun buildSpots(
        motionEvents: List<RecordedMotionEvent>,
        manualMarks: List<ManualPotholeMark>,
    ): List<DearGormintJoltSpot> {
        val bumpSpots = motionEvents
            .filter { it.type == RoadEventType.BUMP }
            .map { ev ->
                DearGormintJoltSpot(
                    timestampMs = ev.timestampMs,
                    lat = ev.lat,
                    lon = ev.lon,
                    severity = mapSeverity(ev.severity),
                    peakG = ev.peakG,
                    speedKmh = ev.speedKmh,
                    roadName = ev.roadName,
                    note = ev.note,
                    isManualMark = false,
                )
            }
        val markSpots = manualMarks.map { m ->
            DearGormintJoltSpot(
                timestampMs = m.timestampMs,
                lat = m.lat,
                lon = m.lon,
                severity = m.severity,
                peakG = when (m.severity) {
                    JoltSeverity.SEVERE -> 1.1f
                    JoltSeverity.MAJOR -> 0.8f
                    JoltSeverity.MINOR -> 0.45f
                },
                speedKmh = 0.0,
                roadName = m.roadName,
                note = m.note.ifBlank { "Manually marked pothole" },
                isManualMark = true,
                photoPath = m.photoPath,
            )
        }
        return (bumpSpots + markSpots).sortedBy { it.timestampMs }
    }

    fun computeInvoice(
        spots: List<DearGormintJoltSpot>,
        distanceKm: Double,
        roadName: String,
        areaLabel: String,
        authority: ResolvedRoadAuthority,
        createdAtMs: Long = System.currentTimeMillis(),
        reportId: String = generateReportId(createdAtMs),
    ): DearGormintInvoice {
        var minor = 0
        var major = 0
        var severe = 0
        var manual = 0
        for (s in spots) {
            if (s.isManualMark) manual++
            when (s.severity) {
                JoltSeverity.MINOR -> minor++
                JoltSeverity.MAJOR -> major++
                JoltSeverity.SEVERE -> severe++
            }
        }
        val minorSub = minor * DearGormintRates.MINOR_RS
        val majorSub = major * DearGormintRates.MAJOR_RS
        val severeSub = severe * DearGormintRates.SEVERE_RS
        val surcharge = if (major > 0 || severe > 0) DearGormintRates.BAD_STRETCH_SURCHARGE_RS else 0
        val total = minorSub + majorSub + severeSub + surcharge

        val worst = spots
            .sortedWith(compareByDescending<DearGormintJoltSpot> { it.severity.ordinal }.thenByDescending { it.peakG })
            .take(10)

        return DearGormintInvoice(
            reportId = reportId,
            createdAtMs = createdAtMs,
            distanceKm = distanceKm.coerceAtLeast(0.0),
            roadName = roadName.ifBlank { authority.roadRefOrName },
            areaLabel = areaLabel.ifBlank { authority.placeLabel },
            authorityName = authority.office.name,
            authorityLevel = authority.office.level,
            roadTypeCode = authority.roadType.code,
            toEmails = authority.allToEmails,
            ccEmails = authority.allCcEmails,
            legalBasis = authority.legalBasis,
            minorCount = minor,
            majorCount = major,
            severeCount = severe,
            manualMarkCount = manual,
            minorSubtotalRs = minorSub,
            majorSubtotalRs = majorSub,
            severeSubtotalRs = severeSub,
            badStretchSurchargeRs = surcharge,
            totalBillRs = total,
            worstSpots = worst,
        )
    }

    /** Formats a CSV of all detected jolts & marked potholes for attaching to office emails or sharing. */
    fun formatJoltsCsv(invoice: DearGormintInvoice, spots: List<DearGormintJoltSpot>): String {
        val sb = StringBuilder()
        sb.appendLine("report_id,timestamp_iso,severity,rate_rs,peak_g,speed_kmh,lat,lon,manual_mark,road_name,note,google_maps_url")
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        for (s in spots) {
            val mapsUrl = if (s.lat != null && s.lon != null) {
                String.format(Locale.US, "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f", s.lat, s.lon)
            } else ""
            sb.append(csv(invoice.reportId)).append(',')
            sb.append(csv(sdf.format(Date(s.timestampMs)))).append(',')
            sb.append(s.severity.name).append(',')
            sb.append(s.severity.rateRs).append(',')
            sb.append(String.format(Locale.US, "%.3f", s.peakG)).append(',')
            sb.append(String.format(Locale.US, "%.1f", s.speedKmh)).append(',')
            sb.append(s.lat?.let { String.format(Locale.US, "%.6f", it) }.orEmpty()).append(',')
            sb.append(s.lon?.let { String.format(Locale.US, "%.6f", it) }.orEmpty()).append(',')
            sb.append(s.isManualMark).append(',')
            sb.append(csv(s.roadName)).append(',')
            sb.append(csv(s.note)).append(',')
            sb.appendLine(csv(mapsUrl))
        }
        return sb.toString()
    }

    private fun csv(raw: String): String =
        if (raw.any { it == ',' || it == '"' || it == '\n' }) "\"${raw.replace("\"", "\"\"")}\"" else raw
}

/**
 * Pure Kotlin parser & offline resolver for the MIT-licensed `authorities.json` directory
 * from `aieduservices/dear-gormint-web` (MoRTH, NHAI, NHIDCL, 36 State PWDs, 34 City Corporations).
 */
class IndianRoadAuthorityResolver(rawJson: String) {
    val version: String
    val defaultMoRth: RoadAuthorityOffice
    val nhai: RoadAuthorityOffice
    val legalTexts: Map<String, String>
    val statePwds: Map<String, RoadAuthorityOffice>
    val cities: List<CityEntry>

    data class CityEntry(
        val key: String,
        val state: String,
        val matchTokens: List<String>,
        val office: RoadAuthorityOffice,
    )

    init {
        val root = JSONObject(rawJson)
        version = root.optString("version", "unknown")
        defaultMoRth = parseOffice(root.optJSONObject("default"), "Ministry of Road Transport and Highways (MoRTH)", "central")
        val national = root.optJSONObject("national")
        nhai = parseOffice(national?.optJSONObject("NHAI"), "National Highways Authority of India (NHAI)", "central")

        val legalObj = root.optJSONObject("legal")
        val leg = mutableMapOf<String, String>()
        legalObj?.keys()?.forEach { k -> leg[k.uppercase(Locale.US)] = legalObj.optString(k) }
        legalTexts = leg

        val statesObj = root.optJSONObject("states")
        val stMap = mutableMapOf<String, RoadAuthorityOffice>()
        statesObj?.keys()?.forEach { stateName ->
            val stObj = statesObj.optJSONObject(stateName)
            val pwdObj = stObj?.optJSONObject("pwd")
            if (pwdObj != null) {
                stMap[stateName.lowercase(Locale.US)] = parseOffice(pwdObj, "$stateName PWD", "state")
            }
        }
        statePwds = stMap

        val citiesObj = root.optJSONObject("cities")
        val cityList = mutableListOf<CityEntry>()
        citiesObj?.keys()?.forEach { cityKey ->
            val cObj = citiesObj.optJSONObject(cityKey) ?: return@forEach
            val arr = cObj.optJSONArray("match")
            val tokens = buildList {
                add(cityKey.lowercase(Locale.US))
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        arr.optString(i).trim().lowercase(Locale.US).takeIf { it.isNotEmpty() }?.let { add(it) }
                    }
                }
            }.distinct()
            cityList.add(
                CityEntry(
                    key = cityKey,
                    state = cObj.optString("state"),
                    matchTokens = tokens,
                    office = parseOffice(cObj, "$cityKey Municipal Corporation", "local"),
                ),
            )
        }
        cities = cityList
    }

    fun classifyRoadType(roadName: String, highwayClass: String, cityMatched: Boolean): IndianRoadType {
        val upper = roadName.uppercase(Locale.US)
        val hw = highwayClass.lowercase(Locale.US)
        return when {
            hw == "motorway" || hw == "motorway_link" || hw == "trunk" || hw == "trunk_link" ||
                Regex("""\b(NH|NE)\s*-?\s*\d+""").containsMatchIn(upper) ||
                upper.contains("NATIONAL HIGHWAY") || upper.contains("EXPRESSWAY") -> IndianRoadType.NH
            Regex("""\bSH\s*-?\s*\d+""").containsMatchIn(upper) ||
                upper.contains("STATE HIGHWAY") -> IndianRoadType.SH
            upper.contains("MDR") || upper.contains("DISTRICT ROAD") -> IndianRoadType.MDR
            cityMatched || hw in setOf("residential", "living_street", "tertiary", "secondary") -> {
                if (cityMatched) IndianRoadType.URBAN else IndianRoadType.RURAL
            }
            hw == "unclassified" -> IndianRoadType.RURAL
            else -> IndianRoadType.UNKNOWN
        }
    }

    fun resolve(roadName: String, highwayClass: String, areaLabel: String, regionLabel: String): ResolvedRoadAuthority {
        val placeCombined = "$areaLabel $regionLabel".lowercase(Locale.US)
        val matchedCity = cities.firstOrNull { entry ->
            entry.matchTokens.any { tok -> tok.length >= 3 && placeCombined.contains(tok) }
        }
        val matchedStatePwd = statePwds.entries.firstOrNull { (stateLower, _) ->
            placeCombined.contains(stateLower) ||
                (matchedCity != null && matchedCity.state.equals(stateLower, ignoreCase = true))
        }?.value

        val roadType = classifyRoadType(roadName, highwayClass, matchedCity != null)
        val primaryOffice = when (roadType) {
            IndianRoadType.NH -> nhai
            IndianRoadType.SH, IndianRoadType.MDR -> matchedStatePwd ?: defaultMoRth
            IndianRoadType.URBAN -> matchedCity?.office ?: matchedStatePwd ?: defaultMoRth
            IndianRoadType.RURAL -> matchedStatePwd ?: defaultMoRth
            IndianRoadType.UNKNOWN -> matchedCity?.office ?: matchedStatePwd ?: defaultMoRth
        }

        val toList = primaryOffice.toEmails.ifEmpty { defaultMoRth.toEmails }.distinct()
        val ccList = (primaryOffice.ccEmails + defaultMoRth.ccEmails + defaultMoRth.toEmails)
            .filter { it !in toList }
            .distinct()
        val legal = legalTexts[roadType.code]
            ?: legalTexts["UNKNOWN"]
            ?: "Citizens may escalate road-safety hazards and pothole damage to the responsible highway/municipal authority and the Ministry of Road Transport and Highways (MoRTH)."

        return ResolvedRoadAuthority(
            roadType = roadType,
            roadRefOrName = roadName.ifBlank { roadType.label },
            placeLabel = listOfNotNull(areaLabel.takeIf { it.isNotBlank() }, regionLabel.takeIf { it.isNotBlank() }).joinToString(" · "),
            office = primaryOffice,
            defaultMoRth = defaultMoRth,
            legalBasis = legal,
            allToEmails = toList,
            allCcEmails = ccList,
        )
    }

    private fun parseOffice(obj: JSONObject?, fallbackName: String, fallbackLevel: String): RoadAuthorityOffice {
        if (obj == null) return RoadAuthorityOffice(name = fallbackName, level = fallbackLevel)
        fun arrToList(key: String): List<String> {
            val a = obj.optJSONArray(key) ?: return emptyList()
            return buildList {
                for (i in 0 until a.length()) {
                    a.optString(i).trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                }
            }
        }
        return RoadAuthorityOffice(
            name = obj.optString("name").ifBlank { fallbackName },
            level = obj.optString("level").ifBlank { fallbackLevel },
            toEmails = arrToList("to"),
            ccEmails = arrToList("cc"),
            portalUrl = obj.optString("portal"),
            phone = obj.optString("phone"),
            twitter = obj.optString("twitter"),
            sourceUrl = obj.optString("source"),
        )
    }
}

/** Formats the "Dear Respected Government" satirical pothole bill email draft. */
object DearGormintEmailComposer {
    fun buildSubject(invoice: DearGormintInvoice): String =
        "Dear Respected Government — Pothole Bump Bill #${invoice.reportId} (Rs ${invoice.totalBillRs})"

    fun buildBody(invoice: DearGormintInvoice): String = buildString {
        appendLine("Dear Respected Government (${invoice.authorityName}),")
        appendLine()
        val areaPart = if (invoice.areaLabel.isNotBlank()) " (${invoice.areaLabel})" else ""
        appendLine("Thank you for the unforgettable road experience on ${invoice.roadName.ifBlank { "this stretch" }}$areaPart.")
        if (invoice.tollCorridorSummary.isNotBlank()) {
            appendLine("Toll corridor / gates on route: ${invoice.tollCorridorSummary}")
        }
        appendLine("Please find below my satirical \"Bump Bill\" logged via phone sensors on a ${String.format(Locale.US, "%.2f", invoice.distanceKm)} km trip:")
        appendLine()
        appendLine("ITEMISED INVOICE — Report ID: ${invoice.reportId}")
        appendLine("• Minor impacts (${invoice.minorCount} × Rs ${DearGormintRates.MINOR_RS}): Rs ${invoice.minorSubtotalRs}")
        appendLine("• Major impacts (${invoice.majorCount} × Rs ${DearGormintRates.MAJOR_RS}): Rs ${invoice.majorSubtotalRs}")
        appendLine("• Severe impacts (${invoice.severeCount} × Rs ${DearGormintRates.SEVERE_RS}): Rs ${invoice.severeSubtotalRs}")
        if (invoice.badStretchSurchargeRs > 0) {
            appendLine("• Bad-stretch surcharge: Rs ${invoice.badStretchSurchargeRs}")
        }
        appendLine("TOTAL (Humorous Estimate): Rs ${invoice.totalBillRs}")
        appendLine()
        if (invoice.worstSpots.isNotEmpty()) {
            appendLine("WORST SPOTS (with Google Maps links):")
            invoice.worstSpots.take(8).forEachIndexed { idx, s ->
                val loc = if (s.lat != null && s.lon != null) {
                    String.format(Locale.US, "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f", s.lat, s.lon)
                } else "GPS unavailable"
                appendLine("${idx + 1}. [${s.severity.label}] ${s.note} — $loc")
            }
            appendLine()
        }
        if (invoice.legalBasis.isNotBlank()) {
            appendLine("LEGAL BASIS / MAINTENANCE RESPONSIBILITY:")
            appendLine(invoice.legalBasis)
            appendLine()
        }
        appendLine("India's live pothole map: ${DearGormintRates.LIVE_MAP_URL}")
        appendLine()
        appendLine("DISCLAIMER: Satire with a purpose — not affiliated with any government body. Amounts are humorous estimates, not legal claims. Phone sensors detect road impacts; visual verification confirms potholes.")
        appendLine("Inspired by Pankaj Tanwar's \"Dear Gormint\" (${DearGormintRates.ORIGINAL_GITHUB_URL}).")
    }
}

/**
 * Pure Kotlin enricher attaching Dear Gormint's offline MIT road authority directory
 * (NHAI / State PWD / City Corp, helpline e.g. 1033, portal, MoRTH CC, legal citation)
 * to every toll gate along a live route.
 */
object DearGormintTollEnricher {
    fun enrichTollGates(
        gates: List<com.example.openobd.domain.toll.RouteTollGateDetail>,
        resolver: IndianRoadAuthorityResolver,
        fallbackHighwayClass: String,
        fallbackArea: String,
        fallbackRegion: String,
    ): List<com.example.openobd.domain.toll.RouteTollGateDetail> = gates.map { g ->
        val inferredHw = when {
            g.roadName.contains("NH", ignoreCase = true) || g.roadName.contains("NE-", ignoreCase = true) ||
                g.roadName.contains("EXPRESSWAY", ignoreCase = true) || g.source == "CATALOG" -> "trunk"
            g.roadName.contains("SH", ignoreCase = true) -> "secondary"
            else -> fallbackHighwayClass
        }
        val res = resolver.resolve(
            roadName = g.roadName.ifBlank { g.name },
            highwayClass = inferredHw,
            areaLabel = fallbackArea,
            regionLabel = fallbackRegion,
        )
        g.copy(
            authorityName = res.office.name,
            authorityLevel = res.office.level,
            authorityPhone = res.office.phone,
            authorityEmail = res.allToEmails.firstOrNull().orEmpty(),
            authorityPortal = res.office.portalUrl,
            legalBasis = res.legalBasis,
        )
    }

    /**
     * Counts real BUMP events & computes Dear Gormint ₹ bill for each toll-to-toll segment
     * on the route. Each bump is assigned to at most ONE toll section (no double-counting).
     */
    fun computeSectionBumpStats(
        gates: List<com.example.openobd.domain.toll.RouteTollGateDetail>,
        spots: List<DearGormintJoltSpot>,
    ): Map<String, Pair<Int, Int>> {
        if (gates.isEmpty() || spots.isEmpty()) return emptyMap()
        val buckets = mutableMapOf<String, MutableList<DearGormintJoltSpot>>()
        for (s in spots) {
            val lat = s.lat ?: continue
            val lon = s.lon ?: continue
            val assignedGate = if (gates.size == 1) {
                val g = gates[0]
                val d = com.example.openobd.domain.toll.TollGeoUtils.haversineKm(lat, lon, g.lat, g.lon)
                if (d <= maxOf(5.0, g.distanceFromStartKm + 2.0)) g else null
            } else {
                var bestGate: com.example.openobd.domain.toll.RouteTollGateDetail? = null
                var bestDist = Double.MAX_VALUE
                // Check every inter-gate segment [i-1 -> i]
                for (i in 1 until gates.size) {
                    val a = gates[i - 1]
                    val b = gates[i]
                    val vx = b.lon - a.lon
                    val vy = b.lat - a.lat
                    val lenSq = vx * vx + vy * vy
                    if (lenSq <= 1e-12) continue
                    val t = ((lon - a.lon) * vx + (lat - a.lat) * vy) / lenSq
                    if (t in 0.0..1.05) {
                        val projLat = a.lat + vy * t.coerceIn(0.0, 1.0)
                        val projLon = a.lon + vx * t.coerceIn(0.0, 1.0)
                        val d = com.example.openobd.domain.toll.TollGeoUtils.haversineKm(lat, lon, projLat, projLon)
                        if (d <= 2.5 && d < bestDist) {
                            bestDist = d
                            bestGate = b
                        }
                    }
                }
                // If not on any inter-gate segment, check approach corridor before gate 0
                if (bestGate == null) {
                    val g0 = gates[0]
                    val g1 = gates[1]
                    val vx = g1.lon - g0.lon
                    val vy = g1.lat - g0.lat
                    val dot = (lon - g0.lon) * vx + (lat - g0.lat) * vy
                    val d0 = com.example.openobd.domain.toll.TollGeoUtils.haversineKm(lat, lon, g0.lat, g0.lon)
                    if (dot <= 0.0 && d0 <= maxOf(5.0, g0.distanceFromStartKm + 2.0)) {
                        bestGate = g0
                    }
                }
                bestGate
            }
            if (assignedGate != null) {
                buckets.getOrPut(assignedGate.id) { mutableListOf() }.add(s)
            }
        }
        return buckets.mapValues { (_, sectionSpots) ->
            val minor = sectionSpots.count { it.severity == JoltSeverity.MINOR }
            val major = sectionSpots.count { it.severity == JoltSeverity.MAJOR }
            val severe = sectionSpots.count { it.severity == JoltSeverity.SEVERE }
            val surcharge = if (major > 0 || severe > 0) DearGormintRates.BAD_STRETCH_SURCHARGE_RS else 0
            val totalRs = minor * DearGormintRates.MINOR_RS + major * DearGormintRates.MAJOR_RS + severe * DearGormintRates.SEVERE_RS + surcharge
            sectionSpots.size to totalRs
        }
    }
}
