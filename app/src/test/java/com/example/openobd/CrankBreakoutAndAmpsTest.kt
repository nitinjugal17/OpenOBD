package com.example.openobd

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.electrical.ElectricalMonitorController
import com.example.openobd.data.local.OpenObdDatabase
import com.example.openobd.data.local.OpenObdRepository
import com.example.openobd.domain.battery.BatteryConfig
import com.example.openobd.domain.battery.BatteryWaveformSample
import com.example.openobd.domain.car3d.ModulePowerBreakdown
import com.example.openobd.domain.car3d.ValueBasis
import com.example.openobd.domain.electrical.AlternatorHealthState
import com.example.openobd.domain.electrical.AmpMeasurementBasis
import com.example.openobd.domain.electrical.CrankBreakoutCause
import com.example.openobd.domain.electrical.CrankWaveformPoint
import com.example.openobd.domain.electrical.ElectricalExporter
import com.example.openobd.domain.electrical.ElectricalPowerAndCrankEngine
import com.example.openobd.domain.obd.DetectedFuelType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CrankBreakoutAndAmpsTest {

    @Test
    fun alternatorRpmCurve_andCrankCurrentPhysics_areRealistic() {
        assertEquals(0.0, ElectricalPowerAndCrankEngine.computeAlternatorRpmFactor(200.0, false), 0.001)
        val idleF = ElectricalPowerAndCrankEngine.computeAlternatorRpmFactor(800.0, false)
        assertTrue("Idle alt factor should be 0.40..0.55, got $idleF", idleF in 0.40..0.55)
        assertEquals(1.0, ElectricalPowerAndCrankEngine.computeAlternatorRpmFactor(2500.0, false), 0.001)
        assertEquals(1.0, ElectricalPowerAndCrankEngine.computeAlternatorRpmFactor(0.0, true), 0.001)

        val rTotal = ElectricalPowerAndCrankEngine.effectiveCrankResistanceMohm(BatteryConfig(ratedValue = 680))
        val amps = ElectricalPowerAndCrankEngine.estimateCrankCurrentAmps(12.6, 10.0, rTotal, DetectedFuelType.PETROL)
        assertTrue("Expected realistic petrol crank amps (150..350 A), got $amps", amps in 150.0..350.0)
        assertEquals(0.0, ElectricalPowerAndCrankEngine.estimateCrankCurrentAmps(12.6, 10.0, rTotal, DetectedFuelType.EV), 0.001)
        assertEquals(212.5, ElectricalPowerAndCrankEngine.estimateCrankCurrentAmps(12.6, 10.0, rTotal, DetectedFuelType.PETROL, measuredCurrentA = -212.5), 0.01)
    }

    @Test
    fun liveBalance_classifiesHealthy_deficit_lowOutput_overVoltage_andMeasuredClamp() {
        val basePower = ModulePowerBreakdown(
            busVoltageV = 14.1,
            busVoltageSource = "OBD 0142",
            totalCurrentA = 28.0,
            alternatorCapacityA = 110.0,
            hasLiveVehicle = true,
            basis = ValueBasis.ESTIMATED,
        )
        val healthy = ElectricalPowerAndCrankEngine.computeLiveBalance(
            power = basePower,
            rpm = 1800.0,
            fuelType = DetectedFuelType.PETROL,
            measuredClampBatteryA = null,
            socHintPct = 85.0,
            isSimulated = false,
        )
        assertEquals(AlternatorHealthState.CHARGING_HEALTHY, healthy.altState)
        assertTrue(healthy.ampsGeneratedA > healthy.ampsUsedA)
        assertTrue(healthy.netBatteryCurrentA > 0.0)
        assertEquals(AmpMeasurementBasis.ESTIMATED, healthy.basis)

        val lowOut = ElectricalPowerAndCrankEngine.computeLiveBalance(
            power = basePower.copy(busVoltageV = 12.1),
            rpm = 900.0,
            fuelType = DetectedFuelType.PETROL,
            measuredClampBatteryA = null,
            socHintPct = 80.0,
            isSimulated = false,
        )
        assertEquals(AlternatorHealthState.LOW_OUTPUT, lowOut.altState)
        assertTrue(lowOut.netBatteryCurrentA < 0.0)

        val overV = ElectricalPowerAndCrankEngine.computeLiveBalance(
            power = basePower.copy(busVoltageV = 15.6),
            rpm = 2000.0,
            fuelType = DetectedFuelType.PETROL,
            measuredClampBatteryA = null,
            socHintPct = 90.0,
            isSimulated = false,
        )
        assertEquals(AlternatorHealthState.OVER_VOLTAGE, overV.altState)

        val measured = ElectricalPowerAndCrankEngine.computeLiveBalance(
            power = basePower.copy(totalCurrentA = 25.0),
            rpm = 1200.0,
            fuelType = DetectedFuelType.PETROL,
            measuredClampBatteryA = 12.0,
            socHintPct = 80.0,
            isSimulated = false,
        )
        assertEquals(AmpMeasurementBasis.MEASURED, measured.basis)
        assertEquals(37.0, measured.ampsGeneratedA, 0.01)
        assertEquals(12.0, measured.netBatteryCurrentA, 0.01)
    }

    @Test
    fun analyzeCrankCapture_detectsClean_lowSag_brownout_andResetBanner() {
        val cleanPts = listOf(
            CrankWaveformPoint(0, 12.55, 0.0),
            CrankWaveformPoint(250, 10.75, 220.0),
            CrankWaveformPoint(650, 10.55, 290.0),
            CrankWaveformPoint(1100, 12.30, 680.0),
            CrankWaveformPoint(2200, 14.12, 850.0),
        )
        val clean = ElectricalPowerAndCrankEngine.analyzeCrankCapture(
            sessionKey = "s1",
            vehicleKey = "V1",
            vehicleLabel = "2016 Honda",
            vin = "MAKGH775DG4003825",
            adapterName = "KONNWEI",
            protocolName = "CAN 29/500",
            triggerSource = "AUTO_CONNECT",
            rawPoints = cleanPts,
        )
        assertEquals(CrankBreakoutCause.CLEAN_CRANK, clean.cause)
        assertTrue(clean.peakCrankAmpsA > 120.0)
        assertTrue(clean.crankMahUsed > 10.0)
        assertNotNull(clean.riseToChargeMs)

        val lowSagPts = listOf(
            CrankWaveformPoint(0, 12.2, 0.0),
            CrankWaveformPoint(300, 9.1, 180.0),
            CrankWaveformPoint(900, 9.3, 210.0),
            CrankWaveformPoint(1700, 13.8, 760.0),
        )
        val lowSag = ElectricalPowerAndCrankEngine.analyzeCrankCapture(
            sessionKey = "s1", vehicleKey = "V1", vehicleLabel = "2016 Honda", vin = "", adapterName = "KONNWEI",
            protocolName = "CAN", triggerSource = "AUTO_CONNECT", rawPoints = lowSagPts,
        )
        assertEquals(CrankBreakoutCause.LOW_BATTERY_SAG, lowSag.cause)

        val brownout = ElectricalPowerAndCrankEngine.analyzeCrankCapture(
            sessionKey = "s1", vehicleKey = "V1", vehicleLabel = "2016 Honda", vin = "", adapterName = "KONNWEI",
            protocolName = "CAN", triggerSource = "AUTO_CONNECT", rawPoints = cleanPts, linkDropCount = 1, outageMs = 1450L,
        )
        assertEquals(CrankBreakoutCause.ADAPTER_BROWNOUT, brownout.cause)

        val reset = ElectricalPowerAndCrankEngine.analyzeCrankCapture(
            sessionKey = "s1", vehicleKey = "V1", vehicleLabel = "2016 Honda", vin = "", adapterName = "KONNWEI",
            protocolName = "CAN", triggerSource = "AUTO_CONNECT", rawPoints = cleanPts, resetBannerSeen = true,
        )
        assertEquals(CrankBreakoutCause.ECU_BUS_RESET, reset.cause)
    }

    @Test
    fun liveMonitor_tracksPostConnectCrank_brownoutOutage_andTripAhIntegration() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, OpenObdDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = OpenObdRepository(db.dao())
            val controller = ElectricalMonitorController(ctx, repo, sessionLogger = null)

            controller.onVehicleConnected(
                vehicleLabel = "2016 Honda",
                vin = "MAKGH775DG4003825",
                adapterName = "KONNWEI",
                protocolName = "ISO 15765-4 (CAN 29/500)",
                isSimulated = false,
                isAutoReconnect = false,
                nowMs = 1_000L,
            )
            assertEquals("ARMED", controller.liveSnapshot.value.crankWatchStatus)

            fun pwr(v: Double, a: Double) = ModulePowerBreakdown(
                busVoltageV = v,
                busVoltageSource = "OBD 0142",
                totalCurrentA = a,
                alternatorCapacityA = 110.0,
                hasLiveVehicle = true,
                basis = ValueBasis.ESTIMATED,
            )

            // Pre-crank healthy key-on
            controller.onTelemetrySample(pwr(12.5, 10.0), 0.0, "2016 Honda", "MAKGH775DG4003825", "CAN 29/500", DetectedFuelType.PETROL, BatteryConfig(), null, null, 85.0, false, false, nowMs = 2_000L)
            // Crank sag + brownout drop + reconnect + recovery to charging
            controller.onTelemetrySample(pwr(10.1, 14.0), 220.0, "2016 Honda", "MAKGH775DG4003825", "CAN 29/500", DetectedFuelType.PETROL, BatteryConfig(), null, null, 85.0, false, false, nowMs = 2_500L)
            controller.onLinkBreakout(emptyPolls = 2, resetBannerSeen = false, isHardDrop = true, batteryConfig = BatteryConfig(), fuelType = DetectedFuelType.PETROL, nowMs = 2_900L)
            controller.onTelemetrySample(pwr(14.15, 24.0), 820.0, "2016 Honda", "MAKGH775DG4003825", "CAN 29/500", DetectedFuelType.PETROL, BatteryConfig(), null, null, 85.0, false, false, nowMs = 4_200L)
            controller.onTelemetrySample(pwr(14.18, 25.0), 850.0, "2016 Honda", "MAKGH775DG4003825", "CAN 29/500", DetectedFuelType.PETROL, BatteryConfig(), null, null, 85.0, false, false, nowMs = 6_200L)

            val savedEvents = repo.getAllElectricalCrankEvents()
            assertEquals("Crank brownout event must be persisted", 1, savedEvents.size)
            assertEquals(CrankBreakoutCause.ADAPTER_BROWNOUT, savedEvents.first().cause)
            assertTrue("Expected positive outageMs >= 1000, got ${savedEvents.first().outageMs}", savedEvents.first().outageMs >= 1_000L)
            assertTrue(controller.liveSnapshot.value.tripAhGenerated > 0.0)
            assertTrue(controller.liveSnapshot.value.tripAhUsed > 0.0)

            // Verify manual crank capture persistence
            controller.recordManualCrankCapture(
                vehicleLabel = "2016 Honda",
                vin = "MAKGH775DG4003825",
                adapterName = "KONNWEI",
                protocolName = "CAN 29/500",
                samples = listOf(
                    BatteryWaveformSample(0, 12.6),
                    BatteryWaveformSample(300, 10.4),
                    BatteryWaveformSample(900, 10.7),
                    BatteryWaveformSample(1800, 14.1),
                ),
                batteryConfig = BatteryConfig(),
                measuredResistanceMohm = null,
                fuelType = DetectedFuelType.PETROL,
                isSimulated = false,
                hasMeasuredCurrent = false,
                postAltGenAmpsA = 32.0,
                postLoadUsedAmpsA = 24.0,
            )
            assertEquals(2, repo.getAllElectricalCrankEvents().size)
            assertEquals(2, controller.liveSnapshot.value.crankCount)
            assertEquals(2, repo.getAllElectricalTripSummaries().first().crankCount)

            // Export sanity check
            val csvEvents = ElectricalExporter.exportCrankEventsToCsv(repo.getAllElectricalCrankEvents())
            assertTrue(csvEvents.contains("ADAPTER_BROWNOUT"))
            val csvTrips = ElectricalExporter.exportTripSummariesToCsv(repo.getAllElectricalTripSummaries())
            assertTrue(csvTrips.contains("2016 Honda"))
            val jsonBundle = ElectricalExporter.exportBundleToJson(repo.getAllElectricalCrankEvents(), repo.getAllElectricalTripSummaries())
            assertTrue(jsonBundle.contains("MAKGH775DG4003825"))

            controller.onSessionEnded(BatteryConfig(), null, DetectedFuelType.PETROL, nowMs = 8_000L)
            assertEquals(1, repo.getAllElectricalTripSummaries().size)
            assertNotNull(repo.getAllElectricalTripSummaries().first().endedAtMs)
        } finally {
            db.close()
        }
    }
}
