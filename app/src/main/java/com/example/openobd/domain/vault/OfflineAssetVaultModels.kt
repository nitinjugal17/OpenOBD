package com.example.openobd.domain.vault

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class VaultAssetKind(val label: String) {
    DIAGRAM_IMAGE("Diagram / Image"),
    DATASHEET_PDF("PDF Datasheet"),
    DOCUMENT_TEXT("Text / MSDS"),
    CAN_DBC("CAN DBC"),
}

@Serializable
data class CachedVaultAsset(
    val id: String,
    val title: String,
    val kind: VaultAssetKind,
    val sourceSite: String,
    val sourceUrl: String = "",
    val vehicleLabel: String = "",
    val mimeType: String,
    val fileName: String,
    val sizeBytes: Long,
    val savedAtMs: Long,
)

data class VaultSourceStatus(
    val site: String,
    val mode: String,
    val detail: String,
    val isDirectPull: Boolean,
)

data class VaultUiState(
    val isLoading: Boolean = false,
    val assets: List<CachedVaultAsset> = emptyList(),
    val selectedAsset: CachedVaultAsset? = null,
    val filterKind: VaultAssetKind? = null,
    val totalBytes: Long = 0L,
    val statusText: String = "",
    val error: String? = null,
)

/**
 * Pure-Kotlin helper functions for validating, classifying, and formatting cached offline assets
 * (wiring diagrams, PDF datasheets, PubChem 2D structure PNGs, MSDS text, and CAN `.dbc` files).
 */
object OfflineAssetVaultHelper {
    val SOURCE_CAPABILITY_MATRIX: List<VaultSourceStatus> = listOf(
        VaultSourceStatus(
            site = "LEMON (1960–2025) & CHARM (1982–2014)",
            mode = "DIRECT PULL",
            detail = "Static HTML + factory wiring PNGs cached inline offline; AUTO prefers LEMON for MY ≥ 2014.",
            isDirectPull = true,
        ),
        VaultSourceStatus(
            site = "PubChem PUG REST (NIH)",
            mode = "DIRECT PULL",
            detail = "Free JSON specs, GHS hazards & 2D PNG structure images (no API key).",
            isDirectPull = true,
        ),
        VaultSourceStatus(
            site = "Nexar / DigiKey APIs",
            mode = "KEYED PULL",
            detail = "With your free-tier key: pulls official manufacturer PDF datasheets & specs.",
            isDirectPull = true,
        ),
        VaultSourceStatus(
            site = "OVCS / BogGyver DBC (MIT)",
            mode = "DIRECT PULL",
            detail = "Public MIT `.dbc` files imported directly into opendbc & Vault.",
            isDirectPull = true,
        ),
        VaultSourceStatus(
            site = "cardiagn.com",
            mode = "SHARE BACK (403)",
            detail = "Blocks automated clients (HTTP 403). Save PDF/image in browser → Share to OpenOBD AI.",
            isDirectPull = false,
        ),
        VaultSourceStatus(
            site = "AllDataSheet / SamacSys / MatWeb",
            mode = "SHARE BACK (403)",
            detail = "Blocks automated clients (HTTP 403). Save PDF/image in browser → Share or Import.",
            isDirectPull = false,
        ),
        VaultSourceStatus(
            site = "boodmo.com",
            mode = "BROWSER / B2B",
            detail = "Copyrighted OEM catalog (not mirrored). Save diagram/invoice → Import into Vault.",
            isDirectPull = false,
        ),
    )

    fun detectKind(mimeType: String, fileNameOrUrl: String): VaultAssetKind {
        val m = mimeType.lowercase(Locale.US)
        val name = fileNameOrUrl.lowercase(Locale.US)
        return when {
            m.contains("pdf") || name.endsWith(".pdf") -> VaultAssetKind.DATASHEET_PDF
            m.startsWith("image/") ||
                name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") ||
                name.endsWith(".webp") || name.endsWith(".gif") -> VaultAssetKind.DIAGRAM_IMAGE
            name.endsWith(".dbc") -> VaultAssetKind.CAN_DBC
            else -> VaultAssetKind.DOCUMENT_TEXT
        }
    }

    fun extensionFor(mimeType: String, kind: VaultAssetKind, fileNameOrUrl: String = ""): String {
        val m = mimeType.lowercase(Locale.US)
        val n = fileNameOrUrl.lowercase(Locale.US)
        return when {
            m.contains("pdf") || n.endsWith(".pdf") -> "pdf"
            m.contains("png") || n.endsWith(".png") -> "png"
            m.contains("jpeg") || m.contains("jpg") || n.endsWith(".jpg") || n.endsWith(".jpeg") -> "jpg"
            m.contains("webp") || n.endsWith(".webp") -> "webp"
            m.contains("gif") || n.endsWith(".gif") -> "gif"
            n.endsWith(".dbc") -> "dbc"
            n.endsWith(".json") || m.contains("json") -> "json"
            n.endsWith(".md") -> "md"
            kind == VaultAssetKind.DIAGRAM_IMAGE -> "png"
            kind == VaultAssetKind.DATASHEET_PDF -> "pdf"
            kind == VaultAssetKind.CAN_DBC -> "dbc"
            else -> "txt"
        }
    }

    fun mimeForExtension(ext: String): String = when (ext.lowercase(Locale.US).trimStart('.')) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "dbc" -> "application/octet-stream"
        "json" -> "application/json"
        "md" -> "text/markdown"
        else -> "text/plain"
    }

    /** Detects when a server returned an HTML login/block/error page instead of a real PDF or image. */
    fun looksLikeHtmlPage(bytes: ByteArray, contentType: String = ""): Boolean {
        if (contentType.contains("text/html", ignoreCase = true)) return true
        val sample = bytes.take(256).toByteArray().toString(Charsets.UTF_8).trimStart().lowercase(Locale.US)
        return sample.startsWith("<!doctype html") || sample.startsWith("<html") || sample.startsWith("<head")
    }

    /** Validates basic PDF magic header (`%PDF-`) so truncated/garbage responses are never cached as PDFs. */
    fun isValidPdfHeader(bytes: ByteArray): Boolean =
        bytes.size >= 5 && bytes.copyOfRange(0, 5).toString(Charsets.US_ASCII) == "%PDF-"

    /** Validates common raster image magic headers (PNG, JPEG, GIF, WEBP). */
    fun isValidImageHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val isPng = (bytes[0].toInt() and 0xFF) == 0x89 && bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte()
        val isJpg = (bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xFF) == 0xD8
        val isGif = bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()
        val isWebp = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        return isPng || isJpg || isGif || isWebp
    }

    fun formatBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L)
        return when {
            b >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", b / (1024.0 * 1024.0))
            b >= 1024L -> String.format(Locale.US, "%.1f KB", b / 1024.0)
            else -> "$b B"
        }
    }

    fun sanitizeTitle(raw: String, fallback: String): String =
        raw.trim().replace(Regex("[\\r\\n\\t]+"), " ").take(96).ifBlank { fallback }

    /** Rejects loopback, link-local, and RFC1918 private hosts to prevent SSRF on remote PDF/image redirects. */
    fun isBlockedDownloadHost(rawHost: String): Boolean {
        val h = rawHost.trim().lowercase(Locale.US).trim('[', ']')
        if (h.isEmpty() || h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local")) return true
        if (h == "::1" || h == "0.0.0.0" || h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")) return true
        val parts = h.split('.')
        if (parts.size == 4) {
            val nums = parts.map { it.toIntOrNull() }
            if (nums.all { it != null && it in 0..255 }) {
                val a = nums[0] ?: 0
                val b = nums[1] ?: 0
                if (a == 0 || a == 10 || a == 127) return true
                if (a == 169 && b == 254) return true
                if (a == 172 && b in 16..31) return true
                if (a == 192 && b == 168) return true
            }
        }
        return false
    }
}
