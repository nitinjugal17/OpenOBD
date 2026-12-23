package com.example.openobd.domain.obd

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.transport.ObdTransport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

data class ElmInitReport(
    val adapterVersion: String = "ELM327",
    val protocolDescription: String = "AUTO",
    val supportedPids: Set<Int> = emptySet(),
    val usesAtrvFallback: Boolean = false,
)

/**
 * Thread-safe ELM327 command engine.
 * - Serializes every AT/OBD command through a Mutex.
 * - Buffers incoming chunks until the prompt delimiter `>` arrives.
 * - Supports configurable timeout (default 2500ms) and automatic retry on BUS INIT... ERROR / NO DATA.
 */
class Elm327ProtocolEngine(
    private val defaultTimeoutMs: Long = 2_500L,
    private val maxRetries: Int = 1,
) {
    private val commandMutex = Mutex()
    private val responseBuffer = StringBuilder()
    private var activeTransport: ObdTransport? = null
    private var collectorJob: Job? = null
    private var pendingResponse: CompletableDeferred<String>? = null
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _initReport = MutableStateFlow<ElmInitReport?>(null)
    val initReport: StateFlow<ElmInitReport?> = _initReport.asStateFlow()

    private val _initStepLog = MutableStateFlow<List<String>>(emptyList())
    val initStepLog: StateFlow<List<String>> = _initStepLog.asStateFlow()

    private val _lastRawFrame = MutableStateFlow("")
    val lastRawFrame: StateFlow<String> = _lastRawFrame.asStateFlow()

    private val _isAtrvFallback = MutableStateFlow(false)

    fun attachTransport(transport: ObdTransport) {
        detachTransport()
        activeTransport = transport
        collectorJob = engineScope.launch {
            transport.incomingData.collect { chunk ->
                onChunkReceived(chunk)
            }
        }
    }

    fun detachTransport() {
        collectorJob?.cancel()
        collectorJob = null
        activeTransport = null
        synchronized(responseBuffer) { responseBuffer.setLength(0) }
        pendingResponse?.cancel()
        pendingResponse = null
        _initReport.value = null
        _initStepLog.value = emptyList()
    }

    fun release() {
        detachTransport()
        engineScope.cancel()
    }

    private fun onChunkReceived(chunk: String) {
        synchronized(responseBuffer) {
            responseBuffer.append(chunk)
            val promptIndex = responseBuffer.indexOf('>')
            if (promptIndex >= 0) {
                val complete = responseBuffer.substring(0, promptIndex)
                    .replace('\r', ' ')
                    .replace('\n', ' ')
                    .trim()
                responseBuffer.setLength(0)
                _lastRawFrame.value = complete
                pendingResponse?.complete(complete)
            }
        }
    }

    suspend fun sendCommand(
        command: String,
        timeoutMs: Long = defaultTimeoutMs,
        retries: Int = maxRetries,
    ): String = commandMutex.withLock {
        val transport = activeTransport ?: return@withLock "DISCONNECTED"
        var attempt = 0
        var lastResult = ""
        while (attempt <= retries) {
            val deferred = CompletableDeferred<String>()
            synchronized(responseBuffer) {
                responseBuffer.setLength(0)
                pendingResponse = deferred
            }
            try {
                transport.sendCommand(command)
                val result = withTimeoutOrNull(timeoutMs) { deferred.await() } ?: "TIMEOUT"
                lastResult = result
                val upper = result.uppercase()
                val shouldRetry = (upper.contains("BUS INIT") && upper.contains("ERROR")) ||
                    upper == "NO DATA" ||
                    upper.contains("UNABLE TO CONNECT")
                if (!shouldRetry || attempt == retries) {
                    return@withLock result
                }
                delay(180L)
            } finally {
                synchronized(responseBuffer) {
                    if (pendingResponse === deferred) pendingResponse = null
                }
            }
            attempt++
        }
        lastResult
    }

    /**
     * Runs the required ELM327 initialization sequence:
     * ATZ -> ATE0 -> ATL0 -> ATS0 -> ATSP0 -> 0100 (+ 0120 / 0140 if advertised)
     */
    suspend fun initialize(): ElmInitReport {
        val steps = mutableListOf<String>()
        fun log(entry: String) {
            steps.add(entry)
            _initStepLog.value = steps.toList()
        }

        val version = sendCommand("ATZ", timeoutMs = 3_000L, retries = 0)
            .ifBlank { "ELM327" }
        log("ATZ → $version")

        val echo = sendCommand("ATE0")
        log("ATE0 → $echo")

        val lf = sendCommand("ATL0")
        log("ATL0 → $lf")

        val spaces = sendCommand("ATS0")
        log("ATS0 → $spaces")

        val proto = sendCommand("ATSP0")
        log("ATSP0 → $proto")

        val supported = mutableSetOf<Int>()
        val p00 = sendCommand("0100", timeoutMs = 3_000L, retries = 1)
        supported.addAll(ObdPidRegistry.parseSupportedPidsBitmask(0x00, p00))
        log("0100 → ${supported.size} PIDs advertised")

        if (0x20 in supported) {
            val p20 = sendCommand("0120")
            supported.addAll(ObdPidRegistry.parseSupportedPidsBitmask(0x20, p20))
        }
        if (0x40 in supported) {
            val p40 = sendCommand("0140")
            supported.addAll(ObdPidRegistry.parseSupportedPidsBitmask(0x40, p40))
        }

        // If ECU did not return a bitmask (older adapter quirk), fall back to querying core PIDs
        if (supported.isEmpty()) {
            supported.addAll(PidId.entries.map { it.pidByte })
            log("Fallback → polling core PID list")
        }

        val useAtrv = 0x42 !in supported
        _isAtrvFallback.value = useAtrv
        if (useAtrv) {
            log("0142 unsupported → using ATRV voltage")
        }

        val dp = sendCommand("ATDP", retries = 0)
        val report = ElmInitReport(
            adapterVersion = version.take(36),
            protocolDescription = dp.ifBlank { "AUTO" }.take(40),
            supportedPids = supported,
            usesAtrvFallback = useAtrv,
        )
        _initReport.value = report
        return report
    }

    suspend fun pollSnapshot(supportedPids: Set<Int>, timestampMs: Long = System.currentTimeMillis()): VehicleHealthSnapshot {
        suspend fun queryPid(pid: PidId): Double? {
            if (supportedPids.isNotEmpty() && pid.pidByte !in supportedPids) return null
            val resp = sendCommand(pid.command, retries = 0)
            return ObdPidRegistry.parseDouble(pid, resp)
        }

        val rpm = queryPid(PidId.RPM)
        val speed = queryPid(PidId.SPEED)
        val coolant = queryPid(PidId.COOLANT_TEMP)
        val iat = queryPid(PidId.IAT)
        val maf = queryPid(PidId.MAF)
        val throttle = queryPid(PidId.THROTTLE)
        val load = queryPid(PidId.ENGINE_LOAD)
        val stft = queryPid(PidId.STFT_BANK1)
        val ltft = queryPid(PidId.LTFT_BANK1)
        val map = queryPid(PidId.MAP)
        val voltage = if (_isAtrvFallback.value || 0x42 !in supportedPids) {
            ObdPidRegistry.parseAtrvVoltage(sendCommand("ATRV", retries = 0))
        } else {
            queryPid(PidId.CONTROL_MODULE_VOLTAGE)
                ?: ObdPidRegistry.parseAtrvVoltage(sendCommand("ATRV", retries = 0))
        }

        return VehicleHealthSnapshot(
            timestampMs = timestampMs,
            rpm = rpm,
            speedKmh = speed,
            coolantTempC = coolant,
            intakeAirTempC = iat,
            mafGramsPerSec = maf,
            throttlePercent = throttle,
            engineLoadPercent = load,
            stftPercent = stft,
            ltftPercent = ltft,
            mapKpa = map,
            voltageV = voltage,
        )
    }

    suspend fun readAllDtcs(): List<DtcRecord> {
        val all = mutableListOf<DtcRecord>()
        for (mode in DtcMode.entries) {
            val raw = sendCommand(mode.command, timeoutMs = 3_000L, retries = 1)
            all.addAll(DtcDecoder.decodeResponse(mode, raw))
        }
        return all
    }

    suspend fun clearDtcs(): Boolean {
        val resp = sendCommand("04", timeoutMs = 3_000L, retries = 0).uppercase()
        return resp.contains("44") || resp.contains("OK")
    }
}
