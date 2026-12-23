package com.example.openobd.data.transport

import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.SimulatorScenario
import com.example.openobd.domain.transport.TransportType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import java.util.Locale

/**
 * Full-fidelity virtual ELM327 v1.5 adapter responding with real hex OBD-II frames.
 * Exercises the exact same Elm327ProtocolEngine, PID bitmask, DTC decoder, and AnomalyDetector
 * code paths used by physical Konnwei/ELM327 hardware.
 */
class SimulatedElm327Transport(
    override val device: ObdDevice = defaultDevice(),
    private val scenarioProvider: () -> SimulatorScenario,
) : ObdTransport {

    companion object {
        fun defaultDevice() = ObdDevice(
            id = "sim://elm327-virtual",
            name = "ELM327 v1.5 Virtual Simulator",
            address = "VIRTUAL-ECU-01",
            transportType = TransportType.SIMULATOR,
            rssi = -38,
            matchedSignature = "ELM327",
            isBonded = true,
        )
    }

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _incomingData = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 64,
    )
    override val incomingData: Flow<String> = _incomingData.asSharedFlow()

    private var tick = 0
    private var dtcsCleared = false
    private var lastScenario: SimulatorScenario? = null

    override suspend fun connect() {
        _connectionState.value = ConnectionState.CONNECTING
        delay(220)
        tick = 0
        dtcsCleared = false
        lastScenario = scenarioProvider()
        _connectionState.value = ConnectionState.CONNECTED
    }

    override suspend fun disconnect() {
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    override suspend fun sendCommand(rawCommand: String) {
        val cmd = rawCommand.trim().uppercase().replace(" ", "")
        val scenario = scenarioProvider()
        if (scenario != lastScenario) {
            dtcsCleared = false
            lastScenario = scenario
        }
        tick++
        // Realistic compact adapter latency
        delay(if (cmd == "ATZ") 160L else 28L)

        val response = buildResponse(cmd, scenario)
        _incomingData.emit("$response\r\r>")
    }

    private fun buildResponse(cmd: String, scenario: SimulatorScenario): String {
        return when (cmd) {
            "ATZ" -> "ELM327 v1.5"
            "ATE0", "ATL0", "ATS0", "ATSP0", "ATSP6", "ATH0" -> "OK"
            "ATDP" -> "AUTO, ISO 15765-4 (CAN 11/500)"
            "ATRV" -> String.format(Locale.US, "%.1fV", computeVoltage(scenario))
            // Supported PIDs bitmask:
            // 0100: 04,05,06,07,0B,0C,0D,0F,10,11,20 -> 0x1E1F8001? Let's compute accurately:
            // Bit31=01, Bit28=04, Bit27=05, Bit26=06, Bit25=07, Bit21=0B, Bit20=0C, Bit19=0D,
            // Bit17=0F, Bit16=10, Bit15=11, Bit0=20 => 0x1E3B8001
            "0100" -> "41001E3B8001"
            // 0120: only bit0=40 => 0x00000001
            "0120" -> "412000000001"
            // 0140: bit30=42 (control module voltage) => 0x40000000
            "0140" -> "414040000000"
            "010C" -> encodeRpm(computeRpm(scenario))
            "010D" -> encodeBytePid("410D", computeSpeed(scenario))
            "0105" -> encodeBytePid("4105", computeCoolant(scenario) + 40)
            "010F" -> encodeBytePid("410F", computeIat(scenario) + 40)
            "0110" -> encodeMaf(computeMaf(scenario))
            "0111" -> encodePercentPid("4111", computeThrottle(scenario))
            "0104" -> encodePercentPid("4104", computeLoad(scenario))
            "0106" -> encodeTrimPid("4106", computeStft(scenario))
            "0107" -> encodeTrimPid("4107", computeLtft(scenario))
            "010B" -> encodeBytePid("410B", computeMap(scenario))
            "0142" -> encodeVoltagePid(computeVoltage(scenario))
            "03" -> encodeDtcResponse("43", if (dtcsCleared) emptyList() else storedDtcs(scenario))
            "07" -> encodeDtcResponse("47", if (dtcsCleared) emptyList() else pendingDtcs(scenario))
            "0A" -> encodeDtcResponse("4A", permanentDtcs(scenario))
            "04" -> {
                dtcsCleared = true
                "44"
            }
            else -> "NO DATA"
        }
    }

    private fun jitter(amp: Double): Double = (Random.nextDouble() - 0.5) * 2.0 * amp

    private fun computeRpm(s: SimulatorScenario): Int = when (s) {
        SimulatorScenario.HEALTHY_CRUISE -> (790 + sin(tick * 0.2) * 18 + jitter(10.0)).roundToInt()
        SimulatorScenario.OVERHEATING -> (920 + sin(tick * 0.3) * 28 + jitter(15.0)).roundToInt()
        SimulatorScenario.THERMOSTAT_STUCK -> (1120 + sin(tick * 0.15) * 35 + jitter(20.0)).roundToInt()
        SimulatorScenario.LEAN_VACUUM_LEAK -> (890 + sin(tick * 0.4) * 55 + jitter(25.0)).roundToInt()
        SimulatorScenario.FAILING_ALTERNATOR -> (1180 + sin(tick * 0.2) * 20 + jitter(15.0)).roundToInt()
        SimulatorScenario.IDLE_INSTABILITY -> {
            // Swing strongly ±190 RPM and dip under 550 RPM to fire rule reliably
            val wave = sin(tick * 0.9) * 210
            (720 + wave + jitter(30.0)).roundToInt().coerceIn(480, 1080)
        }
        SimulatorScenario.MAF_FAULT -> (2450 + sin(tick * 0.25) * 80 + jitter(20.0)).roundToInt()
    }

    private fun computeSpeed(s: SimulatorScenario): Int = when (s) {
        SimulatorScenario.HEALTHY_CRUISE,
        SimulatorScenario.OVERHEATING,
        SimulatorScenario.LEAN_VACUUM_LEAK,
        SimulatorScenario.IDLE_INSTABILITY -> 0
        SimulatorScenario.THERMOSTAT_STUCK -> 48
        SimulatorScenario.FAILING_ALTERNATOR -> 24
        SimulatorScenario.MAF_FAULT -> 68
    }

    private fun computeCoolant(s: SimulatorScenario): Int = when (s) {
        SimulatorScenario.HEALTHY_CRUISE -> 89 + (tick % 3 == 0).toInt()
        SimulatorScenario.OVERHEATING -> (108 + (tick % 5)).coerceAtMost(116)
        SimulatorScenario.THERMOSTAT_STUCK -> 56 + (tick % 3)
        SimulatorScenario.LEAN_VACUUM_LEAK -> 91
        SimulatorScenario.FAILING_ALTERNATOR -> 87
        SimulatorScenario.IDLE_INSTABILITY -> 88
        SimulatorScenario.MAF_FAULT -> 90
    }

    private fun computeIat(s: SimulatorScenario): Int = when (s) {
        SimulatorScenario.OVERHEATING -> 49
        SimulatorScenario.THERMOSTAT_STUCK -> 18
        else -> 32 + (tick % 2)
    }

    private fun computeMaf(s: SimulatorScenario): Double = when (s) {
        SimulatorScenario.HEALTHY_CRUISE -> 3.4 + jitter(0.2)
        SimulatorScenario.OVERHEATING -> 4.1 + jitter(0.2)
        SimulatorScenario.THERMOSTAT_STUCK -> 11.8 + jitter(0.5)
        SimulatorScenario.LEAN_VACUUM_LEAK -> 2.8 + jitter(0.2)
        SimulatorScenario.FAILING_ALTERNATOR -> 6.5 + jitter(0.3)
        SimulatorScenario.IDLE_INSTABILITY -> 3.1 + jitter(0.5)
        SimulatorScenario.MAF_FAULT -> 1.8 + jitter(0.15) // Implausibly low for 2450 RPM / 54% load!
    }

    private fun computeThrottle(s: SimulatorScenario): Double = when (s) {
        SimulatorScenario.HEALTHY_CRUISE,
        SimulatorScenario.OVERHEATING,
        SimulatorScenario.LEAN_VACUUM_LEAK -> 12.2 + jitter(0.4)
        SimulatorScenario.IDLE_INSTABILITY -> 11.4 + jitter(0.6)
        SimulatorScenario.THERMOSTAT_STUCK -> 24.0 + jitter(1.0)
        SimulatorScenario.FAILING_ALTERNATOR -> 18.0 + jitter(0.6)
        SimulatorScenario.MAF_FAULT -> 42.5 + jitter(1.2)
    }

    private fun computeLoad(s: SimulatorScenario): Double = when (s) {
        SimulatorScenario.HEALTHY_CRUISE -> 21.5 + jitter(1.0)
        SimulatorScenario.OVERHEATING -> 29.0 + jitter(1.5)
        SimulatorScenario.THERMOSTAT_STUCK -> 34.0 + jitter(2.0)
        SimulatorScenario.LEAN_VACUUM_LEAK -> 24.5 + jitter(1.5)
        SimulatorScenario.FAILING_ALTERNATOR -> 27.0 + jitter(1.2)
        SimulatorScenario.IDLE_INSTABILITY -> 26.0 + jitter(4.0)
        SimulatorScenario.MAF_FAULT -> 54.0 + jitter(2.0)
    }

    private fun computeStft(s: SimulatorScenario): Double = when (s) {
        SimulatorScenario.LEAN_VACUUM_LEAK -> 12.5 + jitter(1.0)
        SimulatorScenario.IDLE_INSTABILITY -> 6.8 + jitter(2.5)
        SimulatorScenario.MAF_FAULT -> 9.4 + jitter(1.2)
        else -> 1.2 + jitter(1.4)
    }

    private fun computeLtft(s: SimulatorScenario): Double = when (s) {
        SimulatorScenario.LEAN_VACUUM_LEAK -> 10.2 + jitter(0.3) // Total ~ +22.7%
        SimulatorScenario.MAF_FAULT -> 8.2 + jitter(0.4) // Total ~ +17.6%
        else -> 0.8 + jitter(0.3)
    }

    private fun computeMap(s: SimulatorScenario): Int = when (s) {
        SimulatorScenario.HEALTHY_CRUISE -> 34
        SimulatorScenario.OVERHEATING -> 38
        SimulatorScenario.LEAN_VACUUM_LEAK -> 44
        SimulatorScenario.MAF_FAULT -> 76
        else -> 36
    }

    private fun computeVoltage(s: SimulatorScenario): Double = when (s) {
        SimulatorScenario.FAILING_ALTERNATOR -> 12.5 + jitter(0.1) // Critical while running!
        SimulatorScenario.HEALTHY_CRUISE -> 14.1 + jitter(0.08)
        else -> 13.9 + jitter(0.1)
    }

    private fun storedDtcs(s: SimulatorScenario): List<String> = when (s) {
        SimulatorScenario.HEALTHY_CRUISE -> emptyList()
        SimulatorScenario.OVERHEATING -> listOf("P0217")
        SimulatorScenario.THERMOSTAT_STUCK -> emptyList()
        SimulatorScenario.LEAN_VACUUM_LEAK -> listOf("P0171")
        SimulatorScenario.FAILING_ALTERNATOR -> emptyList()
        SimulatorScenario.IDLE_INSTABILITY -> listOf("P0300")
        SimulatorScenario.MAF_FAULT -> listOf("P0101")
    }

    private fun pendingDtcs(s: SimulatorScenario): List<String> = when (s) {
        SimulatorScenario.HEALTHY_CRUISE -> emptyList()
        SimulatorScenario.OVERHEATING -> listOf("P0118")
        SimulatorScenario.THERMOSTAT_STUCK -> listOf("P0128")
        SimulatorScenario.LEAN_VACUUM_LEAK -> listOf("P0174")
        SimulatorScenario.FAILING_ALTERNATOR -> listOf("P0562")
        SimulatorScenario.IDLE_INSTABILITY -> listOf("P0302")
        SimulatorScenario.MAF_FAULT -> listOf("P0102")
    }

    private fun permanentDtcs(s: SimulatorScenario): List<String> = when (s) {
        SimulatorScenario.LEAN_VACUUM_LEAK -> listOf("P0171")
        SimulatorScenario.MAF_FAULT -> listOf("P0101")
        else -> emptyList()
    }

    private fun encodeRpm(rpm: Int): String {
        val raw = (rpm * 4).coerceIn(0, 65535)
        return "410C%04X".format(raw)
    }

    private fun encodeMaf(gps: Double): String {
        val raw = (gps * 100.0).roundToInt().coerceIn(0, 65535)
        return "4110%04X".format(raw)
    }

    private fun encodeVoltagePid(volts: Double): String {
        val raw = (volts * 1000.0).roundToInt().coerceIn(0, 65535)
        return "4142%04X".format(raw)
    }

    private fun encodeBytePid(header: String, value: Int): String {
        return "%s%02X".format(header, value.coerceIn(0, 255))
    }

    private fun encodePercentPid(header: String, percent: Double): String {
        val raw = (percent * 255.0 / 100.0).roundToInt().coerceIn(0, 255)
        return "%s%02X".format(header, raw)
    }

    private fun encodeTrimPid(header: String, trimPercent: Double): String {
        val raw = ((trimPercent * 128.0 / 100.0) + 128.0).roundToInt().coerceIn(0, 255)
        return "%s%02X".format(header, raw)
    }

    private fun encodeDtcResponse(modeHeader: String, dtcs: List<String>): String {
        if (dtcs.isEmpty()) return "${modeHeader}00"
        val encoded = dtcs.joinToString("") { code ->
            val safe = code.trim().uppercase()
            if (safe.length < 5) return@joinToString "0000"
            val prefixNibble = when (safe[0]) {
                'P' -> 0
                'C' -> 4
                'B' -> 8
                'U' -> 12
                else -> 0
            }
            val second = safe[1].digitToIntOrNull() ?: 0
            val a = ((prefixNibble + second) shl 4) or (safe[2].digitToIntOrNull(16) ?: 0)
            val b = safe.substring(3, 5).toIntOrNull(16) ?: 0
            String.format(Locale.US, "%02X%02X", a and 0xFF, b and 0xFF)
        }
        return String.format(Locale.US, "%s%02X%s", modeHeader, dtcs.size, encoded)
    }

    private fun Boolean.toInt(): Int = if (this) 1 else 0
}
