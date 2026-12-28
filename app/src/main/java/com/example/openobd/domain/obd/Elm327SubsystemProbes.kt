package com.example.openobd.domain.obd

import com.example.openobd.domain.battery.ObdBatteryParser
import com.example.openobd.domain.battery.ObdBatterySnapshot
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TpmsProtocolParser
import java.util.Locale

data class TpmsProbeEngineResult(
    val linkLost: Boolean,
    val foundWheels: Map<TirePosition, Double>,
    val foundModule: String,
    val logs: List<String>,
    val skippedNote: String = "",
)

private fun isNonCanProtocolDescription(dp: String): Boolean {
    val u = dp.uppercase(Locale.US)
    return u.contains("9141") || u.contains("14230") || u.contains("KWP") ||
        u.contains("J1850") || u.contains("VPW") || u.contains("PWM")
}

private fun is29BitCanProtocolDescription(dp: String): Boolean {
    val u = dp.uppercase(Locale.US)
    return u.contains("29/") || u.contains("29-BIT") || u.contains("29 BIT")
}

/**
 * Read-only battery/BMS voltage + UDS DID probe executed strictly through public
 * [Elm327ProtocolEngine.sendCommand] with guaranteed broadcast-header restoration.
 */
suspend fun Elm327ProtocolEngine.probeBatteryBmsReadOnly(): Triple<ObdBatterySnapshot?, Boolean, String> {
    val dp = initReport.value?.protocolDescription.orEmpty()
    val isNonCan = isNonCanProtocolDescription(dp)
    val is29Bit = is29BitCanProtocolDescription(dp)
    var changedHeader = false
    var linkLost = false
    return try {
        val atrvRaw = sendCommand("ATRV", timeoutMs = 1_500L, retries = 0)
        if (atrvRaw.equals("DISCONNECTED", ignoreCase = true)) {
            return Triple(null, true, "OBD link lost during battery probe — reconnect adapter.")
        }
        val p42Raw = sendCommand("0142", timeoutMs = 1_500L, retries = 0)
        val rpmRaw = sendCommand("010C", timeoutMs = 1_500L, retries = 0)
        val ambRaw = sendCommand("0146", timeoutMs = 1_500L, retries = 0)
        if (listOf(p42Raw, rpmRaw, ambRaw).any { it.equals("DISCONNECTED", ignoreCase = true) }) {
            return Triple(null, true, "OBD link lost during battery probe — reconnect adapter.")
        }
        val pin16V = ObdBatteryParser.parseAtrvVoltage(atrvRaw)
        val ecuV = ObdBatteryParser.parsePid42Voltage(p42Raw)
        val rpm = ObdBatteryParser.parsePid0CRpm(rpmRaw)
        val ambC = ObdBatteryParser.parsePid46AmbientTempC(ambRaw)
        val dropV = ObdBatteryParser.computeHarnessDropV(pin16V, ecuV)

        var bmsSoc: Double? = null
        var bmsTemp: Double? = null
        var bmsFound = false
        if (!isNonCan && !is29Bit) {
            for (hdr in listOf("7E0", "726", "730")) {
                val hdrRx = sendCommand("ATSH $hdr", timeoutMs = 1_000L, retries = 0)
                if (hdrRx.equals("DISCONNECTED", ignoreCase = true)) {
                    linkLost = true
                    break
                }
                changedHeader = true
                val socRaw = sendCommand("224029", timeoutMs = 1_500L, retries = 0)
                if (socRaw.equals("DISCONNECTED", ignoreCase = true)) {
                    linkLost = true
                    break
                }
                val socBytes = ObdBatteryParser.parseUdsDidPayload(socRaw, "40", "29")
                if (socBytes != null && socBytes.isNotEmpty()) {
                    bmsSoc = (socBytes[0] * 100.0 / 255.0).coerceIn(0.0, 100.0)
                    bmsFound = true
                }
                val tempRaw = sendCommand("22402B", timeoutMs = 1_500L, retries = 0)
                if (tempRaw.equals("DISCONNECTED", ignoreCase = true)) {
                    linkLost = true
                    break
                }
                val tempBytes = ObdBatteryParser.parseUdsDidPayload(tempRaw, "40", "2B")
                if (tempBytes != null && tempBytes.isNotEmpty()) {
                    bmsTemp = (tempBytes[0] - 40.0).coerceIn(-40.0, 85.0)
                    bmsFound = true
                }
                if (bmsFound) break
            }
        }

        if (linkLost) {
            return Triple(null, true, "OBD link lost during BMS DID probe — reconnect adapter.")
        }
        val summary = buildString {
            append(if (pin16V != null) "ATRV ${"%.2f".format(Locale.US, pin16V)}V" else "ATRV N/A")
            append(" · ")
            append(if (ecuV != null) "0142 ${"%.2f".format(Locale.US, ecuV)}V" else "0142 N/A")
            if (dropV != null) append(" · ΔV ${"%.2f".format(Locale.US, dropV)}V")
            if (ambC != null) append(" · Amb ${ambC.toInt()}°C")
            append(
                when {
                    bmsFound -> " · BMS DID responded!"
                    isNonCan -> " · Non-CAN bus (using ATRV+0142)"
                    is29Bit -> " · 29-bit CAN (using ATRV+0142)"
                    else -> " · No OEM BMS UDS DID (using ATRV+0142)"
                },
            )
        }
        val snap = ObdBatterySnapshot(
            adapterPin16VoltageV = pin16V,
            ecuModuleVoltageV = ecuV,
            harnessDropV = dropV,
            engineRpm = rpm,
            ambientTempC = ambC,
            bmsSocPct = bmsSoc,
            bmsTempC = bmsTemp,
            bmsModuleFound = bmsFound,
            enginePhaseLabel = ObdBatteryParser.classifyEnginePhase(rpm, pin16V ?: ecuV),
            bmsProbeSummary = summary,
        )
        Triple(snap, false, summary)
    } finally {
        if (changedHeader && !linkLost) {
            runCatching { sendCommand("ATCRA", timeoutMs = 800L, retries = 0) }
            runCatching { sendCommand(if (is29Bit) "ATSH 18DB33F1" else "ATSH 7DF", timeoutMs = 800L, retries = 0) }
        }
    }
}

/**
 * Read-only UDS TPMS DID probe with non-CAN / 29-bit guards and guaranteed broadcast-header restore.
 */
suspend fun Elm327ProtocolEngine.probeTpmsDidReadOnly(): TpmsProbeEngineResult {
    val dp = initReport.value?.protocolDescription.orEmpty()
    val isNonCan = isNonCanProtocolDescription(dp)
    val is29Bit = is29BitCanProtocolDescription(dp)
    if (isNonCan) {
        return TpmsProbeEngineResult(
            linkLost = false,
            foundWheels = emptyMap(),
            foundModule = "",
            logs = emptyList(),
            skippedNote = "Non-CAN bus detected — OBD-UDS TPMS DIDs require CAN. Use BLE/JK valve sensors instead.",
        )
    }
    if (is29Bit) {
        return TpmsProbeEngineResult(
            linkLost = false,
            foundWheels = emptyMap(),
            foundModule = "",
            logs = emptyList(),
            skippedNote = "29-bit CAN bus detected — standard 11-bit TPMS DID headers skipped. Use BLE/JK valve sensors or Honda VCAN probe.",
        )
    }
    val headers = listOf("7E0" to "Engine", "726" to "BCM", "750" to "TPMS/Body", "7C0" to "Cluster", "730" to "TPMS")
    val dids = listOf("22C00B", "222813", "220111", "220210")
    val logs = mutableListOf<String>()
    var foundWheels: Map<TirePosition, Double> = emptyMap()
    var foundModule = ""
    var changedHeader = false
    var linkLost = false
    return try {
        for ((hdr, label) in headers) {
            val hdrRx = sendCommand("ATSH $hdr", timeoutMs = 1_000L, retries = 0)
            if (hdrRx.equals("DISCONNECTED", ignoreCase = true)) {
                linkLost = true
                break
            }
            changedHeader = true
            for (did in dids) {
                val rx = sendCommand(did, timeoutMs = 1_500L, retries = 0).trim()
                if (rx.equals("DISCONNECTED", ignoreCase = true)) {
                    linkLost = true
                    break
                }
                if (rx.isNotEmpty() && !rx.contains("NO DATA", true) && !rx.contains("ERROR", true)) {
                    logs.add("$hdr ($label) $did → ${rx.replace("\n", " ").take(60)}")
                    val decoded = TpmsProtocolParser.parseObdTpmsDidResponse(rx)
                    if (decoded.isNotEmpty()) {
                        foundWheels = decoded
                        foundModule = "$hdr ($label)"
                        break
                    }
                }
            }
            if (foundWheels.isNotEmpty() || linkLost) break
        }
        TpmsProbeEngineResult(linkLost, foundWheels, foundModule, logs)
    } finally {
        if (changedHeader && !linkLost) {
            runCatching { sendCommand("ATCRA", timeoutMs = 800L, retries = 0) }
            runCatching { sendCommand("ATSH 7DF", timeoutMs = 800L, retries = 0) }
        }
    }
}
