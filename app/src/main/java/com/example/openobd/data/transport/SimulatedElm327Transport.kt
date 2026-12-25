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
    private var headersEnabled = false
    private var activeHeader = "7DF"
    private var simDoorsLocked = false
    private var simAutoLock = true
    private var simHornChirp = true
    private var simCalId = "37805-RBB-A560"
    private var simCvn = "A1B2C3D4"
    private var simFlashSession = false
    private var simDpfSootPct = 78.0
    private var simDpfAshGrams = 34.2
    private var simDpfDiffKpa = 18.4
    private var simDpfInletTempC = 285.0
    private var simDpfOutletTempC = 262.0
    private var simDpfRegenActive = false
    private var simDistSinceRegenKm = 612.0
    private var simAdbluePct = 42.0

    override suspend fun connect() {
        _connectionState.value = ConnectionState.CONNECTING
        delay(220)
        tick = 0
        dtcsCleared = false
        headersEnabled = false
        activeHeader = "7DF"
        lastScenario = scenarioProvider()
        _connectionState.value = ConnectionState.CONNECTED
    }

    override suspend fun disconnect() {
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    override suspend fun sendCommand(rawCommand: String) {
        val cmd = rawCommand.trim().uppercase(java.util.Locale.US).replace(" ", "")
        val scenario = scenarioProvider()
        if (scenario != lastScenario) {
            dtcsCleared = false
            simDpfSootPct = if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) 78.0 else 0.0
            simDpfAshGrams = if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) 34.2 else 0.0
            simDpfDiffKpa = if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) 18.4 else 0.0
            simDpfInletTempC = if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) 285.0 else 0.0
            simDpfOutletTempC = if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) 262.0 else 0.0
            simDpfRegenActive = false
            simDistSinceRegenKm = if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) 612.0 else 0.0
            simAdbluePct = 42.0
            lastScenario = scenario
        }
        tick++
        // Realistic compact adapter latency
        delay(if (cmd == "ATZ") 160L else 28L)

        val response = buildResponse(cmd, scenario)
        _incomingData.emit("$response\r\r>")
    }

    private fun buildResponse(cmd: String, scenario: SimulatorScenario): String {
        if (cmd.startsWith("ATSP") && cmd.length == 5) return "OK"
        if (cmd.startsWith("ATSH")) {
            activeHeader = cmd.removePrefix("ATSH").ifBlank { "7DF" }
            return "OK"
        }

        // Simulated BCM / Body Control Module on header 7C0
        if (activeHeader == "7C0") {
            return when (cmd) {
                "190209" -> encodeUds1902Response(if (dtcsCleared) emptyList() else bcmModuleDtcs(scenario))
                "14FFFFFF" -> { dtcsCleared = true; "54" }
                "22F187" -> "62F187" + "38800-BCM-A12".toHexAscii()
                "22F188" -> "62F188" + "BCM-SW-4.10".toHexAscii()
                "22F010" -> "62F010" + if (simDoorsLocked) "01" else "00"
                "224010" -> "62401003C8"
                "2FF0100301" -> { simDoorsLocked = true; "6FF0100301" }
                "2FF0100300" -> { simDoorsLocked = false; "6FF0100300" }
                "2EF02001" -> { simAutoLock = true; "6EF020" }
                "2EF02000" -> { simAutoLock = false; "6EF020" }
                "2EF02101" -> { simHornChirp = true; "6EF021" }
                "2EF02100" -> { simHornChirp = false; "6EF021" }
                else -> "7F2211"
            }
        }

        // Simulated additional CAN ECU modules responding to UDS Service 0x19 02 09 and read-only DIDs
        if (activeHeader in setOf("7E1", "7E2", "7E3", "7E4", "7E5", "720", "760", "7A0", "7D1", "7D4", "7D2", "7B0", "780", "750", "7B3")) {
            return when (cmd) {
                "190209" -> {
                    val list = if (dtcsCleared) emptyList() else secondaryModuleDtcs(activeHeader, scenario)
                    encodeUds1902Response(list)
                }
                "14FFFFFF" -> { dtcsCleared = true; "54" }
                "22F187" -> when (activeHeader) {
                    "7E1" -> "62F187" + "28100-TCM-B04".toHexAscii()
                    "7E2", "760", "7B0" -> "62F187" + "57110-ABS-C09".toHexAscii()
                    "7A0", "750" -> "62F187" + "36700-BCM-M12".toHexAscii()
                    "720" -> "62F187" + "34100-IPC-K05".toHexAscii()
                    else -> "NO DATA"
                }
                "22F188" -> when (activeHeader) {
                    "7E1" -> "62F188" + "TCM-CAL-1.9".toHexAscii()
                    else -> "NO DATA"
                }
                "222101" -> if (activeHeader == "7E1") "622101015A" else "NO DATA"
                "223001" -> if (activeHeader == "7E2") "623001000F" else "NO DATA"
                else -> "NO DATA"
            }
        }

        // Simulate ICE vehicle without HV BMS (7E6)
        if (activeHeader == "7E6") {
            return "NO DATA"
        }

        // Simulated UDS target on physical Engine ECM header (7E0)
        if (activeHeader == "7E0") {
            return when {
                cmd == "1001" -> { simFlashSession = false; "5001003201F4" }
                cmd == "1002" -> { simFlashSession = true; "5002003201F4" }
                cmd == "1003" -> "5003003201F4"
                cmd == "1101" -> { simFlashSession = false; "5101" }
                cmd == "14FFFFFF" -> { dtcsCleared = true; "54" }
                cmd == "22F190" -> "62F190" + "1HGCM82633A004352".toHexAscii()
                cmd == "22F187" -> "62F187" + "37820-RBB-A56".toHexAscii()
                cmd == "22F188" -> "62F188" + simCalId.toHexAscii()
                cmd == "22F189" -> "62F189" + "ECM-V2.4".toHexAscii()
                cmd == "22F191" -> "62F191" + "HW-REV-C3".toHexAscii()
                cmd == "22F197" -> "62F197" + "PGM-FI-ECM".toHexAscii()
                cmd == "221234" -> "6212340A4F"
                cmd == "223456" -> "62345654455354"
                cmd == "222014" -> if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) {
                    "622014%02X".format((simDpfSootPct * 255.0 / 100.0).roundToInt().coerceIn(0, 255))
                } else "7F2231"
                cmd == "222015" -> if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) {
                    "622015%04X%04X".format(
                        (simDpfAshGrams * 10.0).roundToInt().coerceIn(0, 65535),
                        simDistSinceRegenKm.roundToInt().coerceIn(0, 65535),
                    )
                } else "7F2231"
                cmd == "222016" -> if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) {
                    "622016%02X".format((simAdbluePct * 255.0 / 100.0).roundToInt().coerceIn(0, 255))
                } else "7F2231"
                cmd == "31010F01" -> if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) {
                    simDpfRegenActive = true
                    "71010F0101"
                } else "7F3112"
                cmd == "31030F01" -> if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT && simDpfRegenActive) {
                    simDpfSootPct = (simDpfSootPct - 16.0).coerceAtLeast(12.0)
                    simDpfDiffKpa = (simDpfDiffKpa - 3.6).coerceAtLeast(3.2)
                    simDpfInletTempC = if (simDpfSootPct > 20.0) 612.0 else 440.0
                    simDpfOutletTempC = if (simDpfSootPct > 20.0) 638.0 else 415.0
                    if (simDpfSootPct <= 14.0) {
                        simDpfRegenActive = false
                        simDistSinceRegenKm = 0.0
                        dtcsCleared = true
                    }
                    "71030F01" + if (simDpfRegenActive) "01" else "02"
                } else "71030F0102"
                cmd == "31010F02" -> if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) {
                    simDpfAshGrams = 0.0
                    simDpfDiffKpa = 2.8
                    simDistSinceRegenKm = 0.0
                    "71010F0200"
                } else "7F3112"
                cmd == "2701" -> "6701A5C39E11"
                cmd.startsWith("2702") -> if (simFlashSession) "6702" else "7F2722"
                cmd.startsWith("34") -> if (simFlashSession) "74200400" else "7F347F"
                cmd.startsWith("36") -> if (simFlashSession) "76${cmd.drop(2).take(2).padStart(2, '0')}" else "7F3624"
                cmd.startsWith("37") -> {
                    val hint = cmd.removePrefix("37").take(16)
                    if (hint.isNotBlank()) simCalId = hint
                    simCvn = String.format(Locale.US, "%08X", simCalId.hashCode())
                    "77"
                }
                cmd == "3E00" -> "7E00"
                cmd == "8501" -> "C501"
                cmd == "8502" -> "C502"
                else -> "7F${cmd.take(2).ifBlank { "00" }}11"
            }
        }

        return when (cmd) {
            "ATZ", "ATWS" -> "ELM327 v1.5"
            "ATI" -> "ELM327 v1.5"
            "AT@1" -> "OBDII to RS232 Interpreter"
            "ATE0", "ATE1", "ATL0", "ATL1", "ATS0", "ATS1" -> "OK"
            "ATH1" -> { headersEnabled = true; "OK" }
            "ATH0" -> { headersEnabled = false; "OK" }
            "ATDP" -> "AUTO, ISO 15765-4 (CAN 11/500)"
            "ATDPN" -> "A6"
            "ATRV" -> String.format(Locale.US, "%.1fV", computeVoltage(scenario))
            // Supported PIDs bitmasks (with extended decoded + unmapped vendor PIDs):
            "0100" -> if (headersEnabled) {
                "7E80641009E7F8013\r7E906410080000000"
            } else {
                "41009E7F8013"
            }
            "0101" -> encodeMilReadiness(scenario)
            "010A" -> encodeBytePid("410A", (118 + (tick % 5) * 2).coerceIn(0, 255)) // 354–378 kPa fuel pressure
            "010E" -> encodeBytePid("410E", (152 + (tick % 4) * 2).coerceIn(0, 255)) // ~12°–15° BTDC timing advance
            "011C" -> "411C01" // OBD-II (CARB)
            "011F" -> "411F%04X".format((tick * 2 + 120).coerceIn(0, 65535))
            "0120" -> "41208003A001"
            "0121" -> "4121%04X".format(if (dtcsCleared || storedDtcs(scenario).isEmpty()) 0 else 42)
            "012F" -> encodePercentPid("412F", 64.0) // Fuel tank level
            "0130" -> "4130%02X".format(if (dtcsCleared) 0 else 14)
            "0131" -> "4131%04X".format(if (dtcsCleared) 0 else 386)
            "0133" -> encodeBytePid("4133", 101) // Barometric pressure 101 kPa
            "0140" -> "414044048017"
            "0146" -> encodeBytePid("4146", 22 + 40) // Ambient air temp 22 °C
            "014E" -> "414E%04X".format(if (dtcsCleared) 0 else 640)
            "0151" -> if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) "415104" else "415101" // 04=Diesel, 01=Gasoline
            "015C" -> encodeBytePid("415C", (computeCoolant(scenario) + 6).coerceAtLeast(20) + 40) // Engine oil temp
            "015E" -> "415E%04X".format(((computeMaf(scenario) * 0.34).coerceAtLeast(0.6) * 20.0).roundToInt().coerceIn(0, 65535)) // Fuel rate L/h
            "015F" -> "415F01A4" // Unmapped / vendor emission PID sample
            "0160" -> "4160C4000000"
            "0161" -> encodeBytePid("4161", 125 + 18) // Driver demand torque +18%
            "0162" -> encodeBytePid("4162", 125 + 16) // Actual engine torque +16%
            "0166" -> "4166071F002A" // Multi-sensor MAF/vendor raw sample (unmapped)
            "0178" -> if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) {
                val raw = ((simDpfInletTempC + 22.0 + 40.0) * 10.0).roundToInt().coerceIn(0, 65535)
                "417801%04X".format(raw)
            } else "NO DATA"
            "017A" -> if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) {
                val dpRaw = ((simDpfDiffKpa + 327.68) * 100.0).roundToInt().coerceIn(0, 65535)
                "417A01%04X0000".format(dpRaw)
            } else "NO DATA"
            "017C" -> if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) {
                val inRaw = ((simDpfInletTempC + 40.0) * 10.0).roundToInt().coerceIn(0, 65535)
                val outRaw = ((simDpfOutletTempC + 40.0) * 10.0).roundToInt().coerceIn(0, 65535)
                "417C03%04X%04X".format(inRaw, outRaw)
            } else "NO DATA"
            "018B" -> if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) {
                "418B%02X%02X".format(
                    (simDpfSootPct * 255.0 / 100.0).roundToInt().coerceIn(0, 255),
                    if (simDpfRegenActive) 1 else 0,
                )
            } else "NO DATA"
            "020200", "0202" -> {
                val first = if (dtcsCleared) null else storedDtcs(scenario).firstOrNull()
                if (first == null) "4202000000" else "420200${encodeSingleDtcHex(first)}"
            }
            // Mode 09 deep ECU identity (valid check-digit VIN: 1HGCM82633A004352 = 2003 Honda)
            "0900" -> "490055400000"
            "0902" -> "014\r0:490201314847\r1:434D3832363333\r2:41303034333532"
            "0904" -> "490401" + simCalId.toHexAscii()
            "0906" -> "490601$simCvn"
            "090A" -> "490A01" + "ECM-EngineCtrl".toHexAscii()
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

    private fun encodeMilReadiness(scenario: SimulatorScenario): String {
        val storedCount = if (dtcsCleared) 0 else storedDtcs(scenario).size
        val milBit = if (storedCount > 0) 0x80 else 0x00
        val byteA = milBit or (storedCount and 0x7F)
        // Spark vs Compression ignition (bit 3 = 0x08 for Diesel!)
        val byteB = if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) 0x0F else 0x07
        // Non-continuous supported: Cat, EVAP, O2, O2 Heater, EGR (0xE5)
        val byteC = 0xE5
        // Right after DTC clear, Catalyst/EVAP/O2/EGR show incomplete (not ready yet) until drive cycle!
        val byteD = if (dtcsCleared) 0xE5 else 0x00
        return String.format(Locale.US, "4101%02X%02X%02X%02X", byteA, byteB, byteC, byteD)
    }

    private fun encodeSingleDtcHex(code: String): String {
        val safe = code.trim().uppercase(java.util.Locale.US)
        if (safe.length < 5) return "0000"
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
        return String.format(Locale.US, "%02X%02X", a and 0xFF, b and 0xFF)
    }

    private fun String.toHexAscii(): String =
        this.toByteArray(Charsets.US_ASCII).joinToString("") { String.format(Locale.US, "%02X", it) }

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
        SimulatorScenario.DIESEL_DPF_HIGH_SOOT -> if (simDpfRegenActive) 2050 + (tick % 4) * 15 else (760 + sin(tick * 0.2) * 15).roundToInt()
    }

    private fun computeSpeed(s: SimulatorScenario): Int = when (s) {
        SimulatorScenario.HEALTHY_CRUISE,
        SimulatorScenario.OVERHEATING,
        SimulatorScenario.LEAN_VACUUM_LEAK,
        SimulatorScenario.IDLE_INSTABILITY,
        SimulatorScenario.DIESEL_DPF_HIGH_SOOT -> 0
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
        SimulatorScenario.DIESEL_DPF_HIGH_SOOT -> if (simDpfRegenActive) 94 else 88
    }

    private fun computeIat(s: SimulatorScenario): Int = when (s) {
        SimulatorScenario.OVERHEATING -> 49
        SimulatorScenario.THERMOSTAT_STUCK -> 18
        SimulatorScenario.DIESEL_DPF_HIGH_SOOT -> 38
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
        SimulatorScenario.DIESEL_DPF_HIGH_SOOT -> if (simDpfRegenActive) 28.0 + jitter(1.0) else 10.5 + jitter(0.4)
    }

    private fun computeThrottle(s: SimulatorScenario): Double = when (s) {
        SimulatorScenario.HEALTHY_CRUISE,
        SimulatorScenario.OVERHEATING,
        SimulatorScenario.LEAN_VACUUM_LEAK -> 12.2 + jitter(0.4)
        SimulatorScenario.IDLE_INSTABILITY -> 11.4 + jitter(0.6)
        SimulatorScenario.THERMOSTAT_STUCK -> 24.0 + jitter(1.0)
        SimulatorScenario.FAILING_ALTERNATOR -> 18.0 + jitter(0.6)
        SimulatorScenario.MAF_FAULT -> 42.5 + jitter(1.2)
        SimulatorScenario.DIESEL_DPF_HIGH_SOOT -> if (simDpfRegenActive) 32.0 else 100.0
    }

    private fun computeLoad(s: SimulatorScenario): Double = when (s) {
        SimulatorScenario.HEALTHY_CRUISE -> 21.5 + jitter(1.0)
        SimulatorScenario.OVERHEATING -> 29.0 + jitter(1.5)
        SimulatorScenario.THERMOSTAT_STUCK -> 34.0 + jitter(2.0)
        SimulatorScenario.LEAN_VACUUM_LEAK -> 24.5 + jitter(1.5)
        SimulatorScenario.FAILING_ALTERNATOR -> 27.0 + jitter(1.2)
        SimulatorScenario.IDLE_INSTABILITY -> 26.0 + jitter(4.0)
        SimulatorScenario.MAF_FAULT -> 54.0 + jitter(2.0)
        SimulatorScenario.DIESEL_DPF_HIGH_SOOT -> if (simDpfRegenActive) 48.0 else 28.0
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
        SimulatorScenario.DIESEL_DPF_HIGH_SOOT -> if (simDpfRegenActive) 138 else 102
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
        SimulatorScenario.DIESEL_DPF_HIGH_SOOT -> listOf("P2463")
    }

    private fun pendingDtcs(s: SimulatorScenario): List<String> = when (s) {
        SimulatorScenario.HEALTHY_CRUISE -> emptyList()
        SimulatorScenario.OVERHEATING -> listOf("P0118")
        SimulatorScenario.THERMOSTAT_STUCK -> listOf("P0128")
        SimulatorScenario.LEAN_VACUUM_LEAK -> listOf("P0174")
        SimulatorScenario.FAILING_ALTERNATOR -> listOf("P0562")
        SimulatorScenario.IDLE_INSTABILITY -> listOf("P0302")
        SimulatorScenario.MAF_FAULT -> listOf("P0102")
        SimulatorScenario.DIESEL_DPF_HIGH_SOOT -> listOf("P2002")
    }

    private fun permanentDtcs(s: SimulatorScenario): List<String> = when (s) {
        SimulatorScenario.LEAN_VACUUM_LEAK -> listOf("P0171")
        SimulatorScenario.MAF_FAULT -> listOf("P0101")
        SimulatorScenario.DIESEL_DPF_HIGH_SOOT -> listOf("P2463")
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
        return String.format(java.util.Locale.US, "%s%02X", header, value.coerceIn(0, 255))
    }

    private fun encodePercentPid(header: String, percent: Double): String {
        val raw = (percent * 255.0 / 100.0).roundToInt().coerceIn(0, 255)
        return String.format(java.util.Locale.US, "%s%02X", header, raw)
    }

    private fun encodeTrimPid(header: String, trimPercent: Double): String {
        val raw = ((trimPercent * 128.0 / 100.0) + 128.0).roundToInt().coerceIn(0, 255)
        return String.format(java.util.Locale.US, "%s%02X", header, raw)
    }

    private fun encodeDtcResponse(modeHeader: String, dtcs: List<String>): String {
        if (dtcs.isEmpty()) return "${modeHeader}00"
        val encoded = dtcs.joinToString("") { code ->
            val safe = code.trim().uppercase(java.util.Locale.US)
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

    private fun bcmModuleDtcs(scenario: SimulatorScenario): List<Pair<String, Int>> = when (scenario) {
        SimulatorScenario.FAILING_ALTERNATOR -> listOf("U0100" to 0x08) // Lost comm w/ ECM (Confirmed)
        else -> emptyList()
    }

    private fun secondaryModuleDtcs(header: String, scenario: SimulatorScenario): List<Pair<String, Int>> =
        when (header) {
            "7E1" -> when (scenario) { // TCM Transmission
                SimulatorScenario.MAF_FAULT -> listOf("P0700" to 0x08)
                else -> emptyList()
            }
            "7E2", "760", "7B0", "7D1" -> when (scenario) { // ABS / ESP / ESC
                SimulatorScenario.FAILING_ALTERNATOR -> listOf("C0035" to 0x08)
                else -> emptyList()
            }
            "7A0", "750" -> when (scenario) { // BCM (Maruti Suzuki / Hyundai / Toyota / Mahindra / Tata)
                SimulatorScenario.FAILING_ALTERNATOR -> listOf("B1325" to 0x04)
                else -> emptyList()
            }
            "7E3" -> when (scenario) { // SRS Airbag
                else -> emptyList()
            }
            "7E4" -> when (scenario) { // EPS Power Steering
                SimulatorScenario.FAILING_ALTERNATOR -> listOf("P0562" to 0x04) // pending low voltage
                else -> emptyList()
            }
            "7E5" -> when (scenario) { // HVAC Climate
                SimulatorScenario.OVERHEATING -> listOf("B1000" to 0x04)
                else -> emptyList()
            }
            "720" -> when (scenario) { // IPC Instrument Cluster
                SimulatorScenario.IDLE_INSTABILITY -> listOf("U0101" to 0x04)
                else -> emptyList()
            }
            else -> emptyList()
        }

    private fun encodeUds1902Response(dtcs: List<Pair<String, Int>>): String {
        if (dtcs.isEmpty()) return "5902FF"
        val body = dtcs.joinToString("") { (code, statusByte) ->
            val twoByte = encodeSingleDtcHex(code)
            "${twoByte}00%02X".format(statusByte and 0xFF)
        }
        return "5902FF$body"
    }

    private fun Boolean.toInt(): Int = if (this) 1 else 0
}
