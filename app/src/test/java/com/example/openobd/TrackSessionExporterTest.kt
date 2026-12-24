package com.example.openobd

import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.drag.SavedDragRun
import com.example.openobd.domain.drag.SpeedSourceMode
import com.example.openobd.domain.drag.TelemetryLogSample
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.dyno.LivePowerPeakSummary
import com.example.openobd.domain.dyno.LivePowerSample
import com.example.openobd.domain.dyno.PowerEstimationMode
import com.example.openobd.domain.dyno.PowerFuelProfile
import com.example.openobd.domain.egt.EgtAlertZone
import com.example.openobd.domain.egt.EgtDataSource
import com.example.openobd.domain.egt.EgtFuelType
import com.example.openobd.domain.egt.EgtPeakSummary
import com.example.openobd.domain.egt.EgtTelemetrySample
import com.example.openobd.domain.egt.TurbineCalculatorConfig
import com.example.openobd.domain.export.GForceLogBuffer
import com.example.openobd.domain.export.SessionExportFormat
import com.example.openobd.domain.export.TrackExportDataset
import com.example.openobd.domain.export.TrackSessionExporter
import com.example.openobd.domain.gforce.GForceCalibration
import com.example.openobd.domain.gforce.GForceFilterMode
import com.example.openobd.domain.gforce.GForceMountMode
import com.example.openobd.domain.gforce.GForcePeakEnvelope
import com.example.openobd.domain.gforce.GForceSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackSessionExporterTest {

    @Test
    fun buildFileNameSanitizesVehicleAndMatchesFormat() {
        val name = TrackSessionExporter.buildFileName(
            dataset = TrackExportDataset.LIVE_DYNO,
            format = SessionExportFormat.CSV,
            vehicleTitle = "2023 GR Supra (A91)!",
            timestampMs = 1_700_000_000_000L,
        )
        assertTrue(name.startsWith("openobd_dyno_2023_gr_supra_a91_"))
        assertTrue(name.endsWith(".csv"))
    }

    @Test
    fun liveDynoExportsValidCsvAndJson() {
        val samples = listOf(
            LivePowerSample(
                timestampMs = 1_000L,
                rpm = 3500.0,
                mafGramsPerSec = 95.0,
                speedKmh = 80.0,
                throttlePercent = 92.0,
                engineLoadPercent = 88.0,
                vehicleWeightKg = 1520.0,
                crankHp = 210.0,
                wheelHp = 178.5,
                wheelKw = 133.1,
                crankTorqueNm = 428.0,
                wheelTorqueNm = 363.8,
                crankTorqueFtLb = 315.7,
                wheelTorqueFtLb = 268.3,
                accelCrossCheckWhp = 175.0,
                powerToWeightWhpPerTon = 117.4,
                powerToWeightLbPerWhp = 18.8,
                drivetrainLossPct = 15.0,
                saeFactor = 1.01,
                effectiveAfr = 12.6,
                isBlendedWithAccel = true,
                accelG = 0.38,
                aeroLossHp = 8.4,
                rollingLossHp = 5.2,
                estimationSource = "BLENDED",
            ),
            LivePowerSample(
                timestampMs = 2_000L,
                rpm = 5200.0,
                mafGramsPerSec = 152.0,
                speedKmh = 122.0,
                throttlePercent = 100.0,
                engineLoadPercent = 98.0,
                vehicleWeightKg = 1520.0,
                crankHp = 320.0,
                wheelHp = 272.0,
                wheelKw = 202.8,
                crankTorqueNm = 438.0,
                wheelTorqueNm = 372.3,
                crankTorqueFtLb = 323.0,
                wheelTorqueFtLb = 274.6,
                accelCrossCheckWhp = 268.0,
                powerToWeightWhpPerTon = 178.9,
                powerToWeightLbPerWhp = 12.3,
                drivetrainLossPct = 15.0,
                saeFactor = 1.01,
                effectiveAfr = 12.2,
                isBlendedWithAccel = true,
                accelG = 0.44,
                aeroLossHp = 29.8,
                rollingLossHp = 8.1,
                estimationSource = "BLENDED",
            ),
        )
        val peaks = LivePowerPeakSummary(peakWheelHp = 272.0, peakWheelHpRpm = 5200.0, peakCrankHp = 320.0)
        val csv = TrackSessionExporter.formatLiveDyno(
            samples = samples,
            peaks = peaks,
            config = DynoVehicleConfig.DEFAULT,
            fuelProfile = PowerFuelProfile.TURBO_PETROL,
            mode = PowerEstimationMode.BLENDED,
            vehicleTitle = "Track Test Car",
            unitSystem = UnitSystem.METRIC,
            format = SessionExportFormat.CSV,
            exportedAtMs = 5_000L,
        )
        assertTrue(csv.startsWith("timestamp_iso,elapsed_s,rpm,speed_kmh,maf_gps"))
        assertEquals(3, csv.trim().lines().size)

        val json = TrackSessionExporter.formatLiveDyno(
            samples = samples,
            peaks = peaks,
            config = DynoVehicleConfig.DEFAULT,
            fuelProfile = PowerFuelProfile.TURBO_PETROL,
            mode = PowerEstimationMode.BLENDED,
            vehicleTitle = "Track Test Car",
            unitSystem = UnitSystem.METRIC,
            format = SessionExportFormat.JSON,
            exportedAtMs = 5_000L,
        )
        assertTrue(json.contains("\"dataset\": \"live_dyno\""))
        assertTrue(json.contains("\"peakWheelHp\": 272.0"))
        assertTrue(json.contains("\"wheelHp\": 178.5"))
    }

    @Test
    fun gForceEgtAndCombinedBundleExportValidStructure() {
        val gBuffer = GForceLogBuffer(maxSamples = 5)
        repeat(7) { i ->
            gBuffer.ingest(GForceSample(timestampMs = 1_000L + i * 50L, lateralG = 0.6f, longitudinalG = -0.8f, combinedG = 1.0f))
        }
        assertEquals(5, gBuffer.size())

        val gCsv = TrackSessionExporter.formatGForce(
            samples = gBuffer.snapshot(),
            peaks = GForcePeakEnvelope(maxRightG = 0.6f, maxBrakeG = 0.8f, maxCombinedG = 1.0f),
            mountMode = GForceMountMode.FLAT,
            filterMode = GForceFilterMode.BALANCED,
            calibration = GForceCalibration(isCalibrated = true),
            isSimulated = false,
            vehicleTitle = "Track Car",
            format = SessionExportFormat.CSV,
            exportedAtMs = 2_000L,
        )
        assertTrue(gCsv.startsWith("timestamp_iso,elapsed_s,lateral_g,longitudinal_g,combined_g,maneuver"))
        assertTrue(gCsv.contains("TRAIL_BRAKE_RIGHT"))
        assertEquals(6, gCsv.trim().lines().size)

        val egtSamples = listOf(
            EgtTelemetrySample(
                timestampMs = 1_000L,
                egtC = 785.0,
                source = EgtDataSource.OBD_DIRECT_0178,
                airflowGps = 112.0,
                isAirflowEstimated = false,
                fuelFlowGps = 8.9,
                exhaustMassFlowGps = 120.9,
                lambda = 0.86,
                isLambdaEstimated = false,
                afr = 12.6,
                mapKpa = 185.0,
                baroKpa = 101.3,
                boostPsi = 12.1,
                pressureRatio = 1.83,
                compressorOutletTempC = 98.0,
                compressorWorkKw = 7.6,
                turbineIdealPowerKw = 14.2,
                turbineEfficiencyPct = 56.3,
                turbineDeltaTC = 58.0,
                alertZone = EgtAlertZone.OPTIMAL,
            ),
        )
        val egtJsonModel = TrackSessionExporter.buildEgtModel(
            samples = egtSamples,
            peaks = EgtPeakSummary(maxEgtC = 785.0, maxExhaustFlowGps = 120.9, maxBoostPsi = 12.1, maxCompressorWorkKw = 7.6, avgTurbineEffPct = 56.3, sampleCount = 1),
            fuelType = EgtFuelType.GASOLINE,
            config = TurbineCalculatorConfig(),
            isSimulated = false,
            vehicleTitle = "Track Car",
            exportedAtMs = 2_000L,
        )
        val dragRun = SavedDragRun(
            id = 7L,
            timestampMs = 1_000L,
            vehicleLabel = "Track Car",
            sourceMode = SpeedSourceMode.FUSED,
            usedRollout = false,
            isSimulated = false,
            zeroTo60KmhSec = 2.6,
            zeroTo100KmhSec = 4.9,
            zeroTo60MphSec = 4.7,
            sixtyFtSec = 2.0,
            eighthMileSec = 8.3,
            eighthMileTrapKmh = 142.0,
            quarterMileSec = 12.9,
            quarterMileTrapKmh = 178.0,
            peakSpeedKmh = 185.0,
            peakAccelG = 0.68,
            maxRpm = 6400.0,
            slopePercent = -0.2,
            sampleCount = 1,
            samples = listOf(TelemetryLogSample(timeSec = 1.0, speedKmh = 50.0, distanceM = 12.0, accelG = 0.6)),
        )
        val dragJsonModel = TrackSessionExporter.buildDragRunsModel(listOf(dragRun), "Track Car", UnitSystem.METRIC, 2_000L)
        val bundle = TrackSessionExporter.formatCombinedBundleJson(
            vehicleTitle = "Track Car",
            unitSystem = UnitSystem.METRIC,
            dyno = null,
            dragRuns = dragJsonModel,
            gForce = TrackSessionExporter.buildGForceModel(gBuffer.snapshot(), GForcePeakEnvelope(maxCombinedG = 1.0f), GForceMountMode.FLAT, GForceFilterMode.BALANCED, GForceCalibration(), false, "Track Car", 2_000L),
            egt = egtJsonModel,
            exportedAtMs = 2_000L,
        )
        assertTrue(bundle.contains("\"bundleType\": \"openobd_track_analysis_bundle\""))
        assertTrue(bundle.contains("\"egt_turbine_telemetry\""))
        assertTrue(bundle.contains("\"gforce_telemetry\""))
        assertTrue(bundle.contains("\"drag_telemetry_runs\""))
    }
}
