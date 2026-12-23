package com.example.openobd.domain.obd

import java.security.MessageDigest
import java.util.Locale
import java.util.zip.CRC32

enum class TerminalEntryKind {
    TX,
    RX,
    SYSTEM,
    WARNING,
    ERROR,
}

data class TerminalLogEntry(
    val id: Long,
    val timestampMs: Long,
    val kind: TerminalEntryKind,
    val text: String,
    val decodedHint: String? = null,
    val risk: CommandRiskLevel = CommandRiskLevel.SAFE_READ,
    val pairedTx: String? = null,
)

enum class FirmwareFormat(val label: String) {
    INTEL_HEX("Intel HEX"),
    MOTOROLA_SREC("Motorola S-Record"),
    ODX_CONTAINER("ODX XML Container"),
    VAG_FRF("FRF Encrypted Container"),
    RAW_BIN("Raw Binary (.bin)"),
    UNKNOWN("Binary / Unknown"),
}

data class LoadedFirmwareInfo(
    val fileName: String,
    val sizeBytes: Long,
    val format: FirmwareFormat,
    val sha256Hex: String,
    val crc32Hex: String,
    val previewHex: String,
    val detectedCalHint: String? = null,
) {
    val shortSha256: String
        get() = if (sha256Hex.length >= 16) "${sha256Hex.take(8)}…${sha256Hex.takeLast(8)}" else sha256Hex
}

data class FlashSafetyCheckItem(
    val label: String,
    val passed: Boolean,
    val warningOnly: Boolean = false,
    val detail: String,
)

enum class FlashStageStatus {
    PENDING,
    RUNNING,
    DONE,
    WARNING,
    BLOCKED,
    FAILED,
}

data class FlashStage(
    val title: String,
    val udsService: String,
    val status: FlashStageStatus,
    val detail: String,
)

enum class FlashSessionOutcome {
    IDLE,
    PROBING,
    FLASHING,
    SIMULATED_COMPLETE,
    BLOCKED_UNSAFE_GATEWAY,
    BLOCKED_SAFETY_CHECK,
    FAILED,
}

data class UdsBootloaderProbeResult(
    val extendedSessionOk: Boolean,
    val oemPartNumber: String?,
    val softwareVersion: String?,
    val udsVin: String?,
    val securitySeedHex: String?,
    val rawSummary: String,
)

data class FlashWorkbenchState(
    val firmware: LoadedFirmwareInfo? = null,
    val isBusy: Boolean = false,
    val progress: Float = 0f,
    val outcome: FlashSessionOutcome = FlashSessionOutcome.IDLE,
    val summary: String? = null,
    val bootloaderProbe: UdsBootloaderProbeResult? = null,
    val backupVin: String? = null,
    val backupCalId: String? = null,
    val backupCvn: String? = null,
    val postCalId: String? = null,
    val postCvn: String? = null,
    val stages: List<FlashStage> = emptyList(),
)

/**
 * Computes real integrity checksums (SHA-256 + CRC-32) and sniffs ECU firmware container headers.
 */
object FirmwareInspector {

    private val calHintRegex = Regex("[A-Z0-9]{4,8}-[A-Z0-9]{3,6}-[A-Z0-9]{3,6}")

    fun inspect(fileName: String, bytes: ByteArray): LoadedFirmwareInfo {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sha256 = digest.joinToString("") { String.format(Locale.US, "%02X", it) }

        val crc = CRC32().apply { update(bytes) }.value
        val crcHex = String.format(Locale.US, "%08X", crc)

        val headText = bytes.take(256).map { (it.toInt() and 0xFF).toChar() }.joinToString("")
        val lowerName = fileName.lowercase(Locale.US)
        val format = when {
            lowerName.endsWith(".hex") || headText.trimStart().startsWith(":") && headText.lines().firstOrNull()?.let { it.length >= 11 && it.startsWith(":") } == true ->
                FirmwareFormat.INTEL_HEX
            lowerName.endsWith(".s19") || lowerName.endsWith(".srec") || Regex("^S[0-3][0-9A-F]{4}").containsMatchIn(headText.trimStart()) ->
                FirmwareFormat.MOTOROLA_SREC
            lowerName.endsWith(".odx") || headText.contains("<ODX", ignoreCase = true) || headText.trimStart().startsWith("<?xml") ->
                FirmwareFormat.ODX_CONTAINER
            lowerName.endsWith(".frf") -> FirmwareFormat.VAG_FRF
            lowerName.endsWith(".bin") || lowerName.endsWith(".cal") -> FirmwareFormat.RAW_BIN
            else -> FirmwareFormat.UNKNOWN
        }

        val preview = bytes.take(48).chunked(8).joinToString("\n") { chunk ->
            chunk.joinToString(" ") { String.format(Locale.US, "%02X", it) }
        }

        val asciiScan = bytes.take(4096)
            .map { val b = it.toInt() and 0xFF; if (b in 0x20..0x7E) b.toChar() else ' ' }
            .joinToString("")
        val calHint = calHintRegex.find(asciiScan)?.value

        return LoadedFirmwareInfo(
            fileName = fileName,
            sizeBytes = bytes.size.toLong(),
            format = format,
            sha256Hex = sha256,
            crc32Hex = crcHex,
            previewHex = preview.ifBlank { "(empty file)" },
            detectedCalHint = calHint,
        )
    }
}
