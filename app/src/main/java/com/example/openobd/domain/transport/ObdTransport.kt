package com.example.openobd.domain.transport

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class TransportType(val label: String) {
    BLE("BLE"),
    SPP("Classic BT"),
    WIFI("Wi-Fi TCP"),
    USB("USB Serial"),
    SIMULATOR("Simulator"),
}

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    INITIALIZING,
    CONNECTED,
    ERROR,
}

data class ObdDevice(
    val id: String,
    val name: String,
    val address: String,
    val transportType: TransportType,
    val rssi: Int? = null,
    val matchedSignature: String? = null,
    val isBonded: Boolean = false,
    val usbChipset: String? = null,
    val usbVendorId: Int? = null,
    val usbProductId: Int? = null,
) {
    val isKnownObdSignature: Boolean get() = matchedSignature != null
}

enum class SimulatorScenario(
    val displayName: String,
    val subtitle: String,
    val shortBadge: String,
) {
    HEALTHY_CRUISE("Healthy Idle", "Normal telemetry, 0 DTCs", "OK"),
    OVERHEATING("Overheating", "Coolant > 107°C, P0217", "COOLANT"),
    THERMOSTAT_STUCK("Thermostat Open", "Runtime > 8m, < 60°C", "STAT"),
    LEAN_VACUUM_LEAK("Lean / Vacuum Leak", "STFT+LTFT +22%, P0171", "FUEL"),
    FAILING_ALTERNATOR("Weak Alternator", "12.6V running, P0562", "VOLT"),
    IDLE_INSTABILITY("Idle / Misfire Risk", "Warm idle ±190 RPM, P0300", "IDLE"),
    MAF_FAULT("MAF Plausibility", "High RPM/load, MAF 1.9 g/s", "MAF"),
    DIESEL_DPF_HIGH_SOOT("Diesel DPF Soot", "BS6 CRDi · 78% soot, P2002", "DPF"),
}

/**
 * Abstraction for any half-duplex ELM327-compatible byte stream transport.
 */
interface ObdTransport {
    val device: ObdDevice
    val connectionState: StateFlow<ConnectionState>
    val incomingData: Flow<String>

    suspend fun connect()
    suspend fun sendCommand(rawCommand: String)
    suspend fun disconnect()
}
