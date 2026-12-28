package com.example.openobd.domain.car3d

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.egt.EgtMonitorUiState
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DetectedFuelType
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.EcuDeepInfo
import com.example.openobd.domain.obd.VehicleDetectionResult
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class FourStrokePhase(val shortLabel: String, val displayLabel: String) {
    INTAKE("INT", "Intake"),
    COMPRESSION("CMP", "Compression"),
    POWER("PWR", "Power"),
    EXHAUST("EXH", "Exhaust"),
}

enum class CylinderHealthStatus(val label: String) {
    HEALTHY("OK"),
    WATCH("WATCH"),
    MISFIRE("MISFIRE"),
    INJECTOR_FAULT("INJ FAULT"),
    TIMING_WARN("TIMING"),
    OFFLINE("OFF"),
}

data class EngineGeometrySpec(
    val layoutLabel: String,
    val cylinderCount: Int,
    val valvetrainLabel: String,
    val firingOrder: List<Int>,
    val displacementLiters: Double,
    val boreMm: Double,
    val strokeMm: Double,
    val connectingRodMm: Double,
    val compressionRatio: Double,
    val intakeValveLiftMaxMm: Double,
    val exhaustValveLiftMaxMm: Double,
    val pistonCount: Int = cylinderCount,
    val valveCount: Int = cylinderCount * 4,
    val sparkCount: Int = cylinderCount,
    val glowPlugCount: Int = 0,
    val injectorCount: Int = cylinderCount,
    val injectorTypeLabel: String = "MPFi",
    val hasDualIntake: Boolean = false,
    val hasDualBank: Boolean = false,
    val dualIntakeEvidence: String = "Single intake plenum",
    val specSourceLabel: String = "Fuel Default",
    val engineCodeLabel: String = "",
    val isEstimatedSpec: Boolean = true,
) {
    val sweptVolumePerCylCc: Double
        get() = (PI / 4.0) * (boreMm / 10.0).pow(2) * (strokeMm / 10.0)

    val totalDisplacementCc: Double
        get() = sweptVolumePerCylCc * cylinderCount

    val boreToStrokeRatio: Double
        get() = if (strokeMm > 0.0) boreMm / strokeMm else 1.0

    val geometryCharacter: String
        get() = when {
            boreToStrokeRatio > 1.04 -> "Oversquare (High-RPM)"
            boreToStrokeRatio < 0.96 -> "Undersquare (Low-End Torque)"
            else -> "Square (Balanced)"
        }

    val clearanceVolumeCc: Double
        get() = sweptVolumePerCylCc / (compressionRatio - 1.0).coerceAtLeast(1.0)

    val firingOrderText: String
        get() = firingOrder.joinToString("-")
}

data class CylinderLiveState(
    val cylinderNumber: Int, // 1-indexed
    val crankAngleDeg: Double, // 0..720° in 4-stroke cycle
    val phase: FourStrokePhase,
    val pistonDisplacementMm: Double, // 0 = TDC, strokeMm = BDC
    val pistonNormalized: Float, // 0f = TDC (top), 1f = BDC (bottom)
    val pistonInstantSpeedMs: Double,
    val intakeValveLiftMm: Double,
    val exhaustValveLiftMm: Double,
    val intakeValveNormalized: Float, // 0f closed .. 1f full lift
    val exhaustValveNormalized: Float, // 0f closed .. 1f full lift
    val chamberVolumeCc: Double,
    val sparkOrInjectionActive: Boolean,
    val estimatedPeakBar: Double?,
    val health: CylinderHealthStatus,
    val relatedDtcs: List<String>,
    val issueSummary: String,
)

data class EngineInternalsSnapshot(
    val spec: EngineGeometrySpec,
    val fuelType: DetectedFuelType,
    val isConnected: Boolean,
    val isSimulated: Boolean,
    val isElectricMotor: Boolean,
    val rpm: Double?,
    val meanPistonSpeedMs: Double?,
    val maxPistonSpeedMs: Double?,
    val timingAdvanceDeg: Double?,
    val timingBasis: ValueBasis,
    val mapKpa: Double?,
    val mafGps: Double?,
    val engineLoadPct: Double?,
    val coolantTempC: Double?,
    val fuelTrimPct: Double?,
    val cycleCrankAngleDeg: Double, // 0..720°
    val effectiveCompressionBarEst: Double?,
    val valveTimingStatus: String,
    val camshaftIssueCodes: List<String>,
    val cylinders: List<CylinderLiveState>,
    val engineIssues: List<String>,
    val hasDualIntake: Boolean = spec.hasDualIntake,
    val hasDualBank: Boolean = spec.hasDualBank,
)

/**
 * Pure-Kotlin 4-stroke slider-crank kinematic calculator for real-time visualization of
 * bore, stroke, connecting rod ratio, piston displacement/velocity, intake/exhaust valve
 * lift curves, chamber volume V(θ), peak cylinder pressure estimate, hardware counts
 * (pistons/valves/sparks/glows/injectors), dual air intake / dual-bank detection, and
 * per-cylinder DTC faults.
 */
object EngineInternalsCalculator {

    private val BANK2_AND_DUAL_PIDS: Map<Int, String> = mapOf(
        0x08 to "0108 STFT B2",
        0x09 to "0109 LTFT B2",
        0x18 to "0118 O2 B2S1",
        0x19 to "0119 O2 B2S2",
        0x1A to "011A O2 B2S3",
        0x1B to "011B O2 B2S4",
        0x28 to "0128 WR-O2 B2S1",
        0x29 to "0129 WR-O2 B2S2",
        0x38 to "0138 WR-O2 B2S1",
        0x39 to "0139 WR-O2 B2S2",
        0x3E to "013E Cat B2S1",
        0x3F to "013F Cat B2S2",
        0x66 to "0166 Dual MAF",
        0x67 to "0167 Dual ECT",
        0x68 to "0168 Dual IAT",
        0x69 to "0169 Dual O2",
        0x79 to "0179 EGT B2",
    )

    private val ENGINE_CODE_DISPLACEMENT: List<Pair<Regex, Pair<Double, String>>> = listOf(
        Regex("""\bJ35[A-Z0-9]*\b""") to (3.5 to "V6"),
        Regex("""\bJ32[A-Z0-9]*\b""") to (3.2 to "V6"),
        Regex("""\bJ30[A-Z0-9]*\b""") to (3.0 to "V6"),
        Regex("""\bK24[A-Z0-9]*\b""") to (2.4 to "I4"),
        Regex("""\bK20[A-Z0-9]*\b""") to (2.0 to "I4"),
        Regex("""\bR20[A-Z0-9]*\b""") to (2.0 to "I4"),
        Regex("""\bR18[A-Z0-9]*\b""") to (1.8 to "I4"),
        Regex("""\bL15[A-Z0-9]*\b""") to (1.5 to "I4"),
        Regex("""\bL12[A-Z0-9]*\b""") to (1.2 to "I4"),
        Regex("""\bK15[A-Z0-9]*\b""") to (1.5 to "I4"),
        Regex("""\bK12[A-Z0-9]*\b""") to (1.2 to "I4"),
        Regex("""\bZ12E\b""") to (1.2 to "I3"),
        Regex("""\bK10[A-Z0-9]*\b""") to (1.0 to "I3"),
        Regex("""\bB58[A-Z0-9]*\b""") to (3.0 to "I6"),
        Regex("""\bB48[A-Z0-9]*\b""") to (2.0 to "I4"),
        Regex("""\bB47[A-Z0-9]*\b""") to (2.0 to "I4"),
        Regex("""\bOM654[A-Z0-9]*\b""") to (2.0 to "I4"),
        Regex("""\bM254[A-Z0-9]*\b""") to (2.0 to "I4"),
        Regex("""\bEA888\b""") to (2.0 to "I4"),
        Regex("""\b1GD[A-Z0-9\-]*\b""") to (2.8 to "I4"),
        Regex("""\b2GD[A-Z0-9\-]*\b""") to (2.4 to "I4"),
        Regex("""\bA25A[A-Z0-9\-]*\b""") to (2.5 to "I4"),
        Regex("""\bM20A[A-Z0-9\-]*\b""") to (2.0 to "I4"),
        Regex("""\b2TR[A-Z0-9\-]*\b""") to (2.7 to "I4"),
        Regex("""\bFB25[A-Z0-9]*\b""") to (2.5 to "H4"),
        Regex("""\bFA24[A-Z0-9]*\b""") to (2.4 to "H4"),
        Regex("""\b2GR[A-Z0-9\-]*\b""") to (3.5 to "V6"),
        Regex("""\bVQ35[A-Z0-9]*\b""") to (3.5 to "V6"),
        Regex("""\bVQ37[A-Z0-9]*\b""") to (3.7 to "V6"),
    )

    fun resolveSpec(
        displacementLitersHint: Double?,
        detectedVehicle: VehicleDetectionResult,
        vehicleProfile: VehicleProfile? = null,
        caruspexEngineText: String = "",
        oilCatalogEngine: String = "",
        ecuInfo: EcuDeepInfo? = null,
        supportedPids: Set<Int> = emptySet(),
        isUserDisplacementOverride: Boolean = false,
    ): EngineGeometrySpec {
        val isEv = detectedVehicle.fuelType == DetectedFuelType.EV
        val isDiesel = detectedVehicle.fuelType.isCompressionIgnition
        val isTurbo = detectedVehicle.fuelType == DetectedFuelType.TURBO_PETROL
        val allSupportedPids = if (supportedPids.isNotEmpty()) supportedPids else ecuInfo?.supportedMode01Pids.orEmpty()

        val cardEngine = vehicleProfile?.engine?.trim().orEmpty()
        val detEngine = detectedVehicle.engineHint.trim()
        val caruText = caruspexEngineText.trim()
        val oilText = oilCatalogEngine.trim()
        val ecuBlob = listOfNotNull(ecuInfo?.ecuName, ecuInfo?.calibrationId, ecuInfo?.hardwarePartNumber, ecuInfo?.softwareVersion)
            .joinToString(" ")
        val vehicleContextBlob = listOf(cardEngine, detEngine, caruText, oilText, ecuBlob, detectedVehicle.model, vehicleProfile?.model.orEmpty())
            .joinToString(" ")
        val lowBlob = vehicleContextBlob.lowercase(Locale.US)

        // Resolve displacement & source in strict priority order:
        // 1. Saved Vehicle Card -> 2. Detected/Caruspex engine hint -> 3. Oil Catalog -> 4. ECU Hint -> 5. User Dyno override -> 6. Fuel Default
        var chosenDisp: Double? = null
        var layoutFromCode: String? = null
        var specSource = "Fuel Default"
        var engineCode = ""

        if (isEv) {
            return EngineGeometrySpec(
                layoutLabel = "EV",
                cylinderCount = 0,
                valvetrainLabel = "Electric Drive Motor",
                firingOrder = emptyList(),
                displacementLiters = 0.0,
                boreMm = 0.0,
                strokeMm = 0.0,
                connectingRodMm = 0.0,
                compressionRatio = 0.0,
                intakeValveLiftMaxMm = 0.0,
                exhaustValveLiftMaxMm = 0.0,
                pistonCount = 0,
                valveCount = 0,
                sparkCount = 0,
                glowPlugCount = 0,
                injectorCount = 0,
                injectorTypeLabel = "None (BEV)",
                hasDualIntake = false,
                hasDualBank = false,
                dualIntakeEvidence = "No intake / BEV powertrain",
                specSourceLabel = if (cardEngine.isNotBlank()) "Vehicle Card" else "OBD Fuel Profile",
                engineCodeLabel = cardEngine.ifBlank { oilText.ifBlank { "BEV" } },
                isEstimatedSpec = false,
            )
        }

        val preVinCandidates: List<Pair<String, String>> = listOf(
            cardEngine to "Vehicle Card",
            detEngine to (if (detectedVehicle.matchedCaruspexGen != null) "Caruspex" else "Vehicle Card"),
            caruText to "Caruspex",
        )
        for ((text, label) in preVinCandidates) {
            if (text.isBlank()) continue
            val dispFromNum = inferDisplacementFromText(text)
            val codeHit = inferFromEngineCode(text)
            if (dispFromNum != null) {
                chosenDisp = dispFromNum
                layoutFromCode = codeHit?.second ?: inferLayoutFromText(text)
                specSource = label
                engineCode = extractEngineCodeLabel(text)
                break
            } else if (codeHit != null) {
                chosenDisp = codeHit.first
                layoutFromCode = codeHit.second
                specSource = label
                engineCode = extractEngineCodeLabel(text)
                break
            }
        }

        // Honda Accord 1HGCM8 VIN pattern (2003–2007 3.0L V6 J30A) beats generic oil-catalog fallback for newer gens
        if (chosenDisp == null && detectedVehicle.vin.startsWith("1HGCM8", ignoreCase = true)) {
            chosenDisp = 3.0
            layoutFromCode = "V6"
            specSource = "VIN Pattern"
            engineCode = "J30A (V6)"
        }

        if (chosenDisp == null) {
            val fallbackCandidates: List<Pair<String, String>> = listOf(
                oilText to "Oil Catalog",
                ecuBlob to "ECU Hint",
            )
            for ((text, label) in fallbackCandidates) {
                if (text.isBlank()) continue
                val dispFromNum = inferDisplacementFromText(text)
                val codeHit = inferFromEngineCode(text)
                if (dispFromNum != null) {
                    chosenDisp = dispFromNum
                    layoutFromCode = codeHit?.second ?: inferLayoutFromText(text)
                    specSource = label
                    engineCode = extractEngineCodeLabel(text)
                    break
                } else if (codeHit != null) {
                    chosenDisp = codeHit.first
                    layoutFromCode = codeHit.second
                    specSource = label
                    engineCode = extractEngineCodeLabel(text)
                    break
                }
            }
        }

        if (chosenDisp == null && isUserDisplacementOverride && displacementLitersHint != null && displacementLitersHint in 0.6..8.0) {
            chosenDisp = displacementLitersHint
            specSource = "Dyno Override"
        }
        if (chosenDisp == null && displacementLitersHint != null && displacementLitersHint in 0.6..8.0 && cardEngine.isBlank() && caruText.isBlank() && oilText.isBlank()) {
            // Legacy fallback only when NO vehicle card / Caruspex / Oil catalog / VIN pattern matched
            chosenDisp = displacementLitersHint
            specSource = "Dyno Config"
        }

        val rawDisp = chosenDisp ?: when (detectedVehicle.fuelType) {
            DetectedFuelType.DIESEL -> 2.0
            DetectedFuelType.TURBO_PETROL -> 1.5
            DetectedFuelType.CNG, DetectedFuelType.LPG -> 1.2
            else -> 1.8
        }
        if (engineCode.isBlank()) {
            engineCode = listOf(cardEngine, detEngine, caruText, oilText).firstOrNull { it.isNotBlank() }?.take(24).orEmpty()
        }

        val explicitLayout = layoutFromCode ?: inferLayoutFromText(vehicleContextBlob)
        val has3CylText = Regex("""\b(3[\s-]?cyl|i3|1\.0l\s+k10|z12e|revotron\s+1\.2)\b""", RegexOption.IGNORE_CASE).containsMatchIn(vehicleContextBlob)
        val hasI6Text = Regex("""\b(i6|inline[\s-]?6|straight[\s-]?6|b58)\b""", RegexOption.IGNORE_CASE).containsMatchIn(vehicleContextBlob)
        val hasV6Text = Regex("""\b(v6|vr6|j30|j32|j35|2gr|vq35|vq37)\b""", RegexOption.IGNORE_CASE).containsMatchIn(vehicleContextBlob)
        val hasV8Text = Regex("""\b(v8|coyote|ecotec3|hemi|ls3|ls1)\b""", RegexOption.IGNORE_CASE).containsMatchIn(vehicleContextBlob)
        val hasH4Text = Regex("""\b(boxer|flat[\s-]?4|h4|fb25|fa24|ej25)\b""", RegexOption.IGNORE_CASE).containsMatchIn(vehicleContextBlob)
        val hasH6Text = Regex("""\b(flat[\s-]?6|h6)\b""", RegexOption.IGNORE_CASE).containsMatchIn(vehicleContextBlob)

        val (cylCount, layout, order) = when {
            explicitLayout == "V8" || hasV8Text -> Triple(8, "V8", listOf(1, 8, 4, 3, 6, 5, 7, 2))
            explicitLayout == "H6" || hasH6Text -> Triple(6, "H6", listOf(1, 6, 2, 4, 3, 5))
            explicitLayout == "I6" || hasI6Text -> Triple(6, "I6", listOf(1, 5, 3, 6, 2, 4))
            explicitLayout == "V6" || hasV6Text -> Triple(6, "V6", listOf(1, 4, 2, 5, 3, 6))
            explicitLayout == "H4" || hasH4Text -> Triple(4, "H4", listOf(1, 3, 2, 4))
            explicitLayout == "I3" || has3CylText -> Triple(3, "I3", listOf(1, 2, 3))
            explicitLayout == "I4" -> Triple(4, "I4", listOf(1, 3, 4, 2))
            rawDisp <= 1.08 -> Triple(3, "I3", listOf(1, 2, 3))
            rawDisp <= 2.55 -> Triple(4, "I4", listOf(1, 3, 4, 2))
            rawDisp <= 3.85 -> Triple(6, "V6", listOf(1, 4, 2, 5, 3, 6))
            else -> Triple(8, "V8", listOf(1, 8, 4, 3, 6, 5, 7, 2))
        }

        // Detect dual air intake & dual-bank architecture from OBD supported PIDs + layout/text
        val dualPidEvidence = allSupportedPids.sorted().mapNotNull { pid -> BANK2_AND_DUAL_PIDS[pid] }
        val dualBankFromPids = allSupportedPids.any { it in setOf(0x08, 0x09, 0x18, 0x19, 0x1A, 0x1B, 0x28, 0x29, 0x38, 0x39, 0x3E, 0x3F, 0x79) }
        val dualIntakeFromPids = 0x66 in allSupportedPids || 0x68 in allSupportedPids
        val dualIntakeFromText = Regex("""(dual[\s-]?intake|twin[\s-]?intake|twin[\s-]?turbo|bi[\s-]?turbo|biturbo|twin[\s-]?scroll)""", RegexOption.IGNORE_CASE).containsMatchIn(vehicleContextBlob)
        val hasDualBank = dualBankFromPids || layout in setOf("V6", "V8", "H4", "H6")
        val hasDualIntake = dualIntakeFromPids || dualIntakeFromText || layout in setOf("V6", "V8", "H6")
        val dualIntakeEvidence = buildList {
            if (dualPidEvidence.isNotEmpty()) add("OBD PIDs: ${dualPidEvidence.take(4).joinToString(", ")}")
            if (layout in setOf("V6", "V8", "H6")) add("$layout dual-bank geometry")
            if (dualIntakeFromText) add("Twin/Dual intake or bi-turbo spec")
        }.joinToString(" · ").ifBlank { "Single intake plenum (Bank 1)" }

        // Hardware counts: pistons, valves, spark/glow plugs, injectors
        val isTwinSpark = Regex("""(twin[\s-]?spark|i-dsi|idsi|dual[\s-]?spark|dts-i|hemi)""", RegexOption.IGNORE_CASE).containsMatchIn(lowBlob)
        val isBiFuel = detectedVehicle.fuelType in setOf(DetectedFuelType.CNG, DetectedFuelType.LPG) ||
            Regex("""\b(cng|lpg|bi-fuel|bifuel)\b""").containsMatchIn(lowBlob)
        val isDualInjection = Regex("""(d-4s|d4s|dual[\s-]?inj|dualjet|mpi\+gdi|port\+direct)""", RegexOption.IGNORE_CASE).containsMatchIn(lowBlob)
        val is2ValvePerCyl = isTwinSpark && lowBlob.contains("i-dsi")
        val valvesPerCyl = if (is2ValvePerCyl) 2 else 4

        val sparkCount = when {
            isDiesel -> 0
            isTwinSpark -> cylCount * 2
            else -> cylCount
        }
        val glowPlugCount = if (isDiesel) cylCount else 0
        val injectorCount = when {
            isBiFuel || isDualInjection -> cylCount * 2
            else -> cylCount
        }
        val injectorTypeLabel = when {
            isDiesel -> "CRDi High-Press"
            isBiFuel -> "Bi-Fuel (2×/cyl)"
            isDualInjection -> "Direct+Port (2×/cyl)"
            isTurbo || lowBlob.contains("gdi") || lowBlob.contains("tsi") || lowBlob.contains("tfsi") -> "GDI Direct"
            else -> "MPFi Port"
        }

        val volPerCylCc = (rawDisp * 1000.0) / cylCount
        val strokeOverBore = when {
            isDiesel -> 1.12
            isTurbo || lowBlob.contains("turbo") -> 1.03
            rawDisp <= 1.4 -> 1.08
            rawDisp >= 3.0 -> 0.94
            else -> 1.01
        }
        val boreCm = ((4.0 * volPerCylCc) / (PI * strokeOverBore)).pow(1.0 / 3.0)
        val strokeCm = boreCm * strokeOverBore
        val boreMm = (boreCm * 10.0).coerceIn(66.0, 108.0)
        val strokeMm = (strokeCm * 10.0).coerceIn(62.0, 118.0)
        val rodMm = strokeMm * 1.66
        val cr = when {
            isDiesel -> 16.5
            isTurbo || lowBlob.contains("turbo") -> 9.8
            detectedVehicle.fuelType == DetectedFuelType.CNG -> 11.2
            detectedVehicle.fuelType == DetectedFuelType.E85 -> 11.0
            else -> 10.5
        }
        val totalValves = cylCount * valvesPerCyl
        val valvetrain = when {
            isDiesel -> "DOHC ${totalValves}V CRDi"
            isTwinSpark -> "SOHC ${totalValves}V Twin-Spark"
            isTurbo || lowBlob.contains("turbo") -> "DOHC ${totalValves}V VVT-T"
            else -> "DOHC ${totalValves}V VVT"
        }

        return EngineGeometrySpec(
            layoutLabel = layout,
            cylinderCount = cylCount,
            valvetrainLabel = valvetrain,
            firingOrder = order,
            displacementLiters = rawDisp,
            boreMm = boreMm,
            strokeMm = strokeMm,
            connectingRodMm = rodMm,
            compressionRatio = cr,
            intakeValveLiftMaxMm = if (isDiesel) 9.8 else 10.6,
            exhaustValveLiftMaxMm = if (isDiesel) 9.4 else 9.9,
            pistonCount = cylCount,
            valveCount = totalValves,
            sparkCount = sparkCount,
            glowPlugCount = glowPlugCount,
            injectorCount = injectorCount,
            injectorTypeLabel = injectorTypeLabel,
            hasDualIntake = hasDualIntake,
            hasDualBank = hasDualBank,
            dualIntakeEvidence = dualIntakeEvidence,
            specSourceLabel = specSource,
            engineCodeLabel = engineCode,
            isEstimatedSpec = specSource in setOf("Fuel Default", "Dyno Config"),
        )
    }

    fun calculate(
        spec: EngineGeometrySpec,
        snapshot: VehicleHealthSnapshot?,
        egtUiState: EgtMonitorUiState,
        detectedVehicle: VehicleDetectionResult,
        dtcs: List<DtcRecord>,
        crankAngleDeg: Double,
        isConnected: Boolean,
        isSimulated: Boolean,
    ): EngineInternalsSnapshot {
        val isEv = detectedVehicle.fuelType == DetectedFuelType.EV
        val wrappedBase = normalize720(crankAngleDeg)
        val rpm = snapshot?.rpm?.takeIf { isConnected }
        val timingDeg = egtUiState.sensorBundle.timingAdvanceDeg?.takeIf { isConnected }
        val timingBasis = if (timingDeg != null) ValueBasis.MEASURED else ValueBasis.OFFLINE
        val mapKpa = snapshot?.mapKpa?.takeIf { isConnected }
        val mafGps = snapshot?.mafGramsPerSec?.takeIf { isConnected }
        val loadPct = snapshot?.engineLoadPercent?.takeIf { isConnected }
        val ectC = snapshot?.coolantTempC?.takeIf { isConnected }
        val trimSum = snapshot?.combinedFuelTrimPercent?.takeIf { isConnected }

        val strokeMeters = spec.strokeMm / 1000.0
        val meanPistonSpeed = rpm?.let { (2.0 * strokeMeters * it) / 60.0 }
        val crankRadiusMm = spec.strokeMm * 0.5
        val lambda = (crankRadiusMm / spec.connectingRodMm).coerceIn(0.1, 0.5)
        val omegaRadSec = rpm?.let { (2.0 * PI * it) / 60.0 }

        val allCodes = dtcs.map { it.code.uppercase(Locale.US) }.toSet()
        val hasRandomMisfire = "P0300" in allCodes
        val camCodes = allCodes.filter {
            it in setOf("P0010", "P0011", "P0012", "P0013", "P0014", "P0016", "P0017", "P0340", "P0341", "P0335", "P0336")
        }
        val effectivePeakBar = if (isConnected && !isEv && rpm != null) {
            val intakeBar = (mapKpa ?: 45.0) / 100.0
            val pComp = intakeBar * spec.compressionRatio.pow(1.28)
            val burnFactor = 1.6 + ((loadPct ?: 25.0) / 100.0) * 1.45
            (pComp * burnFactor).coerceIn(6.0, if (detectedVehicle.fuelType.isCompressionIgnition) 180.0 else 95.0)
        } else null

        val phaseSpacing = 720.0 / spec.cylinderCount.coerceAtLeast(1)
        val cylStates = (1..spec.cylinderCount).map { cylNum ->
            val fireIndex = spec.firingOrder.indexOf(cylNum).coerceAtLeast(0)
            // Offset so firingOrder[fireIndex] hits TDC Power (360°) at sequential 720/N intervals
            val theta = normalize720(wrappedBase - fireIndex * phaseSpacing)
            val thetaRad = Math.toRadians(theta)
            val phase = when {
                theta < 180.0 -> FourStrokePhase.INTAKE
                theta < 360.0 -> FourStrokePhase.COMPRESSION
                theta < 540.0 -> FourStrokePhase.POWER
                else -> FourStrokePhase.EXHAUST
            }

            // Exact slider-crank displacement (0 mm at TDC, strokeMm at BDC)
            val dispMm = crankRadiusMm * (
                (1.0 - cos(thetaRad)) + (1.0 / lambda) * (1.0 - sqrt((1.0 - (lambda * sin(thetaRad)).pow(2)).coerceAtLeast(0.01)))
                )
            val clampedDisp = dispMm.coerceIn(0.0, spec.strokeMm)
            val pistonNorm = (clampedDisp / spec.strokeMm).toFloat().coerceIn(0f, 1f)

            val instantSpeedMs = if (omegaRadSec != null) {
                abs(
                    (crankRadiusMm / 1000.0) * omegaRadSec * (
                        sin(thetaRad) + (lambda * sin(2.0 * thetaRad)) / (2.0 * sqrt((1.0 - (lambda * sin(thetaRad)).pow(2)).coerceAtLeast(0.01)))
                        )
                )
            } else 0.0

            // Intake valve opens ~350°..5° -> 0..205° (simplified realistic 10° BTDC .. 25° ABDC)
            val intNorm = computeValveLiftNormalized(theta, openStartDeg = 0.0, closeEndDeg = 205.0)
            // Exhaust valve opens ~515°..720° (+ slight overlap to 15°)
            val exhNorm = computeValveLiftNormalized(theta, openStartDeg = 515.0, closeEndDeg = 720.0)

            val chamberVolCc = spec.clearanceVolumeCc + (spec.sweptVolumePerCylCc * pistonNorm)
            val sparkWindowStart = 358.0 - (timingDeg ?: 12.0).coerceIn(-5.0, 42.0)
            val sparkActive = isConnected && !isEv && theta in sparkWindowStart..392.0

            val misfireCode = "P030$cylNum"
            val injCode = "P020$cylNum"
            val cylDtcs = allCodes.filter { it == misfireCode || it == injCode || (hasRandomMisfire && it == "P0300") }
            val health = when {
                !isConnected -> CylinderHealthStatus.OFFLINE
                misfireCode in allCodes || hasRandomMisfire -> CylinderHealthStatus.MISFIRE
                injCode in allCodes -> CylinderHealthStatus.INJECTOR_FAULT
                camCodes.isNotEmpty() -> CylinderHealthStatus.TIMING_WARN
                trimSum != null && abs(trimSum) >= detectedVehicle.fuelType.fuelTrimLimitPct -> CylinderHealthStatus.WATCH
                else -> CylinderHealthStatus.HEALTHY
            }
            val issueSummary = when (health) {
                CylinderHealthStatus.OFFLINE -> "Connect OBD adapter to monitor live stroke & ignition."
                CylinderHealthStatus.MISFIRE -> "Misfire detected ($misfireCode${if (hasRandomMisfire) "/P0300" else ""}) — check coil pack, spark plug, injector, or compression."
                CylinderHealthStatus.INJECTOR_FAULT -> "Injector circuit fault ($injCode) — check connector continuity, coil ohms, and fuel pressure."
                CylinderHealthStatus.TIMING_WARN -> "Cam/crank correlation warning (${camCodes.joinToString()}) — inspect VVT solenoid, chain/belt stretch, or CMP sensor."
                CylinderHealthStatus.WATCH -> String.format(Locale.US, "Fuel trim drift (%+.1f%%) affecting combustion balance.", trimSum ?: 0.0)
                CylinderHealthStatus.HEALTHY -> "Normal combustion, valve phase & stroke balance."
            }

            CylinderLiveState(
                cylinderNumber = cylNum,
                crankAngleDeg = theta,
                phase = phase,
                pistonDisplacementMm = clampedDisp,
                pistonNormalized = pistonNorm,
                pistonInstantSpeedMs = instantSpeedMs,
                intakeValveLiftMm = spec.intakeValveLiftMaxMm * intNorm,
                exhaustValveLiftMm = spec.exhaustValveLiftMaxMm * exhNorm,
                intakeValveNormalized = intNorm.toFloat(),
                exhaustValveNormalized = exhNorm.toFloat(),
                chamberVolumeCc = chamberVolCc,
                sparkOrInjectionActive = sparkActive,
                estimatedPeakBar = effectivePeakBar,
                health = health,
                relatedDtcs = cylDtcs,
                issueSummary = issueSummary,
            )
        }

        val maxInstSpeed = if (rpm != null) cylStates.maxOfOrNull { it.pistonInstantSpeedMs } else null
        val issues = buildList {
            if (isEv) {
                add("Battery Electric Vehicle detected — reciprocating pistons & valves are replaced by electric drive motor.")
            } else {
                if (hasRandomMisfire) add("Random/multiple misfire (P0300) active across cylinders.")
                allCodes.filter { it.matches(Regex("P030[1-8]")) }.sorted().forEach {
                    add("Cylinder ${it.last()} misfire ($it) — inspect spark/coil/injector/compression.")
                }
                allCodes.filter { it.matches(Regex("P020[1-8]")) }.sorted().forEach {
                    add("Cylinder ${it.last()} injector circuit fault ($it).")
                }
                if (camCodes.isNotEmpty()) {
                    add("Valve/cam timing codes active: ${camCodes.joinToString(", ")}.")
                }
                if (trimSum != null && abs(trimSum) >= detectedVehicle.fuelType.fuelTrimLimitPct) {
                    add(String.format(Locale.US, "Fuel trim out of spec (%+.1f%%) — %s mixture.", trimSum, if (trimSum > 0) "lean" else "rich"))
                }
                if (meanPistonSpeed != null && meanPistonSpeed >= 18.0) {
                    add(String.format(Locale.US, "High mean piston speed (%.1f m/s) — watch redline stress.", meanPistonSpeed))
                }
            }
        }

        return EngineInternalsSnapshot(
            spec = spec,
            fuelType = detectedVehicle.fuelType,
            isConnected = isConnected,
            isSimulated = isSimulated,
            isElectricMotor = isEv,
            rpm = rpm,
            meanPistonSpeedMs = meanPistonSpeed,
            maxPistonSpeedMs = maxInstSpeed,
            timingAdvanceDeg = timingDeg,
            timingBasis = timingBasis,
            mapKpa = mapKpa,
            mafGps = mafGps,
            engineLoadPct = loadPct,
            coolantTempC = ectC,
            fuelTrimPct = trimSum,
            cycleCrankAngleDeg = wrappedBase,
            effectiveCompressionBarEst = effectivePeakBar,
            valveTimingStatus = when {
                camCodes.isNotEmpty() -> "FAULT (${camCodes.first()})"
                !isConnected -> "OFFLINE"
                else -> "SYNC OK"
            },
            camshaftIssueCodes = camCodes,
            cylinders = cylStates,
            engineIssues = issues,
        )
    }

    internal fun computeValveLiftNormalized(thetaDeg: Double, openStartDeg: Double, closeEndDeg: Double): Double {
        if (thetaDeg !in openStartDeg..closeEndDeg) return 0.0
        val span = (closeEndDeg - openStartDeg).coerceAtLeast(1.0)
        val frac = (thetaDeg - openStartDeg) / span
        // Smooth bell-shaped cam lobe profile (sin^1.3)
        return max(0.0, sin(frac * PI).pow(1.3))
    }

    internal fun normalize720(deg: Double): Double {
        var a = deg % 720.0
        if (a < 0.0) a += 720.0
        return a
    }

    private fun inferDisplacementFromText(text: String): Double? {
        val m = Regex("""(\d\.\d)\s*[lL]\b""").find(text) ?: return null
        return m.groupValues[1].toDoubleOrNull()?.takeIf { it in 0.6..8.0 }
    }

    private fun inferFromEngineCode(text: String): Pair<Double, String>? {
        val up = text.uppercase(Locale.US)
        for ((regex, pair) in ENGINE_CODE_DISPLACEMENT) {
            if (regex.containsMatchIn(up)) return pair
        }
        return null
    }

    private fun inferLayoutFromText(text: String): String? {
        val up = text.uppercase(Locale.US)
        return when {
            Regex("""\bV8\b""").containsMatchIn(up) -> "V8"
            Regex("""\bH6\b|\bFLAT[\s-]?6\b""").containsMatchIn(up) -> "H6"
            Regex("""\bI6\b|\bINLINE[\s-]?6\b|\bSTRAIGHT[\s-]?6\b""").containsMatchIn(up) -> "I6"
            Regex("""\bV6\b|\bVR6\b""").containsMatchIn(up) -> "V6"
            Regex("""\bH4\b|\bFLAT[\s-]?4\b|\bBOXER\b""").containsMatchIn(up) -> "H4"
            Regex("""\bI4\b|\b4[\s-]?CYL\b""").containsMatchIn(up) -> "I4"
            Regex("""\bI3\b|\b3[\s-]?CYL\b""").containsMatchIn(up) -> "I3"
            else -> null
        }
    }

    private fun extractEngineCodeLabel(text: String): String {
        val clean = text.trim()
        val m = Regex("""\b([A-Z]{1,3}\d{2,3}[A-Z0-9\-]*)\b""").find(clean)
        return m?.groupValues?.get(1) ?: clean.take(22)
    }
}
