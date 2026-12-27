package com.example.openobd.domain.manual

import android.net.Uri
import kotlinx.serialization.Serializable

@Serializable
data class VehicleProfile(
    val id: Long = 1L,
    val year: String = "",
    val make: String = "",
    val model: String = "",
    val engine: String = "",
    val vin: String = "",
    val notes: String = "",
) {
    val isConfigured: Boolean get() = year.isNotBlank() || make.isNotBlank() || model.isNotBlank()

    fun displayTitle(): String {
        val parts = listOf(year, make, model, engine).filter { it.isNotBlank() }
        return if (parts.isEmpty()) "Vehicle not set" else parts.joinToString(" ")
    }
}

data class ManualDocumentInfo(
    val id: Long,
    val title: String,
    val fileName: String,
    val mimeType: String,
    val pageCount: Int,
    val chunkCount: Int,
    val sizeBytes: Long,
    val importedAtMs: Long,
)

data class ManualChunkItem(
    val id: Long = 0,
    val documentId: Long,
    val documentTitle: String,
    val pageNumber: Int,
    val text: String,
)

@Serializable
data class ManualCitation(
    val documentTitle: String,
    val pageNumber: Int,
    val excerpt: String,
    val matchScore: Int = 0,
)

@Serializable
data class OfficialWebCitation(
    val title: String,
    val url: String,
    val domain: String = "",
    val isOfficialPortal: Boolean = false,
    val portalType: String = "",
    val snippet: String = "",
)

data class OfficialPortalLink(
    val title: String,
    val subtitle: String,
    val url: String,
)

object OfficialLookupLinks {
    fun buildForVehicle(profile: VehicleProfile, topDtc: String? = null): List<OfficialPortalLink> {
        val queryParts = listOfNotNull(
            profile.year.takeIf { it.isNotBlank() },
            profile.make.takeIf { it.isNotBlank() },
            profile.model.takeIf { it.isNotBlank() },
            topDtc?.takeIf { it.isNotBlank() },
        ).joinToString(" ")
        val encoded = Uri.encode(queryParts.ifBlank { "OBD-II diagnostic trouble code" })
        val vinParam = profile.vin.trim()
        val nhtsaRecallUrl = if (vinParam.length == 17) {
            "https://www.nhtsa.gov/recalls?vin=${Uri.encode(vinParam)}"
        } else {
            "https://www.nhtsa.gov/recalls"
        }
        return listOf(
            OfficialPortalLink(
                title = "NHTSA Recalls & TSBs",
                subtitle = if (vinParam.length == 17) "Lookup VIN $vinParam" else "Official safety recalls & technical bulletins",
                url = nhtsaRecallUrl,
            ),
            OfficialPortalLink(
                title = "OEM Service & DTC Lookup",
                subtitle = "Cross-check $queryParts official repair specs",
                url = "https://www.google.com/search?q=${encoded}+OEM+service+manual+torque+spec",
            ),
            OfficialPortalLink(
                title = "OBD-II Standard Reference",
                subtitle = if (!topDtc.isNullOrBlank()) "Check $topDtc definition & freeze-frame guidance" else "Browse OBD-II DTC definitions & freeze-frame guidance",
                url = if (!topDtc.isNullOrBlank()) {
                    "https://www.google.com/search?q=${Uri.encode(topDtc.trim().uppercase(java.util.Locale.US))}+site:obd-codes.com+OR+site:repairpal.com"
                } else {
                    "https://www.obd-codes.com/"
                },
            ),
        )
    }
}
