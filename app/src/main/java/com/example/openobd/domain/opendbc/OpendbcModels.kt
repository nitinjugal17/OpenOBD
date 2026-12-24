package com.example.openobd.domain.opendbc

import kotlinx.serialization.Serializable
import java.util.Locale

/**
 * Pure Kotlin domain models for offline `commaai/opendbc` integration (MIT License).
 * Supports Intel (@1) and Motorola (@0) bit ordering, signed/unsigned values, multiplexing,
 * 11-bit & 29-bit CAN IDs, `VAL_` enums, and `CM_` comments. See THIRD_PARTY_NOTICES.md.
 */
@Serializable
data class DbcIndexEntry(
    val name: String,
    val make: String,
    val title: String,
    val msgCount: Int,
    val sigCount: Int,
    val valCount: Int,
    val generated: Boolean = false,
    val remotePath: String = "",
    val sizeBytes: Int = 0,
)

@Serializable
data class DbcIndexSnapshot(
    val source: String = "https://github.com/commaai/opendbc",
    val commit: String = "",
    val license: String = "MIT",
    val totalDbcs: Int = 0,
    val totalMessages: Int = 0,
    val totalSignals: Int = 0,
    val entries: List<DbcIndexEntry> = emptyList(),
)

data class DbcSignal(
    val name: String,
    val startBit: Int,
    val size: Int,
    val isLittleEndian: Boolean,
    val isSigned: Boolean,
    val factor: Double,
    val offset: Double,
    val min: Double,
    val max: Double,
    val unit: String,
    val msb: Int,
    val lsb: Int,
    val isMultiplexor: Boolean = false,
    val muxSelectorValue: Int? = null,
    val comment: String = "",
) {
    val endianLabel: String
        get() = if (isLittleEndian) "Intel @1" else "Motorola @0"

    val layoutSummary: String
        get() = "$startBit|$size@${if (isLittleEndian) 1 else 0}${if (isSigned) "-" else "+"}"
}

data class DbcMessage(
    val address: Long,
    val isExtended: Boolean,
    val name: String,
    val size: Int,
    val sender: String,
    val signals: List<DbcSignal>,
    val valueTables: Map<String, Map<Long, String>> = emptyMap(),
    val comment: String = "",
) {
    val addressHex: String
        get() = if (isExtended) {
            String.format(Locale.US, "0x%08X", address)
        } else {
            String.format(Locale.US, "0x%03X", address)
        }

    val arbIdCompactHex: String
        get() = if (isExtended) {
            String.format(Locale.US, "%08X", address)
        } else {
            String.format(Locale.US, "%03X", address)
        }
}

data class DbcFile(
    val name: String,
    val messagesByAddress: Map<Long, DbcMessage>,
    val messagesByName: Map<String, DbcMessage>,
    val totalSignals: Int,
    val valCount: Int,
) {
    val messageCount: Int get() = messagesByAddress.size
}

data class DbcDecodedSignal(
    val name: String,
    val rawValue: Long,
    val physicalValue: Double,
    val unit: String,
    val enumLabel: String? = null,
    val formattedValue: String,
)

data class DbcDecodedMessage(
    val address: Long,
    val addressHex: String,
    val isExtended: Boolean,
    val messageName: String,
    val signals: List<DbcDecodedSignal>,
) {
    fun compactSummary(maxSignals: Int = 3): String {
        if (signals.isEmpty()) return messageName
        val preview = signals.take(maxSignals).joinToString(" · ") { "${it.name}=${it.formattedValue}" }
        return if (signals.size > maxSignals) "$preview (+${signals.size - maxSignals})" else preview
    }
}

@Serializable
data class DbcCachedRecord(
    val name: String,
    val etag: String = "",
    val syncedAtMs: Long = 0L,
    val source: String = "BUNDLED",
    val msgCount: Int = 0,
    val sigCount: Int = 0,
)

@Serializable
data class DbcSyncMetadata(
    val activeSnifferDbc: String? = null,
    val records: Map<String, DbcCachedRecord> = emptyMap(),
)

data class DbcSyncResult(
    val updated: Int = 0,
    val notModified: Int = 0,
    val failed: Int = 0,
    val offlineFallback: Boolean = false,
    val message: String,
)
