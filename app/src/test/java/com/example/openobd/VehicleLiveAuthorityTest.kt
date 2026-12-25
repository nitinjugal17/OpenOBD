package com.example.openobd

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.caruspex.CaruspexRepository
import com.example.openobd.data.obdb.ObdbRepository
import com.example.openobd.data.opendbc.OpendbcRepository
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.intelligence.DiagStageId
import com.example.openobd.domain.intelligence.OneClickDiagnosisEngine
import com.example.openobd.domain.intelligence.OneClickDiagnosisInput
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.domain.transport.VehicleLinkStatus
import com.example.openobd.domain.transport.VehicleLinkStatusResolver
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VehicleLiveAuthorityTest {

    @Test
    fun resolver_distinguishesLiveUnavailableLostFailedDiscoveryAndSim() {
        val live = VehicleLinkStatusResolver.resolve(
            state = ConnectionState.CONNECTED,
            transportType = TransportType.BLE,
            activeDeviceName = "KONNWEI KW903",
            hasLiveData = true,
            consecutiveEmptyPolls = 0,
        )
        assertEquals(VehicleLinkStatus.LIVE_VEHICLE, live.status)
        assertTrue(live.isRealVehicleConnected)
        assertTrue(live.blocksSimulations)
        assertFalse(live.isSimulator)

        val unavail = VehicleLinkStatusResolver.resolve(
            state = ConnectionState.CONNECTED,
            transportType = TransportType.SPP,
            activeDeviceName = "ELM327 v1.5",
            consecutiveEmptyPolls = 3,
        )
        assertEquals(VehicleLinkStatus.VEHICLE_UNAVAILABLE, unavail.status)
        assertTrue(unavail.blocksSimulations)
        assertTrue(unavail.detail.contains("ignition ON", ignoreCase = true))

        val lost = VehicleLinkStatusResolver.resolve(
            state = ConnectionState.DISCONNECTED,
            transportType = TransportType.BLE,
            activeDeviceName = "KW903",
            linkWasLost = true,
        )
        assertEquals(VehicleLinkStatus.CONNECTION_LOST, lost.status)
        assertTrue(lost.status.isErrorState)

        val connErr = VehicleLinkStatusResolver.resolve(
            state = ConnectionState.ERROR,
            transportType = TransportType.WIFI,
            activeDeviceName = "Wi-Fi OBD-II",
            errorMessage = "ECONNREFUSED",
        )
        assertEquals(VehicleLinkStatus.CONNECTION_FAILED, connErr.status)
        assertTrue(connErr.detail.contains("192.168.0.10"))

        val discErr = VehicleLinkStatusResolver.resolve(
            state = ConnectionState.DISCONNECTED,
            transportType = null,
            activeDeviceName = null,
            discoveryFailed = true,
            scanStatusMessage = "Bluetooth is turned off.",
        )
        assertEquals(VehicleLinkStatus.DISCOVERY_FAILED, discErr.status)
        assertTrue(discErr.detail.contains("Bluetooth is turned off"))

        val sim = VehicleLinkStatusResolver.resolve(
            state = ConnectionState.CONNECTED,
            transportType = TransportType.SIMULATOR,
            activeDeviceName = "Virtual ELM327",
        )
        assertEquals(VehicleLinkStatus.SIMULATOR_MODE, sim.status)
        assertTrue(sim.isSimulator)
        assertFalse(sim.isRealVehicleConnected)
        assertFalse(sim.blocksSimulations)
    }

    @Test
    fun bleScanAndEmptySnapshotHelpers_returnClearDiagnostics() {
        assertTrue(VehicleLinkStatusResolver.isEmptyVehicleSnapshot(VehicleHealthSnapshot(timestampMs = 1L)))
        assertFalse(VehicleLinkStatusResolver.isEmptyVehicleSnapshot(VehicleHealthSnapshot(timestampMs = 1L, rpm = 820.0)))
        assertTrue(VehicleLinkStatusResolver.describeBleScanError(6).contains("too frequently", ignoreCase = true))
        assertTrue(VehicleLinkStatusResolver.describeConnectionError("GATT status 133", "KW903").contains("KW903"))
        assertTrue(VehicleLinkStatusResolver.describeConnectionError("Socket closed").contains("ignition ON", ignoreCase = true))

        val noRoute = VehicleLinkStatusResolver.describeConnectionError("EHOSTUNREACH (No route to host)", "Wi-Fi OBD-II")
        assertTrue("Expected Wi-Fi hotspot guidance, got: $noRoute", noRoute.contains("hotspot", ignoreCase = true))
        assertTrue(noRoute.contains("192.168.0.10"))

        val netUnreach = VehicleLinkStatusResolver.describeConnectionError("ENETUNREACH (Network is unreachable)")
        assertTrue(netUnreach.contains("hotspot", ignoreCase = true))

        val cleanDisconnect = VehicleLinkStatusResolver.resolve(
            state = ConnectionState.DISCONNECTED,
            transportType = null,
            activeDeviceName = null,
            linkWasLost = false,
        )
        assertEquals(VehicleLinkStatus.DISCONNECTED, cleanDisconnect.status)
        assertFalse(cleanDisconnect.status.isErrorState)

        val scanner = com.example.openobd.data.transport.AndroidDeviceScanner(
            ApplicationProvider.getApplicationContext<Context>()
        )
        scanner.startScan()
        assertFalse("Scanner must never stay stuck spinning when BT unavailable", scanner.isScanning.value)
        assertTrue("Scanner must report discoveryFailed when BT cannot start", scanner.discoveryFailed.value)
    }

    @Test
    fun oneClickDiagnosis_realVehicleConnected_disablesSyntheticOpendbcPreview() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val report = OneClickDiagnosisEngine.runFullDiagnosis(
            input = OneClickDiagnosisInput(
                vehicleProfile = VehicleProfile(year = "2003", make = "Honda", model = "Accord"),
                isObdConnected = true,
                isSimulator = false,
                capturedCanFrames = emptyList(),
                currentSnapshot = VehicleHealthSnapshot(timestampMs = 100L, rpm = 840.0, coolantTempC = 89.0, voltageV = 14.1),
            ),
            caruspexRepository = CaruspexRepository.create(ctx),
            obdbRepository = ObdbRepository(ctx),
            opendbcRepository = OpendbcRepository(ctx),
        )
        val dbcStage = report.stages.first { it.id == DiagStageId.OPENDBC_CAN }
        assertFalse("Real vehicle must NEVER fabricate synthetic preview CAN frames", report.canIsPreview)
        assertEquals(0, report.canDecodedCount)
        assertTrue(dbcStage.headline.contains("awaiting live CAN capture", ignoreCase = true))
        assertTrue(dbcStage.detailLines.any { it.contains("synthetic DBC preview disabled", ignoreCase = true) })
    }
}
