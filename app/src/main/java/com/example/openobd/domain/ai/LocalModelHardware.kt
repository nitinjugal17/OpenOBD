package com.example.openobd.domain.ai

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import java.io.File
import java.util.Locale

enum class LocalLlmBackend(val displayName: String, val shortLabel: String) {
    AUTO("Auto (GPU → CPU)", "Auto"),
    GPU("GPU Delegate", "GPU"),
    CPU("CPU Only", "CPU"),
}

enum class DeviceAiTier(val label: String) {
    INSUFFICIENT("Limited Hardware"),
    LOW_MEM("Entry • 1B INT4"),
    MID_RANGE("Balanced • 1B–2B INT4"),
    HIGH_PERF("High • 2B–4B INT4"),
}

enum class LocalEnginePhase(val label: String) {
    UNLOADED("UNLOADED"),
    LOADING("LOADING"),
    READY("READY"),
    GENERATING("GENERATING"),
    FAILED("ERROR"),
}

data class LocalModelRuntimeStatus(
    val phase: LocalEnginePhase = LocalEnginePhase.UNLOADED,
    val loadedModelPath: String? = null,
    val loadedMaxTokens: Int = 0,
    val activeBackendLabel: String = "Not loaded",
    val usedFallbackFromGpu: Boolean = false,
    val lastLoadTimeMs: Long? = null,
    val lastInferenceTimeMs: Long? = null,
    val lastTokensPerSec: Double? = null,
    val fileSizeBytes: Long = 0L,
    val fileReadable: Boolean = false,
    val lastNotice: String? = null,
    val lastError: String? = null,
)

data class DeviceAiCapabilities(
    val totalRamMb: Long,
    val availRamMb: Long,
    val freeStorageMb: Long,
    val cpuCores: Int,
    val primaryAbi: String,
    val is64Bit: Boolean,
    val isLowRamDevice: Boolean,
    val apiLevel: Int,
    val thermalStatusLabel: String,
    val isThermallyThrottled: Boolean,
    val recommendedTier: DeviceAiTier,
    val recommendedMaxTokens: Int,
    val recommendedBackend: LocalLlmBackend,
    val guidanceMessage: String,
) {
    companion object {
        val UNKNOWN = DeviceAiCapabilities(
            totalRamMb = 0L,
            availRamMb = 0L,
            freeStorageMb = 0L,
            cpuCores = 1,
            primaryAbi = "unknown",
            is64Bit = true,
            isLowRamDevice = false,
            apiLevel = 0,
            thermalStatusLabel = "Nominal",
            isThermallyThrottled = false,
            recommendedTier = DeviceAiTier.MID_RANGE,
            recommendedMaxTokens = 1024,
            recommendedBackend = LocalLlmBackend.AUTO,
            guidanceMessage = "Tap refresh to inspect device RAM, storage, ABI, and thermal headroom.",
        )
    }
}

data class PreloadSafetyResult(
    val canLoad: Boolean,
    val warningMessage: String? = null,
    val blockingReason: String? = null,
)

data class ImportStorageResult(
    val canImport: Boolean,
    val requiredMb: Long,
    val availableMb: Long,
    val reason: String? = null,
)

/**
 * Profiles Android hardware headroom (RAM, internal storage, CPU cores, 64-bit ABI,
 * low-RAM flag, and thermal throttling) and provides pure, deterministic safety checks
 * so offline MediaPipe LLM models run reliably without triggering native OOM kills.
 */
object DeviceAiHardwareProbe {

    val SUPPORTED_EXTENSIONS: Set<String> = setOf("task", "bin")
    val SUPPORTED_MAX_TOKENS: List<Int> = listOf(512, 1024, 2048)

    fun probe(context: Context, modelSizeBytes: Long? = null): DeviceAiCapabilities {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo()
        if (am != null) {
            am.getMemoryInfo(memInfo)
        }
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)
        val isLowRam = am?.isLowRamDevice ?: false

        val freeStorageMb = runCatching {
            val stat = StatFs(appContext.filesDir.absolutePath)
            stat.availableBytes / (1024L * 1024L)
        }.getOrDefault(0L)

        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val abis = Build.SUPPORTED_ABIS ?: emptyArray()
        val primaryAbi = abis.firstOrNull().orEmpty().ifBlank { "unknown" }
        val is64Bit = Build.SUPPORTED_64_BIT_ABIS?.isNotEmpty() == true ||
            primaryAbi.contains("64")

        val (thermalLabel, isThrottled) = readThermalStatus(appContext)

        return classifyCapabilities(
            totalRamMb = totalRamMb,
            availRamMb = availRamMb,
            freeStorageMb = freeStorageMb,
            cpuCores = cpuCores,
            primaryAbi = primaryAbi,
            is64Bit = is64Bit,
            isLowRamDevice = isLowRam,
            apiLevel = Build.VERSION.SDK_INT,
            thermalStatusLabel = thermalLabel,
            isThermallyThrottled = isThrottled,
            modelSizeBytes = modelSizeBytes,
        )
    }

    private fun readThermalStatus(context: Context): Pair<String, Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "N/A" to false
        }
        val pm = context.getSystemService(PowerManager::class.java) ?: return "Unknown" to false
        return when (runCatching { pm.currentThermalStatus }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)) {
            PowerManager.THERMAL_STATUS_NONE -> "Nominal" to false
            PowerManager.THERMAL_STATUS_LIGHT -> "Cool" to false
            PowerManager.THERMAL_STATUS_MODERATE -> "Warm" to false
            PowerManager.THERMAL_STATUS_SEVERE -> "Hot (Throttling)" to true
            PowerManager.THERMAL_STATUS_CRITICAL -> "Critical" to true
            PowerManager.THERMAL_STATUS_EMERGENCY,
            PowerManager.THERMAL_STATUS_SHUTDOWN,
            -> "Overheating" to true
            else -> "Nominal" to false
        }
    }

    fun classifyCapabilities(
        totalRamMb: Long,
        availRamMb: Long,
        freeStorageMb: Long,
        cpuCores: Int,
        primaryAbi: String,
        is64Bit: Boolean,
        isLowRamDevice: Boolean,
        apiLevel: Int,
        thermalStatusLabel: String = "Nominal",
        isThermallyThrottled: Boolean = false,
        modelSizeBytes: Long? = null,
    ): DeviceAiCapabilities {
        val tier: DeviceAiTier
        val recTokens: Int
        val recBackend: LocalLlmBackend
        val baseGuidance: String

        when {
            !is64Bit -> {
                tier = DeviceAiTier.INSUFFICIENT
                recTokens = 512
                recBackend = LocalLlmBackend.CPU
                baseGuidance = "MediaPipe LLM requires a 64-bit ABI (arm64-v8a). Use Cloud AI on this device."
            }
            isLowRamDevice || (totalRamMb in 1L..3_499L) -> {
                tier = DeviceAiTier.INSUFFICIENT
                recTokens = 512
                recBackend = LocalLlmBackend.CPU
                baseGuidance = "Device has limited RAM (<3.5 GB). Keep context at 512 tokens with a tiny INT4 model, or use Cloud AI."
            }
            totalRamMb < 5_800L -> {
                tier = DeviceAiTier.LOW_MEM
                recTokens = 512
                recBackend = LocalLlmBackend.CPU
                baseGuidance = "Entry RAM tier. Prefer Gemma-3-1B INT4 (~0.6–0.9 GB), CPU backend, and 512 tokens to avoid GPU OOM."
            }
            totalRamMb < 9_000L -> {
                tier = DeviceAiTier.MID_RANGE
                recTokens = 1024
                recBackend = LocalLlmBackend.AUTO
                baseGuidance = "Balanced tier. Auto (GPU→CPU) with 1024 tokens handles Gemma-3-1B or Gemma-2-2B INT4 smoothly."
            }
            else -> {
                tier = DeviceAiTier.HIGH_PERF
                recTokens = 2048
                recBackend = LocalLlmBackend.AUTO
                baseGuidance = "High-memory device. Auto (GPU→CPU) with 1024–2048 tokens runs 2B–4B quantized models comfortably."
            }
        }

        val extras = mutableListOf<String>()
        if (isThermallyThrottled) {
            extras.add("Device is running hot — expect slower token speed; CPU or shorter prompts reduce heat.")
        }
        if (modelSizeBytes != null && modelSizeBytes > 0L) {
            val requiredMb = estimateRequiredRamMb(modelSizeBytes)
            if (availRamMb in 1L until requiredMb) {
                extras.add("Free RAM (~${formatMbAsGb(availRamMb)}) is tight for this model (needs ~${formatMbAsGb(requiredMb)}).")
            }
        }

        val finalGuidance = if (extras.isEmpty()) baseGuidance else "$baseGuidance ${extras.joinToString(" ")}"

        return DeviceAiCapabilities(
            totalRamMb = totalRamMb,
            availRamMb = availRamMb,
            freeStorageMb = freeStorageMb,
            cpuCores = cpuCores.coerceAtLeast(1),
            primaryAbi = primaryAbi,
            is64Bit = is64Bit,
            isLowRamDevice = isLowRamDevice,
            apiLevel = apiLevel,
            thermalStatusLabel = thermalStatusLabel,
            isThermallyThrottled = isThermallyThrottled,
            recommendedTier = tier,
            recommendedMaxTokens = recTokens,
            recommendedBackend = recBackend,
            guidanceMessage = finalGuidance,
        )
    }

    /**
     * Estimates peak native RAM footprint (weights + KV cache + allocator overhead).
     */
    fun estimateRequiredRamMb(modelSizeBytes: Long): Long {
        if (modelSizeBytes <= 0L) return 650L
        val fileMb = modelSizeBytes / (1024.0 * 1024.0)
        return maxOf(650L, (fileMb * 1.45 + 320.0).toLong())
    }

    fun checkPreloadSafety(
        capabilities: DeviceAiCapabilities,
        modelSizeBytes: Long,
    ): PreloadSafetyResult {
        if (!capabilities.is64Bit) {
            return PreloadSafetyResult(
                canLoad = false,
                blockingReason = "This device uses a 32-bit ABI (${capabilities.primaryAbi}). Offline MediaPipe LLMs require 64-bit Android.",
            )
        }
        if (modelSizeBytes <= 0L) {
            return PreloadSafetyResult(
                canLoad = false,
                blockingReason = "Model file is empty or unreadable (0 bytes). Re-import a valid .task or .bin model.",
            )
        }

        val requiredMb = estimateRequiredRamMb(modelSizeBytes)
        val availMb = capabilities.availRamMb
        // Block only when free memory is severely below estimated footprint so we avoid guaranteed LMK kills.
        if (availMb > 0L && availMb < (requiredMb * 0.50).toLong()) {
            return PreloadSafetyResult(
                canLoad = false,
                blockingReason = "Not enough free RAM (${formatMbAsGb(availMb)} available; model needs ~${formatMbAsGb(requiredMb)}). Close background apps or switch to a smaller INT4 model.",
            )
        }

        val warnings = mutableListOf<String>()
        if (availMb > 0L && availMb < requiredMb) {
            warnings.add("Free RAM is tight (${formatMbAsGb(availMb)} free vs ~${formatMbAsGb(requiredMb)} recommended).")
        }
        if (capabilities.isThermallyThrottled) {
            warnings.add("Thermal state: ${capabilities.thermalStatusLabel} — inference may be throttled.")
        }

        return PreloadSafetyResult(
            canLoad = true,
            warningMessage = warnings.takeIf { it.isNotEmpty() }?.joinToString(" "),
        )
    }

    fun checkImportStorageSafety(
        freeStorageMb: Long,
        fileSizeBytes: Long,
        safetyBufferMb: Long = 512L,
    ): ImportStorageResult {
        if (fileSizeBytes <= 0L) {
            return ImportStorageResult(
                canImport = true,
                requiredMb = safetyBufferMb,
                availableMb = freeStorageMb,
            )
        }
        val fileMb = (fileSizeBytes / (1024L * 1024L)).coerceAtLeast(1L)
        val requiredMb = fileMb + safetyBufferMb
        return if (freeStorageMb in 1L until requiredMb) {
            ImportStorageResult(
                canImport = false,
                requiredMb = requiredMb,
                availableMb = freeStorageMb,
                reason = "Insufficient internal storage: need ${formatMbAsGb(requiredMb)} free (including 512 MB buffer), found ${formatMbAsGb(freeStorageMb)}.",
            )
        } else {
            ImportStorageResult(
                canImport = true,
                requiredMb = requiredMb,
                availableMb = freeStorageMb,
            )
        }
    }

    fun buildBackendAttemptOrder(
        preferred: LocalLlmBackend,
        recommended: LocalLlmBackend,
        isLowRamDevice: Boolean,
    ): List<LocalLlmBackend> = when (preferred) {
        LocalLlmBackend.CPU -> listOf(LocalLlmBackend.CPU)
        LocalLlmBackend.GPU -> listOf(LocalLlmBackend.GPU, LocalLlmBackend.CPU)
        LocalLlmBackend.AUTO -> {
            if (isLowRamDevice || recommended == LocalLlmBackend.CPU) {
                listOf(LocalLlmBackend.CPU)
            } else {
                listOf(LocalLlmBackend.GPU, LocalLlmBackend.CPU)
            }
        }
    }

    /**
     * Reserves ~40% of the context window for output tokens and converts the input budget to chars.
     */
    fun resolvePromptCharBudget(maxTokens: Int): Int {
        val safeMax = maxTokens.coerceIn(512, 4096)
        val inputTokenBudget = (safeMax * 0.60).toInt().coerceAtLeast(256)
        return (inputTokenBudget * 3.5).toInt().coerceIn(900, 10_000)
    }

    fun resolveMaxTopK(tier: DeviceAiTier): Int = when (tier) {
        DeviceAiTier.INSUFFICIENT, DeviceAiTier.LOW_MEM -> 24
        DeviceAiTier.MID_RANGE -> 40
        DeviceAiTier.HIGH_PERF -> 64
    }

    fun isValidModelExtension(fileName: String): Boolean {
        val ext = File(fileName).extension.lowercase(Locale.US)
        return ext in SUPPORTED_EXTENSIONS
    }

    @Suppress("DEPRECATION")
    fun shouldUnloadForTrimLevel(level: Int): Boolean = when (level) {
        ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
        ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
        ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
        ComponentCallbacks2.TRIM_MEMORY_MODERATE,
        ComponentCallbacks2.TRIM_MEMORY_COMPLETE,
        -> true
        else -> false
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.0f MB", mb)
        }
    }

    fun formatMbAsGb(mb: Long): String =
        if (mb >= 1024L) {
            String.format(Locale.US, "%.1f GB", mb / 1024.0)
        } else {
            "$mb MB"
        }
}
