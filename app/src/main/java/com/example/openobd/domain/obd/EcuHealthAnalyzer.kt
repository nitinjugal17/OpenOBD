package com.example.openobd.domain.obd

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Serializable
enum class HealthDimensionStatus {
    OPTIMAL,
    GOOD,
    WARNING,
    CRITICAL,
}

@Serializable
data class EcuHealthDimension(
    val name: String,
    val score: Int,
    val maxScore: Int,
    val status: HealthDimensionStatus,
    val evidence: String,
)

@Serializable
enum class ActionPriority(val label: String) {
    HIGH("HIGH"),
    MEDIUM("RECOMMENDED"),
    LOW("INFO"),
}

@Serializable
data class EcuRecommendedAction(
    val title: String,
    val priority: ActionPriority,
    val detail: String,
    val commandHint: String? = null,
)

@Serializable
data class EcuBusReliabilityMetrics(
    val avgLatencyMs: Int = 0,
    val maxLatencyMs: Int = 0,
    val jitterMs: Int = 0,
    val probeSuccessCount: Int = 0,
    val probeTotalCount: Int = 0,
    val responseConsistencyPct: Int = 0,
    val voltageMinV: Double? = null,
    val voltageMaxV: Double? = null,
    val voltageDeltaV: Double? = null,
)

@Serializable
data class EcuHealthReport(
    val overallScore: Int,
    val grade: String,
    val reliabilityLabel: String,
    val ecuType: EcuTypeClassification,
    val vendorHint: EcuVendorHint,
    val complianceLabel: String,
    val indianMarketNote: String? = null,
    val dimensions: List<EcuHealthDimension>,
    val metrics: EcuBusReliabilityMetrics,
    val recommendedActions: List<EcuRecommendedAction>,
    val summary: String,
)

/**
 * Pure-Kotlin software ECU reliability & health auditor.
 * Combines real measured OBD-II bus telemetry (latency, jitter, error rate, voltage stability)
 * with Mode 01/02/09 identity, fault state, and ECU-type-specific maintenance guidance.
 */
object EcuHealthAnalyzer {

    fun analyze(
        ecuInfo: EcuDeepInfo,
        metrics: EcuBusReliabilityMetrics,
        storedDtcCount: Int = ecuInfo.milReadiness?.storedDtcCount ?: 0,
        pendingDtcCount: Int = 0,
        permanentDtcCount: Int = 0,
    ): EcuHealthReport {
        val ecuType = IndianAndGlobalVehicleDatabase.classifyEcuType(
            fuelTypeLabel = ecuInfo.fuelTypeLabel,
            milCompressionIgnition = ecuInfo.milReadiness?.compressionIgnition,
            ecuName = ecuInfo.ecuName,
            detectedModules = ecuInfo.detectedModules,
            obdStandardLabel = ecuInfo.obdStandardLabel,
        )
        val vendorHint = IndianAndGlobalVehicleDatabase.inferVendorFamily(
            calibrationId = ecuInfo.calibrationId,
            hardwarePartNumber = ecuInfo.hardwarePartNumber,
            ecuName = ecuInfo.ecuName,
            manufacturer = ecuInfo.vinInfo?.manufacturer,
        )
        val compliance = IndianAndGlobalVehicleDatabase.inferComplianceLabel(
            obdStandardLabel = ecuInfo.obdStandardLabel,
            region = ecuInfo.vinInfo?.region,
            manufacturer = ecuInfo.vinInfo?.manufacturer,
        )
        val indianProfile = IndianAndGlobalVehicleDatabase.lookupIndianProfile(ecuInfo.vinInfo?.manufacturer)

        // 1. Communication Reliability (25 pts)
        val commScore = if (metrics.probeTotalCount == 0) {
            15 // not swept yet
        } else {
            val successScore = (metrics.probeSuccessCount.toDouble() / metrics.probeTotalCount.toDouble()) * 14.0
            val latencyPenalty = when {
                metrics.avgLatencyMs <= 120 -> 0.0
                metrics.avgLatencyMs <= 260 -> 2.0
                metrics.avgLatencyMs <= 450 -> 5.0
                else -> 8.0
            }
            val jitterPenalty = when {
                metrics.jitterMs <= 60 -> 0.0
                metrics.jitterMs <= 150 -> 2.0
                else -> 4.0
            }
            val bonus = 11.0 - latencyPenalty - jitterPenalty
            (successScore + bonus.coerceAtLeast(0.0)).roundToInt().coerceIn(0, 25)
        }
        val commStatus = statusOf(commScore, 25)
        val commEvidence = if (metrics.probeTotalCount > 0) {
            "${metrics.probeSuccessCount}/${metrics.probeTotalCount} replies · avg ${metrics.avgLatencyMs}ms · jitter ${metrics.jitterMs}ms"
        } else {
            "No bus ping sweep recorded yet"
        }

        // 2. Power & Voltage Stability (20 pts)
        val volt = ecuInfo.batteryVoltageV ?: metrics.voltageMaxV
        val delta = metrics.voltageDeltaV ?: 0.0
        val powerScore = when {
            volt == null -> 10
            volt in 13.2..14.8 && delta <= 0.35 -> 20
            volt in 12.2..14.9 && delta <= 0.55 -> 16
            volt in 11.8..15.1 -> 11
            else -> 4
        }
        val powerStatus = statusOf(powerScore, 20)
        val powerEvidence = when {
            volt == null -> "Voltage unavailable (check ATRV / 0142)"
            metrics.voltageDeltaV != null ->
                String.format(Locale.US, "%.2f V (swing %.2f V)", volt, delta)
            else -> String.format(Locale.US, "%.2f V nominal", volt)
        }

        // 3. Identity & Firmware Integrity (15 pts)
        var idScore = 0
        val idParts = mutableListOf<String>()
        if (ecuInfo.vinInfo != null) {
            if (ecuInfo.vinInfo.checkDigitValid == true) {
                idScore += 6
                idParts.add("VIN valid")
            } else {
                idScore += 3
                idParts.add("VIN checksum warn")
            }
        }
        if (!ecuInfo.calibrationId.isNullOrBlank()) {
            idScore += 4
            idParts.add("Cal ID OK")
        }
        if (!ecuInfo.cvn.isNullOrBlank()) {
            idScore += 3
            idParts.add("CVN OK")
        }
        if (!ecuInfo.ecuName.isNullOrBlank() || !ecuInfo.hardwarePartNumber.isNullOrBlank()) {
            idScore += 2
            idParts.add("ECU ID OK")
        }
        idScore = idScore.coerceIn(0, 15)
        val idStatus = statusOf(idScore, 15)
        val idEvidence = if (idParts.isEmpty()) "Limited Mode 09 identity exposed" else idParts.joinToString(" · ")

        // 4. Fault & Readiness Health (25 pts)
        val milOn = ecuInfo.milReadiness?.milOn == true
        var faultScore = 25
        if (milOn) faultScore -= 10
        faultScore -= (storedDtcCount * 4).coerceAtMost(10)
        faultScore -= (pendingDtcCount * 2).coerceAtMost(4)
        faultScore -= (permanentDtcCount * 3).coerceAtMost(6)
        if (!ecuInfo.freezeFrameDtc.isNullOrBlank()) faultScore -= 2
        faultScore = faultScore.coerceIn(0, 25)
        val faultStatus = statusOf(faultScore, 25)
        val faultEvidence = "MIL ${if (milOn) "ON" else "OFF"} · S:$storedDtcCount P:$pendingDtcCount 0A:$permanentDtcCount"

        // 5. Post-Clear & Bus Topology Maturity (15 pts)
        val readiness = ecuInfo.milReadiness
        var maturityScore = 8
        if (readiness != null && readiness.supportedCount > 0) {
            val ratio = readiness.completeCount.toDouble() / readiness.supportedCount.toDouble()
            maturityScore = (ratio * 11.0).roundToInt()
        }
        if (ecuInfo.detectedModules.size >= 2) maturityScore += 4
        else if (ecuInfo.detectedModules.isNotEmpty()) maturityScore += 2
        if ((ecuInfo.distanceSinceClearKm ?: 99.0) < 25.0) maturityScore = (maturityScore - 3).coerceAtLeast(2)
        maturityScore = maturityScore.coerceIn(0, 15)
        val maturityStatus = statusOf(maturityScore, 15)
        val maturityEvidence = buildString {
            if (readiness != null) append("${readiness.completeCount}/${readiness.supportedCount} monitors ready")
            else append("Readiness N/A")
            if (ecuInfo.detectedModules.isNotEmpty()) append(" · ${ecuInfo.detectedModules.size} ECU(s)")
        }

        val dimensions = listOf(
            EcuHealthDimension("Bus & Timing Reliability", commScore, 25, commStatus, commEvidence),
            EcuHealthDimension("Power & Voltage Stability", powerScore, 20, powerStatus, powerEvidence),
            EcuHealthDimension("Identity & Firmware Integrity", idScore, 15, idStatus, idEvidence),
            EcuHealthDimension("Faults & MIL Status", faultScore, 25, faultStatus, faultEvidence),
            EcuHealthDimension("Readiness & Module Health", maturityScore, 15, maturityStatus, maturityEvidence),
        )

        val total = dimensions.sumOf { it.score }.coerceIn(0, 100)
        val (grade, label) = when {
            total >= 90 -> "A" to "EXCELLENT"
            total >= 78 -> "B" to "GOOD"
            total >= 62 -> "C" to "FAIR"
            total >= 45 -> "D" to "DEGRADED"
            else -> "F" to "POOR / ATTENTION"
        }

        val actions = buildRecommendedActions(
            ecuType = ecuType,
            ecuInfo = ecuInfo,
            metrics = metrics,
            storedDtcCount = storedDtcCount,
            pendingDtcCount = pendingDtcCount,
            permanentDtcCount = permanentDtcCount,
            indianProfile = indianProfile,
        )

        val summary = when (grade) {
            "A" -> "Healthy ${ecuType.displayName} with clean communication, stable power, and verified software ID."
            "B" -> "Reliable ECU operation with minor warnings or incomplete monitors worth checking."
            "C" -> "Moderate health score — address flagged voltage, fault codes, or incomplete drive-cycle monitors."
            "D" -> "Degraded ECU reliability detected — resolve high-priority electrical or fault items before clearing/flashing."
            else -> "Critical ECU/bus attention required — verify battery, ground straps, and active fault codes immediately."
        }

        return EcuHealthReport(
            overallScore = total,
            grade = grade,
            reliabilityLabel = label,
            ecuType = ecuType,
            vendorHint = vendorHint,
            complianceLabel = compliance,
            indianMarketNote = indianProfile?.diagnosticNotes,
            dimensions = dimensions,
            metrics = metrics,
            recommendedActions = actions,
            summary = summary,
        )
    }

    fun computeMetricsFromSamples(
        latenciesMs: List<Long>,
        successCount: Int,
        totalCount: Int,
        voltageSamples: List<Double>,
    ): EcuBusReliabilityMetrics {
        val avg = if (latenciesMs.isEmpty()) 0 else latenciesMs.average().roundToInt()
        val max = latenciesMs.maxOrNull()?.toInt() ?: 0
        val min = latenciesMs.minOrNull()?.toInt() ?: 0
        val jitter = (max - min).coerceAtLeast(0)
        val consistency = if (totalCount == 0) 0 else ((successCount * 100.0) / totalCount).roundToInt()
        val vMin = voltageSamples.minOrNull()
        val vMax = voltageSamples.maxOrNull()
        val vDelta = if (vMin != null && vMax != null) abs(vMax - vMin) else null
        return EcuBusReliabilityMetrics(
            avgLatencyMs = avg,
            maxLatencyMs = max,
            jitterMs = jitter,
            probeSuccessCount = successCount,
            probeTotalCount = totalCount,
            responseConsistencyPct = consistency,
            voltageMinV = vMin,
            voltageMaxV = vMax,
            voltageDeltaV = vDelta,
        )
    }

    private fun statusOf(score: Int, maxScore: Int): HealthDimensionStatus {
        val pct = if (maxScore <= 0) 0.0 else score.toDouble() / maxScore.toDouble()
        return when {
            pct >= 0.85 -> HealthDimensionStatus.OPTIMAL
            pct >= 0.68 -> HealthDimensionStatus.GOOD
            pct >= 0.45 -> HealthDimensionStatus.WARNING
            else -> HealthDimensionStatus.CRITICAL
        }
    }

    private fun buildRecommendedActions(
        ecuType: EcuTypeClassification,
        ecuInfo: EcuDeepInfo,
        metrics: EcuBusReliabilityMetrics,
        storedDtcCount: Int,
        pendingDtcCount: Int,
        permanentDtcCount: Int,
        indianProfile: IndianMarketProfile?,
    ): List<EcuRecommendedAction> {
        val out = mutableListOf<EcuRecommendedAction>()

        // Voltage & bus health checks
        val v = ecuInfo.batteryVoltageV ?: metrics.voltageMaxV
        if (v != null && v < 12.2) {
            out.add(
                EcuRecommendedAction(
                    title = "Charge Battery & Check Grounds",
                    priority = ActionPriority.HIGH,
                    detail = "Supply voltage is ${String.format(Locale.US, "%.2f V", v)}. Low voltage triggers phantom DTCs and corrupts ECU resets/writes.",
                    commandHint = "ATRV",
                )
            )
        } else if (v != null && v > 14.9) {
            out.add(
                EcuRecommendedAction(
                    title = "Inspect Alternator Voltage Regulator",
                    priority = ActionPriority.HIGH,
                    detail = "Over-voltage (${String.format(Locale.US, "%.2f V", v)}) risks damaging ECU capacitors and sensors.",
                    commandHint = "0142",
                )
            )
        }
        if ((metrics.voltageDeltaV ?: 0.0) > 0.55) {
            out.add(
                EcuRecommendedAction(
                    title = "Inspect Battery Terminals & Alternator Ripple",
                    priority = ActionPriority.MEDIUM,
                    detail = "Voltage swung ${String.format(Locale.US, "%.2f V", metrics.voltageDeltaV)} during bus sweep; clean chassis/ECU earth straps.",
                )
            )
        }
        if (metrics.probeTotalCount > 0 && metrics.responseConsistencyPct < 90) {
            out.add(
                EcuRecommendedAction(
                    title = "Stabilize OBD-II Connection / Protocol",
                    priority = ActionPriority.HIGH,
                    detail = "Only ${metrics.responseConsistencyPct}% of reliability pings answered cleanly. Reseat adapter or test explicit CAN/KWP protocol (ATSP6/ATSP7/ATSP3).",
                    commandHint = "ATDP",
                )
            )
        } else if (metrics.avgLatencyMs > 300) {
            out.add(
                EcuRecommendedAction(
                    title = "High Adapter Latency (${metrics.avgLatencyMs} ms)",
                    priority = ActionPriority.MEDIUM,
                    detail = "Slow Bluetooth/clone ELM327 adapter detected. Avoid sending write/flash commands over high-jitter links.",
                )
            )
        }

        // Fault & readiness checks
        if (ecuInfo.milReadiness?.milOn == true || storedDtcCount > 0 || pendingDtcCount > 0) {
            out.add(
                EcuRecommendedAction(
                    title = "Diagnose & Repair Before Clearing Codes",
                    priority = ActionPriority.HIGH,
                    detail = "Active faults detected (Stored: $storedDtcCount, Pending: $pendingDtcCount). Inspect freeze frame (${ecuInfo.freezeFrameDtc ?: "none"}) and live trims first.",
                    commandHint = "03 / 020200",
                )
            )
        }
        if (permanentDtcCount > 0) {
            out.add(
                EcuRecommendedAction(
                    title = "Complete Drive Cycle for Permanent Codes",
                    priority = ActionPriority.MEDIUM,
                    detail = "$permanentDtcCount Mode 0A permanent code(s) remain locked until the ECU passes self-tests over normal driving.",
                    commandHint = "0A",
                )
            )
        }
        val readiness = ecuInfo.milReadiness
        if (readiness != null && !readiness.allReady && readiness.supportedCount > 0) {
            val incNames = readiness.incompleteMonitors.joinToString(", ") { it.name }
            out.add(
                EcuRecommendedAction(
                    title = "Complete Emission Readiness Monitors",
                    priority = ActionPriority.MEDIUM,
                    detail = "Incomplete: $incNames. Mix cold start, steady 60–90 km/h cruise, and light decel before PUC/emission inspection.",
                    commandHint = "0101",
                )
            )
        }
        if (ecuInfo.vinInfo?.checkDigitValid == false) {
            out.add(
                EcuRecommendedAction(
                    title = "Verify VIN / Possible ECU Swap",
                    priority = ActionPriority.MEDIUM,
                    detail = "ISO 3779 check digit mismatch on ${ecuInfo.vinInfo.vin}. Note: some Indian/European/Asian non-NA VINs omit check digits; verify against RC/windshield.",
                )
            )
        }

        // ECU-Type-Specific Action Playbook
        when (ecuType) {
            EcuTypeClassification.DIESEL_CRDI_ECM -> {
                out.add(
                    EcuRecommendedAction(
                        title = "Diesel CRDi / DPF / SCR Health Check",
                        priority = ActionPriority.LOW,
                        detail = "Check rail pressure stability, EGR valve position, DPF soot/ash accumulation, and AdBlue/DEF level. Avoid frequent short trips that abort DPF regeneration (BS6 diesels).",
                    )
                )
            }
            EcuTypeClassification.CNG_LPG_BIFUEL_ECM -> {
                out.add(
                    EcuRecommendedAction(
                        title = "CNG / LPG Bifuel Calibration Check",
                        priority = ActionPriority.LOW,
                        detail = "Compare STFT/LTFT fuel trims on Petrol vs CNG/LPG mode. Large trim divergence (> ±12%) indicates clogged gas filter, injector wear, or reducer pressure drift.",
                        commandHint = "0106 / 0107",
                    )
                )
            }
            EcuTypeClassification.HYBRID_POWERTRAIN_ECU -> {
                out.add(
                    EcuRecommendedAction(
                        title = "Hybrid HV Controller & Cooling Check",
                        priority = ActionPriority.LOW,
                        detail = "Verify both Engine ECM (7E8) and HV Controller (7EA) respond, keep HV battery intake fan filter clean, and monitor 12V auxiliary battery health separately.",
                        commandHint = "ATH1 / 0100",
                    )
                )
            }
            EcuTypeClassification.EV_VCU_BMS -> {
                out.add(
                    EcuRecommendedAction(
                        title = "EV VCU / BMS & 12V Aux Check",
                        priority = ActionPriority.LOW,
                        detail = "Standard OBD-II emits limited PIDs on EVs. Monitor 12V auxiliary battery carefully (weak 12V triggers cascading EV warnings) and use OEM UDS DIDs for cell voltage balance.",
                        commandHint = "ATRV / 22F190",
                    )
                )
            }
            EcuTypeClassification.GASOLINE_EFI_ECM -> {
                out.add(
                    EcuRecommendedAction(
                        title = "Gasoline EFI Trim & Ignition Health Check",
                        priority = ActionPriority.LOW,
                        detail = "Verify coolant reaches 88–96°C, idle STFT+LTFT stay within ±8%, and inspect spark plugs/MAF/throttle body if load or idle fluctuates.",
                        commandHint = "0105 / 0110",
                    )
                )
            }
            EcuTypeClassification.UNKNOWN_GENERIC_ECU -> {
                out.add(
                    EcuRecommendedAction(
                        title = "Run Full Deep Scan With Ignition ON",
                        priority = ActionPriority.LOW,
                        detail = "Fuel type or ECU metadata was incomplete. Confirm ignition ON and rescan or try switching ATSP protocol manually for older KWP/ISO cars.",
                        commandHint = "0151 / 0902",
                    )
                )
            }
        }

        if (indianProfile != null) {
            out.add(
                EcuRecommendedAction(
                    title = "${indianProfile.brandName} Platform Guidance",
                    priority = ActionPriority.LOW,
                    detail = indianProfile.diagnosticNotes,
                )
            )
        }

        return out
    }
}
