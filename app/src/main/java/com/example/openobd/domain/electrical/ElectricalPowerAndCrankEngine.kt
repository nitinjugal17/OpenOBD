package com.example.openobd.domain.electrical

import com.example.openobd.domain.battery.BatteryConfig
import com.example.openobd.domain.battery.BatteryTestAnalyzer
import com.example.openobd.domain.car3d.ModulePowerBreakdown
import com.example.openobd.domain.obd.DetectedFuelType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure-Kotlin physics & state engine for:
 * 1. Continuous live amp usage (loads), alternator/DC-DC generation (amps), net battery flow,
 *    headroom, and trapezoidal Ah / Wh energy integration.
 * 2. Starter cranking amp estimation (from measured clamp/shunt current when present, or Ohm's
 *    law ΔV / (R_batt + R_harness) clearly tagged EST when only OBD voltage is available).
 * 3. Automatic post-connect / live crank breakout & adapter brownout detection and classification.
 */
object ElectricalPowerAndCrankEngine {

    /** Typical starter cable + solenoid + chassis ground resistance added to battery internal R. */
    const val STARTER_HARNESS_RESISTANCE_MOHM = 6.0
    const val MAX_INTEGRATION_DT_SEC = 15.0
    const val CRANK_SAG_THRESHOLD_V = 11.15
    const val CRANK_DROP_TRIGGER_V = 1.05
    const val CHARGING_RECOVERY_V = 13.35
    private const val MAX_TREND_POINTS = 90
    private const val MAX_PRE_SAMPLES = 25

    /**
     * Real automotive alternators deliver ~40–52% of rated current at idle (650–900 RPM),
     * ramp steeply through mid-RPM, and hit 100% nameplate output around ~2,300 RPM.
     * EV/Hybrid DC-DC converters output full rated low-voltage current independent of RPM.
     */
    fun computeAlternatorRpmFactor(rpm: Double?, isEvOrHybrid: Boolean): Double {
        if (isEvOrHybrid) return 1.0
        val r = (rpm ?: 0.0).coerceAtLeast(0.0)
        return when {
            r < 350.0 -> 0.0
            r < 650.0 -> 0.25 + ((r - 350.0) / 300.0) * 0.17
            r < 950.0 -> 0.42 + ((r - 650.0) / 300.0) * 0.13
            r < 1_600.0 -> 0.55 + ((r - 950.0) / 650.0) * 0.27
            r < 2_350.0 -> 0.82 + ((r - 1_600.0) / 750.0) * 0.18
            else -> 1.0
        }.coerceIn(0.0, 1.0)
    }

    /**
     * Effective series resistance (mΩ) used to convert voltage sag into estimated starter amps.
     */
    fun effectiveCrankResistanceMohm(
        config: BatteryConfig,
        measuredBatteryMohm: Double? = null,
    ): Double {
        val battR = measuredBatteryMohm?.takeIf { it in 1.5..60.0 }
            ?: run {
                val baseR = BatteryTestAnalyzer.baselineHealthyResistanceMohm(config)
                // Cold battery electrolyte increases internal resistance (~+1.5% per °C below 25°C)
                val coldFactor = if (config.ambientTempC < 25.0) {
                    1.0 + ((25.0 - config.ambientTempC) * 0.015).coerceAtMost(0.85)
                } else {
                    1.0
                }
                baseR * coldFactor
            }
        return (battR + STARTER_HARNESS_RESISTANCE_MOHM).coerceIn(6.5, 65.0)
    }

    /**
     * Converts a single voltage sample into estimated crank current (A) drawn from the battery.
     * Uses real shunt/clamp magnitude when provided; otherwise ΔV / R_total.
     */
    fun estimateCrankCurrentAmps(
        preCrankVoltageV: Double,
        sampleVoltageV: Double,
        resistanceMohm: Double,
        fuelType: DetectedFuelType = DetectedFuelType.UNKNOWN,
        measuredCurrentA: Double? = null,
    ): Double {
        if (measuredCurrentA != null) {
            return abs(measuredCurrentA).coerceIn(0.0, 1_200.0)
        }
        if (fuelType == DetectedFuelType.EV) return 0.0
        val sagV = (preCrankVoltageV - sampleVoltageV).coerceAtLeast(0.0)
        if (sagV < 0.18) return 0.0
        val rOhm = (resistanceMohm.coerceIn(6.5, 65.0)) / 1000.0
        val raw = sagV / rOhm
        // Diesel compression requires higher peak torque/inrush ceiling than small petrol engines
        val ceiling = if (fuelType.isCompressionIgnition) 680.0 else 480.0
        return raw.coerceIn(0.0, ceiling)
    }

    /**
     * Estimates post-start / steady-state battery recharge acceptance current (A) absorbed by the
     * 12V battery while the alternator or DC-DC holds charging voltage.
     */
    fun estimateRechargeAbsorptionAmps(
        busVoltageV: Double,
        isEngineRunning: Boolean,
        rpmFactor: Double,
        socHintPct: Double? = null,
        secondsSinceCrank: Double? = null,
    ): Double {
        if (!isEngineRunning || busVoltageV < 12.9 || rpmFactor <= 0.0) return 0.0
        val soc = (socHintPct ?: 82.0).coerceIn(10.0, 100.0)
        // Base absorption decays smoothly as SOC approaches 100%
        val socDemandA = ((100.0 - soc) * 0.28).coerceIn(1.2, 22.0)
        val postCrankBoostA = when {
            secondsSinceCrank == null -> 0.0
            secondsSinceCrank < 15.0 -> 14.0
            secondsSinceCrank < 60.0 -> 14.0 * (1.0 - (secondsSinceCrank - 15.0) / 45.0)
            else -> 0.0
        }
        val voltageFactor = when {
            busVoltageV >= 13.8 -> 1.0
            busVoltageV >= 13.3 -> 0.65
            else -> 0.25
        }
        return ((socDemandA + postCrankBoostA) * voltageFactor * rpmFactor.coerceAtLeast(0.45))
            .coerceIn(0.0, 35.0)
    }

    data class LiveBalanceResult(
        val ampsUsedA: Double,
        val ampsGeneratedA: Double,
        val netBatteryCurrentA: Double,
        val batteryDischargeDrawA: Double,
        val alternatorAvailableAtRpmA: Double,
        val alternatorUtilizationPct: Double,
        val headroomA: Double,
        val headroomPct: Double,
        val rechargeAbsorptionA: Double,
        val altState: AlternatorHealthState,
        val basis: AmpMeasurementBasis,
        val statusHeadline: String,
    )

    fun computeLiveBalance(
        power: ModulePowerBreakdown,
        rpm: Double?,
        fuelType: DetectedFuelType,
        measuredClampBatteryA: Double?,
        socHintPct: Double?,
        isSimulated: Boolean,
        secondsSinceCrank: Double? = null,
        isCrankingNow: Boolean = false,
        speedKmh: Double? = null,
    ): LiveBalanceResult {
        val v = power.busVoltageV ?: 0.0
        val isEvOrHybrid = fuelType == DetectedFuelType.EV || fuelType.isHybrid
        val engineRunning = if (isEvOrHybrid) {
            v >= 13.1 || (speedKmh ?: 0.0) > 0.5 || (rpm != null && rpm > 420.0)
        } else {
            (rpm != null && rpm > 420.0) || (rpm == null && v >= 13.25)
        }
        val altCap = power.alternatorCapacityA.coerceAtLeast(55.0)
        val rpmFactor = computeAlternatorRpmFactor(rpm, isEvOrHybrid)
        val availAtRpm = if (engineRunning) altCap * rpmFactor else 0.0
        // Use modeled accessory/ECU load when present so an attached BLE battery clamp
        // does not get double-counted as both load and net battery current.
        val loadUsedA = (power.modeledLoadCurrentA ?: power.totalCurrentA ?: 0.0).coerceAtLeast(0.0)
        val basis = when {
            !power.hasLiveVehicle -> AmpMeasurementBasis.OFFLINE
            isSimulated -> AmpMeasurementBasis.SIMULATED
            measuredClampBatteryA != null -> AmpMeasurementBasis.MEASURED
            else -> AmpMeasurementBasis.ESTIMATED
        }

        if (isCrankingNow) {
            return LiveBalanceResult(
                ampsUsedA = loadUsedA,
                ampsGeneratedA = 0.0,
                netBatteryCurrentA = -loadUsedA,
                batteryDischargeDrawA = loadUsedA,
                alternatorAvailableAtRpmA = 0.0,
                alternatorUtilizationPct = 0.0,
                headroomA = 0.0,
                headroomPct = 0.0,
                rechargeAbsorptionA = 0.0,
                altState = AlternatorHealthState.CRANKING,
                basis = basis,
                statusHeadline = "Starter cranking — alternator offline, battery supplying peak inrush.",
            )
        }

        val rechargeA: Double
        val genA: Double
        val netBattA: Double
        if (measuredClampBatteryA != null && !isSimulated) {
            // Convention: positive clamp reading during charging = amps going INTO battery;
            // if negative, battery is supplementing load (discharging).
            val signedClamp = if (!engineRunning) -abs(measuredClampBatteryA) else measuredClampBatteryA
            val inferredGen = if (engineRunning && v >= 12.8) {
                (loadUsedA + signedClamp).coerceAtLeast(0.0)
            } else {
                0.0
            }
            genA = inferredGen
            netBattA = if (engineRunning && v >= 12.8) signedClamp else -loadUsedA.coerceAtLeast(abs(measuredClampBatteryA))
            rechargeA = netBattA.coerceAtLeast(0.0)
        } else {
            val absTarget = estimateRechargeAbsorptionAmps(
                busVoltageV = v,
                isEngineRunning = engineRunning,
                rpmFactor = rpmFactor,
                socHintPct = socHintPct,
                secondsSinceCrank = secondsSinceCrank,
            )
            if (!engineRunning) {
                genA = 0.0
                rechargeA = 0.0
                netBattA = -loadUsedA
            } else if (v < 12.65) {
                // Alternator not exciting / failed belt / dead regulator — battery carries load
                val partialGen = (loadUsedA * 0.25).coerceAtMost(availAtRpm)
                genA = partialGen
                rechargeA = 0.0
                netBattA = genA - loadUsedA
            } else {
                val rawNeeded = loadUsedA + absTarget
                val cappedGen = rawNeeded.coerceAtMost(availAtRpm.coerceAtLeast(0.0))
                genA = cappedGen
                netBattA = cappedGen - loadUsedA
                rechargeA = netBattA.coerceAtLeast(0.0)
            }
        }

        val dischargeDrawA = (-netBattA).coerceAtLeast(0.0)
        val utilPct = if (availAtRpm > 0.5) ((genA / availAtRpm) * 100.0).coerceIn(0.0, 125.0) else 0.0
        val headroomA = (availAtRpm - genA).coerceAtLeast(0.0)
        val headroomPct = if (availAtRpm > 0.5) ((headroomA / availAtRpm) * 100.0).coerceIn(0.0, 100.0) else 0.0

        val state: AlternatorHealthState
        val headline: String
        when {
            !power.hasLiveVehicle -> {
                state = AlternatorHealthState.OFFLINE
                headline = "Offline — connect OBD-II adapter or BLE clamp."
            }
            !engineRunning -> {
                state = AlternatorHealthState.BATTERY_ONLY
                headline = String.format(Locale.US, "Engine off — battery supplying %.1f A (%.2f V).", dischargeDrawA, v)
            }
            v > 15.15 -> {
                state = AlternatorHealthState.OVER_VOLTAGE
                headline = String.format(Locale.US, "Over-voltage %.2f V — inspect alternator regulator.", v)
            }
            v < 12.65 -> {
                state = AlternatorHealthState.LOW_OUTPUT
                headline = String.format(Locale.US, "Low output (%.2f V) — battery discharging %.1f A.", v, dischargeDrawA)
            }
            netBattA < -0.5 -> {
                state = AlternatorHealthState.IDLE_DEFICIT
                headline = String.format(
                    Locale.US,
                    "Load %.1f A exceeds %.1f A @ RPM — drawing %.1f A from battery.",
                    loadUsedA, genA, dischargeDrawA,
                )
            }
            utilPct >= 82.0 -> {
                state = AlternatorHealthState.CHARGING_HIGH_LOAD
                headline = String.format(Locale.US, "Alternator heavy load (%.0f%%) · net +%.1f A.", utilPct, netBattA)
            }
            else -> {
                state = AlternatorHealthState.CHARGING_HEALTHY
                headline = String.format(
                    Locale.US,
                    "Healthy — gen %.1f A covers %.1f A load (+%.1f A recharge).",
                    genA, loadUsedA, netBattA,
                )
            }
        }

        return LiveBalanceResult(
            ampsUsedA = loadUsedA,
            ampsGeneratedA = genA,
            netBatteryCurrentA = netBattA,
            batteryDischargeDrawA = dischargeDrawA,
            alternatorAvailableAtRpmA = availAtRpm,
            alternatorUtilizationPct = utilPct,
            headroomA = headroomA,
            headroomPct = headroomPct,
            rechargeAbsorptionA = rechargeA,
            altState = state,
            basis = basis,
            statusHeadline = headline,
        )
    }

    /**
     * Analyzes a captured cranking waveform (from automatic post-connect monitoring, live crank,
     * manual Battery Tester crank run, or adapter brownout reconnect) and produces a persisted
     * [CrankBreakoutEventRecord] with peak/avg amps, Ah/mAh drawn, outage duration & diagnosis.
     */
    fun analyzeCrankCapture(
        sessionKey: String,
        vehicleKey: String,
        vehicleLabel: String,
        vin: String,
        adapterName: String,
        protocolName: String,
        triggerSource: String,
        rawPoints: List<CrankWaveformPoint>,
        preCrankVoltageOverrideV: Double? = null,
        batteryConfig: BatteryConfig = BatteryConfig(),
        measuredResistanceMohm: Double? = null,
        fuelType: DetectedFuelType = DetectedFuelType.UNKNOWN,
        linkDropCount: Int = 0,
        emptyPollCount: Int = 0,
        outageMs: Long = 0L,
        resetBannerSeen: Boolean = false,
        postAltGenAmpsA: Double? = null,
        postLoadUsedAmpsA: Double? = null,
        basis: AmpMeasurementBasis = AmpMeasurementBasis.ESTIMATED,
        isSimulated: Boolean = false,
        startedAtMsOverride: Long? = null,
        recoveredAtMsOverride: Long? = null,
    ): CrankBreakoutEventRecord {
        val startedAtMs = startedAtMsOverride ?: System.currentTimeMillis()
        val rMohm = effectiveCrankResistanceMohm(batteryConfig, measuredResistanceMohm)
        if (rawPoints.isEmpty()) {
            val preV = preCrankVoltageOverrideV ?: 0.0
            val cause = if (linkDropCount > 0) CrankBreakoutCause.LINK_DROP_OUTSIDE_CRANK else CrankBreakoutCause.PENDING
            return CrankBreakoutEventRecord(
                sessionKey = sessionKey,
                vehicleKey = vehicleKey,
                vehicleLabel = vehicleLabel.ifBlank { "Connected Vehicle" },
                vin = vin,
                adapterName = adapterName,
                protocolName = protocolName,
                triggerSource = triggerSource,
                cause = cause,
                startedAtMs = startedAtMs,
                recoveredAtMs = recoveredAtMsOverride,
                outageMs = outageMs.coerceAtLeast(0L),
                preCrankVoltageV = preV,
                minVoltageV = preV,
                recoveryVoltageV = preV,
                sagDropV = 0.0,
                assumedResistanceMohm = rMohm,
                peakCrankAmpsA = 0.0,
                avgCrankAmpsA = 0.0,
                crankAmpSeconds = 0.0,
                crankMahUsed = 0.0,
                postAltGenAmpsA = postAltGenAmpsA,
                postLoadUsedAmpsA = postLoadUsedAmpsA,
                postNetAmpsA = if (postAltGenAmpsA != null && postLoadUsedAmpsA != null) postAltGenAmpsA - postLoadUsedAmpsA else null,
                linkDropCount = linkDropCount,
                emptyPollCount = emptyPollCount,
                resetBannerSeen = resetBannerSeen,
                basis = basis,
                isSimulated = isSimulated,
                headline = if (linkDropCount > 0) "Connection dropped ($outageMs ms outage)." else "No waveform samples recorded.",
                recommendation = if (linkDropCount > 0) "Check OBD port pin tightness, battery terminal voltage, and adapter power stability." else "Start the engine during capture to measure crank sag & amps.",
            )
        }

        val sorted = rawPoints.sortedBy { it.offsetMs }
        val preV = preCrankVoltageOverrideV
            ?: sorted.take(3).maxOf { it.voltageV }.coerceAtLeast(sorted.first().voltageV)
        val minPt = sorted.minByOrNull { it.voltageV } ?: sorted.first()
        val endPt = sorted.last()
        val sagDrop = (preV - minPt.voltageV).coerceAtLeast(0.0)

        // Annotate each sample with derived crank amps if not already measured
        val enriched = sorted.map { pt ->
            val drawnA = if (pt.ampsDrawnA > 0.0) {
                pt.ampsDrawnA
            } else {
                estimateCrankCurrentAmps(
                    preCrankVoltageV = preV,
                    sampleVoltageV = pt.voltageV,
                    resistanceMohm = rMohm,
                    fuelType = fuelType,
                    measuredCurrentA = null,
                )
            }
            val tag = when {
                pt.eventTag.isNotEmpty() -> pt.eventTag
                pt === minPt && sagDrop >= 0.4 -> "SAG"
                pt.voltageV >= CHARGING_RECOVERY_V -> "CHG"
                pt.offsetMs == sorted.first().offsetMs -> "PRE"
                else -> "OK"
            }
            pt.copy(ampsDrawnA = drawnA, eventTag = tag)
        }

        // Crank window: samples dipping >= 0.55 V below pre-crank OR showing >= 25 A starter draw
        val crankThresholdV = preV - 0.55
        val crankIndices = enriched.indices.filter { idx ->
            val pt = enriched[idx]
            pt.voltageV < crankThresholdV || pt.ampsDrawnA >= 25.0 || (pt.rpm != null && pt.rpm in 1.0..480.0)
        }
        val crankPoints = if (crankIndices.isNotEmpty()) crankIndices.map { enriched[it] } else emptyList()
        val crankDurationMs = if (crankPoints.size >= 2) {
            (crankPoints.last().offsetMs - crankPoints.first().offsetMs).coerceAtLeast(150L)
        } else if (crankPoints.size == 1) {
            350L
        } else {
            0L
        }

        // Trapezoidal integration of starter amp-seconds (Coulombs) & mAh
        var ampSeconds = 0.0
        for (i in 0 until enriched.lastIndex) {
            val a = enriched[i]
            val b = enriched[i + 1]
            val dtSec = ((b.offsetMs - a.offsetMs).coerceIn(0L, 10_000L)) / 1000.0
            if (a.ampsDrawnA >= 15.0 || b.ampsDrawnA >= 15.0) {
                ampSeconds += 0.5 * (a.ampsDrawnA + b.ampsDrawnA) * dtSec
            }
        }
        if (ampSeconds <= 0.0 && crankPoints.isNotEmpty()) {
            val avg = crankPoints.map { it.ampsDrawnA }.average()
            ampSeconds = avg * (crankDurationMs / 1000.0)
        }
        val mahUsed = ampSeconds / 3.6 // 1 mAh = 3.6 A·s
        val peakAmps = enriched.maxOf { it.ampsDrawnA }
        val avgAmps = if (crankPoints.isNotEmpty()) {
            crankPoints.map { it.ampsDrawnA }.average()
        } else {
            0.0
        }

        val chargePt = enriched.firstOrNull { it.offsetMs >= minPt.offsetMs && it.voltageV >= CHARGING_RECOVERY_V }
        val riseToChargeMs = chargePt?.let { (it.offsetMs - minPt.offsetMs).coerceAtLeast(0L) }
        val postChargeV = enriched.filter { it.offsetMs >= minPt.offsetMs && it.voltageV >= 12.8 }
            .maxOfOrNull { it.voltageV }
        val postNetA = if (postAltGenAmpsA != null && postLoadUsedAmpsA != null) {
            postAltGenAmpsA - postLoadUsedAmpsA
        } else null

        val excessDrawCeiling = if (fuelType.isCompressionIgnition) 480.0 else 320.0
        val cause: CrankBreakoutCause
        val headline: String
        val recommendation: String
        when {
            resetBannerSeen -> {
                cause = CrankBreakoutCause.ECU_BUS_RESET
                headline = String.format(Locale.US, "Adapter/ELM reset during crank (min %.2f V, %d ms outage).", minPt.voltageV, outageMs)
                recommendation = "Battery sag dropped below adapter logic rail (~8–9 V) causing reboot. Load-test battery or verify OBD Pin-16 fuse/ground."
            }
            linkDropCount > 0 && sagDrop >= 0.85 -> {
                cause = CrankBreakoutCause.ADAPTER_BROWNOUT
                headline = String.format(Locale.US, "Connection breakout — brownout at %.2f V (%d ms outage).", minPt.voltageV, outageMs)
                recommendation = "OBD dongle dropped off the bus during starter voltage dip. Clean battery terminals, charge battery, or use a lower-dropout USB/wired adapter."
            }
            linkDropCount > 0 && emptyPollCount >= 2 -> {
                cause = CrankBreakoutCause.LINK_DROP_DURING_CRANK
                headline = String.format(Locale.US, "ECU link paused %d polls (%d ms) after start.", emptyPollCount, outageMs)
                recommendation = "Normal on some ECUs during crank cut-off; auto-recovery succeeded. Monitor if drop exceeds 4 seconds."
            }
            triggerSource == "LINK_DROP" && sagDrop < 0.85 -> {
                cause = CrankBreakoutCause.LINK_DROP_OUTSIDE_CRANK
                headline = String.format(Locale.US, "Unexpected connection drop outside crank (%d ms).", outageMs)
                recommendation = "No major battery sag detected — check Bluetooth range, USB OTG seating, or adapter auto-sleep firmware."
            }
            minPt.voltageV < 9.6 -> {
                cause = CrankBreakoutCause.LOW_BATTERY_SAG
                headline = String.format(Locale.US, "Critical crank sag to %.2f V (~%.0f A peak, %.1f mAh).", minPt.voltageV, peakAmps, mahUsed)
                recommendation = "Battery dropped below 9.6 V cranking floor. Recharge and retest conductance/CCA; replace if SOH < 70%."
            }
            peakAmps >= excessDrawCeiling -> {
                cause = CrankBreakoutCause.STARTER_EXCESS_DRAW
                headline = String.format(Locale.US, "High starter current draw (~%.0f A peak, %.1f mAh).", peakAmps, mahUsed)
                recommendation = "Excessive starter draw may indicate dragging starter bushings, heavy cold oil, or high-resistance battery/ground cables."
            }
            postChargeV == null && endPt.voltageV < 13.1 && (endPt.rpm ?: 0.0) >= 550.0 -> {
                cause = CrankBreakoutCause.REGULATOR_DELAY
                headline = String.format(Locale.US, "Engine started (%.2f V) but alternator stayed below 13.1 V.", endPt.voltageV)
                recommendation = "Inspect alternator serpentine belt tension, regulator excitation wire, and fuse link."
            }
            else -> {
                cause = CrankBreakoutCause.CLEAN_CRANK
                headline = String.format(
                    Locale.US,
                    "Clean crank: %.2f → %.2f V (~%.0f A peak, %.1f mAh) · Alt %s.",
                    preV,
                    minPt.voltageV,
                    peakAmps,
                    mahUsed,
                    postChargeV?.let { String.format(Locale.US, "%.2f V", it) } ?: "standby",
                )
                recommendation = "Starter, battery voltage floor, and OBD adapter stayed healthy through cranking."
            }
        }

        return CrankBreakoutEventRecord(
            sessionKey = sessionKey,
            vehicleKey = vehicleKey,
            vehicleLabel = vehicleLabel.ifBlank { "Connected Vehicle" },
            vin = vin,
            adapterName = adapterName,
            protocolName = protocolName,
            triggerSource = triggerSource,
            cause = cause,
            startedAtMs = startedAtMs,
            recoveredAtMs = recoveredAtMsOverride ?: (startedAtMs + sorted.last().offsetMs),
            outageMs = outageMs.coerceAtLeast(0L),
            crankDurationMs = crankDurationMs,
            riseToChargeMs = riseToChargeMs,
            preCrankVoltageV = preV,
            minVoltageV = minPt.voltageV,
            recoveryVoltageV = endPt.voltageV,
            postChargeVoltageV = postChargeV,
            sagDropV = sagDrop,
            assumedResistanceMohm = rMohm,
            peakCrankAmpsA = peakAmps,
            avgCrankAmpsA = avgAmps,
            crankAmpSeconds = ampSeconds,
            crankMahUsed = mahUsed,
            postAltGenAmpsA = postAltGenAmpsA,
            postLoadUsedAmpsA = postLoadUsedAmpsA,
            postNetAmpsA = postNetA,
            linkDropCount = linkDropCount,
            emptyPollCount = emptyPollCount,
            resetBannerSeen = resetBannerSeen,
            basis = basis,
            isSimulated = isSimulated,
            headline = headline,
            recommendation = recommendation,
            waveform = enriched.takeLast(120),
        )
    }

    /**
     * Stateful real-time monitor that watches post-connect voltage, RPM, timeouts, link drops,
     * and ELM reset banners to automatically detect and close crank breakout events.
     */
    class LiveCrankBreakoutMonitor {
        private var sessionKey: String = ""
        private var vehicleKey: String = ""
        private var vehicleLabel: String = ""
        private var vin: String = ""
        private var adapterName: String = ""
        private var protocolName: String = ""
        private var isSimulated: Boolean = false
        private var connectedAtMs: Long = 0L

        private val preBuffer = ArrayDeque<CrankWaveformPoint>()
        private val activeCapture = mutableListOf<CrankWaveformPoint>()
        private var isInCrankEvent = false
        private var crankStartMs = 0L
        private var preCrankBaselineV = 12.6
        private var crankRecoveryStartMs = 0L
        private var activeLinkDrops = 0
        private var activeEmptyPolls = 0
        private var activeOutageStartMs: Long? = null
        private var accumulatedOutageMs = 0L
        private var activeResetSeen = false
        private var activeTrigger = "AUTO_CONNECT"

        private var lastIntegrationMs = 0L
        private var lastLoadA = 0.0
        private var lastGenA = 0.0
        private var lastVoltV = 0.0
        private var lastCrankCompletedMs: Long? = null
        private var lastCrankMinV: Double? = null
        private var lastCrankPeakA: Double? = null
        private var lastCrankCause: CrankBreakoutCause? = null

        var tripAhUsed = 0.0; private set
        var tripAhGenerated = 0.0; private set
        var tripWhUsed = 0.0; private set
        var tripWhGenerated = 0.0; private set
        var peakLoadA = 0.0; private set
        var peakGeneratedA = 0.0; private set
        var peakBatteryDischargeA = 0.0; private set
        var minVoltageV: Double? = null; private set
        var maxVoltageV: Double? = null; private set
        private var voltSum = 0.0
        var voltCount = 0; private set
        var crankCount = 0; private set
        var breakoutCount = 0; private set
        var sampleCount = 0; private set
        private var sawMeasuredClamp = false
        private val trend = ArrayDeque<LiveElectricalTrendPoint>()

        fun resetSession() {
            startSession(
                sessionKey = "",
                vehicleKey = "",
                vehicleLabel = "",
                vin = "",
                adapterName = "",
                protocolName = "",
                isSimulated = false,
                nowMs = 0L,
            )
        }

        fun startSession(
            sessionKey: String,
            vehicleKey: String,
            vehicleLabel: String,
            vin: String,
            adapterName: String,
            protocolName: String,
            isSimulated: Boolean,
            nowMs: Long = System.currentTimeMillis(),
        ) {
            this.sessionKey = sessionKey
            this.vehicleKey = vehicleKey
            this.vehicleLabel = vehicleLabel
            this.vin = vin
            this.adapterName = adapterName
            this.protocolName = protocolName
            this.isSimulated = isSimulated
            this.connectedAtMs = nowMs
            preBuffer.clear()
            activeCapture.clear()
            trend.clear()
            isInCrankEvent = false
            crankStartMs = 0L
            preCrankBaselineV = 12.6
            crankRecoveryStartMs = 0L
            activeLinkDrops = 0
            activeEmptyPolls = 0
            activeOutageStartMs = null
            accumulatedOutageMs = 0L
            activeResetSeen = false
            lastIntegrationMs = 0L
            lastLoadA = 0.0
            lastGenA = 0.0
            lastVoltV = 0.0
            lastCrankCompletedMs = null
            lastCrankMinV = null
            lastCrankPeakA = null
            lastCrankCause = null
            tripAhUsed = 0.0
            tripAhGenerated = 0.0
            tripWhUsed = 0.0
            tripWhGenerated = 0.0
            peakLoadA = 0.0
            peakGeneratedA = 0.0
            peakBatteryDischargeA = 0.0
            minVoltageV = null
            maxVoltageV = null
            voltSum = 0.0
            voltCount = 0
            crankCount = 0
            breakoutCount = 0
            sampleCount = 0
            sawMeasuredClamp = false
        }

        fun updateIdentity(vehicleKey: String, vehicleLabel: String, vin: String, protocolName: String) {
            if (vehicleKey.isNotBlank()) this.vehicleKey = vehicleKey
            if (vehicleLabel.isNotBlank()) this.vehicleLabel = vehicleLabel
            if (vin.isNotBlank()) this.vin = vin
            if (protocolName.isNotBlank()) this.protocolName = protocolName
        }

        fun watchStatus(nowMs: Long): String {
            val doneMs = lastCrankCompletedMs
            val lastCause = lastCrankCause
            return when {
                isInCrankEvent && activeLinkDrops > 0 -> "BROWNOUT"
                isInCrankEvent && crankRecoveryStartMs > 0L -> "RECOVERING"
                isInCrankEvent -> "CRANKING"
                lastCause != null && doneMs != null && (nowMs - doneMs) < 120_000L ->
                    if (lastCause.isFault) "BROWNOUT" else "RECOVERED"
                connectedAtMs > 0L -> "ARMED"
                else -> "IDLE"
            }
        }

        fun avgVoltageV(): Double? = if (voltCount > 0) voltSum / voltCount else null

        fun currentSessionKey(): String = sessionKey
        fun currentStartedAtMs(): Long = connectedAtMs
        fun currentVehicleKey(): String = vehicleKey
        fun currentVehicleLabel(): String = vehicleLabel
        fun currentVin(): String = vin
        fun currentAdapterName(): String = adapterName
        fun currentIsSimulated(): Boolean = isSimulated
        fun currentTrend(): List<LiveElectricalTrendPoint> = trend.toList()

        fun secondsSinceLastCrank(nowMs: Long): Double? {
            val done = lastCrankCompletedMs ?: return null
            return ((nowMs - done).coerceAtLeast(0L)) / 1000.0
        }

        fun onLinkBreakout(
            nowMs: Long,
            emptyPolls: Int,
            resetBannerSeen: Boolean,
            isHardDrop: Boolean,
            batteryConfig: BatteryConfig,
            fuelType: DetectedFuelType,
        ): CrankBreakoutEventRecord? {
            if (sessionKey.isBlank()) return null
            val lastV = preBuffer.lastOrNull()?.voltageV ?: lastVoltV.takeIf { it > 4.0 } ?: 12.2
            if (!isInCrankEvent && (isHardDrop || resetBannerSeen)) {
                val postConnectWindow = (nowMs - connectedAtMs) in 0L..90_000L
                isInCrankEvent = true
                crankStartMs = nowMs
                crankRecoveryStartMs = 0L
                preCrankBaselineV = preBuffer.maxOfOrNull { it.voltageV } ?: lastV
                activeTrigger = if (postConnectWindow) "AUTO_CONNECT" else "LINK_DROP"
                activeCapture.clear()
                val seedPts = preBuffer.takeLast(6)
                val firstBase = seedPts.firstOrNull()?.offsetMs ?: nowMs
                seedPts.forEach { pt ->
                    activeCapture.add(pt.copy(offsetMs = (pt.offsetMs - firstBase).coerceAtLeast(0L), eventTag = "PRE"))
                }
                crankStartMs = firstBase
            }
            if (!isInCrankEvent) return null
            if (isHardDrop) {
                activeLinkDrops++
                if (activeOutageStartMs == null) activeOutageStartMs = nowMs
            }
            if (emptyPolls > activeEmptyPolls) activeEmptyPolls = emptyPolls
            if (resetBannerSeen) activeResetSeen = true
            val tag = when {
                resetBannerSeen -> "RESET"
                isHardDrop -> "DROP"
                else -> "OK"
            }
            activeCapture.add(
                CrankWaveformPoint(
                    offsetMs = (nowMs - crankStartMs).coerceAtLeast(0L),
                    voltageV = lastV,
                    eventTag = tag,
                )
            )
            // Keep open until link recovers or hard-drop times out in finalizePendingBreakout
            return null
        }

        fun onSample(
            nowMs: Long,
            power: ModulePowerBreakdown,
            rpm: Double?,
            fuelType: DetectedFuelType,
            batteryConfig: BatteryConfig,
            measuredClampBatteryA: Double?,
            measuredResistanceMohm: Double?,
            socHintPct: Double?,
            resetBannerSeen: Boolean,
        ): Pair<LiveElectricalSnapshot, CrankBreakoutEventRecord?> {
            val v = power.busVoltageV ?: 0.0
            if (v > 4.0) {
                val prevMin = minVoltageV
                val prevMax = maxVoltageV
                minVoltageV = if (prevMin == null) v else minOf(prevMin, v)
                maxVoltageV = if (prevMax == null) v else maxOf(prevMax, v)
                voltSum += v
                voltCount++
            }

            // Close any pending outage timer on first healthy sample back
            val outageStart = activeOutageStartMs
            if (outageStart != null && v > 4.0) {
                accumulatedOutageMs += (nowMs - outageStart).coerceAtLeast(0L)
                activeOutageStartMs = null
            }

            // Detect cranking start or ongoing crank
            val baselineCandidate = preBuffer.takeLast(8).maxOfOrNull { it.voltageV } ?: v
            val isRpmCranking = rpm != null && rpm in 1.0..480.0
            val isVoltCranking = v in 4.0..CRANK_SAG_THRESHOLD_V ||
                (v > 4.0 && baselineCandidate >= 11.9 && (baselineCandidate - v) >= CRANK_DROP_TRIGGER_V)

            if (!isInCrankEvent && (isRpmCranking || isVoltCranking || resetBannerSeen)) {
                isInCrankEvent = true
                crankRecoveryStartMs = 0L
                preCrankBaselineV = baselineCandidate.coerceAtLeast(v)
                activeTrigger = if ((nowMs - connectedAtMs) in 0L..90_000L) "AUTO_CONNECT" else "AUTO_LIVE"
                activeResetSeen = resetBannerSeen
                activeCapture.clear()
                val seedPts = preBuffer.takeLast(5)
                val firstBase = seedPts.firstOrNull()?.offsetMs ?: nowMs
                crankStartMs = firstBase
                seedPts.forEach { sp ->
                    activeCapture.add(sp.copy(offsetMs = (sp.offsetMs - firstBase).coerceAtLeast(0L), eventTag = "PRE"))
                }
            }

            val bal = computeLiveBalance(
                power = power,
                rpm = rpm,
                fuelType = fuelType,
                measuredClampBatteryA = measuredClampBatteryA,
                socHintPct = socHintPct,
                isSimulated = isSimulated,
                secondsSinceCrank = secondsSinceLastCrank(nowMs),
                isCrankingNow = isInCrankEvent && crankRecoveryStartMs == 0L && (isRpmCranking || isVoltCranking),
            )
            if (bal.basis == AmpMeasurementBasis.MEASURED) sawMeasuredClamp = true

            // Trapezoidal energy integration (guard against huge sleep/background gaps > 15s and invalid voltage)
            if (v > 4.0 && lastIntegrationMs > 0L && nowMs > lastIntegrationMs) {
                val dtSec = ((nowMs - lastIntegrationMs) / 1000.0)
                if (dtSec in 0.05..MAX_INTEGRATION_DT_SEC) {
                    val avgLoad = 0.5 * (lastLoadA + bal.ampsUsedA)
                    val avgGen = 0.5 * (lastGenA + bal.ampsGeneratedA)
                    val avgV = if (lastVoltV > 4.0) 0.5 * (lastVoltV + v) else v
                    tripAhUsed += (avgLoad * dtSec) / 3600.0
                    tripAhGenerated += (avgGen * dtSec) / 3600.0
                    tripWhUsed += (avgLoad * avgV * dtSec) / 3600.0
                    tripWhGenerated += (avgGen * avgV * dtSec) / 3600.0
                }
            }
            if (v > 4.0) {
                lastIntegrationMs = nowMs
                lastLoadA = bal.ampsUsedA
                lastGenA = bal.ampsGeneratedA
                lastVoltV = v
            }
            sampleCount++
            if (bal.ampsUsedA > peakLoadA) peakLoadA = bal.ampsUsedA
            if (bal.ampsGeneratedA > peakGeneratedA) peakGeneratedA = bal.ampsGeneratedA
            if (bal.batteryDischargeDrawA > peakBatteryDischargeA) peakBatteryDischargeA = bal.batteryDischargeDrawA

            if (v > 4.0) {
                val tp = LiveElectricalTrendPoint(
                    timestampMs = nowMs,
                    voltageV = v,
                    ampsUsedA = bal.ampsUsedA,
                    ampsGeneratedA = bal.ampsGeneratedA,
                    netBatteryA = bal.netBatteryCurrentA,
                    rpm = rpm,
                )
                trend.addLast(tp)
                while (trend.size > MAX_TREND_POINTS) trend.removeFirst()

                preBuffer.addLast(
                    CrankWaveformPoint(
                        offsetMs = nowMs,
                        voltageV = v,
                        rpm = rpm,
                        ampsUsedA = bal.ampsUsedA,
                        ampsGeneratedA = bal.ampsGeneratedA,
                    )
                )
                while (preBuffer.size > MAX_PRE_SAMPLES) preBuffer.removeFirst()
            }

            var finishedEvent: CrankBreakoutEventRecord? = null
            if (isInCrankEvent && v > 4.0) {
                if (resetBannerSeen) activeResetSeen = true
                val rMohm = effectiveCrankResistanceMohm(batteryConfig, measuredResistanceMohm)
                val drawnA = estimateCrankCurrentAmps(
                    preCrankVoltageV = preCrankBaselineV,
                    sampleVoltageV = v,
                    resistanceMohm = rMohm,
                    fuelType = fuelType,
                    measuredCurrentA = measuredClampBatteryA?.takeIf { it < 0.0 || isRpmCranking || isVoltCranking },
                )
                val offset = (nowMs - crankStartMs).coerceAtLeast(0L)
                val tag = when {
                    resetBannerSeen -> "RESET"
                    v >= CHARGING_RECOVERY_V -> "CHG"
                    isVoltCranking || isRpmCranking -> "SAG"
                    crankRecoveryStartMs > 0L -> "REC"
                    else -> "OK"
                }
                activeCapture.add(
                    CrankWaveformPoint(
                        offsetMs = offset,
                        voltageV = v,
                        rpm = rpm,
                        ampsDrawnA = drawnA,
                        ampsGeneratedA = bal.ampsGeneratedA,
                        ampsUsedA = bal.ampsUsedA,
                        eventTag = tag,
                    )
                )
                if (!isVoltCranking && !isRpmCranking && v >= 11.8) {
                    if (crankRecoveryStartMs == 0L) crankRecoveryStartMs = nowMs
                } else if (isVoltCranking || isRpmCranking) {
                    crankRecoveryStartMs = 0L
                }
                val settledLongEnough = crankRecoveryStartMs > 0L && (nowMs - crankRecoveryStartMs) >= 4_500L
                val reachedCharging = crankRecoveryStartMs > 0L && v >= CHARGING_RECOVERY_V && (nowMs - crankRecoveryStartMs) >= 1_500L
                val timedOut = (nowMs - crankStartMs) >= 18_000L
                if (reachedCharging || settledLongEnough || timedOut) {
                    finishedEvent = finalizeActiveEvent(
                        nowMs = nowMs,
                        batteryConfig = batteryConfig,
                        measuredResistanceMohm = measuredResistanceMohm,
                        fuelType = fuelType,
                        postAltGenA = bal.ampsGeneratedA,
                        postLoadUsedA = bal.ampsUsedA,
                        basis = bal.basis,
                    )
                }
            }

            val snap = LiveElectricalSnapshot(
                timestampMs = nowMs,
                busVoltageV = power.busVoltageV,
                pin16VoltageV = power.busVoltageV.takeIf { power.busVoltageSource.contains("Pin 16") || power.busVoltageSource.contains("ATRV") },
                ecuModuleVoltageV = power.busVoltageV.takeIf { power.busVoltageSource.contains("0142") },
                harnessDropV = power.harnessDropV,
                busVoltageSource = power.busVoltageSource,
                rpm = rpm,
                ampsUsedA = bal.ampsUsedA,
                ampsGeneratedA = bal.ampsGeneratedA,
                netBatteryCurrentA = bal.netBatteryCurrentA,
                batteryDischargeDrawA = bal.batteryDischargeDrawA,
                alternatorCapacityA = power.alternatorCapacityA,
                alternatorAvailableAtRpmA = bal.alternatorAvailableAtRpmA,
                alternatorUtilizationPct = bal.alternatorUtilizationPct,
                headroomA = bal.headroomA,
                headroomPct = bal.headroomPct,
                wattsUsedW = bal.ampsUsedA * v,
                wattsGeneratedW = bal.ampsGeneratedA * v,
                rechargeAbsorptionA = bal.rechargeAbsorptionA,
                tripAhUsed = tripAhUsed,
                tripAhGenerated = tripAhGenerated,
                tripNetAh = tripAhGenerated - tripAhUsed,
                tripWhUsed = tripWhUsed,
                tripWhGenerated = tripWhGenerated,
                peakLoadA = peakLoadA,
                peakGeneratedA = peakGeneratedA,
                peakBatteryDischargeA = peakBatteryDischargeA,
                peakCrankAmpsA = lastCrankPeakA,
                lastCrankMinV = lastCrankMinV,
                lastCrankCause = lastCrankCause,
                minVoltageV = minVoltageV,
                maxVoltageV = maxVoltageV,
                tripElapsedSec = if (connectedAtMs > 0L) ((nowMs - connectedAtMs).coerceAtLeast(0L)) / 1000L else 0L,
                crankCount = crankCount,
                breakoutCount = breakoutCount,
                sampleCount = sampleCount,
                crankWatchStatus = watchStatus(nowMs),
                basis = bal.basis,
                altState = bal.altState,
                statusHeadline = bal.statusHeadline,
                isEngineRunning = bal.altState != AlternatorHealthState.BATTERY_ONLY && bal.altState != AlternatorHealthState.OFFLINE,
                isCranking = bal.altState == AlternatorHealthState.CRANKING,
                hasLiveVehicle = power.hasLiveVehicle,
                isSimulated = isSimulated,
                recentTrend = trend.toList(),
            )
            return snap to finishedEvent
        }

        fun finalizePendingOnDisconnect(
            nowMs: Long,
            batteryConfig: BatteryConfig,
            measuredResistanceMohm: Double?,
            fuelType: DetectedFuelType,
        ): CrankBreakoutEventRecord? {
            if (!isInCrankEvent) return null
            val outageStart = activeOutageStartMs
            if (outageStart != null) {
                accumulatedOutageMs += (nowMs - outageStart).coerceAtLeast(0L)
                activeOutageStartMs = null
            }
            return finalizeActiveEvent(
                nowMs = nowMs,
                batteryConfig = batteryConfig,
                measuredResistanceMohm = measuredResistanceMohm,
                fuelType = fuelType,
                postAltGenA = null,
                postLoadUsedA = null,
                basis = if (isSimulated) AmpMeasurementBasis.SIMULATED else AmpMeasurementBasis.ESTIMATED,
            )
        }

        private fun finalizeActiveEvent(
            nowMs: Long,
            batteryConfig: BatteryConfig,
            measuredResistanceMohm: Double?,
            fuelType: DetectedFuelType,
            postAltGenA: Double?,
            postLoadUsedA: Double?,
            basis: AmpMeasurementBasis,
        ): CrankBreakoutEventRecord {
            val ev = analyzeCrankCapture(
                sessionKey = sessionKey,
                vehicleKey = vehicleKey,
                vehicleLabel = vehicleLabel,
                vin = vin,
                adapterName = adapterName,
                protocolName = protocolName,
                triggerSource = activeTrigger,
                rawPoints = activeCapture.toList(),
                preCrankVoltageOverrideV = preCrankBaselineV,
                batteryConfig = batteryConfig,
                measuredResistanceMohm = measuredResistanceMohm,
                fuelType = fuelType,
                linkDropCount = activeLinkDrops,
                emptyPollCount = activeEmptyPolls,
                outageMs = accumulatedOutageMs,
                resetBannerSeen = activeResetSeen,
                postAltGenAmpsA = postAltGenA,
                postLoadUsedAmpsA = postLoadUsedA,
                basis = basis,
                isSimulated = isSimulated,
                startedAtMsOverride = crankStartMs.takeIf { it > 0L } ?: nowMs,
                recoveredAtMsOverride = nowMs,
            )
            val crankAh = ev.crankMahUsed / 1000.0
            if (crankAh > 0.0) {
                tripAhUsed += crankAh
                tripWhUsed += crankAh * ev.minVoltageV.coerceAtLeast(0.0)
            }
            crankCount++
            if (ev.cause.isFault) breakoutCount++
            lastCrankCompletedMs = nowMs
            lastCrankMinV = ev.minVoltageV
            lastCrankPeakA = ev.peakCrankAmpsA
            lastCrankCause = ev.cause

            isInCrankEvent = false
            activeCapture.clear()
            activeLinkDrops = 0
            activeEmptyPolls = 0
            activeOutageStartMs = null
            accumulatedOutageMs = 0L
            activeResetSeen = false
            crankRecoveryStartMs = 0L
            return ev
        }

        fun recordExternalCrankEvent(ev: CrankBreakoutEventRecord, nowMs: Long = System.currentTimeMillis()) {
            crankCount++
            if (ev.cause.isFault) breakoutCount++
            lastCrankCompletedMs = nowMs
            lastCrankMinV = ev.minVoltageV
            lastCrankPeakA = ev.peakCrankAmpsA
            lastCrankCause = ev.cause
        }

        fun buildTripSummary(nowMs: Long, ended: Boolean): ElectricalTripSummaryRecord? {
            if (sessionKey.isBlank() || sampleCount == 0) return null
            val durSec = ((nowMs - connectedAtMs).coerceAtLeast(0L)) / 1000L
            return ElectricalTripSummaryRecord(
                sessionKey = sessionKey,
                vehicleKey = vehicleKey,
                vehicleLabel = vehicleLabel.ifBlank { "Connected Vehicle" },
                vin = vin,
                adapterName = adapterName,
                startedAtMs = connectedAtMs,
                endedAtMs = if (ended) nowMs else null,
                durationSec = durSec,
                sampleCount = sampleCount,
                ahUsed = tripAhUsed,
                ahGenerated = tripAhGenerated,
                netAh = tripAhGenerated - tripAhUsed,
                whUsed = tripWhUsed,
                whGenerated = tripWhGenerated,
                peakLoadA = peakLoadA,
                peakGenA = peakGeneratedA,
                minVoltageV = minVoltageV,
                maxVoltageV = maxVoltageV,
                avgVoltageV = avgVoltageV(),
                crankCount = crankCount,
                breakoutCount = breakoutCount,
                basis = when {
                    isSimulated -> AmpMeasurementBasis.SIMULATED
                    sawMeasuredClamp -> AmpMeasurementBasis.MEASURED
                    else -> AmpMeasurementBasis.ESTIMATED
                },
                isSimulated = isSimulated,
            )
        }
    }

    fun formatAmps(value: Double?): String =
        value?.let { String.format(Locale.US, "%.1f A", it) } ?: "-- A"

    fun formatSignedAmps(value: Double?): String =
        value?.let { String.format(Locale.US, "%+.1f A", it) } ?: "-- A"

    fun formatAh(value: Double): String = when {
        abs(value) < 0.1 -> String.format(Locale.US, "%.1f mAh", value * 1000.0)
        else -> String.format(Locale.US, "%.2f Ah", value)
    }
}
