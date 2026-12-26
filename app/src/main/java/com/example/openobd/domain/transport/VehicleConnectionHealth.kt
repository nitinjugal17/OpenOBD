package com.example.openobd.domain.transport

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import java.util.Locale

/**
 * Single source of truth describing whether OpenOBD AI is currently reading a real
 * connected vehicle, waiting on an unresponsive ECU, disconnected, failed discovery,
 * failed connection, or running explicitly in virtual simulator mode.
 */
enum class VehicleLinkStatus(
    val badgeLabel: String,
    val isHealthyLive: Boolean = false,
    val isErrorState: Boolean = false,
) {
    LIVE_VEHICLE("LIVE VEHICLE", isHealthyLive = true),
    CONNECTING("CONNECTING"),
    VEHICLE_UNAVAILABLE("VEHICLE UNAVAILABLE", isErrorState = true),
    DISCOVERY_FAILED("DISCOVERY FAILED", isErrorState = true),
    CONNECTION_FAILED("CONNECTION FAILED", isErrorState = true),
    CONNECTION_LOST("LINK LOST", isErrorState = true),
    DISCONNECTED("DISCONNECTED"),
    SIMULATOR_MODE("SIMULATOR MODE"),
}

data class VehicleLinkHealth(
    val status: VehicleLinkStatus,
    val headline: String,
    val detail: String = "",
    val deviceName: String = "",
    val isRealVehicleConnected: Boolean = false,
    val isSimulator: Boolean = false,
    val blocksSimulations: Boolean = false,
    val showRetryAction: Boolean = false,
) {
    val badgeLabel: String get() = status.badgeLabel

    companion object {
        fun disconnected(): VehicleLinkHealth = VehicleLinkHealth(
            status = VehicleLinkStatus.DISCONNECTED,
            headline = "No vehicle connected",
            detail = "Pair or connect a Bluetooth/Wi-Fi OBD-II adapter to read actual vehicle data.",
            showRetryAction = true,
        )
    }
}

object VehicleLinkStatusResolver {

    const val DEFAULT_UNRESPONSIVE_POLL_THRESHOLD = 3

    fun isEmptyVehicleSnapshot(snap: VehicleHealthSnapshot): Boolean =
        snap.rpm == null &&
            snap.speedKmh == null &&
            snap.coolantTempC == null &&
            snap.voltageV == null &&
            snap.mafGramsPerSec == null &&
            snap.throttlePercent == null &&
            snap.mapKpa == null &&
            snap.intakeAirTempC == null &&
            snap.engineLoadPercent == null &&
            snap.stftPercent == null &&
            snap.ltftPercent == null

    fun isRealVehicleActive(state: ConnectionState, transportType: TransportType?): Boolean =
        transportType != null &&
            transportType != TransportType.SIMULATOR &&
            state in setOf(ConnectionState.CONNECTING, ConnectionState.INITIALIZING, ConnectionState.CONNECTED)

    fun resolve(
        state: ConnectionState,
        transportType: TransportType?,
        activeDeviceName: String?,
        errorMessage: String? = null,
        scanStatusMessage: String? = null,
        discoveryFailed: Boolean = false,
        linkWasLost: Boolean = false,
        consecutiveEmptyPolls: Int = 0,
        hasLiveData: Boolean = false,
        unresponsiveThreshold: Int = DEFAULT_UNRESPONSIVE_POLL_THRESHOLD,
    ): VehicleLinkHealth {
        val devName = activeDeviceName?.trim().orEmpty()
        val isSim = transportType == TransportType.SIMULATOR
        val realActive = isRealVehicleActive(state, transportType)

        return when {
            isSim && state == ConnectionState.CONNECTED -> VehicleLinkHealth(
                status = VehicleLinkStatus.SIMULATOR_MODE,
                headline = "Virtual ELM327 Simulator active",
                detail = "Demo data only — connect a real vehicle adapter to disable simulation automatically.",
                deviceName = devName.ifBlank { "Simulator" },
                isSimulator = true,
                blocksSimulations = false,
            )

            state == ConnectionState.CONNECTING || state == ConnectionState.INITIALIZING -> VehicleLinkHealth(
                status = VehicleLinkStatus.CONNECTING,
                headline = if (state == ConnectionState.INITIALIZING) {
                    "Initializing ${devName.ifBlank { "OBD-II adapter" }}..."
                } else {
                    "Connecting to ${devName.ifBlank { "vehicle adapter" }}..."
                },
                detail = if (isSim) "Starting virtual simulator." else "Simulation paused while connecting to real vehicle.",
                deviceName = devName,
                isRealVehicleConnected = realActive,
                isSimulator = isSim,
                blocksSimulations = realActive,
            )

            state == ConnectionState.CONNECTED && !isSim -> {
                if (consecutiveEmptyPolls >= unresponsiveThreshold) {
                    VehicleLinkHealth(
                        status = VehicleLinkStatus.VEHICLE_UNAVAILABLE,
                        headline = "Vehicle unavailable — ECU not responding",
                        detail = "Adapter '$devName' is connected, but no live PIDs came back ($consecutiveEmptyPolls empty polls). Check ignition ON (not ACC), engine/bus awake, or protocol.",
                        deviceName = devName,
                        isRealVehicleConnected = true,
                        blocksSimulations = true,
                        showRetryAction = true,
                    )
                } else {
                    VehicleLinkHealth(
                        status = VehicleLinkStatus.LIVE_VEHICLE,
                        headline = if (hasLiveData) {
                            "Live vehicle connected: ${devName.ifBlank { "OBD-II" }}"
                        } else {
                            "Connected to ${devName.ifBlank { "OBD-II" }} — awaiting first ECU response"
                        },
                        detail = "All modules use real vehicle data. Simulations are turned off.",
                        deviceName = devName,
                        isRealVehicleConnected = true,
                        blocksSimulations = true,
                    )
                }
            }

            state == ConnectionState.ERROR -> {
                val described = describeConnectionError(errorMessage.orEmpty(), devName)
                VehicleLinkHealth(
                    status = VehicleLinkStatus.CONNECTION_FAILED,
                    headline = "Connection failed${if (devName.isNotBlank()) " — $devName" else ""}",
                    detail = described,
                    deviceName = devName,
                    showRetryAction = true,
                )
            }

            linkWasLost -> VehicleLinkHealth(
                status = VehicleLinkStatus.CONNECTION_LOST,
                headline = "Disconnected — vehicle link lost${if (devName.isNotBlank()) " ($devName)" else ""}",
                detail = errorMessage?.takeIf { it.isNotBlank() }
                    ?: "Bluetooth/Wi-Fi link dropped unexpectedly. Verify adapter power, range, and ignition ON, then reconnect.",
                deviceName = devName,
                showRetryAction = true,
            )

            discoveryFailed -> VehicleLinkHealth(
                status = VehicleLinkStatus.DISCOVERY_FAILED,
                headline = "Adapter discovery failed",
                detail = scanStatusMessage?.takeIf { it.isNotBlank() }
                    ?: "No OBD-II adapter could be scanned. Check Bluetooth, permissions, or Wi-Fi adapter IP.",
                showRetryAction = true,
            )

            else -> VehicleLinkHealth.disconnected()
        }
    }

    fun describeBleScanError(errorCode: Int): String = when (errorCode) {
        1 -> "BLE scan already running (error 1). Wait a moment and tap Scan again."
        2 -> "BLE app registration failed (error 2). Toggle Bluetooth OFF/ON and retry."
        3 -> "Internal Bluetooth stack error (error 3). Toggle Bluetooth OFF/ON or use Classic BT / Wi-Fi."
        4 -> "BLE scanning unsupported on this hardware (error 4). Use Classic BT or Wi-Fi TCP."
        5 -> "Out of Bluetooth scan slots (error 5). Close other BLE apps or restart Bluetooth."
        6 -> "Scanning too frequently (error 6). Wait 30 seconds before scanning again."
        else -> "BLE discovery failed (code $errorCode). Check Bluetooth state, permissions, or use Classic BT / Wi-Fi."
    }

    fun describeConnectionError(rawError: String, deviceName: String = ""): String {
        val clean = rawError.trim()
        val low = clean.lowercase(Locale.US)
        val target = if (deviceName.isNotBlank()) "'$deviceName'" else "the OBD-II adapter"
        return when {
            "permission" in low && "usb" in low -> "USB permission was denied for $target. Tap the USB adapter again and choose Allow."
            "permission" in low -> "Bluetooth permission missing. Grant Nearby Devices / Location permission and retry."
            "detach" in low || "unplug" in low || "claim interface" in low || "claiminterface" in low ->
                "USB adapter disconnected or busy ($target). Unplug and replug the OTG cable, then retry."
            "no response at any baud" in low || "did not respond at" in low ->
                "USB serial chip opened, but ELM327 did not respond. Check ignition ON, DLC power, OTG cable, or pick baud manually (38400 / 115200 / 9600)."
            "bulktransfer" in low || "usb endpoint" in low ->
                "USB serial transfer failed on $target. Check the OTG adapter, cable seating, or try a lower baud rate."
            "unavailable" in low && "bluetooth" in low -> "Bluetooth radio is turned off or unavailable. Enable Bluetooth and retry."
            "econnrefused" in low || "connection refused" in low -> "Wi-Fi adapter refused connection. Verify adapter Wi-Fi network, IP (192.168.0.10), and port (35000)."
            "ehostunreach" in low || "no route to host" in low || "enetunreach" in low || "network is unreachable" in low ->
                "Cannot reach Wi-Fi adapter. Connect this phone/tablet to the adapter's own Wi-Fi hotspot and verify IP (192.168.0.10) and port (35000)."
            "timeout" in low || "timed out" in low -> "Timed out reaching $target. Ensure ignition is ON, adapter is seated firmly, and phone is in range."
            "gatt" in low || "133" in low -> "BLE GATT handshake failed with $target. Power-cycle the adapter or retry pairing."
            "socket closed" in low || "read failed" in low || "broken pipe" in low -> "Link dropped from $target. Check ignition ON, adapter power, and Bluetooth/Wi-Fi range."
            "no data" in low || "unable to connect" in low -> "Adapter reached, but vehicle ECU did not respond. Verify ignition ON (engine/bus awake) and protocol support."
            clean.isNotEmpty() -> clean
            else -> "Could not connect to $target. Check power, ignition ON, and adapter pairing."
        }
    }
}
