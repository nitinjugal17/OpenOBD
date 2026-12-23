package com.example.openobd.domain.transport

import kotlinx.coroutines.flow.StateFlow

object ObdSignatures {
    val KNOWN_SIGNATURES = listOf(
        "KONNWEI",
        "KDIAG",
        "SRS201",
        "KW901",
        "KW902",
        "KW903",
        "KW905",
        "KW906",
        "OBDII",
        "OBD2",
        "OBD",
        "ELM327",
        "V-LINK",
        "VLINK",
        "VEEPEAK",
        "CARISTA",
    )

    fun match(deviceName: String?): String? {
        if (deviceName.isNullOrBlank()) return null
        val upper = deviceName.uppercase()
        return KNOWN_SIGNATURES.firstOrNull { upper.contains(it) }
    }
}

interface DeviceScanner {
    val devices: StateFlow<List<ObdDevice>>
    val isScanning: StateFlow<Boolean>
    val statusMessage: StateFlow<String?>

    fun startScan()
    fun stopScan()
    fun addWifiEndpoint(host: String, port: Int): ObdDevice
    fun getSimulatorDevice(): ObdDevice
    fun clear()
}
