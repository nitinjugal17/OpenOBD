package com.example.openobd.domain.obd

import java.util.Locale

enum class DpfHealthLevel(val label: String, val guidance: String) {
    OPTIMAL("OPTIMAL", "Filter is clean. Continue normal driving."),
    MODERATE("MODERATE", "Normal accumulation. Passive highway regen will keep it clear."),
    HIGH_SOOT("HIGH SOOT", "Take a steady 20-minute highway drive (> 60 km/h) or run Service Regen."),
    CRITICAL_BLOCKED("CRITICAL", "Soot load critical — run stationary Service Regen or inspect filter before driving."),
    UNSUPPORTED("NOT DETECTED", "No diesel DPF/GPF system detected on this vehicle."),
}

enum class DpfCleanupOutcome {
    REGEN_VERIFIED_CLEAN,
    REGEN_PARTIAL,
    BLOCKED_PRECONDITIONS,
    LOCKED_BY_SAFETY,
    NOT_SUPPORTED_BY_ECU,
    FAILED,
}

data class DpfPreconditionCheck(
    val id: String,
    val label: String,
    val currentValue: String,
    val requirement: String,
    val passed: Boolean,
    val isBlocker: Boolean = true,
)

enum class DpfAshStatus(val label: String, val guidance: String) {
    LOW("LOW ASH", "Plenty of filter life remaining before physical cleaning is needed."),
    MODERATE("ACCUMULATING", "Normal non-combustible ash build-up. Monitor every service interval."),
    SERVICE_SOON("SERVICE SOON", "Approaching typical DPF ash limit (70 g). Plan ultrasonic cleaning."),
    FULL_REPLACE("SERVICE DUE", "Ash capacity reached — forced regen cannot burn ash. Clean or replace DPF, then reset adaptation."),
    UNKNOWN("NO DATA", "Connect a diesel DPF ECU supporting ash counter telemetry (UDS 22 20 15)."),
}

data class DpfSnapshot(
    val supported: Boolean = false,
    val isDieselEngine: Boolean = false,
    val systemLabel: String = "DPF / Particulate Filter",
    val sootLoadPct: Double? = null,
    val ashMassGrams: Double? = null,
    val ashLoadPct: Double? = null,
    val diffPressureKpa: Double? = null,
    val inletTempC: Double? = null,
    val outletTempC: Double? = null,
    val egtBank1TempC: Double? = null,
    val distanceSinceRegenKm: Double? = null,
    val regenActive: Boolean = false,
    val adblueLevelPct: Double? = null,
    val dataSourceNote: String = "Not scanned yet",
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    val computedAshLoadPct: Double?
        get() = ashLoadPct ?: ashMassGrams?.let { (it / DEFAULT_ASH_CAPACITY_G * 100.0).coerceIn(0.0, 100.0) }

    val remainingAshGrams: Double?
        get() = ashMassGrams?.let { (DEFAULT_ASH_CAPACITY_G - it).coerceAtLeast(0.0) }

    val ashStatus: DpfAshStatus
        get() {
            val pct = computedAshLoadPct ?: return DpfAshStatus.UNKNOWN
            return when {
                pct >= 85.0 -> DpfAshStatus.FULL_REPLACE
                pct >= 65.0 -> DpfAshStatus.SERVICE_SOON
                pct >= 35.0 -> DpfAshStatus.MODERATE
                else -> DpfAshStatus.LOW
            }
        }

    val healthLevel: DpfHealthLevel
        get() {
            if (!supported && !isDieselEngine) return DpfHealthLevel.UNSUPPORTED
            val soot = sootLoadPct ?: return when {
                (diffPressureKpa ?: 0.0) >= 22.0 -> DpfHealthLevel.CRITICAL_BLOCKED
                (diffPressureKpa ?: 0.0) >= 12.0 -> DpfHealthLevel.HIGH_SOOT
                else -> DpfHealthLevel.MODERATE
            }
            return when {
                soot >= 85.0 || (diffPressureKpa ?: 0.0) >= 25.0 -> DpfHealthLevel.CRITICAL_BLOCKED
                soot >= 65.0 || (diffPressureKpa ?: 0.0) >= 14.0 -> DpfHealthLevel.HIGH_SOOT
                soot >= 35.0 -> DpfHealthLevel.MODERATE
                else -> DpfHealthLevel.OPTIMAL
            }
        }

    companion object {
        const val DEFAULT_ASH_CAPACITY_G = 70.0
    }
}

data class DpfCleanupStep(
    val title: String,
    val command: String,
    val status: CleanupStepStatus,
    val detail: String,
)

data class DpfCleanupReport(
    val outcome: DpfCleanupOutcome,
    val summary: String,
    val beforeSootPct: Double?,
    val afterSootPct: Double?,
    val beforeDiffPressureKpa: Double?,
    val afterDiffPressureKpa: Double?,
    val peakRegenTempC: Double?,
    val steps: List<DpfCleanupStep>,
    val completedAtMs: Long = System.currentTimeMillis(),
)

object DpfDecoder {

    /**
     * Parses SAE J1979 PID 0x7A (DPF Differential Pressure).
     * Standard 5-byte response: 41 7A <flags> <dp_hi> <dp_lo> <inlet_hi> <inlet_lo>
     * ΔP (kPa) = ((B * 256) + C) * 0.01 - 327.68
     * Also gracefully handles 2-byte OEM responses returning direct kPa * 100.
     */
    fun decodeDiffPressureKpa(rawResponse: String): Double? {
        val hex = cleanHexAfterPrefix(rawResponse, listOf("417A", "62F47A")) ?: return null
        return when {
            hex.length >= 6 -> {
                val b = hex.substring(2, 4).toIntOrNull(16) ?: return null
                val c = hex.substring(4, 6).toIntOrNull(16) ?: return null
                val raw = b * 256 + c
                val signed = raw * 0.01 - 327.68
                // If adapter emits unsigned kPa*10 (short positive value), fall back safely
                if (signed < -5.0 && raw in 0..4500) raw * 0.01 else signed.coerceIn(0.0, 120.0)
            }
            hex.length >= 4 -> {
                val a = hex.substring(0, 2).toIntOrNull(16) ?: return null
                val b = hex.substring(2, 4).toIntOrNull(16) ?: return null
                ((a * 256 + b) * 0.01).coerceIn(0.0, 120.0)
            }
            else -> null
        }
    }

    /**
     * Parses SAE J1979 PID 0x7C (DPF Temperature — inlet and outlet sensors).
     * Standard 5-byte response: 41 7C <flags> <in_hi> <in_lo> <out_hi> <out_lo>
     * Temp (°C) = ((hi * 256) + lo) * 0.1 - 40.0
     */
    fun decodeDpfTempsC(rawResponse: String): Pair<Double?, Double?> {
        val hex = cleanHexAfterPrefix(rawResponse, listOf("417C", "62F47C")) ?: return null to null
        val inlet = if (hex.length >= 6) {
            val b = hex.substring(2, 4).toIntOrNull(16)
            val c = hex.substring(4, 6).toIntOrNull(16)
            if (b != null && c != null) ((b * 256 + c) * 0.1 - 40.0).takeIf { it in -30.0..1100.0 } else null
        } else null
        val outlet = if (hex.length >= 10) {
            val d = hex.substring(6, 8).toIntOrNull(16)
            val e = hex.substring(8, 10).toIntOrNull(16)
            if (d != null && e != null) ((d * 256 + e) * 0.1 - 40.0).takeIf { it in -30.0..1100.0 } else null
        } else null
        return inlet to outlet
    }

    /**
     * Parses SAE J1979 PID 0x78 (Exhaust Gas Temp Bank 1 Sensor 1).
     */
    fun decodeEgtTempC(rawResponse: String): Double? {
        val hex = cleanHexAfterPrefix(rawResponse, listOf("4178", "62F478")) ?: return null
        if (hex.length < 6) return null
        val b = hex.substring(2, 4).toIntOrNull(16) ?: return null
        val c = hex.substring(4, 6).toIntOrNull(16) ?: return null
        return ((b * 256 + c) * 0.1 - 40.0).takeIf { it in -30.0..1100.0 }
    }

    /**
     * Parses normalized soot load % from Mode 01 0x8B or UDS DID 222014 (A * 100 / 255).
     */
    fun decodePercentDid(rawResponse: String, prefixes: List<String>): Double? {
        val hex = cleanHexAfterPrefix(rawResponse, prefixes) ?: return null
        if (hex.length < 2) return null
        val a = hex.substring(0, 2).toIntOrNull(16) ?: return null
        return ((a * 100.0) / 255.0).coerceIn(0.0, 100.0)
    }

    /**
     * Parses UDS DID 222015 returning ash mass (grams * 10 in 2 bytes) + distance since regen (km in 2 bytes).
     */
    fun decodeAshAndDistance(rawResponse: String): Pair<Double?, Double?> {
        val hex = cleanHexAfterPrefix(rawResponse, listOf("622015")) ?: return null to null
        val ash = if (hex.length >= 4) {
            val a = hex.substring(0, 2).toIntOrNull(16)
            val b = hex.substring(2, 4).toIntOrNull(16)
            if (a != null && b != null) ((a * 256 + b) * 0.1).coerceIn(0.0, 250.0) else null
        } else null
        val dist = if (hex.length >= 8) {
            val c = hex.substring(4, 6).toIntOrNull(16)
            val d = hex.substring(6, 8).toIntOrNull(16)
            if (c != null && d != null) (c * 256 + d).toDouble() else null
        } else null
        return ash to dist
    }

    /**
     * Evaluates mandatory stationary regeneration safety preconditions before running cleanup.
     */
    fun evaluatePreconditions(
        coolantTempC: Double?,
        speedKmh: Double?,
        batteryVoltageV: Double?,
        activeDtcs: List<DtcRecord>,
        sootLoadPct: Double?,
    ): List<DpfPreconditionCheck> {
        val coolantOk = coolantTempC != null && coolantTempC >= 65.0
        val speedOk = speedKmh != null && speedKmh <= 1.0
        val voltOk = batteryVoltageV == null || batteryVoltageV >= 12.2
        val blockingCodes = activeDtcs.filter { it.code.uppercase(java.util.Locale.US) in setOf("P0217", "P0087", "P0520", "P0524") }
        val dtcOk = blockingCodes.isEmpty()
        val sootWorthRegen = sootLoadPct == null || sootLoadPct >= 20.0

        return listOf(
            DpfPreconditionCheck(
                id = "speed",
                label = "Vehicle Stationary",
                currentValue = speedKmh?.let { String.format(Locale.US, "%.0f km/h", it) } ?: "Unknown",
                requirement = "0 km/h (Park / Neutral + Handbrake)",
                passed = speedOk,
                isBlocker = true,
            ),
            DpfPreconditionCheck(
                id = "coolant",
                label = "Engine Warmed Up",
                currentValue = coolantTempC?.let { String.format(Locale.US, "%.0f °C", it) } ?: "Unknown",
                requirement = "≥ 65 °C coolant temperature",
                passed = coolantOk,
                isBlocker = true,
            ),
            DpfPreconditionCheck(
                id = "voltage",
                label = "Battery / Alternator",
                currentValue = batteryVoltageV?.let { String.format(Locale.US, "%.1f V", it) } ?: "Not read",
                requirement = "≥ 12.2 V system voltage",
                passed = voltOk,
                isBlocker = true,
            ),
            DpfPreconditionCheck(
                id = "dtcs",
                label = "No Critical Engine Blocks",
                currentValue = if (dtcOk) "Clear" else blockingCodes.joinToString { it.code },
                requirement = "No P0217 / P0087 / oil pressure codes",
                passed = dtcOk,
                isBlocker = true,
            ),
            DpfPreconditionCheck(
                id = "soot_need",
                label = "Regen Recommended",
                currentValue = sootLoadPct?.let { String.format(Locale.US, "%.0f%% soot", it) } ?: "Unknown",
                requirement = "≥ 20% soot load (advisory)",
                passed = sootWorthRegen,
                isBlocker = false,
            ),
        )
    }

    private fun cleanHexAfterPrefix(rawResponse: String, prefixes: List<String>): String? {
        if (rawResponse.isBlank()) return null
        val upper = rawResponse.uppercase(Locale.US)
        if (upper.contains("DISCONNECTED") || upper.contains("TIMEOUT") || upper.contains("STOPPED")) return null
        val cleanedLines = ObdPidRegistry.sanitizeResponse(upper)
            .split(Regex("[\r\n]+"))
            .map { it.replace(Regex("[^0-9A-F]"), "") }
            .filter { it.isNotEmpty() && !it.startsWith("7F") }
        for (line in cleanedLines) {
            for (p in prefixes) {
                var searchFrom = 0
                while (searchFrom <= line.length - p.length) {
                    val idx = line.indexOf(p, searchFrom)
                    if (idx < 0) break
                    if (ObdPidRegistry.isValidFrameHeaderPosition(line, idx)) {
                        return line.substring(idx + p.length)
                    }
                    searchFrom = idx + 1
                }
            }
        }
        return null
    }
}
