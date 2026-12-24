package com.example.openobd

import com.example.openobd.domain.acoustics.AcousticAnalyzerEngine
import com.example.openobd.domain.acoustics.AcousticDsp
import com.example.openobd.domain.acoustics.AcousticFrame
import com.example.openobd.domain.acoustics.AcousticZone
import com.example.openobd.domain.acoustics.DriveCondition
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class AcousticAnalyzerTest {

    @Test
    fun fftDetectsDominant1000HzToneAndValidSpl() {
        val sr = AcousticDsp.SAMPLE_RATE_HZ
        val n = AcousticDsp.FFT_SIZE
        val pcm = ShortArray(n) { i ->
            val t = i.toDouble() / sr
            (0.45 * sin(2.0 * PI * 1000.0 * t) * 32767.0).toInt().toShort()
        }

        val frame = AcousticDsp.analyzePcmFrame(
            pcm = pcm,
            sampleCount = n,
            deviceId = 1,
            deviceName = "Test Mic",
            zone = AcousticZone.ENGINE_BAY,
            driveCondition = DriveCondition.IDLE_STATIONARY,
        )

        assertTrue("Expected dominant freq near 1000 Hz, got ${frame.dominantFreqHz}", frame.dominantFreqHz in 950.0..1050.0)
        assertTrue("SPL should be loud for 0.45 amplitude sine wave, got ${frame.estimatedSplDb}", frame.estimatedSplDb in 80.0..102.0)
        assertTrue("Crest factor for sine wave should be ~3 dB, got ${frame.crestFactorDb}", frame.crestFactorDb in 1.5..5.0)
        assertEquals(7, frame.bandLevels.size)
    }

    @Test
    fun inferDriveConditionTracksSpeedChanges() {
        val engine = AcousticAnalyzerEngine()
        assertEquals(
            DriveCondition.IDLE_STATIONARY,
            engine.inferDriveCondition(VehicleHealthSnapshot(speedKmh = 0.0), DriveCondition.CRUISING),
        )
        assertEquals(
            DriveCondition.ACCELERATING,
            engine.inferDriveCondition(VehicleHealthSnapshot(speedKmh = 60.0), DriveCondition.IDLE_STATIONARY),
        )
        assertEquals(
            DriveCondition.CRUISING,
            engine.inferDriveCondition(VehicleHealthSnapshot(speedKmh = 60.5), DriveCondition.IDLE_STATIONARY),
        )
        assertEquals(
            DriveCondition.ACCELERATING,
            engine.inferDriveCondition(VehicleHealthSnapshot(speedKmh = 65.0), DriveCondition.CRUISING),
        )
        assertEquals(
            DriveCondition.BRAKING,
            engine.inferDriveCondition(VehicleHealthSnapshot(speedKmh = 58.0), DriveCondition.CRUISING),
        )
    }

    @Test
    fun detectsBeltSquealBearingHumAndExhaustLeakAndExportsReport() {
        val engine = AcousticAnalyzerEngine()
        repeat(3) { idx ->
            engine.ingest(
                AcousticFrame(
                    timestampMs = 1000L + idx,
                    deviceId = 1,
                    deviceName = "BT Engine Mic",
                    zone = AcousticZone.ENGINE_BAY.name,
                    driveCondition = DriveCondition.IDLE_STATIONARY.name,
                    rmsDbfs = -20.0,
                    peakDbfs = -14.0,
                    estimatedSplDb = 82.0,
                    crestFactorDb = 6.0,
                    dominantFreqHz = 2250.0,
                    spectralCentroidHz = 2200.0,
                    bandLevels = listOf(0.2, 0.25, 0.2, 0.3, 0.78, 0.25, 0.15),
                    rpm = 820.0,
                    speedKmh = 0.0,
                )
            )
            engine.ingest(
                AcousticFrame(
                    timestampMs = 2000L + idx,
                    deviceId = 2,
                    deviceName = "Wired Wheel Mic",
                    zone = AcousticZone.FRONT_LEFT_WHEEL.name,
                    driveCondition = DriveCondition.CRUISING.name,
                    rmsDbfs = -21.0,
                    peakDbfs = -16.0,
                    estimatedSplDb = 81.0,
                    crestFactorDb = 5.0,
                    dominantFreqHz = 480.0,
                    spectralCentroidHz = 510.0,
                    bandLevels = listOf(0.2, 0.3, 0.74, 0.25, 0.15, 0.1, 0.1),
                    rpm = 2400.0,
                    speedKmh = 72.0,
                )
            )
            engine.ingest(
                AcousticFrame(
                    timestampMs = 3000L + idx,
                    deviceId = 3,
                    deviceName = "USB Exhaust Mic",
                    zone = AcousticZone.EXHAUST_EXTERIOR.name,
                    driveCondition = DriveCondition.ACCELERATING.name,
                    rmsDbfs = -18.0,
                    peakDbfs = -13.0,
                    estimatedSplDb = 85.0,
                    crestFactorDb = 5.0,
                    dominantFreqHz = 72.0,
                    spectralCentroidHz = 120.0,
                    bandLevels = listOf(0.80, 0.35, 0.2, 0.1, 0.1, 0.05, 0.05),
                    rpm = 4100.0,
                    speedKmh = 85.0,
                )
            )
        }

        val report = engine.generateReport("2020 Subaru WRX", nowMs = 1_700_000_000_000L)
        assertEquals(3, report.zonesMapped)
        assertEquals(9, report.totalSamples)
        assertTrue("Score should drop below 80 with 3 faults, got ${report.overallScore}", report.overallScore < 80)

        val titles = report.findings.map { it.title }
        assertTrue("Expected belt squeal finding in $titles", titles.any { it.contains("Belt", ignoreCase = true) })
        assertTrue("Expected wheel bearing finding in $titles", titles.any { it.contains("Bearing", ignoreCase = true) })
        assertTrue("Expected exhaust leak finding in $titles", titles.any { it.contains("Exhaust", ignoreCase = true) })

        val shareText = report.buildShareText()
        assertTrue(shareText.contains("OPENOBD AI ACOUSTIC NOISE REPORT"))
        assertTrue(shareText.contains("2020 Subaru WRX"))

        val csv = report.buildCsv()
        assertTrue(csv.startsWith("zone,drive_condition,samples,"))
        assertTrue(csv.contains("Engine Bay"))
    }
}
