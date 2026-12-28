package com.example.openobd.domain.transport

import kotlinx.coroutines.flow.StateFlow

object ObdSignatures {
    val KNOWN_SIGNATURES = listOf(
        "KONNWEI",
        "KONWEI",
        "KDIAG",
        "SRS201",
        "SK201",
        "KW901",
        "KW902",
        "KW903",
        "KW905",
        "KW906",
        "OBDLINK",
        "VLINKER",
        "VGATE",
        "ICAR",
        "OBDCHECK",
        "LELINK",
        "TONWON",
        "STN11",
        "STN21",
        "OBDII",
        "OBD2",
        "OBD",
        "ELM327",
        "ELM",
        "V-LINK",
        "VLINK",
        "VEEPEAK",
        "CARISTA",
        "BAFX",
        "NEXAS",
        "THINKDIAG",
        "MUCAR",
        "FOXWELL",
        "LAUNCH",
        "AUTEL",
        "ANCEL",
        "TOPDON",
    )

    // BLE GATT service UUID hints only — generic Classic BT SPP (0x1101) is intentionally excluded
    // because headphones, printers, and GPS pucks also advertise it.
    val KNOWN_BLE_SERVICE_UUID_HINTS = listOf(
        "fff0" to "BLE-FFF0",
        "ffe0" to "BLE-FFE0",
        "6e400001" to "NORDIC-UART",
        "18f0" to "OBD-18F0",
        "e7810a71" to "OBD-UART",
    )

    fun match(deviceName: String?): String? {
        if (deviceName.isNullOrBlank()) return null
        val upper = deviceName.uppercase(java.util.Locale.US)
        return KNOWN_SIGNATURES.firstOrNull { upper.contains(it) }
    }

    fun matchServiceUuids(serviceUuids: List<String>): String? {
        if (serviceUuids.isEmpty()) return null
        val normalized = serviceUuids.map { it.lowercase(java.util.Locale.US) }
        return KNOWN_BLE_SERVICE_UUID_HINTS.firstOrNull { (prefix, _) ->
            normalized.any { it.contains(prefix) }
        }?.second
    }

    fun matchAdapter(deviceName: String?, serviceUuids: List<String> = emptyList()): String? {
        return match(deviceName) ?: matchServiceUuids(serviceUuids)
    }
}

interface DeviceScanner {
    val devices: StateFlow<List<ObdDevice>>
    val isScanning: StateFlow<Boolean>
    val statusMessage: StateFlow<String?>
    val discoveryFailed: StateFlow<Boolean>

    fun startScan()
    fun stopScan()
    fun addWifiEndpoint(host: String, port: Int): ObdDevice
    fun getSimulatorDevice(): ObdDevice
    fun refreshUsbDevices(): List<ObdDevice> = emptyList()
    fun release() {}
    fun clear()
}
