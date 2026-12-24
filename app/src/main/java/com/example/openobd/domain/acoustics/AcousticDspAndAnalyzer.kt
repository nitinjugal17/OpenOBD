package com.example.openobd.domain.acoustics

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin Radix-2 FFT audio analyzer + automotive NVH fault inference engine.
 * Converts 16-bit mono PCM audio frames (16 kHz) into SPL dB, crest factor,
 * dominant frequency, 7 diagnostic bands, zone summaries, and actionable fault reports.
 */
object AcousticDsp {
    const val SAMPLE_RATE_HZ = 16_000
    const val FFT_SIZE = 512

    private val hannWindow = DoubleArray(FFT_SIZE) { i ->
        0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))
    }

    fun analyzePcmFrame(
        pcm: ShortArray,
        sampleCount: Int,
        deviceId: Int,
        deviceName: String,
        zone: AcousticZone,
        driveCondition: DriveCondition,
        rpm: Double? = null,
        speedKmh: Double? = null,
        timestampMs: Long = System.currentTimeMillis(),
        isSimulated: Boolean = false,
    ): AcousticFrame {
        val n = sampleCount.coerceAtMost(pcm.size).coerceAtLeast(1)
        var sumSq = 0.0
        var peakAbs = 0.0
        for (i in 0 until n) {
            val norm = pcm[i] / 32768.0
            sumSq += norm * norm
            val a = kotlin.math.abs(norm)
            if (a > peakAbs) peakAbs = a
        }
        val rms = sqrt(sumSq / n).coerceAtLeast(1e-6)
        val peak = peakAbs.coerceAtLeast(1e-6)
        val rmsDbfs = (20.0 * log10(rms)).coerceIn(-96.0, 0.0)
        val peakDbfs = (20.0 * log10(peak)).coerceIn(-96.0, 0.0)
        // Approximate SPL reference for handheld consumer microphones (relative calibration)
        val estimatedSplDb = (rmsDbfs + 102.0).coerceIn(22.0, 130.0)
        val crestFactorDb = (peakDbfs - rmsDbfs).coerceIn(0.0, 30.0)

        // Prepare windowed FFT buffer
        val real = DoubleArray(FFT_SIZE)
        val imag = DoubleArray(FFT_SIZE)
        val copyLen = n.coerceAtMost(FFT_SIZE)
        for (i in 0 until copyLen) {
            real[i] = (pcm[i] / 32768.0) * hannWindow[i]
        }
        fftInPlace(real, imag)

        val half = FFT_SIZE / 2
        val binHz = SAMPLE_RATE_HZ.toDouble() / FFT_SIZE.toDouble()
        var domBin = 1
        var domMag = 0.0
        var weightedFreqSum = 0.0
        var magSum = 0.0
        val magnitudes = DoubleArray(half)

        for (k in 1 until half) {
            val mag = sqrt(real[k] * real[k] + imag[k] * imag[k]) / (FFT_SIZE / 4.0)
            magnitudes[k] = mag
            val freq = k * binHz
            if (freq >= 20.0 && mag > domMag) {
                domMag = mag
                domBin = k
            }
            if (freq >= 20.0) {
                weightedFreqSum += freq * mag
                magSum += mag
            }
        }

        val dominantFreqHz = (domBin * binHz).coerceIn(20.0, 8000.0)
        val spectralCentroidHz = if (magSum > 1e-8) (weightedFreqSum / magSum).coerceIn(20.0, 8000.0) else dominantFreqHz

        val bandLevels = AcousticBand.entries.map { band ->
            val startBin = (band.minHz / binHz).toInt().coerceIn(1, half - 1)
            val endBin = (band.maxHz / binHz).toInt().coerceIn(startBin, half - 1)
            var energy = 0.0
            var count = 0
            for (k in startBin..endBin) {
                energy += magnitudes[k] * magnitudes[k]
                count++
            }
            val bandRms = sqrt(energy / max(1, count)).coerceAtLeast(1e-6)
            val bandDbfs = 20.0 * log10(bandRms)
            // Normalize -76 dBFS .. -10 dBFS into 0.0 .. 1.0 visual scale
            ((bandDbfs + 76.0) / 66.0).coerceIn(0.0, 1.0)
        }

        return AcousticFrame(
            timestampMs = timestampMs,
            deviceId = deviceId,
            deviceName = deviceName,
            zone = zone.name,
            driveCondition = driveCondition.name,
            rmsDbfs = rmsDbfs,
            peakDbfs = peakDbfs,
            estimatedSplDb = estimatedSplDb,
            crestFactorDb = crestFactorDb,
            dominantFreqHz = dominantFreqHz,
            spectralCentroidHz = spectralCentroidHz,
            bandLevels = bandLevels,
            rpm = rpm,
            speedKmh = speedKmh,
            isSimulated = isSimulated,
        )
    }

    /**
     * In-place iterative Cooley-Tukey Radix-2 FFT.
     */
    fun fftInPlace(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenR = cos(ang)
            val wLenI = sin(ang)
            var i = 0
            while (i < n) {
                var wR = 1.0
                var wI = 0.0
                for (k in 0 until len / 2) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + len / 2] * wR - imag[i + k + len / 2] * wI
                    val vI = real[i + k + len / 2] * wI + imag[i + k + len / 2] * wR
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + len / 2] = uR - vR
                    imag[i + k + len / 2] = uI - vI
                    val nextR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextR
                }
                i += len
            }
            len = len shl 1
        }
    }
}

/**
 * Stateful accumulator mapping acoustic frames across vehicle zones and drive conditions,
 * correlating sound signatures with OBD-II speed & RPM to build diagnostic fault reports.
 */
class AcousticAnalyzerEngine(
    private val maxFramesPerBucket: Int = 120,
) {
    private data class BucketKey(val zone: AcousticZone, val condition: DriveCondition)

    private val buckets = mutableMapOf<BucketKey, ArrayDeque<AcousticFrame>>()
    private val micNames = linkedSetOf<String>()
    private var prevSpeedKmh: Double? = null
    private var totalSamples = 0
    private var anySimulated = false

    fun reset() {
        buckets.clear()
        micNames.clear()
        prevSpeedKmh = null
        totalSamples = 0
        anySimulated = false
    }

    fun inferDriveCondition(snapshot: VehicleHealthSnapshot?, fallback: DriveCondition): DriveCondition {
        if (snapshot == null) return fallback
        val speed = snapshot.speedKmh ?: return fallback
        val prev = prevSpeedKmh
        prevSpeedKmh = speed
        if (speed <= 3.0) return DriveCondition.IDLE_STATIONARY
        if (prev != null) {
            val delta = speed - prev
            if (delta >= 2.2 || (snapshot.throttlePercent ?: 0.0) >= 48.0) return DriveCondition.ACCELERATING
            if (delta <= -2.2) return DriveCondition.BRAKING
        }
        return DriveCondition.CRUISING
    }

    fun ingest(frame: AcousticFrame) {
        val zone = AcousticZone.entries.firstOrNull { it.name == frame.zone } ?: AcousticZone.CABIN_FRONT
        val cond = DriveCondition.entries.firstOrNull { it.name == frame.driveCondition } ?: DriveCondition.IDLE_STATIONARY
        val key = BucketKey(zone, cond)
        val dq = buckets.getOrPut(key) { ArrayDeque() }
        dq.addLast(frame)
        while (dq.size > maxFramesPerBucket) dq.removeFirst()
        micNames.add(frame.deviceName)
        totalSamples++
        if (frame.isSimulated) anySimulated = true
    }

    fun totalSampleCount(): Int = totalSamples

    fun buildZoneSummaries(): List<ZoneNoiseSummary> = buckets.entries
        .sortedWith(compareBy({ it.key.zone.ordinal }, { it.key.condition.ordinal }))
        .map { (key, dq) ->
            val count = dq.size.coerceAtLeast(1)
            val avgSpl = dq.sumOf { it.estimatedSplDb } / count
            val peakSpl = dq.maxOf { it.estimatedSplDb }
            val avgCrest = dq.sumOf { it.crestFactorDb } / count
            val avgDomHz = dq.sumOf { it.dominantFreqHz } / count
            val avgBands = List(AcousticBand.entries.size) { bIdx ->
                dq.sumOf { it.bandLevels.getOrElse(bIdx) { 0.0 } } / count
            }
            val rpms = dq.mapNotNull { it.rpm }
            val speeds = dq.mapNotNull { it.speedKmh }
            val severity = classifyZoneSeverity(key.zone, key.condition, avgSpl, avgCrest, avgBands)
            ZoneNoiseSummary(
                zoneName = key.zone.name,
                driveConditionName = key.condition.name,
                sampleCount = dq.size,
                avgSplDb = avgSpl,
                peakSplDb = peakSpl,
                avgCrestDb = avgCrest,
                dominantFreqHz = avgDomHz,
                avgBandLevels = avgBands,
                severityName = severity.name,
                avgRpm = rpms.takeIf { it.isNotEmpty() }?.average(),
                avgSpeedKmh = speeds.takeIf { it.isNotEmpty() }?.average(),
            )
        }

    fun analyzeFaults(summaries: List<ZoneNoiseSummary>): List<AcousticFaultFinding> {
        val findings = mutableListOf<AcousticFaultFinding>()
        for (z in summaries) {
            if (z.sampleCount < 2) continue
            val b = z.avgBandLevels
            val sub = b.getOrElse(0) { 0.0 }
            val knock = b.getOrElse(1) { 0.0 }
            val bearing = b.getOrElse(2) { 0.0 }
            val valve = b.getOrElse(3) { 0.0 }
            val belt = b.getOrElse(4) { 0.0 }
            val turbo = b.getOrElse(5) { 0.0 }
            val hiss = b.getOrElse(6) { 0.0 }

            when (z.zone) {
                AcousticZone.ENGINE_BAY -> {
                    if (belt >= 0.56 && z.avgSplDb >= 74.0) {
                        findings += AcousticFaultFinding(
                            id = "belt_${z.driveCondition.name}",
                            title = "Serpentine Belt / Pulley Squeal",
                            severityName = if (belt >= 0.72) FindingSeverity.CRITICAL.name else FindingSeverity.WARNING.name,
                            zoneName = z.zoneName,
                            driveConditionName = z.driveConditionName,
                            likelyCause = "Glazed/loose accessory belt, worn tensioner bearing, or alternator/AC pulley slip.",
                            evidenceSummary = "High 1.5–3.2 kHz energy (${(belt * 100).toInt()}%) at ${fmt1(z.avgSplDb)} dB, dom ${z.dominantFreqHz.toInt()} Hz",
                            inspectionSteps = listOf(
                                "Inspect serpentine belt ribs for glazing, cracking, or oil contamination.",
                                "Briefly check tensioner deflection and spin idler/alternator pulleys with belt off.",
                            ),
                            recommendedFix = "Replace worn belt and noisy idler/tensioner pulley bearing.",
                            confidencePct = (65 + (belt * 28).toInt()).coerceAtMost(95),
                        )
                    }
                    if ((knock >= 0.52 || valve >= 0.58) && z.avgCrestDb >= 11.0 && z.avgSplDb >= 72.0) {
                        findings += AcousticFaultFinding(
                            id = "knock_${z.driveCondition.name}",
                            title = if (knock >= valve) "Low-Frequency Engine Knock / Rod Tap" else "Valvetrain Tick / Injector Clatter",
                            severityName = if (knock >= valve && z.avgCrestDb >= 14.0) FindingSeverity.CRITICAL.name else FindingSeverity.WARNING.name,
                            zoneName = z.zoneName,
                            driveConditionName = z.driveConditionName,
                            likelyCause = if (knock >= valve) {
                                "Possible detonation, worn piston wrist pin, or connecting rod bearing clearance."
                            } else {
                                "Hydraulic lifter wear, low oil pressure/level, or loud high-pressure injector tick."
                            },
                            evidenceSummary = "Impulsive crest ${fmt1(z.avgCrestDb)} dB with ${if (knock >= valve) "100–300 Hz" else "0.7–1.5 kHz"} spike",
                            inspectionSteps = listOf(
                                "Verify engine oil level, viscosity, and check for metallic glitter in oil filter.",
                                "Cross-check live OBD timing advance, fuel trims, and knock/misfire DTCs.",
                            ),
                            recommendedFix = "Stop hard driving if metallic knock persists; inspect lubrication & timing immediately.",
                            confidencePct = (60 + (z.avgCrestDb * 2.0).toInt()).coerceAtMost(92),
                        )
                    }
                    if ((turbo >= 0.55 || hiss >= 0.55) && z.driveCondition == DriveCondition.ACCELERATING) {
                        findings += AcousticFaultFinding(
                            id = "boost_leak_${z.driveCondition.name}",
                            title = "Turbo Whistle / Boost Hose Air Leak",
                            severityName = FindingSeverity.WATCH.name,
                            zoneName = z.zoneName,
                            driveConditionName = z.driveConditionName,
                            likelyCause = "Split intercooler coupler, loose hose clamp, vacuum leak, or turbo compressor wheel whistle.",
                            evidenceSummary = "Elevated 3.2–8 kHz whistle/hiss under acceleration (${fmt1(z.avgSplDb)} dB)",
                            inspectionSteps = listOf(
                                "Smoke-test or visually inspect charge pipes, intercooler boots, and vacuum lines.",
                                "Check MAF vs MAP boost response in the EGT & Live Dashboard monitors.",
                            ),
                            recommendedFix = "Tighten clamps or replace cracked boost/vacuum hose; inspect turbo shaft play.",
                            confidencePct = 72,
                        )
                    }
                }

                AcousticZone.FRONT_LEFT_WHEEL,
                AcousticZone.FRONT_RIGHT_WHEEL,
                AcousticZone.REAR_LEFT_WHEEL,
                AcousticZone.REAR_RIGHT_WHEEL -> {
                    if (bearing >= 0.52 && z.driveCondition != DriveCondition.IDLE_STATIONARY && z.avgSplDb >= 70.0) {
                        findings += AcousticFaultFinding(
                            id = "bearing_${z.zone.name}_${z.driveCondition.name}",
                            title = "Wheel Bearing Hum / Tire Drone",
                            severityName = if (z.avgSplDb >= 80.0) FindingSeverity.WARNING.name else FindingSeverity.WATCH.name,
                            zoneName = z.zoneName,
                            driveConditionName = z.driveConditionName,
                            likelyCause = "Worn wheel hub bearing, cupped/uneven tire tread, or CV axle whine.",
                            evidenceSummary = "Speed-correlated 300–700 Hz hum at ${fmt1(z.avgSplDb)} dB (${z.zone.shortLabel})",
                            inspectionSteps = listOf(
                                "Raise corner safely and test wheel play at 12/6 o'clock while spinning by hand.",
                                "Check tire tread feathering/cupping and compare pressure with TPMS calculator.",
                            ),
                            recommendedFix = "Replace hub/bearing assembly if roughness or play is present; rotate/balance tires.",
                            confidencePct = 74,
                        )
                    }
                    if ((belt >= 0.52 || turbo >= 0.50) && z.driveCondition == DriveCondition.BRAKING) {
                        findings += AcousticFaultFinding(
                            id = "brake_${z.zone.name}",
                            title = "Brake Pad Squeal / Rotor Wear",
                            severityName = FindingSeverity.WARNING.name,
                            zoneName = z.zoneName,
                            driveConditionName = z.driveConditionName,
                            likelyCause = "Low brake pad material touching wear indicator, glazed pads, or dry slide pins.",
                            evidenceSummary = "High 1.5–5.5 kHz screech while braking (${fmt1(z.avgSplDb)} dB)",
                            inspectionSteps = listOf(
                                "Measure inner & outer pad friction thickness and inspect rotor scoring/lip.",
                                "Check caliper slide pins and anti-squeal shims.",
                            ),
                            recommendedFix = "Replace worn brake pads/rotors and lubricate caliper hardware.",
                            confidencePct = 82,
                        )
                    }
                    if (z.avgCrestDb >= 14.5 && z.driveCondition != DriveCondition.IDLE_STATIONARY) {
                        findings += AcousticFaultFinding(
                            id = "clunk_${z.zone.name}_${z.driveCondition.name}",
                            title = "Suspension Clunk / Impulsive Rattle",
                            severityName = FindingSeverity.WATCH.name,
                            zoneName = z.zoneName,
                            driveConditionName = z.driveConditionName,
                            likelyCause = "Loose sway-bar end link, worn ball joint, strut mount, or caliper rattle.",
                            evidenceSummary = "Sharp transient spikes (crest factor ${fmt1(z.avgCrestDb)} dB) at ${z.zone.shortLabel}",
                            inspectionSteps = listOf(
                                "Inspect sway-bar links, control arm bushings, and tie-rod ends for play.",
                            ),
                            recommendedFix = "Torque loose fasteners and replace worn suspension bushings/links.",
                            confidencePct = 66,
                        )
                    }
                }

                AcousticZone.EXHAUST_EXTERIOR -> {
                    if (sub >= 0.58 && z.avgSplDb >= 78.0) {
                        findings += AcousticFaultFinding(
                            id = "exhaust_${z.driveCondition.name}",
                            title = "Exhaust Leak / Blown Gasket Rumble",
                            severityName = if (z.avgSplDb >= 88.0) FindingSeverity.WARNING.name else FindingSeverity.WATCH.name,
                            zoneName = z.zoneName,
                            driveConditionName = z.driveConditionName,
                            likelyCause = "Cracked flex pipe, leaking exhaust flange gasket, or muffler baffle rust-through.",
                            evidenceSummary = "Heavy 20–100 Hz rumble (${fmt1(z.avgSplDb)} dB peak ${fmt1(z.peakSplDb)} dB)",
                            inspectionSteps = listOf(
                                "Inspect underbody exhaust joints, flex pipe, and hangers for black soot traces.",
                            ),
                            recommendedFix = "Replace leaking gasket/clamp or repair cracked flex section.",
                            confidencePct = 76,
                        )
                    }
                }

                AcousticZone.CABIN_FRONT, AcousticZone.CABIN_REAR -> {
                    if (hiss >= 0.48 && z.driveCondition == DriveCondition.CRUISING && z.avgSplDb >= 66.0) {
                        findings += AcousticFaultFinding(
                            id = "wind_${z.zone.name}",
                            title = "Cabin Wind Noise / Door Seal Leak",
                            severityName = FindingSeverity.INFO.name,
                            zoneName = z.zoneName,
                            driveConditionName = z.driveConditionName,
                            likelyCause = "Compressed door weatherstripping, window alignment gap, or wiper cowl trim noise.",
                            evidenceSummary = "Elevated 5.5–8 kHz wind hiss inside ${z.zone.shortLabel} at cruise",
                            inspectionSteps = listOf(
                                "Inspect door/window rubber seals for tears or flattened spots.",
                                "Run a dollar-bill pinch test along closed door frames.",
                            ),
                            recommendedFix = "Condition or replace worn weatherstrip seals and align door striker if needed.",
                            confidencePct = 68,
                        )
                    }
                    if (z.avgSplDb >= 78.0) {
                        findings += AcousticFaultFinding(
                            id = "cabin_nvh_${z.zone.name}_${z.driveCondition.name}",
                            title = "Excessive Cabin Noise (NVH)",
                            severityName = FindingSeverity.WATCH.name,
                            zoneName = z.zoneName,
                            driveConditionName = z.driveConditionName,
                            likelyCause = "Unusually loud interior resonance from exhaust drone, worn mounts, or tire noise.",
                            evidenceSummary = "Average cabin level ${fmt1(z.avgSplDb)} dB exceeds typical passenger threshold",
                            inspectionSteps = listOf(
                                "Compare against engine bay and wheel readings to pinpoint source path.",
                            ),
                            recommendedFix = "Address dominant source component; inspect engine/transmission mounts.",
                            confidencePct = 70,
                        )
                    }
                }
            }
        }
        return findings.sortedByDescending { it.severity.weight }
    }

    fun generateReport(vehicleLabel: String, nowMs: Long = System.currentTimeMillis()): AcousticDiagnosticReport {
        val summaries = buildZoneSummaries()
        val findings = analyzeFaults(summaries)
        val penalty = findings.sumOf {
            when (it.severity) {
                FindingSeverity.CRITICAL -> 22
                FindingSeverity.WARNING -> 12
                FindingSeverity.WATCH -> 6
                FindingSeverity.INFO -> 2
            }
        }
        val score = (100 - penalty).coerceIn(10, 100)
        val headline = when {
            summaries.isEmpty() -> "No acoustic zones recorded yet."
            findings.any { it.severity == FindingSeverity.CRITICAL } ->
                "Critical abnormal noise detected — inspect before sustained driving."
            findings.any { it.severity == FindingSeverity.WARNING } ->
                "Warning-level mechanical noise signatures found — targeted inspection advised."
            findings.isNotEmpty() ->
                "Minor NVH advisories detected across mapped zones."
            else ->
                "Vehicle acoustic signature looks healthy across all mapped zones."
        }
        return AcousticDiagnosticReport(
            generatedAtMs = nowMs,
            vehicleLabel = vehicleLabel,
            overallScore = score,
            totalSamples = totalSamples,
            zonesMapped = summaries.map { it.zone }.distinct().size,
            microphonesUsed = micNames.toList(),
            isSimulated = anySimulated,
            summaryHeadline = headline,
            zoneSummaries = summaries,
            findings = findings,
        )
    }

    companion object {
        fun classifyZoneSeverity(
            zone: AcousticZone,
            condition: DriveCondition,
            avgSplDb: Double,
            avgCrestDb: Double,
            bandLevels: List<Double>,
        ): ZoneSeverity {
            val maxBand = bandLevels.maxOrNull() ?: 0.0
            val thresholdShift = when (zone) {
                AcousticZone.CABIN_FRONT, AcousticZone.CABIN_REAR -> -10.0
                AcousticZone.ENGINE_BAY, AcousticZone.EXHAUST_EXTERIOR -> 4.0
                else -> 0.0
            } + if (condition == DriveCondition.ACCELERATING) 4.0 else 0.0

            return when {
                avgSplDb >= 86.0 + thresholdShift || (maxBand >= 0.72 && avgSplDb >= 76.0 + thresholdShift) -> ZoneSeverity.ABNORMAL
                avgSplDb >= 76.0 + thresholdShift || avgCrestDb >= 14.5 -> ZoneSeverity.ELEVATED
                avgSplDb >= 58.0 + thresholdShift -> ZoneSeverity.NORMAL
                else -> ZoneSeverity.QUIET
            }
        }

        private fun fmt1(v: Double): String = String.format(java.util.Locale.US, "%.1f", v)
    }
}
