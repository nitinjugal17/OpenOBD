package com.example.openobd

import com.example.openobd.data.settings.UserSettings
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.domain.transport.VehicleLinkStatus
import com.example.openobd.domain.transport.VehicleLinkStatusResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimpleModeUxTest {

    @Test
    fun userSettings_defaultsToSimpleModeEnabled() {
        val defaults = UserSettings()
        assertTrue("Simple Mode should be ON by default for effortless UX", defaults.simpleModeEnabled)
        val pro = defaults.copy(simpleModeEnabled = false)
        assertFalse(pro.simpleModeEnabled)
    }

    @Test
    fun linkStatus_staysHonestAndClearInSimpleMode() {
        val off = VehicleLinkStatusResolver.resolve(
            state = ConnectionState.DISCONNECTED,
            transportType = null,
            activeDeviceName = null,
        )
        assertEquals(VehicleLinkStatus.DISCONNECTED, off.status)
        assertEquals("No vehicle connected", off.headline)

        val sim = VehicleLinkStatusResolver.resolve(
            state = ConnectionState.CONNECTED,
            transportType = TransportType.SIMULATOR,
            activeDeviceName = "Demo",
        )
        assertEquals("SIMULATOR MODE", sim.badgeLabel)
    }
}
