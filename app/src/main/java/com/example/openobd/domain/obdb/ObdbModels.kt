package com.example.openobd.domain.obdb

import kotlinx.serialization.Serializable

/**
 * Pure Kotlin domain models for the offline-first OBDb (https://github.com/OBDb) catalog
 * and v3 signalset integration (CC BY-SA 4.0). See THIRD_PARTY_NOTICES.md.
 */
@Serializable
data class ObdbCatalogEntry(
    val repo: String,
    val make: String,
    val model: String,
    val branch: String = "main",
    val updatedAt: String = "",
    val sizeKb: Int = 0,
    val license: String = "cc-by-sa-4.0",
) {
    val displayTitle: String
        get() = if (model.equals(make, ignoreCase = true) || model.isBlank()) make else "$make $model"
}

@Serializable
data class ObdbCatalogSnapshot(
    val fetchedAtMs: Long = 0L,
    val source: String = "bundled",
    val etag: String = "",
    val vehicles: List<ObdbCatalogEntry> = emptyList(),
)

@Serializable
data class ObdbYearFilter(
    val from: Int? = null,
    val to: Int? = null,
    val years: List<Int>? = null,
) {
    fun matches(modelYear: Int): Boolean {
        if (from != null && to != null) {
            if (from < to) {
                if (modelYear in from..to) return true
            } else if (modelYear >= from || modelYear <= to) {
                return true
            }
        } else if (to != null) {
            if (modelYear <= to) return true
        } else if (from != null) {
            if (modelYear >= from) return true
        }
        if (years != null && modelYear in years) return true
        return false
    }

    fun badgeLabel(): String {
        val parts = mutableListOf<String>()
        when {
            from != null && to != null -> parts.add("$from–$to")
            from != null -> parts.add("$from+")
            to != null -> parts.add("≤$to")
        }
        if (!years.isNullOrEmpty()) {
            parts.add(years.sorted().joinToString(","))
        }
        return parts.joinToString(" · ")
    }
}

@Serializable
data class ObdbEcuEntry(
    val hdr: String,
    val eax: String? = null,
    val rax: String? = null,
    val filter: ObdbYearFilter? = null,
    val type: String = "unknown",
)

@Serializable
data class ObdbEnumValue(
    val value: String,
    val description: String = "",
)

@Serializable
data class ObdbSignalFormat(
    val bix: Int = 0,
    val len: Int = 8,
    val blsb: Boolean = false,
    val sign: Boolean = false,
    val min: Double = 0.0,
    val max: Double? = null,
    val add: Double = 0.0,
    val mul: Double = 1.0,
    val div: Double = 1.0,
    val unit: String = "",
    val nullmin: Double? = null,
    val nullmax: Double? = null,
    val omin: Double? = null,
    val omax: Double? = null,
    val oval: Double? = null,
    val map: Map<String, ObdbEnumValue> = emptyMap(),
) {
    val isEnum: Boolean
        get() = map.isNotEmpty()
}

@Serializable
data class ObdbSignalDef(
    val id: String,
    val name: String,
    val description: String? = null,
    val path: String? = null,
    val hidden: Boolean = false,
    val suggestedMetric: String? = null,
    val fmt: ObdbSignalFormat,
)

@Serializable
data class ObdbCommandDef(
    val hdr: String,
    val rax: String? = null,
    val eax: String? = null,
    val pri: String? = null,
    val tst: String? = null,
    val tmo: String? = null,
    val fcm1: Boolean = false,
    val proto: String? = null,
    val din: String? = null,
    val dout: String? = null,
    val baud: Int? = null,
    val service: String,
    val pidHex: String,
    val freq: Double = 1.0,
    val filter: ObdbYearFilter? = null,
    val signals: List<ObdbSignalDef> = emptyList(),
) {
    val is29Bit: Boolean
        get() = hdr.length == 4 || hdr.length == 8 || proto == "15765-4-29bit"

    val requestHex: String
        get() = when (service) {
            "22" -> "22${pidHex.uppercase().padStart(4, '0')}"
            else -> "${service.uppercase()}${pidHex.uppercase().padStart(2, '0')}"
        }

    val expectedPositivePrefix: String
        get() {
            val posSid = (service.toIntOrNull(16) ?: 0) + 0x40
            val sidHex = "%02X".format(java.util.Locale.US, posSid)
            return when (service) {
                "22" -> "$sidHex${pidHex.uppercase().padStart(4, '0')}"
                else -> "$sidHex${pidHex.uppercase().padStart(2, '0')}"
            }
        }
}

@Serializable
data class ObdbSignalGroup(
    val id: String,
    val name: String? = null,
    val path: String? = null,
    val matchingRegex: String,
    val suggestedMetricGroup: String? = null,
)

@Serializable
data class ObdbSignalSet(
    val repo: String,
    val variant: String = "default.json",
    val notice: String? = null,
    val ecus: List<ObdbEcuEntry> = emptyList(),
    val commands: List<ObdbCommandDef> = emptyList(),
    val signalGroups: List<ObdbSignalGroup> = emptyList(),
) {
    val totalSignals: Int
        get() = commands.sumOf { it.signals.size }
}

@Serializable
enum class ObdbCacheSource(val label: String) {
    BUNDLED("BUNDLED"),
    GITHUB_SYNC("SYNCED"),
    CUSTOM_IMPORT("IMPORTED"),
}

@Serializable
data class ObdbCachedRecord(
    val repo: String,
    val variant: String = "default.json",
    val remoteUpdatedAt: String = "",
    val etag: String = "",
    val syncedAtMs: Long = 0L,
    val lastCheckedMs: Long = 0L,
    val source: ObdbCacheSource = ObdbCacheSource.BUNDLED,
    val commandCount: Int = 0,
    val signalCount: Int = 0,
    val availableVariants: List<String> = emptyList(),
)

@Serializable
data class ObdbSyncMetadata(
    val catalogLastSyncMs: Long = 0L,
    val catalogLastCheckedMs: Long = 0L,
    val catalogEtag: String = "",
    val catalogSource: String = "bundled",
    val rateLimitRemaining: Int? = null,
    val rateLimitResetEpochSec: Long? = null,
    val autoSyncOnOpen: Boolean = true,
    val lastError: String? = null,
    val records: Map<String, ObdbCachedRecord> = emptyMap(),
) {
    fun recordKey(repo: String, variant: String = "default.json"): String = "$repo::$variant"
}

data class ObdbDecodedReading(
    val signalId: String,
    val name: String,
    val numericValue: Double?,
    val enumValue: ObdbEnumValue?,
    val formattedValue: String,
    val unitLabel: String,
    val isNullBound: Boolean = false,
    val error: String = "",
)

data class ObdbSyncResult(
    val updated: Int = 0,
    val notModified: Int = 0,
    val failed: Int = 0,
    val offlineFallback: Boolean = false,
    val message: String,
    val rateLimitRemaining: Int? = null,
)

data class ObdbLiveReadResult(
    val command: ObdbCommandDef,
    val rawResponse: String,
    val payloadHex: String?,
    val readings: List<ObdbDecodedReading>,
    val error: String? = null,
)
