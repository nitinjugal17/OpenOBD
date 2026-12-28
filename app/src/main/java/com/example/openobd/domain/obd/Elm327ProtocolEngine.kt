package com.example.openobd.domain.obd

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.TransportType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

data class ElmInitReport(
    val adapterVersion: String = "ELM327",
    val protocolDescription: String = "AUTO",
    val supportedPids: Set<Int> = emptySet(),
    val usesAtrvFallback: Boolean = false,
    val adapterResponded: Boolean = true,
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
    private val busTransactionMutex = Mutex()
    private val responseBuffer = StringBuilder()
    private var activeTransport: ObdTransport? = null
    private var collectorJob: Job? = null
    private var pendingResponse: CompletableDeferred<String>? = null
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Optional hook invoked with `(tag, message)` for persistent diagnostic logging. */
    @Volatile var onBusTrace: ((String, String) -> Unit)? = null

    /** Serializes multi-command ECU transactions (e.g., ATSH -> query -> restore) against live polling. */
    suspend fun <T> runExclusiveTransaction(block: suspend () -> T): T = busTransactionMutex.withLock {
        block()
    }

    private val _initReport = MutableStateFlow<ElmInitReport?>(null)
    val initReport: StateFlow<ElmInitReport?> = _initReport.asStateFlow()

    private val _initStepLog = MutableStateFlow<List<String>>(emptyList())
    val initStepLog: StateFlow<List<String>> = _initStepLog.asStateFlow()

    private val _lastRawFrame = MutableStateFlow("")
    val lastRawFrame: StateFlow<String> = _lastRawFrame.asStateFlow()

    private val _isAtrvFallback = MutableStateFlow(false)
    private val pidMissCounts = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    private val pidBackoffCycles = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    private val retiredPids = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    @Volatile private var lastCommandEndMs: Long = 0L
    @Volatile private var lastCommandTimedOut: Boolean = false
    @Volatile var lastPollLinkLost: Boolean = false
        private set
    @Volatile var lastPollHadEcuData: Boolean = false
        private set
    @Volatile var lastPollTimedOutCount: Int = 0
        private set
    @Volatile var lastPollResetBannerSeen: Boolean = false
        private set
    @Volatile var lastDtcReadLinkLost: Boolean = false
        private set
    @Volatile private var isNonCanProtocol: Boolean = false
    @Volatile private var is29BitCanProtocol: Boolean = false
    @Volatile private var activeProtocolCode: String = "0"
    @Volatile private var modifiedCanPriority: Boolean = false
    private val transportEpoch = java.util.concurrent.atomic.AtomicLong(0L)

    private fun isRealHardware(): Boolean =
        activeTransport?.device?.transportType != TransportType.SIMULATOR

    private fun isConfirmedNonCanProtocol(dp: String): Boolean =
        dp.contains("9141", ignoreCase = true) ||
            dp.contains("14230", ignoreCase = true) ||
            dp.contains("KWP", ignoreCase = true) ||
            dp.contains("J1850", ignoreCase = true)

    private fun isConfirmed29BitCan(dp: String, dpn: String = activeProtocolCode): Boolean {
        val cleanDpn = dpn.uppercase(java.util.Locale.US).replace("A", "").trim()
        return dp.contains("29/", ignoreCase = true) ||
            dp.contains("29-BIT", ignoreCase = true) ||
            dp.contains("29 BIT", ignoreCase = true) ||
            cleanDpn in setOf("7", "9", "B", "D")
    }

    /**
     * Sets a CAN TX header safely across 11-bit CAN, 29-bit CAN (ISO 15765-4 / Honda VCAN),
     * and ELM327 v1.5 clones (e.g. KDIAG327 / KONNWEI) which reject 8-hex `ATSH18DA10F1` with `?`
     * and require `ATCP18` + 6-hex `ATSHDA10F1`.
     */
    private suspend fun setCanHeader(
        headerHex: String,
        timeoutMs: Long = 1_000L,
        assume29Bit: Boolean? = null,
    ): String {
        val clean = headerHex.trim().uppercase(java.util.Locale.US).removePrefix("0X")
        if (clean.isEmpty()) return ""
        if (isNonCanProtocol && assume29Bit == null) {
            onBusTrace?.invoke("HDR_SKIP", "Skipped CAN header $clean on K-line/non-CAN bus")
            return "SKIPPED_NON_CAN"
        }
        val use29Bit = assume29Bit ?: is29BitCanProtocol
        val effectiveHex = when {
            use29Bit && clean == "7DF" -> "18DB33F1"
            use29Bit && clean == "7E0" -> "18DA10F1"
            else -> clean
        }
        return if (effectiveHex.length == 8) {
            val priorityByte = effectiveHex.substring(0, 2)
            val rest6 = effectiveHex.substring(2)
            val cpReply = sendCommand("ATCP$priorityByte", timeoutMs = timeoutMs, retries = 0)
            if (cpReply.equals("DISCONNECTED", ignoreCase = true)) return cpReply
            if (cpReply.contains("?")) {
                // Rare adapter without ATCP support — try full 8-hex ATSH directly
                sendCommand("ATSH$effectiveHex", timeoutMs = timeoutMs, retries = 0)
            } else {
                modifiedCanPriority = true
                sendCommand("ATSH$rest6", timeoutMs = timeoutMs, retries = 0)
            }
        } else {
            if (use29Bit && effectiveHex.length == 3) {
                onBusTrace?.invoke("HDR_SKIP", "Skipped 11-bit header $effectiveHex on 29-bit CAN bus")
                "SKIPPED_29BIT"
            } else {
                sendCommand("ATSH$effectiveHex", timeoutMs = timeoutMs, retries = 0)
            }
        }
    }

    private suspend fun setEcmPhysicalHeader(timeoutMs: Long = 1_000L): String =
        if (is29BitCanProtocol) setCanHeader("18DA10F1", timeoutMs) else setCanHeader("7E0", timeoutMs)

    private suspend fun restoreBroadcastHeader(timeoutMs: Long = 1_000L) {
        if (isNonCanProtocol) return
        if (is29BitCanProtocol) {
            runCatching { setCanHeader("18DB33F1", timeoutMs) }
        } else {
            runCatching { sendCommand("ATSH7DF", timeoutMs = timeoutMs, retries = 0) }
        }
    }

    private suspend fun restoreAdapterState(
        exitSession: Boolean = false,
        reenableDtcLogging: Boolean = false,
        clearCanFilter: Boolean = false,
        headersOff: Boolean = false,
        spacesOff: Boolean = false,
        restoreBroadcastHeader: Boolean = false,
        restoreProtocol: Boolean = false,
    ) {
        if (activeTransport == null) return
        withContext(NonCancellable) {
            if (activeTransport == null) return@withContext
            if (reenableDtcLogging) {
                runCatching { sendCommand("8501", timeoutMs = 1_000L, retries = 0) }
            }
            if (exitSession) {
                runCatching { sendCommand("1001", timeoutMs = 1_000L, retries = 0) }
            }
            if (clearCanFilter) {
                runCatching { sendCommand("ATCRA", timeoutMs = 1_000L, retries = 0) }
            }
            if (headersOff) {
                runCatching { sendCommand("ATH0", timeoutMs = 1_000L, retries = 0) }
            }
            if (spacesOff) {
                runCatching { sendCommand("ATS0", timeoutMs = 1_000L, retries = 0) }
            }
            if (restoreProtocol) {
                runCatching { sendCommand("ATSP$activeProtocolCode", timeoutMs = 1_500L, retries = 0) }
            }
            if (restoreBroadcastHeader && !isNonCanProtocol) {
                if (!is29BitCanProtocol && modifiedCanPriority) {
                    runCatching { sendCommand("ATCP18", timeoutMs = 1_000L, retries = 0) }
                    modifiedCanPriority = false
                }
                restoreBroadcastHeader(timeoutMs = 1_000L)
            }
        }
    }

    /** Aborts ELM327 monitor mode (`ATMA`) safely and restores headers & broadcast addressing. */
    suspend fun abortAndRestoreAfterMonitor() {
        if (activeTransport == null) return
        withContext(NonCancellable) {
            if (isRealHardware()) {
                runCatching { sendCommand("ATI", timeoutMs = 600L, retries = 0) }
                delay(120L)
            }
            restoreAdapterState(headersOff = true, restoreBroadcastHeader = true)
        }
    }

    fun attachTransport(transport: ObdTransport) {
        detachTransport()
        activeTransport = transport
        collectorJob = engineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            transport.incomingData.collect { chunk ->
                onChunkReceived(chunk)
            }
        }
    }

    fun detachTransport() {
        transportEpoch.incrementAndGet()
        collectorJob?.cancel()
        collectorJob = null
        activeTransport = null
        val stalePending: CompletableDeferred<String>?
        synchronized(responseBuffer) {
            responseBuffer.setLength(0)
            stalePending = pendingResponse
            pendingResponse = null
        }
        stalePending?.complete("DISCONNECTED")
        pidMissCounts.clear()
        pidBackoffCycles.clear()
        retiredPids.clear()
        lastCommandEndMs = 0L
        lastCommandTimedOut = false
        lastPollLinkLost = false
        lastPollHadEcuData = false
        lastPollTimedOutCount = 0
        lastPollResetBannerSeen = false
        lastDtcReadLinkLost = false
        isNonCanProtocol = false
        is29BitCanProtocol = false
        activeProtocolCode = "0"
        modifiedCanPriority = false
        _initReport.value = null
        _initStepLog.value = emptyList()
    }

    fun release() {
        detachTransport()
        engineScope.cancel()
    }

    private fun extractCompleteFrameLocked(): String? {
        val promptIndex = responseBuffer.indexOf('>')
        if (promptIndex < 0) return null
        val rawSegment = responseBuffer.substring(0, promptIndex)
        val remainder = responseBuffer.substring(promptIndex + 1)
        responseBuffer.setLength(0)
        if (remainder.isNotEmpty()) {
            responseBuffer.append(remainder)
        }
        // Preserve line boundaries between multi-ECU frames (e.g. 7E8\r7E9) and command echoes
        // while trimming blank lines so ObdPidRegistry parses each ECU independently.
        val complete = rawSegment
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        _lastRawFrame.value = complete
        return complete
    }

    private fun onChunkReceived(chunk: String) {
        if (chunk.isEmpty()) return
        val cleanedChunk = buildString(chunk.length) {
            for (ch in chunk) {
                if (ch == '>' || ch == '\r' || ch == '\n' || ch == '\t' || ch in ' '..'~') {
                    append(ch)
                }
            }
        }
        if (cleanedChunk.isEmpty()) return
        synchronized(responseBuffer) {
            responseBuffer.append(cleanedChunk)
            if (responseBuffer.length > 4096) {
                responseBuffer.delete(0, responseBuffer.length - 2048)
            }
            val complete = extractCompleteFrameLocked()
            if (complete != null) {
                pendingResponse?.complete(complete)
            }
        }
    }

    private fun expectsNonEmptyReply(expectedCommand: String): Boolean {
        val cmd = expectedCommand.trim().uppercase(java.util.Locale.US)
        if (cmd.isEmpty()) return false
        return cmd.startsWith("01") ||
            cmd.startsWith("02") ||
            cmd == "03" || cmd == "04" || cmd == "07" || cmd == "0A" ||
            cmd.startsWith("09") ||
            cmd.startsWith("14") ||
            cmd.startsWith("21") ||
            cmd.startsWith("22") ||
            cmd.startsWith("AT")
    }

    private fun isShiftedReply(expectedCommand: String, response: String): Boolean {
        val cmd = expectedCommand.trim().uppercase(java.util.Locale.US)
        val upper = response.trim().uppercase(java.util.Locale.US)
        if (upper.isEmpty() ||
            upper == "TIMEOUT" ||
            upper == "DISCONNECTED" ||
            upper.contains("NO DATA") ||
            upper.contains("ERROR") ||
            upper.contains("UNABLE") ||
            upper.contains("STOPPED") ||
            upper.contains("BUFFER FULL") ||
            upper.contains("BUS") ||
            ObdPidRegistry.isNegativeMode01(upper)
        ) {
            return false
        }
        val compact = ObdPidRegistry.sanitizeResponse(upper).replace(Regex("[^0-9A-F]"), "")
        val staleObdRegex = Regex("""(?:41|61)[0-9A-F]{2}|62[0-9A-F]{4}""")
        return when {
            cmd.length == 4 && cmd.startsWith("01") -> {
                val expectedHeader = "41${cmd.substring(2)}"
                !compact.contains(expectedHeader) && staleObdRegex.containsMatchIn(compact)
            }
            cmd.length == 4 && cmd.startsWith("21") -> {
                val expectedHeader = "61${cmd.substring(2)}"
                !compact.contains(expectedHeader) && staleObdRegex.containsMatchIn(compact)
            }
            cmd.length == 6 && cmd.startsWith("22") -> {
                val expectedHeader = "62${cmd.substring(2)}"
                !compact.contains(expectedHeader) && staleObdRegex.containsMatchIn(compact)
            }
            cmd.length == 4 && cmd.startsWith("09") -> {
                val expectedHeader = "49${cmd.substring(2)}"
                !compact.contains(expectedHeader) && staleObdRegex.containsMatchIn(compact)
            }
            cmd.startsWith("AT") -> {
                if (cmd == "ATRV" && Regex("""\d{1,2}(?:\.\d{1,2})?\s*V""").containsMatchIn(upper)) {
                    return false
                }
                if (upper == "OK" ||
                    upper.contains("ELM") ||
                    upper.contains("AUTO") ||
                    upper.contains("ISO") ||
                    upper.contains("CAN") ||
                    upper.contains("SAE") ||
                    upper.contains("KWP") ||
                    upper.contains("J1850")
                ) {
                    return false
                }
                Regex("""(?:^|7E[8-F])(?:41|61|62)[0-9A-F]{2,}""").containsMatchIn(compact)
            }
            else -> false
        }
    }

    private fun isSensitiveWriteCommand(rawCommand: String): Boolean {
        val compact = rawCommand.trim().uppercase(java.util.Locale.US).replace(Regex("\\s+"), "")
        if (compact.isEmpty() || compact.startsWith("AT")) return false
        return compact.startsWith("04") ||
            compact.startsWith("08") ||
            compact.startsWith("14") ||
            compact.startsWith("11") ||
            compact.startsWith("27") ||
            compact.startsWith("28") ||
            compact.startsWith("2E") ||
            compact.startsWith("2F") ||
            compact.startsWith("30") ||
            compact.startsWith("31") ||
            compact.startsWith("34") ||
            compact.startsWith("35") ||
            compact.startsWith("36") ||
            compact.startsWith("37") ||
            compact.startsWith("3B") ||
            compact.startsWith("3D") ||
            (compact.startsWith("85") && !compact.startsWith("8501") && !compact.startsWith("8581")) ||
            compact.startsWith("1002") ||
            compact.startsWith("1082")
    }

    suspend fun sendCommand(
        command: String,
        timeoutMs: Long = defaultTimeoutMs,
        retries: Int = maxRetries,
        allowWrite: Boolean = false,
    ): String = commandMutex.withLock {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) {
            onBusTrace?.invoke("TX_BLOCK", "Rejected blank command (prevents ELM327 repeat-buffer re-execution)")
            return@withLock "EMPTY_BLOCKED"
        }
        if (trimmed.contains('\r') || trimmed.contains('\n')) {
            onBusTrace?.invoke("TX_BLOCK", "Rejected multi-line command containing embedded CR/LF")
            return@withLock "BLOCKED_BY_SAFETY_GATE"
        }
        if (!allowWrite && isSensitiveWriteCommand(trimmed)) {
            onBusTrace?.invoke("WRITE_BLOCK", "Blocked unprivileged write/reset command: $trimmed")
            return@withLock "BLOCKED_BY_SAFETY_GATE"
        }
        val startEpoch = transportEpoch.get()
        val transport = activeTransport ?: return@withLock "DISCONNECTED"
        val realHw = isRealHardware()
        var attempt = 0
        var lastResult = ""
        while (attempt <= retries) {
            if (transportEpoch.get() != startEpoch || activeTransport !== transport) {
                return@withLock "DISCONNECTED"
            }
            if (realHw) {
                val minGap = if (lastCommandTimedOut) 110L else 65L
                val elapsed = System.currentTimeMillis() - lastCommandEndMs
                if (elapsed in 0L until minGap) {
                    delay(minGap - elapsed)
                }
            }
            val initialDeferred = CompletableDeferred<String>()
            var activeDeferred = initialDeferred
            val epochStillValid = synchronized(responseBuffer) {
                if (transportEpoch.get() != startEpoch || activeTransport !== transport) {
                    false
                } else {
                    responseBuffer.setLength(0)
                    pendingResponse = initialDeferred
                    true
                }
            }
            if (!epochStillValid) return@withLock "DISCONNECTED"
            fun rearmForNextFrame(): CompletableDeferred<String> {
                val next = CompletableDeferred<String>()
                activeDeferred = next
                synchronized(responseBuffer) {
                    pendingResponse = next
                    val nextComplete = extractCompleteFrameLocked()
                    if (nextComplete != null) {
                        next.complete(nextComplete)
                    }
                }
                return next
            }
            suspend fun drainAfterTimeout() {
                synchronized(responseBuffer) {
                    if (pendingResponse === activeDeferred) pendingResponse = null
                }
                if (realHw) {
                    delay(120L)
                    synchronized(responseBuffer) {
                        responseBuffer.setLength(0)
                    }
                }
            }
            try {
                try {
                    val sent = withTimeoutOrNull(timeoutMs.coerceAtLeast(1_000L)) {
                        transport.sendCommand(trimmed)
                        true
                    }
                    if (sent == null) {
                        lastCommandTimedOut = true
                        drainAfterTimeout()
                        lastCommandEndMs = System.currentTimeMillis()
                        lastResult = "TIMEOUT"
                        onBusTrace?.invoke("TX_TIMEOUT", "$trimmed -> write timed out (attempt ${attempt + 1})")
                        if (attempt == retries) return@withLock "TIMEOUT"
                        delay(120L)
                        attempt++
                        continue
                    }
                } catch (_: TimeoutCancellationException) {
                    lastCommandTimedOut = true
                    drainAfterTimeout()
                    lastCommandEndMs = System.currentTimeMillis()
                    lastResult = "TIMEOUT"
                    onBusTrace?.invoke("TX_TIMEOUT", "$trimmed -> write cancelled by timeout (attempt ${attempt + 1})")
                    if (attempt == retries) return@withLock "TIMEOUT"
                    delay(120L)
                    attempt++
                    continue
                } catch (io: IOException) {
                    lastCommandEndMs = System.currentTimeMillis()
                    lastCommandTimedOut = false
                    onBusTrace?.invoke("TX_IO_ERR", "$trimmed -> ${io.message ?: "IOException"}")
                    return@withLock "DISCONNECTED"
                } catch (c: CancellationException) {
                    throw c
                }

                // Wait for reply, discarding up to 2 stray empty '>' prompts and up to 3
                // stale/shifted OBD frames left over from prior timeouts or clone UART lag.
                val deadlineMs = System.currentTimeMillis() + timeoutMs
                var result = "TIMEOUT"
                var drainedShifted = 0
                var drainedEmpty = 0
                val expectNonEmpty = expectsNonEmptyReply(command)
                while (true) {
                    val frame = if (activeDeferred.isCompleted) {
                        activeDeferred.await()
                    } else {
                        val remaining = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L)
                        if (remaining <= 0L) {
                            result = "TIMEOUT"
                            break
                        }
                        withTimeoutOrNull(remaining) { activeDeferred.await() }
                    }
                    if (frame == null) {
                        result = "TIMEOUT"
                        break
                    }
                    if (frame.isEmpty() && expectNonEmpty && drainedEmpty < 2) {
                        drainedEmpty++
                        rearmForNextFrame()
                        continue
                    }
                    if (drainedShifted < 3 && isShiftedReply(command, frame)) {
                        drainedShifted++
                        rearmForNextFrame()
                        continue
                    }
                    result = frame
                    break
                }
                if (result == "TIMEOUT") {
                    lastCommandTimedOut = true
                    drainAfterTimeout()
                } else {
                    lastCommandTimedOut = false
                }
                lastCommandEndMs = System.currentTimeMillis()
                lastResult = result
                val upper = result.uppercase(java.util.Locale.US)
                val shouldRetry = (upper.contains("BUS INIT") && upper.contains("ERROR")) ||
                    upper.contains("BUS BUSY") ||
                    upper == "NO DATA" ||
                    upper.contains("UNABLE TO CONNECT") ||
                    upper.contains("BUFFER FULL") ||
                    upper == "STOPPED"
                if (!shouldRetry || attempt == retries) {
                    val isErrReply = result == "TIMEOUT" || result == "DISCONNECTED" ||
                        upper.contains("CAN ERROR") || upper.contains("BUS INIT") ||
                        upper.contains("UNABLE TO CONNECT") || upper.contains("BUFFER FULL") ||
                        upper == "STOPPED" || upper.contains("LV RESET") || upper.contains("FB ERROR")
                    if (!trimmed.startsWith("01") || isErrReply || isSensitiveWriteCommand(trimmed)) {
                        onBusTrace?.invoke(if (isErrReply) "CMD_ERR" else "CMD", "$trimmed -> ${result.take(120)}")
                    }
                    return@withLock result
                }
                delay(if (upper.contains("BUFFER FULL")) 260L else 180L)
            } finally {
                synchronized(responseBuffer) {
                    if (pendingResponse === activeDeferred) pendingResponse = null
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

        var version = sendCommand("ATZ", timeoutMs = 3_500L, retries = 0)
        if (isRealHardware() && (version.isBlank() || version.equals("TIMEOUT", ignoreCase = true))) {
            delay(350L)
            version = sendCommand("ATZ", timeoutMs = 3_500L, retries = 0)
        }
        version = version.ifBlank { "ELM327" }
        log("ATZ → $version")
        if (isRealHardware()) {
            // Allow Konnwei KW90x / SK201 clones to finish resetting before ATE0
            delay(450L)
        }

        val echo = sendCommand("ATE0")
        log("ATE0 → $echo")

        val lf = sendCommand("ATL0")
        log("ATL0 → $lf")

        val spaces = sendCommand("ATS0")
        log("ATS0 → $spaces")

        val proto = sendCommand("ATSP0")
        log("ATSP0 → $proto")

        if (isRealHardware()) {
            // Ensure clean CAN/header state in case a cheap clone skipped full ATZ reset.
            // Defer ATSH7DF until after 0100 negotiates the protocol so K-line (ISO 9141/KWP) ECUs are never disrupted.
            runCatching { sendCommand("ATH0", timeoutMs = 1_200L, retries = 0) }
            runCatching { sendCommand("ATCAF1", timeoutMs = 1_200L, retries = 0) }
            runCatching { sendCommand("ATAT1", timeoutMs = 1_200L, retries = 0) }
            isNonCanProtocol = false
            is29BitCanProtocol = false
        } else {
            isNonCanProtocol = false
            is29BitCanProtocol = false
        }
        activeProtocolCode = "0"

        val supported = mutableSetOf<Int>()
        val p00Timeout = if (isRealHardware()) 5_500L else 3_000L
        val p00Retries = if (isRealHardware()) 2 else 1
        var p00 = sendCommand("0100", timeoutMs = p00Timeout, retries = p00Retries)
        supported.addAll(ObdPidRegistry.parseSupportedPidsBitmask(0x00, p00))
        val initDeadlineMs = System.currentTimeMillis() + if (isRealHardware()) 30_000L else 15_000L
        if (isRealHardware() && supported.isEmpty() && !p00.equals("DISCONNECTED", ignoreCase = true) && System.currentTimeMillis() < initDeadlineMs - 4_000L) {
            delay(400L)
            p00 = sendCommand("0100", timeoutMs = 4_000L, retries = 0)
            supported.addAll(ObdPidRegistry.parseSupportedPidsBitmask(0x00, p00))
        }
        if (isRealHardware() && supported.isEmpty() && !p00.equals("DISCONNECTED", ignoreCase = true)) {
            // Try common real-vehicle protocols in priority order when ATSP0 auto-search stalls:
            // CAN 11/500 -> CAN 29/500 (Honda/BS6) -> KWP2000 Fast (older Indian cars) -> ISO 9141-2
            val fallbacks = listOf(
                "6" to "CAN 11/500",
                "7" to "CAN 29/500",
                "5" to "KWP2000 Fast",
                "3" to "ISO 9141-2",
            )
            var locked = false
            for ((code, label) in fallbacks) {
                if (System.currentTimeMillis() >= initDeadlineMs - 2_000L) {
                    log("Init deadline reached — stopping protocol fallback scan")
                    break
                }
                val sp = sendCommand("ATSP$code", timeoutMs = 1_500L, retries = 0)
                if (sp.equals("DISCONNECTED", ignoreCase = true)) break
                val p00Try = sendCommand("0100", timeoutMs = 3_500L, retries = 0)
                val bits = ObdPidRegistry.parseSupportedPidsBitmask(0x00, p00Try)
                if (bits.isNotEmpty()) {
                    p00 = p00Try
                    activeProtocolCode = code
                    isNonCanProtocol = code == "5" || code == "3" || code == "4"
                    is29BitCanProtocol = code in setOf("7", "9", "B", "D")
                    supported.addAll(bits)
                    log("ATSP$code fallback → locked $label (${bits.size} PIDs)")
                    locked = true
                    break
                }
            }
            if (!locked) {
                runCatching { sendCommand("ATSP0", timeoutMs = 1_500L, retries = 0) }
            }
        }
        log("0100 → ${supported.size} PIDs advertised")

        for (base in listOf(0x20, 0x40, 0x60, 0x80, 0xA0, 0xC0)) {
            if (base in supported) {
                val cmdHex = "01%02X".format(java.util.Locale.US, base)
                val resp = sendCommand(cmdHex, timeoutMs = 2_400L, retries = if (base <= 0x40) 1 else 0)
                supported.addAll(ObdPidRegistry.parseSupportedPidsBitmask(base, resp))
            }
        }

        // If ECU did not return a full bitmask, probe only core safe OBD PIDs rather than hammering every PID.
        val coreSupportedCount = PidId.entries.count { it.pidByte in supported }
        if (supported.isEmpty() || (isRealHardware() && coreSupportedCount < 4)) {
            supported.addAll(
                listOf(
                    PidId.RPM, PidId.SPEED, PidId.COOLANT_TEMP, PidId.THROTTLE,
                    PidId.ENGINE_LOAD, PidId.IAT, PidId.MAP,
                ).map { it.pidByte }
            )
            log("Fallback → probing core PID list")
        }

        val useAtrv = 0x42 !in supported
        _isAtrvFallback.value = useAtrv
        if (useAtrv) {
            log("0142 unsupported → using ATRV voltage")
        }

        val dp = sendCommand("ATDP", retries = 0)
        val dpnRaw = sendCommand("ATDPN", retries = 0).uppercase(java.util.Locale.US).trim().removePrefix("A").trim()
        if (dpnRaw.length == 1 && Regex("[0-9A-C]").matches(dpnRaw)) {
            activeProtocolCode = dpnRaw
        }
        if (dp.isNotBlank() && !dp.equals("TIMEOUT", ignoreCase = true) && !dp.equals("DISCONNECTED", ignoreCase = true)) {
            isNonCanProtocol = isConfirmedNonCanProtocol(dp)
            is29BitCanProtocol = isConfirmed29BitCan(dp, dpnRaw)
            if (isRealHardware() && !isNonCanProtocol && dp.contains("CAN", ignoreCase = true)) {
                restoreBroadcastHeader(timeoutMs = 1_000L)
            }
        }
        val rawReplies = listOf(version, echo, lf, spaces, proto, p00, dp)
        val adapterResponded = rawReplies.any { r ->
            val u = r.trim().uppercase(java.util.Locale.US)
            u.isNotEmpty() && u != "TIMEOUT" && u != "DISCONNECTED"
        }
        if (!adapterResponded) {
            log("Warning → adapter did not reply to AT/OBD init commands")
        }
        val report = ElmInitReport(
            adapterVersion = version.take(36),
            protocolDescription = dp.ifBlank { "AUTO" }.take(40),
            supportedPids = supported,
            usesAtrvFallback = useAtrv,
            adapterResponded = adapterResponded,
        )
        _initReport.value = report
        return report
    }

    /**
     * Lightweight in-place recovery when an adapter stays BLE/SPP connected but stops returning
     * valid ECU PIDs (e.g. stuck ATSH header, stalled ELM parser, or post-timeout desync).
     */
    suspend fun recoverBusSync(): Boolean {
        val transport = activeTransport ?: return false
        if (transport.device.transportType == TransportType.SIMULATOR) return true
        synchronized(responseBuffer) { responseBuffer.setLength(0) }
        val wake = sendCommand("ATI", timeoutMs = 1_200L, retries = 0)
        if (wake.equals("DISCONNECTED", ignoreCase = true)) {
            lastPollLinkLost = true
            return false
        }
        sendCommand("ATE0", timeoutMs = 1_200L, retries = 0)
        sendCommand("ATL0", timeoutMs = 1_200L, retries = 0)
        sendCommand("ATS0", timeoutMs = 1_200L, retries = 0)
        sendCommand("ATH0", timeoutMs = 1_200L, retries = 0)
        sendCommand("ATCAF1", timeoutMs = 1_200L, retries = 0)
        if (activeProtocolCode != "0") {
            sendCommand("ATSP$activeProtocolCode", timeoutMs = 1_500L, retries = 0)
        }
        if (!isNonCanProtocol) {
            restoreBroadcastHeader(timeoutMs = 1_200L)
        }
        val p00 = sendCommand("0100", timeoutMs = 3_500L, retries = 1)
        if (p00.equals("DISCONNECTED", ignoreCase = true)) {
            lastPollLinkLost = true
            return false
        }
        val bits = ObdPidRegistry.parseSupportedPidsBitmask(0x00, p00)
        if (bits.isNotEmpty()) {
            pidBackoffCycles.clear()
            pidMissCounts.clear()
            retiredPids.clear()
            return true
        }
        // Only treat bus as recovered if a real Mode 01 PID decodes cleanly (never CAN ERROR / ? / OK)
        for (probePid in listOf(PidId.RPM, PidId.COOLANT_TEMP, PidId.SPEED)) {
            val probeResp = sendCommand(probePid.command, timeoutMs = 1_600L, retries = 0)
            if (probeResp.equals("DISCONNECTED", ignoreCase = true)) {
                lastPollLinkLost = true
                return false
            }
            if (ObdPidRegistry.parseDouble(probePid, probeResp) != null) {
                pidBackoffCycles.clear()
                pidMissCounts.clear()
                retiredPids.clear()
                return true
            }
        }
        return false
    }

    suspend fun pollSnapshot(
        supportedPids: Set<Int>,
        timestampMs: Long = System.currentTimeMillis(),
        includeSlowPids: Boolean = true,
    ): VehicleHealthSnapshot {
        var consecutiveTimeouts = 0
        var totalTimeouts = 0
        var linkLost = false
        var resetSeen = false
        val realHw = isRealHardware()
        val pollTimeoutMs = if (realHw) 1_200L else defaultTimeoutMs

        suspend fun queryPid(pid: PidId): Double? {
            if (linkLost || consecutiveTimeouts >= 3) return null
            if (supportedPids.isNotEmpty() && pid.pidByte !in supportedPids) return null
            if (realHw && pid.pidByte in retiredPids) return null
            if (realHw) {
                val backoff = pidBackoffCycles[pid.pidByte] ?: 0
                if (backoff > 0) {
                    pidBackoffCycles[pid.pidByte] = backoff - 1
                    return null
                }
            }
            val resp = sendCommand(pid.command, timeoutMs = pollTimeoutMs, retries = 0)
            val upper = resp.uppercase(java.util.Locale.US)
            if (realHw && (upper.contains("ELM327") || upper.contains("LV RESET") || upper.contains("FB ERROR"))) {
                resetSeen = true
                onBusTrace?.invoke("BROWN_RESET", "Reset banner during ${pid.command}: ${upper.take(64)}")
            }
            when {
                upper == "DISCONNECTED" -> {
                    linkLost = true
                    return null
                }
                upper == "TIMEOUT" -> {
                    consecutiveTimeouts++
                    totalTimeouts++
                    if (realHw) {
                        val misses = (pidMissCounts[pid.pidByte] ?: 0) + 1
                        pidMissCounts[pid.pidByte] = misses
                        if (misses >= 3 && pid != PidId.RPM && pid != PidId.SPEED) {
                            pidBackoffCycles[pid.pidByte] = 6
                        }
                    }
                    return null
                }
                upper == "NO DATA" || upper.contains("UNABLE") || ObdPidRegistry.isNegativeMode01(resp) -> {
                    consecutiveTimeouts = 0
                    if (realHw) {
                        val misses = (pidMissCounts[pid.pidByte] ?: 0) + 1
                        pidMissCounts[pid.pidByte] = misses
                        val isCorePid = pid in setOf(
                            PidId.RPM, PidId.SPEED, PidId.COOLANT_TEMP, PidId.ENGINE_LOAD,
                            PidId.MAP, PidId.IAT, PidId.THROTTLE, PidId.MAF,
                        )
                        if (misses >= 3 && pid != PidId.RPM && pid != PidId.SPEED) {
                            if (isCorePid) {
                                // Never permanently retire core live telemetry PIDs — a transient
                                // header/protocol hiccup must not wipe Coolant/IAT/Load/MAP/MAF!
                                pidBackoffCycles[pid.pidByte] = 6
                            } else {
                                retiredPids.add(pid.pidByte)
                                onBusTrace?.invoke("PID_RETIRE", "Retired unsupported PID ${pid.command} after $misses misses")
                            }
                        }
                    }
                    return null
                }
                else -> {
                    consecutiveTimeouts = 0
                    val parsed = ObdPidRegistry.parseDouble(pid, resp)
                    if (parsed != null) {
                        pidMissCounts[pid.pidByte] = 0
                        pidBackoffCycles[pid.pidByte] = 0
                    } else if (realHw) {
                        val misses = (pidMissCounts[pid.pidByte] ?: 0) + 1
                        pidMissCounts[pid.pidByte] = misses
                        if (misses >= 3 && pid != PidId.RPM && pid != PidId.SPEED) {
                            pidBackoffCycles[pid.pidByte] = 4
                        }
                    }
                    return parsed
                }
            }
        }

        // Fast PIDs queried every cycle
        val rpm = queryPid(PidId.RPM)
        val speed = queryPid(PidId.SPEED)
        val maf = queryPid(PidId.MAF)
        val throttle = queryPid(PidId.THROTTLE)
        val load = queryPid(PidId.ENGINE_LOAD)
        val map = queryPid(PidId.MAP)

        // Slow-changing PIDs queried every cycle by default (or every 2nd cycle on real HW to reduce BLE saturation)
        val coolant = if (includeSlowPids) queryPid(PidId.COOLANT_TEMP) else null
        val iat = if (includeSlowPids) queryPid(PidId.IAT) else null
        val stft = if (includeSlowPids) queryPid(PidId.STFT_BANK1) else null
        val ltft = if (includeSlowPids) queryPid(PidId.LTFT_BANK1) else null
        val voltage = if (!includeSlowPids || linkLost) {
            null
        } else if (_isAtrvFallback.value || 0x42 !in supportedPids || consecutiveTimeouts >= 3) {
            val rawV = sendCommand("ATRV", timeoutMs = pollTimeoutMs, retries = 0)
            val rawVUp = rawV.uppercase(java.util.Locale.US)
            if (realHw && (rawVUp.contains("ELM327") || rawVUp.contains("LV RESET") || rawVUp.contains("FB ERROR"))) {
                resetSeen = true
                onBusTrace?.invoke("BROWN_RESET", "Reset banner during ATRV: ${rawVUp.take(64)}")
            }
            if (rawV.equals("DISCONNECTED", ignoreCase = true)) {
                linkLost = true
                null
            } else {
                ObdPidRegistry.parseAtrvVoltage(rawV)
            }
        } else {
            queryPid(PidId.CONTROL_MODULE_VOLTAGE)
                ?: if (!linkLost) {
                    val rawV = sendCommand("ATRV", timeoutMs = pollTimeoutMs, retries = 0)
                    if (rawV.equals("DISCONNECTED", ignoreCase = true)) {
                        linkLost = true
                        null
                    } else {
                        ObdPidRegistry.parseAtrvVoltage(rawV)
                    }
                } else null
        }

        lastPollLinkLost = linkLost
        lastPollTimedOutCount = totalTimeouts
        lastPollResetBannerSeen = resetSeen
        lastPollHadEcuData = rpm != null || speed != null || coolant != null || iat != null ||
            maf != null || throttle != null || load != null || stft != null || ltft != null || map != null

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

    /**
     * Polls optional Mode 01 thermal/AFR/boost-reference PIDs while the EGT monitor is active:
     * - 0178: EGT Bank 1 Sensor 1 (°C)
     * - 013C: Catalyst Temp Bank 1 Sensor 1 (°C)
     * - 0144: Commanded AFR Equivalence Ratio (λ)
     * - 0133: Barometric Pressure (kPa)
     * - 010E: Timing Advance (° before TDC)
     */
    suspend fun readEgtSensorBundle(supportedPids: Set<Int>): com.example.openobd.domain.egt.EgtObdSensorBundle {
        suspend fun rawIfSupported(pidByte: Int, cmd: String): String? {
            if (supportedPids.isNotEmpty() && pidByte !in supportedPids) return null
            return sendCommand(cmd, timeoutMs = 1_100L, retries = 0).takeIf { it.isNotBlank() }
        }
        fun parseBytes(raw: String?, prefix: String): List<Int>? {
            if (raw == null) return null
            val payload = ObdPidRegistry.extractAllPayloadsAfterHeader(raw, prefix).firstOrNull() ?: return null
            return payload.chunked(2).filter { it.length == 2 }.mapNotNull { it.toIntOrNull(16) }
        }

        val egt1 = rawIfSupported(0x78, "0178")?.let { DpfDecoder.decodeEgtTempC(it) }
        val catB1 = parseBytes(rawIfSupported(0x3C, "013C"), "413C")?.takeIf { it.size >= 2 }?.let { b ->
            (((b[0] * 256) + b[1]) / 10.0 - 40.0).takeIf { it in 50.0..1200.0 }
        }
        val lambda = parseBytes(rawIfSupported(0x44, "0144"), "4144")?.takeIf { it.size >= 2 }?.let { b ->
            (((b[0] * 256) + b[1]) * (2.0 / 65536.0)).takeIf { it in 0.5..2.0 }
        }
        val baro = parseBytes(rawIfSupported(0x33, "0133"), "4133")?.takeIf { it.isNotEmpty() }?.let { b ->
            b[0].toDouble().takeIf { it in 50.0..115.0 }
        }
        val timing = parseBytes(rawIfSupported(0x0E, "010E"), "410E")?.takeIf { it.isNotEmpty() }?.let { b ->
            (b[0] / 2.0 - 64.0).takeIf { it in -40.0..60.0 }
        }
        return com.example.openobd.domain.egt.EgtObdSensorBundle(
            egtBank1C = egt1,
            catalystTempB1S1C = catB1,
            commandedLambda = lambda,
            baroKpa = baro,
            timingAdvanceDeg = timing,
        )
    }

    suspend fun readAllDtcs(): List<DtcRecord> {
        val all = mutableListOf<DtcRecord>()
        lastDtcReadLinkLost = false
        for (mode in DtcMode.entries) {
            val raw = sendCommand(mode.command, timeoutMs = 3_000L, retries = 1)
            if (raw.equals("DISCONNECTED", ignoreCase = true)) {
                lastDtcReadLinkLost = true
                break
            }
            all.addAll(DtcDecoder.decodeResponse(mode, raw))
        }
        return all
    }

    internal fun isPositiveClearResponse(rawResponse: String, positiveServiceHex: String = "44"): Boolean {
        val upper = rawResponse.uppercase(java.util.Locale.US).trim()
        if (upper.isBlank() ||
            upper == "TIMEOUT" ||
            upper == "DISCONNECTED" ||
            upper == "BLOCKED_BY_SAFETY_GATE"
        ) {
            return false
        }
        val svc = positiveServiceHex.uppercase(java.util.Locale.US)
        val reqSvc = if (svc == "54") "14" else "04"
        // Inspect line-by-line so one ECU answering NO DATA doesn't discard another ECU's positive 44/54 reply.
        val lines = upper.replace("\r\n", "\n").replace('\r', '\n').lines().map { it.trim() }.filter { it.isNotEmpty() }
        var hasPositive = false
        for (line in lines) {
            val compact = line.replace(Regex("\\s+"), "")
            if (compact.startsWith("7F") || compact.contains("7F$reqSvc")) return false
            if (line.contains("NO DATA") || line.contains("ERROR") || line.contains("UNABLE")) continue
            if (compact == svc ||
                compact == "01$svc" ||
                compact.startsWith(svc) && !compact.contains("SEARCH") ||
                Regex("""^(?:7[0-9A-F]{2}|18DAF1[0-9A-F]{2})(?:0[1-9])?$svc""").containsMatchIn(compact) ||
                Regex("""\b$svc\b""").containsMatchIn(line)
            ) {
                hasPositive = true
            }
        }
        return hasPositive
    }

    private fun describeClearFailure(rawResponse: String, reqSvcHex: String = "04"): String {
        val compact = rawResponse.uppercase(java.util.Locale.US).replace(Regex("\\s+"), "")
        val nrcMatch = Regex("""7F${reqSvcHex}([0-9A-F]{2})""").find(compact)
        return when (nrcMatch?.groupValues?.get(1)) {
            "22" -> "ECU rejected clear (NRC 0x22: Conditions not correct). Turn ignition ON with engine OFF and vehicle stopped."
            "33" -> "ECU rejected clear (NRC 0x33: Security access required)."
            "78" -> "ECU busy erasing fault memory (NRC 0x78: Response pending). Wait a moment and re-scan."
            "11", "12" -> "Service not supported by this module (NRC 0x${nrcMatch.groupValues[1]})."
            else -> "No positive clear confirmation ($rawResponse). Ensure ignition ON, engine OFF."
        }
    }

    /** Clears fault memory on a single UDS ECU module using Service 0x14 (14 FF FF FF). Always restores ATSH/ATCRA. */
    suspend fun clearUdsModuleDtcs(
        txHeader: String,
        rxHeader: String,
        clearLocked: Boolean,
    ): Pair<Boolean, String> {
        if (clearLocked) {
            return false to "Blocked by DTC Clear Safety Lock. Unlock DTC Clear Lock first."
        }
        return try {
            val hdr = setCanHeader(txHeader, timeoutMs = 1_000L)
            if (hdr == "SKIPPED_NON_CAN") return false to "CAN module clear skipped on K-line/non-CAN bus."
            if (hdr == "SKIPPED_29BIT") return false to "11-bit header $txHeader skipped on 29-bit CAN bus."
            if (hdr.equals("DISCONNECTED", ignoreCase = true)) return false to "Adapter disconnected."
            if (!isNonCanProtocol) {
                val effRx = when {
                    is29BitCanProtocol && rxHeader.equals("7E8", ignoreCase = true) -> "18DAF110"
                    else -> rxHeader
                }
                if (!(is29BitCanProtocol && effRx.length == 3)) {
                    sendCommand("ATCRA$effRx", timeoutMs = 900L, retries = 0)
                }
            }
            val resp = sendCommand("14FFFFFF", timeoutMs = 3_500L, retries = 0, allowWrite = true)
            // Flush ELM327 repeat buffer immediately with a harmless read
            runCatching { sendCommand("ATRV", timeoutMs = 900L, retries = 0) }
            onBusTrace?.invoke("DTC_CLEAR_UDS", "$txHeader -> $resp")
            if (isPositiveClearResponse(resp, positiveServiceHex = "54")) {
                true to "Cleared UDS faults on $txHeader ($resp)"
            } else {
                false to describeClearFailure(resp, reqSvcHex = "14")
            }
        } finally {
            restoreAdapterState(clearCanFilter = true, restoreBroadcastHeader = true)
        }
    }

    /**
     * Lightweight post-connect vehicle & fuel identity check (Mode 0101, 0151, 011C, optional 0152/015B,
     * 0902 with UDS 22F190 fallback on CAN, and 0131/014E clear counters).
     * Runs once after live gauges start streaming so fuel type, VIN, and checks auto-configure quickly.
     */
    suspend fun readLightEcuIdentity(
        adapterVersion: String = _initReport.value?.adapterVersion ?: "ELM327",
        protocolDescription: String = _initReport.value?.protocolDescription ?: "AUTO",
        supportedMode01Pids: Set<Int> = _initReport.value?.supportedPids ?: emptySet(),
    ): EcuDeepInfo {
        val milRaw = sendCommand("0101", timeoutMs = 1_800L, retries = 0)
        val milReadiness = VinAndEcuDecoder.decodeMilAndReadiness(milRaw)
        val fuelLabel = if (0x51 in supportedMode01Pids || supportedMode01Pids.isEmpty()) {
            VinAndEcuDecoder.decodeFuelType(sendCommand("0151", timeoutMs = 1_500L, retries = 0))
        } else null
        val ethPct = if (0x52 in supportedMode01Pids) {
            VinAndEcuDecoder.decodeEthanolPercent(sendCommand("0152", timeoutMs = 1_300L, retries = 0))
        } else null
        val hvPct = if (0x5B in supportedMode01Pids) {
            VinAndEcuDecoder.decodeHybridBatteryPct(sendCommand("015B", timeoutMs = 1_300L, retries = 0))
        } else null
        val obdStd = if (0x1C in supportedMode01Pids || supportedMode01Pids.isEmpty()) {
            VinAndEcuDecoder.decodeObdStandard(sendCommand("011C", timeoutMs = 1_300L, retries = 0))
        } else null

        val vinRaw = sendCommand("0902", timeoutMs = 2_400L, retries = 0)
        var vinInfo = VinAndEcuDecoder.decodeVinResponse(vinRaw)
        if (vinInfo == null && !isNonCanProtocol) {
            vinInfo = try {
                setEcmPhysicalHeader(timeoutMs = 900L)
                VinAndEcuDecoder.decodeUdsVinResponse(sendCommand("22F190", timeoutMs = 2_000L, retries = 0))
            } finally {
                restoreAdapterState(restoreBroadcastHeader = true)
            }
        }
        val distClearKm = if (0x31 in supportedMode01Pids || supportedMode01Pids.isEmpty()) {
            VinAndEcuDecoder.decodeTwoByteUInt("4131", sendCommand("0131", timeoutMs = 1_400L, retries = 0))?.toDouble()
        } else null
        val timeClearMin = if (0x4E in supportedMode01Pids || supportedMode01Pids.isEmpty()) {
            VinAndEcuDecoder.decodeTwoByteUInt("414E", sendCommand("014E", timeoutMs = 1_400L, retries = 0))?.toDouble()
        } else null
        onBusTrace?.invoke(
            "ECU_LIGHT",
            "vin=${vinInfo?.vin ?: "--"}(${vinInfo?.sourceCommand ?: "-"}) fuel=${fuelLabel ?: "--"} ci=${milReadiness?.compressionIgnition} mil=${milReadiness?.milOn} dtcs=${milReadiness?.storedDtcCount} dSinceClr=${distClearKm ?: "--"} tSinceClr=${timeClearMin ?: "--"}",
        )
        return EcuDeepInfo(
            vinInfo = vinInfo,
            protocolName = protocolDescription,
            protocolCode = activeProtocolCode,
            adapterVersion = adapterVersion,
            obdStandardLabel = obdStd,
            fuelTypeLabel = fuelLabel,
            milReadiness = milReadiness,
            distanceSinceClearKm = distClearKm,
            timeSinceClearMin = timeClearMin,
            supportedMode01Pids = supportedMode01Pids,
            ethanolPct = ethPct,
            hybridBatteryPct = hvPct,
        )
    }

    /**
     * Reads deep vehicle & ECU identity across standard universal OBD-II modes:
     * - Mode 09: Supported PIDs (0900), VIN (0902), Calibration ID (0904), CVN (0906), ECU Name (090A)
     * - Mode 01: MIL & Readiness (0101), OBD Standard (011C), Fuel Type (0151),
     *   Runtime (011F), Dist w/ MIL (0121), Warmups (0130), Dist since clear (0131), Time since clear (014E)
     * - Mode 02: Freeze Frame DTC (0202)
     * - Multi-ECU CAN responder ID discovery via safe temporary ATH1 -> 0100 -> ATH0
     */
    suspend fun readDeepEcuInfo(
        adapterVersion: String = _initReport.value?.adapterVersion ?: "ELM327",
        supportedMode01Pids: Set<Int> = _initReport.value?.supportedPids ?: emptySet(),
        knownDtcs: List<DtcRecord>? = null,
    ): EcuDeepInfo {
        val dp = sendCommand("ATDP", retries = 0).ifBlank { "AUTO" }.take(48)
        val dpn = sendCommand("ATDPN", retries = 0).ifBlank { "0" }.take(8)
        val voltage = if (_isAtrvFallback.value || 0x42 !in supportedMode01Pids) {
            ObdPidRegistry.parseAtrvVoltage(sendCommand("ATRV", retries = 0))
        } else {
            ObdPidRegistry.parseDouble(PidId.CONTROL_MODULE_VOLTAGE, sendCommand("0142", retries = 0))
                ?: ObdPidRegistry.parseAtrvVoltage(sendCommand("ATRV", retries = 0))
        }

        // Mode 09 supported mask + universal queries (some ECUs omit 0900 yet still answer 0902)
        val m09MaskRaw = sendCommand("0900", timeoutMs = 3_000L, retries = 0)
        val supported09 = VinAndEcuDecoder.parseSupportedMode09Pids(m09MaskRaw)

        val vinRaw = sendCommand("0902", timeoutMs = 4_000L, retries = 1)
        var vinInfo = VinAndEcuDecoder.decodeVinResponse(vinRaw)
        if (vinInfo == null && !isNonCanProtocol) {
            vinInfo = try {
                setEcmPhysicalHeader(timeoutMs = 900L)
                VinAndEcuDecoder.decodeUdsVinResponse(sendCommand("22F190", timeoutMs = 2_500L, retries = 0))
            } finally {
                restoreAdapterState(restoreBroadcastHeader = true)
            }
        }

        val calIdRaw = if (supported09.isEmpty() || 0x04 in supported09) {
            sendCommand("0904", timeoutMs = 3_500L, retries = 0)
        } else ""
        val calId = VinAndEcuDecoder.decodeMode09Ascii(calIdRaw, "04")

        val cvnRaw = if (supported09.isEmpty() || 0x06 in supported09) {
            sendCommand("0906", timeoutMs = 3_500L, retries = 0)
        } else ""
        val cvn = VinAndEcuDecoder.decodeMode09Cvn(cvnRaw)

        val ecuNameRaw = if (supported09.isEmpty() || 0x0A in supported09) {
            sendCommand("090A", timeoutMs = 3_500L, retries = 0)
        } else ""
        val ecuName = VinAndEcuDecoder.decodeMode09Ascii(ecuNameRaw, "0A")

        // Mode 01 deep metadata & counters
        val milRaw = sendCommand("0101", timeoutMs = 3_000L, retries = 1)
        val milReadiness = VinAndEcuDecoder.decodeMilAndReadiness(milRaw)

        val obdStdRaw = sendCommand("011C", retries = 0)
        val obdStd = VinAndEcuDecoder.decodeObdStandard(obdStdRaw)

        val fuelTypeRaw = sendCommand("0151", retries = 0)
        val fuelType = VinAndEcuDecoder.decodeFuelType(fuelTypeRaw)
        val ethanolPct = if (0x52 in supportedMode01Pids || supportedMode01Pids.isEmpty()) {
            VinAndEcuDecoder.decodeEthanolPercent(sendCommand("0152", timeoutMs = 1_400L, retries = 0))
        } else null
        val hybridBatteryPct = if (0x5B in supportedMode01Pids || supportedMode01Pids.isEmpty()) {
            VinAndEcuDecoder.decodeHybridBatteryPct(sendCommand("015B", timeoutMs = 1_400L, retries = 0))
        } else null

        val runtimeSec = VinAndEcuDecoder.decodeTwoByteUInt("411F", sendCommand("011F", retries = 0))
        val distMilKm = VinAndEcuDecoder.decodeTwoByteUInt("4121", sendCommand("0121", retries = 0))?.toDouble()
        val warmups = VinAndEcuDecoder.decodeOneByteUInt("4130", sendCommand("0130", retries = 0))
        val distClearKm = VinAndEcuDecoder.decodeTwoByteUInt("4131", sendCommand("0131", retries = 0))?.toDouble()
        val timeClearMin = VinAndEcuDecoder.decodeTwoByteUInt("414E", sendCommand("014E", retries = 0))?.toDouble()

        val freezeRaw = sendCommand("020200", retries = 0).let {
            if (it.contains("NO DATA", ignoreCase = true) || it.contains("ERROR", ignoreCase = true)) {
                sendCommand("0202", retries = 0)
            } else it
        }
        val freezeDtc = VinAndEcuDecoder.decodeFreezeFrameDtc(freezeRaw)

        // Safely discover responding ECU modules (ECM, TCM, HV, ABS, etc.)
        val modules = try {
            sendCommand("ATH1", retries = 0)
            val hdrResp = sendCommand("0100", timeoutMs = 3_000L, retries = 0)
            VinAndEcuDecoder.parseDetectedCanModules(hdrResp)
        } finally {
            restoreAdapterState(headersOff = true)
        }

        // Safely read optional UDS hardware/software identifiers (read-only 0x22, restores ATSH7DF)
        var hwPart: String? = null
        var swVer: String? = null
        var archVer: String? = null
        if (!isNonCanProtocol) {
            try {
                setEcmPhysicalHeader(timeoutMs = 1_000L)
                hwPart = decodeUdsDidAscii("22F187", "62F187")
                swVer = decodeUdsDidAscii("22F188", "62F188")
                archVer = decodeUdsDidAscii("22F189", "62F189")
            } finally {
                restoreAdapterState(restoreBroadcastHeader = true)
            }
        }

        // Fast software-based ECU bus reliability & voltage stability sweep (4 pings)
        val latencies = mutableListOf<Long>()
        val voltageSamples = mutableListOf<Double>()
        var successCount = 0
        val totalPings = 4
        voltage?.let { voltageSamples.add(it) }
        for (i in 0 until totalPings) {
            val t0 = System.nanoTime()
            val resp = sendCommand("0100", timeoutMs = 2_000L, retries = 0)
            val rttMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            if (resp.equals("DISCONNECTED", ignoreCase = true)) break
            val upper = resp.uppercase(java.util.Locale.US)
            val ok = upper.isNotBlank() &&
                upper != "TIMEOUT" &&
                upper != "STOPPED" &&
                !upper.contains("ERROR") &&
                !upper.contains("UNABLE") &&
                !upper.contains("NO DATA") &&
                !upper.contains("BUS") &&
                ObdPidRegistry.parseSupportedPidsBitmask(0x00, resp).isNotEmpty()
            if (ok) {
                successCount++
                latencies.add(rttMs)
            }
            if (i % 2 == 1) {
                ObdPidRegistry.parseAtrvVoltage(sendCommand("ATRV", timeoutMs = 1_500L, retries = 0))
                    ?.let { voltageSamples.add(it) }
            }
        }
        val busMetrics = EcuHealthAnalyzer.computeMetricsFromSamples(
            latenciesMs = latencies,
            successCount = successCount,
            totalCount = totalPings,
            voltageSamples = voltageSamples,
        )

        val currentDtcs = knownDtcs ?: runCatching { readAllDtcs() }.getOrDefault(emptyList())
        val storedCnt = currentDtcs.count { it.mode == DtcMode.STORED_03 }
        val pendingCnt = currentDtcs.count { it.mode == DtcMode.PENDING_07 }
        val permCnt = currentDtcs.count { it.mode == DtcMode.PERMANENT_0A }

        val cleanDpn = dpn.uppercase(java.util.Locale.US).removePrefix("A").trim()
        val validatedProtocolCode = if (cleanDpn.length == 1 && Regex("[0-9A-C]").matches(cleanDpn)) {
            activeProtocolCode = cleanDpn
            cleanDpn
        } else {
            activeProtocolCode
        }
        val baseInfo = EcuDeepInfo(
            vinInfo = vinInfo,
            calibrationId = calId,
            cvn = cvn,
            ecuName = ecuName,
            protocolName = dp,
            protocolCode = validatedProtocolCode,
            adapterVersion = adapterVersion,
            batteryVoltageV = voltage,
            obdStandardLabel = obdStd,
            fuelTypeLabel = fuelType,
            milReadiness = milReadiness,
            freezeFrameDtc = freezeDtc,
            distanceWithMilKm = distMilKm,
            distanceSinceClearKm = distClearKm,
            warmupsSinceClear = warmups,
            timeSinceClearMin = timeClearMin,
            runtimeSinceStartSec = runtimeSec,
            supportedMode01Pids = supportedMode01Pids,
            supportedMode09Pids = supported09,
            ethanolPct = ethanolPct,
            hybridBatteryPct = hybridBatteryPct,
            detectedModules = modules,
            hardwarePartNumber = hwPart,
            softwareVersion = swVer,
            ecuArchitectureVersion = archVer,
            scannedAtMs = System.currentTimeMillis(),
        )
        val healthReport = EcuHealthAnalyzer.analyze(
            ecuInfo = baseInfo,
            metrics = busMetrics,
            storedDtcCount = storedCnt.coerceAtLeast(milReadiness?.storedDtcCount ?: 0),
            pendingDtcCount = pendingCnt,
            permanentDtcCount = permCnt,
        )
        return baseInfo.copy(healthReport = healthReport)
    }

    /**
     * Executes a full universal DTC cleanup + post-clear verification & ECU sync:
     * 1. Pre-clear snapshot (03/07/0A + 0101 MIL/Readiness)
     * 2. Safety lock verification
     * 3. Freeze frame backup (0202)
     * 4. Mode 04 clear (with retry for slow K-line/CAN ECUs)
     * 5. Settle window for ECU EEPROM erase
     * 6. Post-clear re-read (03/07/0A, 0101, 0131, 0202) to verify actual car state
     */
    suspend fun performFullDtcCleanupAndSync(
        clearLocked: Boolean,
        onProgress: (List<DtcCleanupStep>) -> Unit = {},
    ): Triple<DtcCleanupReport, List<DtcRecord>, EcuDeepInfo?> {
        val steps = mutableListOf<DtcCleanupStep>()
        fun emit(step: DtcCleanupStep) {
            steps.add(step)
            onProgress(steps.toList())
        }

        val beforeDtcs = readAllDtcs()
        val beforeStored = beforeDtcs.count { it.mode == DtcMode.STORED_03 }
        val beforePending = beforeDtcs.count { it.mode == DtcMode.PENDING_07 }
        val beforePerm = beforeDtcs.count { it.mode == DtcMode.PERMANENT_0A }
        val beforeMil = VinAndEcuDecoder.decodeMilAndReadiness(sendCommand("0101", retries = 0))
        emit(
            DtcCleanupStep(
                title = "Pre-clear vehicle snapshot",
                command = "03 / 07 / 0A / 0101",
                status = CleanupStepStatus.SUCCESS,
                detail = "Stored: $beforeStored · Pending: $beforePending · Permanent: $beforePerm · MIL: ${if (beforeMil?.milOn == true) "ON" else "OFF"}",
            )
        )

        if (clearLocked) {
            emit(
                DtcCleanupStep(
                    title = "DTC Clear Safety Lock",
                    command = "LOCK GUARD",
                    status = CleanupStepStatus.WARNING,
                    detail = "Blocked — unlock 'DTC Clear Lock' in ECU & Locks before erasing fault codes.",
                )
            )
            val report = DtcCleanupReport(
                outcome = DtcCleanupOutcome.LOCKED_BY_SAFETY,
                summary = "Clear blocked by safety lock. Unlock DTC Clear Lock to continue.",
                beforeStoredCount = beforeStored,
                beforePendingCount = beforePending,
                beforePermanentCount = beforePerm,
                afterStoredCount = beforeStored,
                afterPendingCount = beforePending,
                afterPermanentCount = beforePerm,
                milBeforeOn = beforeMil?.milOn,
                milAfterOn = beforeMil?.milOn,
                distanceSinceClearKmAfter = null,
                freezeFrameCleared = false,
                steps = steps.toList(),
            )
            return Triple(report, beforeDtcs, null)
        }

        val preFreeze = VinAndEcuDecoder.decodeFreezeFrameDtc(sendCommand("020200", retries = 0))
        emit(
            DtcCleanupStep(
                title = "Freeze frame check",
                command = "020200",
                status = CleanupStepStatus.SUCCESS,
                detail = preFreeze?.let { "Recorded freeze-frame DTC $it before cleanup" } ?: "No stored freeze-frame DTC",
            )
        )

        // Always restore broadcast header & clear any stale CAN RX filter before issuing Mode 04.
        restoreAdapterState(clearCanFilter = true, restoreBroadcastHeader = true)

        // Issue Mode 04 ONCE (retries = 0) to avoid multi-clearing; then immediately overwrite ELM327 repeat buffer with ATRV.
        var clearResp = sendCommand("04", timeoutMs = 4_000L, retries = 0, allowWrite = true).uppercase(java.util.Locale.US)
        onBusTrace?.invoke("DTC_CLEAR", "04 -> $clearResp")
        var clearCompact = clearResp.replace(Regex("\\s+"), "")
        if (clearCompact.contains("7F0478")) {
            // NRC 0x78 ResponsePending: wait briefly for ECU EEPROM erase rather than firing a second 04!
            delay(1_200L)
            val checkAfterPending = readAllDtcs()
            val pendingCleared = !lastDtcReadLinkLost &&
                checkAfterPending.count { it.mode == DtcMode.STORED_03 || it.mode == DtcMode.PENDING_07 } < (beforeStored + beforePending)
            if (pendingCleared) clearResp = "44 (after NRC 0x78)"
        }
        runCatching { sendCommand("ATRV", timeoutMs = 900L, retries = 0) }
        var clearConfirmed = isPositiveClearResponse(clearResp, positiveServiceHex = "44")
        if (!clearConfirmed && (clearResp.contains("NO DATA") || clearResp.isBlank())) {
            // Some ELM clones/K-line ECUs silently clear without returning 44; verify before failing.
            delay(450L)
            val probeDtcs = readAllDtcs()
            if (!lastDtcReadLinkLost && beforeStored + beforePending > 0 &&
                probeDtcs.count { it.mode == DtcMode.STORED_03 || it.mode == DtcMode.PENDING_07 } == 0
            ) {
                clearConfirmed = true
                clearResp = "VERIFIED_BY_REREAD"
            }
        }

        emit(
            DtcCleanupStep(
                title = "Erase emission DTCs & MIL",
                command = "04",
                status = if (clearConfirmed) CleanupStepStatus.SUCCESS else CleanupStepStatus.ERROR,
                detail = if (clearConfirmed) "ECU acknowledged clear ($clearResp)" else describeClearFailure(clearResp, "04"),
            )
        )

        if (!clearConfirmed) {
            val report = DtcCleanupReport(
                outcome = DtcCleanupOutcome.CLEAR_FAILED,
                summary = describeClearFailure(clearResp, "04"),
                beforeStoredCount = beforeStored,
                beforePendingCount = beforePending,
                beforePermanentCount = beforePerm,
                afterStoredCount = beforeStored,
                afterPendingCount = beforePending,
                afterPermanentCount = beforePerm,
                milBeforeOn = beforeMil?.milOn,
                milAfterOn = beforeMil?.milOn,
                distanceSinceClearKmAfter = null,
                freezeFrameCleared = false,
                steps = steps.toList(),
            )
            return Triple(report, beforeDtcs, null)
        }

        // Allow ECU EEPROM clear & bus re-sync
        delay(450L)
        emit(
            DtcCleanupStep(
                title = "ECU EEPROM settle & bus sync",
                command = "SYNC",
                status = CleanupStepStatus.SUCCESS,
                detail = "Waited 450 ms for ECM modules to flush pending & readiness registers",
            )
        )

        // Verify actual post-clear state across Modes 03/07/0A + PID 0101 + 0131 + 0202
        val afterDtcs = readAllDtcs()
        if (lastDtcReadLinkLost) {
            val report = DtcCleanupReport(
                outcome = DtcCleanupOutcome.CLEAR_FAILED,
                summary = "Clear sent, but adapter disconnected before verification scan completed.",
                beforeStoredCount = beforeStored,
                beforePendingCount = beforePending,
                beforePermanentCount = beforePerm,
                afterStoredCount = beforeStored,
                afterPendingCount = beforePending,
                afterPermanentCount = beforePerm,
                milBeforeOn = beforeMil?.milOn,
                milAfterOn = beforeMil?.milOn,
                distanceSinceClearKmAfter = null,
                freezeFrameCleared = false,
                steps = steps.toList(),
            )
            return Triple(report, beforeDtcs, null)
        }
        val afterStored = afterDtcs.count { it.mode == DtcMode.STORED_03 }
        val afterPending = afterDtcs.count { it.mode == DtcMode.PENDING_07 }
        val afterPerm = afterDtcs.count { it.mode == DtcMode.PERMANENT_0A }
        val deepAfter = readDeepEcuInfo()
        val freezeCleared = deepAfter.freezeFrameDtc == null

        emit(
            DtcCleanupStep(
                title = "Post-clear verification scan",
                command = "03 / 07 / 0A / 0101 / 0131",
                status = when {
                    afterStored > 0 || afterPending > 0 -> CleanupStepStatus.WARNING
                    afterPerm > 0 -> CleanupStepStatus.WARNING
                    else -> CleanupStepStatus.SUCCESS
                },
                detail = "Stored: $afterStored · Pending: $afterPending · Permanent: $afterPerm · Dist: ${deepAfter.distanceSinceClearKm?.toInt() ?: 0} km",
            )
        )

        val outcome = when {
            afterStored > 0 || afterPending > 0 -> DtcCleanupOutcome.ACTIVE_FAULT_PERSISTED
            afterPerm > 0 -> DtcCleanupOutcome.PERMANENT_REMAIN
            else -> DtcCleanupOutcome.VERIFIED_CLEAN
        }

        val summary = when (outcome) {
            DtcCleanupOutcome.VERIFIED_CLEAN -> "Clean & synced — 0 stored/pending DTCs, MIL OFF, readiness monitors reset."
            DtcCleanupOutcome.PERMANENT_REMAIN -> "Stored & pending cleared. $afterPerm Permanent (0A) code(s) remain until ECU drive-cycle passes."
            DtcCleanupOutcome.ACTIVE_FAULT_PERSISTED -> "Clear sent, but $afterStored stored / $afterPending pending code(s) returned immediately — active fault present."
            DtcCleanupOutcome.LOCKED_BY_SAFETY -> "Blocked by safety lock."
            DtcCleanupOutcome.CLEAR_FAILED -> "Clear failed."
        }

        val report = DtcCleanupReport(
            outcome = outcome,
            summary = summary,
            beforeStoredCount = beforeStored,
            beforePendingCount = beforePending,
            beforePermanentCount = beforePerm,
            afterStoredCount = afterStored,
            afterPendingCount = afterPending,
            afterPermanentCount = afterPerm,
            milBeforeOn = beforeMil?.milOn,
            milAfterOn = deepAfter.milReadiness?.milOn,
            distanceSinceClearKmAfter = deepAfter.distanceSinceClearKm,
            freezeFrameCleared = freezeCleared,
            steps = steps.toList(),
        )
        return Triple(report, afterDtcs, deepAfter)
    }

    /**
     * Switches the active ELM327 bus protocol (AUTO or explicit CAN/KWP/ISO/J1850)
     * and refreshes supported PIDs so virtually any car can connect reliably.
     */
    suspend fun setProtocolOption(option: ElmProtocolOption): ElmInitReport {
        sendCommand("ATSP${option.code}", timeoutMs = 3_000L, retries = 0)
        val supported = mutableSetOf<Int>()
        val p00 = sendCommand("0100", timeoutMs = 3_500L, retries = 1)
        supported.addAll(ObdPidRegistry.parseSupportedPidsBitmask(0x00, p00))
        for (base in listOf(0x20, 0x40, 0x60, 0x80, 0xA0, 0xC0)) {
            if (base in supported) {
                val cmdHex = "01%02X".format(java.util.Locale.US, base)
                supported.addAll(ObdPidRegistry.parseSupportedPidsBitmask(base, sendCommand(cmdHex)))
            }
        }
        if (supported.isEmpty()) {
            supported.addAll(PidId.entries.map { it.pidByte })
        }
        val dp = sendCommand("ATDP", retries = 0).ifBlank { option.label }.take(48)
        activeProtocolCode = option.code.ifBlank { "0" }
        if (dp.isNotBlank() && !dp.equals("TIMEOUT", ignoreCase = true) && !dp.equals("DISCONNECTED", ignoreCase = true)) {
            isNonCanProtocol = isConfirmedNonCanProtocol(dp)
            is29BitCanProtocol = isConfirmed29BitCan(dp, activeProtocolCode)
        }
        val prev = _initReport.value
        val updated = ElmInitReport(
            adapterVersion = prev?.adapterVersion ?: "ELM327",
            protocolDescription = dp,
            supportedPids = supported,
            usesAtrvFallback = 0x42 !in supported,
        )
        _initReport.value = updated
        return updated
    }

    /**
     * Probes whether the vehicle BCM exposes UDS/OBD door-lock IO control (always restores ATSH7DF).
     * Never fakes support on locked/protected gateways.
     */
    suspend fun probeBodyLockCapability(): Pair<EcuLockCapability, Boolean?> {
        return try {
            val hdr = setCanHeader("7C0", timeoutMs = 1_000L)
            if (hdr == "SKIPPED_29BIT") return EcuLockCapability.GATEWAY_READ_ONLY to null
            val resp = sendCommand("22F010", timeoutMs = 2_000L, retries = 0).uppercase(java.util.Locale.US)
            when {
                resp.contains("62F010") -> {
                    val locked = resp.endsWith("01")
                    EcuLockCapability.SUPPORTED_LIVE to locked
                }
                else -> EcuLockCapability.GATEWAY_READ_ONLY to null
            }
        } finally {
            restoreAdapterState(restoreBroadcastHeader = true)
        }
    }

    /**
     * Sends a body-control UDS IO-control lock/unlock command (restores ATSH7DF in finally).
     * Returns pair(success, rawResponse).
     */
    suspend fun sendBodyControlCommand(
        udsHex: String,
        expectedAckPrefix: String,
        settingsLocked: Boolean = true,
    ): Pair<Boolean, String> {
        if (settingsLocked) {
            return false to "Blocked by ECU Settings Safety Lock. Unlock ECU Settings Lock first."
        }
        return try {
            val hdr = setCanHeader("7C0", timeoutMs = 1_000L)
            if (hdr == "SKIPPED_29BIT") return false to "11-bit BCM header 7C0 unsupported on 29-bit CAN."
            val resp = sendCommand(udsHex, timeoutMs = 2_500L, retries = 0, allowWrite = true).uppercase(java.util.Locale.US)
            val compact = resp.replace(" ", "")
            val ok = !compact.startsWith("7F") && compact.contains(expectedAckPrefix.uppercase(java.util.Locale.US))
            ok to resp
        } finally {
            restoreAdapterState(restoreBroadcastHeader = true)
        }
    }

    /**
     * Executes a validated raw AT/OBD/UDS terminal command through the serialized mutex.
     * Returns pair(normalizedTx, rawRx).
     */
    suspend fun executeTerminalCommand(
        rawCommand: String,
        timeoutMs: Long = 4_000L,
        allowWrite: Boolean = false,
    ): Pair<String, String> {
        val tx = rawCommand.trim().uppercase(java.util.Locale.US).replace(Regex("\\s+"), "")
        if (tx.isEmpty()) return "" to ""
        val rx = sendCommand(tx, timeoutMs = timeoutMs, retries = 0, allowWrite = allowWrite)
        return tx to rx
    }

    /**
     * Polls a user-defined proprietary manufacturer PID.
     * Switches CAN TX header via `ATSH<header>` when specified and ALWAYS restores `ATSH7DF`
     * in `finally` so standard Mode 01 live dashboard polling is never left on a module header.
     */
    suspend fun pollCustomPid(
        def: CustomPidDefinition,
        previousHistory: List<Double> = emptyList(),
        timeoutMs: Long = 2_200L,
        allowWrite: Boolean = false,
    ): CustomPidReading {
        val cmd = def.normalizedCommand
        if (cmd.isEmpty()) {
            return CustomPidReading(
                pidId = def.id,
                rawResponse = "",
                extractedBytesHex = "",
                value = null,
                formattedValue = "--",
                errorMessage = "Empty command hex",
                history = previousHistory,
            )
        }
        if (def.isWriteService && !allowWrite) {
            return CustomPidReading(
                pidId = def.id,
                rawResponse = "BLOCKED_BY_SAFETY_GATE",
                extractedBytesHex = "",
                value = null,
                formattedValue = "--",
                errorMessage = "Write/reset service blocked in Custom PID polling",
                history = previousHistory,
            )
        }
        val hdr = def.normalizedHeader
        val switchedHeader = hdr.isNotEmpty() && hdr != "7DF" && hdr != "18DB33F1"
        val rx = try {
            if (switchedHeader) {
                val hdrReply = setCanHeader(hdr, timeoutMs = 1_200L)
                if (hdrReply == "SKIPPED_29BIT") {
                    return CustomPidProtocolParser.decodeResponse(def, "NO DATA", previousHistory)
                }
                if (hdrReply.equals("DISCONNECTED", ignoreCase = true)) {
                    return CustomPidProtocolParser.decodeResponse(def, "DISCONNECTED", previousHistory)
                }
            }
            sendCommand(cmd, timeoutMs = timeoutMs, retries = 0, allowWrite = allowWrite)
        } finally {
            if (switchedHeader) {
                restoreAdapterState(restoreBroadcastHeader = true)
            }
        }
        return CustomPidProtocolParser.decodeResponse(def, rx, previousHistory)
    }

    /**
     * Performs a safe, read-only UDS bootloader capability probe targeting ECM (7E0 -> 7E8).
     * Always exits back to Default Session (1001) and restores broadcast header (ATSH7DF).
     */
    suspend fun probeUdsBootloader(requestSecuritySeed: Boolean = false): UdsBootloaderProbeResult {
        var extendedOk = false
        var partNum: String? = null
        var swVer: String? = null
        var udsVin: String? = null
        var seedHex: String? = null
        val summaryParts = mutableListOf<String>()

        try {
            setEcmPhysicalHeader(timeoutMs = 1_000L)
            val extResp = sendCommand("1003", timeoutMs = 2_500L, retries = 0).uppercase(java.util.Locale.US).replace(" ", "")
            extendedOk = extResp.contains("5003")
            summaryParts.add(if (extendedOk) "Extended Session (1003): OK" else "Extended Session (1003): ${extResp.ifBlank { "NO DATA" }}")

            partNum = decodeUdsDidAscii("22F187", "62F187")
            swVer = decodeUdsDidAscii("22F188", "62F188")
            udsVin = decodeUdsDidAscii("22F190", "62F190")

            if (requestSecuritySeed) {
                val seedResp = sendCommand("2701", timeoutMs = 2_500L, retries = 0, allowWrite = true).uppercase(java.util.Locale.US).replace(" ", "")
                if (seedResp.contains("6701")) {
                    seedHex = seedResp.substringAfter("6701").take(16).ifBlank { null }
                    summaryParts.add("Security Seed (2701): ${seedHex ?: "RECEIVED"}")
                } else {
                    summaryParts.add("Security Seed (2701): ${ObdCommandCatalog.decodeResponseAssistant("2701", seedResp)}")
                }
            } else {
                summaryParts.add("Security Seed (2701): skipped (read-only probe)")
            }
        } finally {
            restoreAdapterState(exitSession = true, restoreBroadcastHeader = true)
        }

        return UdsBootloaderProbeResult(
            extendedSessionOk = extendedOk,
            oemPartNumber = partNum,
            softwareVersion = swVer,
            udsVin = udsVin,
            securitySeedHex = seedHex,
            rawSummary = summaryParts.joinToString(" · "),
        )
    }

    /**
     * Exercises the full ISO 14229 UDS reprogramming pipeline (ONLY allowed on the Virtual Simulator).
     * Never writes raw firmware bytes to a real vehicle ECU without OEM seed-key & voltage maintainer.
     */
    suspend fun runSimulatedFlashSequence(
        firmware: LoadedFirmwareInfo,
        onProgress: (Float, List<FlashStage>) -> Unit,
    ): Triple<Boolean, String?, String?> {
        if (isRealHardware()) {
            return Triple(false, null, null)
        }
        val stages = mutableListOf<FlashStage>()
        fun emit(progress: Float, stage: FlashStage) {
            val idx = stages.indexOfFirst { it.udsService == stage.udsService && it.title == stage.title }
            if (idx >= 0) stages[idx] = stage else stages.add(stage)
            onProgress(progress.coerceIn(0f, 1f), stages.toList())
        }

        var postCalId: String? = null
        var postCvn: String? = null
        var ok = false

        try {
            sendCommand("ATSH7E0", retries = 0)

            // 1. Extended Session
            val s1 = sendCommand("1003", retries = 0).uppercase(java.util.Locale.US).replace(" ", "")
            emit(0.12f, FlashStage("Extended Session", "1003", if (s1.contains("5003")) FlashStageStatus.DONE else FlashStageStatus.FAILED, if (s1.contains("5003")) "RX: $s1" else "Session rejected"))
            if (!s1.contains("5003")) return Triple(false, null, null)

            // 2. Disable DTC logging during flash
            val s2 = sendCommand("8502", retries = 0, allowWrite = true).uppercase(java.util.Locale.US).replace(" ", "")
            emit(0.24f, FlashStage("Suppress DTC Logging", "8502", FlashStageStatus.DONE, "RX: $s2"))

            // 3. Programming / Bootloader Session
            val s3 = sendCommand("1002", retries = 0, allowWrite = true).uppercase(java.util.Locale.US).replace(" ", "")
            emit(0.36f, FlashStage("Programming Session", "1002", if (s3.contains("5002")) FlashStageStatus.DONE else FlashStageStatus.FAILED, "Bootloader active ($s3)"))
            if (!s3.contains("5002")) return Triple(false, null, null)

            // 4. SecurityAccess Seed/Key
            val seed = sendCommand("2701", retries = 0, allowWrite = true).uppercase(java.util.Locale.US).replace(" ", "")
            val key = sendCommand("2702SIMKEY01", retries = 0, allowWrite = true).uppercase(java.util.Locale.US).replace(" ", "")
            emit(0.48f, FlashStage("Security Access (Sim Key)", "2701 / 2702", if (key.contains("6702")) FlashStageStatus.DONE else FlashStageStatus.FAILED, "Seed ${seed.substringAfter("6701", "?")} → Unlocked"))
            if (!key.contains("6702")) return Triple(false, null, null)

            // 5. RequestDownload
            val sizeHex = firmware.sizeBytes.coerceIn(1L, 0xFFFFFFL).toString(16).uppercase(java.util.Locale.US).padStart(6, '0')
            val dl = sendCommand("34004400000000$sizeHex", retries = 0, allowWrite = true).uppercase(java.util.Locale.US).replace(" ", "")
            emit(0.58f, FlashStage("Request Download", "34", if (dl.contains("74")) FlashStageStatus.DONE else FlashStageStatus.FAILED, "CRC ${firmware.crc32Hex} · ${firmware.sizeBytes} B"))
            if (!dl.contains("74")) return Triple(false, null, null)

            // 6. TransferData blocks (simulated 4-chunk stream with progress)
            for (blk in 1..4) {
                delay(220)
                val seq = "%02X".format(java.util.Locale.US, blk)
                val tr = sendCommand("36${seq}DEADBEEF", retries = 0, allowWrite = true).uppercase(java.util.Locale.US).replace(" ", "")
                val blockOk = tr.contains("76") && !tr.startsWith("7F")
                val pct = 0.58f + (blk * 0.08f)
                emit(
                    pct,
                    FlashStage(
                        "Transfer Firmware Blocks",
                        "36",
                        when {
                            !blockOk -> FlashStageStatus.FAILED
                            blk == 4 -> FlashStageStatus.DONE
                            else -> FlashStageStatus.RUNNING
                        },
                        if (blockOk) "Block $blk/4 (${blk * 25}%) acknowledged" else "Block $blk/4 rejected ($tr)",
                    ),
                )
                if (!blockOk) return Triple(false, null, null)
            }

            // 7. TransferExit & Hard Reset + Verify Cal ID / CVN
            val calTag = firmware.detectedCalHint ?: "SIM-FLASH-${firmware.crc32Hex.take(4)}"
            val exitResp = sendCommand("37$calTag", retries = 0, allowWrite = true).uppercase(java.util.Locale.US).replace(" ", "")
            val exitOk = exitResp.contains("77") && !exitResp.startsWith("7F")
            emit(
                0.94f,
                FlashStage(
                    "Transfer Exit & Checksum",
                    "37",
                    if (exitOk) FlashStageStatus.DONE else FlashStageStatus.FAILED,
                    if (exitOk) "ECU verified ${firmware.shortSha256}" else "TransferExit rejected ($exitResp)",
                ),
            )
            if (!exitOk) return Triple(false, null, null)

            sendCommand("1101", retries = 0, allowWrite = true)
            delay(200)
            sendCommand("ATSH7DF", retries = 0)

            postCalId = VinAndEcuDecoder.decodeMode09Ascii(sendCommand("0904", retries = 0), "04")
            postCvn = VinAndEcuDecoder.decodeMode09Cvn(sendCommand("0906", retries = 0))
            emit(1.0f, FlashStage("ECU Reset & Verify", "1101 / 0904", FlashStageStatus.DONE, "Cal: ${postCalId ?: calTag} · CVN: ${postCvn ?: firmware.crc32Hex}"))
            ok = true
        } finally {
            restoreAdapterState(exitSession = true, reenableDtcLogging = true, restoreBroadcastHeader = true)
        }
        return Triple(ok, postCalId, postCvn)
    }

    /**
     * Automated comprehensive DTC sweep across all standard ISO 15765-4 / UDS CAN ECUs.
     * Uses Mode 03/07/0A universally on ECM (7E0), and UDS Service 0x19 02 09 (with Mode 03 fallback)
     * across TCM, ABS/ESP, SRS Airbag, EPS, HVAC, BMS, BCM, and IPC. Always restores ATSH7DF.
     */
    suspend fun runFullVehicleDtcScan(
        vehicleLabel: String,
        protocolName: String,
        modules: List<EcuModuleTarget> = MultiEcuScannerCatalog.DEFAULT_MODULES,
        onProgress: (FullVehicleScanReport) -> Unit = {},
    ): FullVehicleScanReport {
        val startedMs = System.currentTimeMillis()
        val states = modules.map {
            EcuModuleScanResult(module = it, status = EcuModuleScanStatus.PENDING)
        }.toMutableList()

        fun buildReport(isScanning: Boolean, activeName: String, doneCount: Int, finishedMs: Long? = null) =
            FullVehicleScanReport(
                startedAtMs = startedMs,
                completedAtMs = finishedMs,
                isScanning = isScanning,
                progressFraction = if (modules.isEmpty()) 1f else (doneCount.toFloat() / modules.size).coerceIn(0f, 1f),
                currentModuleName = activeName,
                vehicleLabel = vehicleLabel,
                protocolName = protocolName,
                modules = states.toList(),
            )

        onProgress(buildReport(isScanning = true, activeName = modules.firstOrNull()?.name.orEmpty(), doneCount = 0))

        try {
            for (i in modules.indices) {
                val target = modules[i]
                states[i] = states[i].copy(status = EcuModuleScanStatus.SCANNING)
                onProgress(buildReport(isScanning = true, activeName = "${target.name} (${target.txHeader})", doneCount = i))

                val t0 = System.currentTimeMillis()
                val result = if (target.supportsObdModes) {
                    if (is29BitCanProtocol) {
                        restoreBroadcastHeader(timeoutMs = 1_000L)
                    } else if (!isNonCanProtocol) {
                        setCanHeader("7E0", timeoutMs = 1_000L)
                        sendCommand("ATCRA7E8", timeoutMs = 1_000L, retries = 0)
                    }
                    val dtcs = readAllDtcs()
                    restoreAdapterState(clearCanFilter = !is29BitCanProtocol && !isNonCanProtocol, restoreBroadcastHeader = true)
                    if (lastDtcReadLinkLost) {
                        states[i] = EcuModuleScanResult(
                            module = target,
                            status = EcuModuleScanStatus.NO_RESPONSE,
                            findings = emptyList(),
                            responseMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                            rawSummary = "OBD link lost during scan",
                        )
                        break
                    }
                    val findings = dtcs.map { dtc ->
                        val (sev, advice) = DtcSeverityClassifier.classify(dtc, target.id)
                        ModuleDtcFinding(target.id, target.name, dtc, sev, advice)
                    }
                    EcuModuleScanResult(
                        module = target,
                        status = if (findings.isEmpty()) EcuModuleScanStatus.CLEAN else EcuModuleScanStatus.FAULTS_FOUND,
                        findings = findings,
                        responseMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                        rawSummary = "Modes 03/07/0A · ${findings.size} code(s)",
                    )
                } else {
                    val hdrRx = setCanHeader(target.txHeader, timeoutMs = 1_000L)
                    if (hdrRx == "SKIPPED_29BIT") {
                        states[i] = EcuModuleScanResult(
                            module = target,
                            status = EcuModuleScanStatus.NO_RESPONSE,
                            findings = emptyList(),
                            responseMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                            rawSummary = "11-bit header skipped on 29-bit CAN (use Honda VCAN / OBDb)",
                        )
                        onProgress(buildReport(isScanning = true, activeName = target.name, doneCount = i + 1))
                        continue
                    }
                    if (hdrRx.equals("DISCONNECTED", ignoreCase = true)) {
                        states[i] = EcuModuleScanResult(target, EcuModuleScanStatus.NO_RESPONSE, emptyList(), 1L, "OBD link lost")
                        break
                    }
                    sendCommand("ATCRA${target.rxHeader}", timeoutMs = 900L, retries = 0)
                    // Query full UDS status mask 0xFF (testFailed|pending|confirmed|MIL); fall back to 0x09 if rejected
                    var raw19 = sendCommand("1902FF", timeoutMs = 1_300L, retries = 0)
                    if (raw19.equals("DISCONNECTED", ignoreCase = true)) {
                        states[i] = EcuModuleScanResult(target, EcuModuleScanStatus.NO_RESPONSE, emptyList(), 1L, "OBD link lost")
                        break
                    }
                    if (!raw19.uppercase(java.util.Locale.US).replace(" ", "").contains("5902")) {
                        val raw19b = sendCommand("190209", timeoutMs = 1_100L, retries = 0)
                        if (raw19b.equals("DISCONNECTED", ignoreCase = true)) {
                            states[i] = EcuModuleScanResult(target, EcuModuleScanStatus.NO_RESPONSE, emptyList(), 1L, "OBD link lost")
                            break
                        }
                        if (raw19b.uppercase(java.util.Locale.US).replace(" ", "").contains("5902")) raw19 = raw19b
                    }
                    val upper19 = raw19.uppercase(java.util.Locale.US).replace(" ", "")
                    val responded19 = upper19.contains("5902")
                    val rawFallback = if (!responded19 && target.supportsObdModes && (upper19.isBlank() || upper19.contains("NODATA") || upper19.contains("7F19"))) {
                        sendCommand("03", timeoutMs = 1_000L, retries = 0)
                    } else {
                        ""
                    }
                    if (rawFallback.equals("DISCONNECTED", ignoreCase = true)) {
                        states[i] = EcuModuleScanResult(target, EcuModuleScanStatus.NO_RESPONSE, emptyList(), 1L, "OBD link lost")
                        break
                    }
                    val upperFb = rawFallback.uppercase(java.util.Locale.US).replace(" ", "")
                    val positiveFb = !upperFb.startsWith("7F") && !upperFb.contains("NODATA") && !upperFb.contains("ERROR") &&
                        (Regex("^(43|0[0-9A-F]{2}43|7[0-9A-F][8-F][0-9A-F]{0,2}43)").containsMatchIn(upperFb))
                    val dtcs = when {
                        responded19 -> DtcSeverityClassifier.decodeUds1902Response(raw19)
                        positiveFb -> DtcDecoder.decodeResponse(DtcMode.STORED_03, rawFallback)
                        else -> emptyList()
                    }
                    restoreAdapterState(clearCanFilter = true)
                    val responded = responded19 || positiveFb
                    val findings = dtcs.map { dtc ->
                        val (sev, advice) = DtcSeverityClassifier.classify(dtc, target.id)
                        ModuleDtcFinding(target.id, target.name, dtc, sev, advice)
                    }
                    EcuModuleScanResult(
                        module = target,
                        status = when {
                            !responded -> EcuModuleScanStatus.NO_RESPONSE
                            findings.isEmpty() -> EcuModuleScanStatus.CLEAN
                            else -> EcuModuleScanStatus.FAULTS_FOUND
                        },
                        findings = findings,
                        responseMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                        rawSummary = when {
                            responded19 -> "UDS 1902 · ${findings.size} code(s)"
                            responded -> "Mode 03 · ${findings.size} code(s)"
                            else -> "No response on ${target.txHeader}"
                        },
                    )
                }

                states[i] = result
                onProgress(buildReport(isScanning = true, activeName = target.name, doneCount = i + 1))
            }
        } finally {
            restoreAdapterState(clearCanFilter = true, restoreBroadcastHeader = true)
        }

        val finalReport = buildReport(
            isScanning = false,
            activeName = "Scan complete",
            doneCount = modules.size,
            finishedMs = System.currentTimeMillis(),
        )
        onProgress(finalReport)
        return finalReport
    }

    /**
     * Reads real diesel DPF / aftertreatment telemetry across universal Mode 01 (0151, 0101,
     * 0178, 017A, 017C, 018B) and optional UDS DIDs (222014 soot %, 222015 ash/distance,
     * 222016 AdBlue %). Always restores broadcast header ATSH7DF.
     */
    suspend fun readDpfSnapshot(
        knownFuelTypeLabel: String? = null,
        knownCompressionIgnition: Boolean = false,
    ): DpfSnapshot {
        val fuelLabel = knownFuelTypeLabel ?: VinAndEcuDecoder.decodeFuelType(sendCommand("0151", timeoutMs = 1_500L, retries = 0))
        val isDiesel = knownCompressionIgnition || fuelLabel.orEmpty().contains("diesel", ignoreCase = true)

        val egtRaw = sendCommand("0178", timeoutMs = 1_400L, retries = 0)
        val dpRaw = sendCommand("017A", timeoutMs = 1_400L, retries = 0)
        val tempRaw = sendCommand("017C", timeoutMs = 1_400L, retries = 0)
        val sootRaw01 = sendCommand("018B", timeoutMs = 1_400L, retries = 0)

        var diffPressure = DpfDecoder.decodeDiffPressureKpa(dpRaw)
        var (inletTemp, outletTemp) = DpfDecoder.decodeDpfTempsC(tempRaw)
        val egt1 = DpfDecoder.decodeEgtTempC(egtRaw)
        var sootPct = DpfDecoder.decodePercentDid(sootRaw01, listOf("418B"))
        var regenActive = sootRaw01.uppercase(java.util.Locale.US).replace(" ", "").let {
            val idx = it.indexOf("418B")
            idx >= 0 && it.length >= idx + 8 && it.substring(idx + 6, idx + 8) == "01"
        }

        var ashGrams: Double? = null
        var distSinceRegen: Double? = null
        var adbluePct: Double? = null

        val probeUds = isDiesel || diffPressure != null || inletTemp != null || sootPct != null
        if (probeUds) {
            try {
                setEcmPhysicalHeader(timeoutMs = 1_000L)
                if (sootPct == null) {
                    sootPct = DpfDecoder.decodePercentDid(
                        sendCommand("222014", timeoutMs = 1_400L, retries = 0),
                        listOf("622014"),
                    )
                }
                val (ash, dist) = DpfDecoder.decodeAshAndDistance(
                    sendCommand("222015", timeoutMs = 1_400L, retries = 0),
                )
                ashGrams = ash
                distSinceRegen = dist
                adbluePct = DpfDecoder.decodePercentDid(
                    sendCommand("222016", timeoutMs = 1_400L, retries = 0),
                    listOf("622016"),
                )
                if (diffPressure == null) {
                    diffPressure = DpfDecoder.decodeDiffPressureKpa(
                        sendCommand("22F47A", timeoutMs = 1_400L, retries = 0),
                    )
                }
                if (inletTemp == null) {
                    val udsTemps = DpfDecoder.decodeDpfTempsC(
                        sendCommand("22F47C", timeoutMs = 1_400L, retries = 0),
                    )
                    inletTemp = udsTemps.first
                    if (outletTemp == null) outletTemp = udsTemps.second
                }
            } finally {
                restoreAdapterState(restoreBroadcastHeader = true)
            }
        }

        val hasAnyDpfPid = sootPct != null || diffPressure != null || inletTemp != null ||
            outletTemp != null || ashGrams != null || distSinceRegen != null || adbluePct != null || egt1 != null
        val supported = hasAnyDpfPid || isDiesel
        val sourceNote = buildString {
            when {
                hasAnyDpfPid && isDiesel -> append("Diesel DPF live telemetry active")
                isDiesel -> append("Diesel engine detected (limited DPF PIDs exposed)")
                hasAnyDpfPid -> append("Particulate filter / GPF PIDs detected")
                !fuelLabel.isNullOrBlank() -> append("Non-diesel powertrain ($fuelLabel) — DPF not applicable")
                else -> append("Fuel type not reported yet — no DPF PIDs detected")
            }
        }

        return DpfSnapshot(
            supported = supported,
            isDieselEngine = isDiesel,
            systemLabel = if (adbluePct != null) "DPF + SCR/AdBlue" else "DPF / Particulate Filter",
            sootLoadPct = sootPct,
            ashMassGrams = ashGrams,
            ashLoadPct = ashGrams?.let { (it / 70.0 * 100.0).coerceIn(0.0, 100.0) },
            diffPressureKpa = diffPressure,
            inletTempC = inletTemp,
            outletTempC = outletTemp,
            egtBank1TempC = egt1,
            distanceSinceRegenKm = distSinceRegen,
            regenActive = regenActive,
            adblueLevelPct = adbluePct,
            dataSourceNote = sourceNote,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    /**
     * Executes a guarded, multi-step stationary DPF Service Regeneration (UDS 31 01 0F 01)
     * with baseline capture, precondition check, active burn-down polling, and post-cleanup
     * soot/pressure verification. Always exits to Default Session & restores ATSH7DF.
     */
    suspend fun executeDpfRegeneration(
        settingsLocked: Boolean,
        coolantTempC: Double?,
        speedKmh: Double?,
        batteryVoltageV: Double?,
        activeDtcs: List<DtcRecord>,
        knownFuelTypeLabel: String? = null,
        knownCompressionIgnition: Boolean? = null,
        onStepProgress: (List<DpfCleanupStep>, DpfSnapshot?) -> Unit,
    ): DpfCleanupReport {
        val steps = mutableListOf(
            DpfCleanupStep("Capture Baseline Levels", "017A / 017C / 222014", CleanupStepStatus.PENDING, "Waiting"),
            DpfCleanupStep("Verify Safety Preconditions", "Speed / ECT / V / DTC", CleanupStepStatus.PENDING, "Waiting"),
            DpfCleanupStep("Open Extended Session", "ATSH7E0 → 1003", CleanupStepStatus.PENDING, "Waiting"),
            DpfCleanupStep("Start & Monitor Regen", "31010F01 / 31030F01", CleanupStepStatus.PENDING, "Waiting"),
            DpfCleanupStep("Post-Regen Soot Verification", "Re-read DPF + DTCs", CleanupStepStatus.PENDING, "Waiting"),
        )
        fun updateStep(idx: Int, status: CleanupStepStatus, detail: String, snap: DpfSnapshot? = null) {
            steps[idx] = steps[idx].copy(status = status, detail = detail)
            onStepProgress(steps.toList(), snap)
        }

        if (settingsLocked) {
            updateStep(1, CleanupStepStatus.WARNING, "ECU Settings Safety Lock is ON. Unlock in ECU Controls first.")
            return DpfCleanupReport(
                outcome = DpfCleanupOutcome.LOCKED_BY_SAFETY,
                summary = "Blocked by ECU Settings Safety Lock. Disable lock to run DPF regeneration.",
                beforeSootPct = null,
                afterSootPct = null,
                beforeDiffPressureKpa = null,
                afterDiffPressureKpa = null,
                peakRegenTempC = null,
                steps = steps.toList(),
            )
        }

        // Step 1: Baseline read (honors actual detected fuel type / compression-ignition flag)
        updateStep(0, CleanupStepStatus.RUNNING, "Reading soot load, ΔP, and EGT…")
        val effFuelLabel = knownFuelTypeLabel?.takeIf { it.isNotBlank() }
        val effCI = knownCompressionIgnition ?: effFuelLabel.orEmpty().contains("diesel", ignoreCase = true)
        val before = readDpfSnapshot(knownFuelTypeLabel = effFuelLabel, knownCompressionIgnition = effCI)
        val sootBefore = before.sootLoadPct
        val dpBefore = before.diffPressureKpa
        updateStep(
            0,
            CleanupStepStatus.SUCCESS,
            "Soot ${sootBefore?.let { "${it.toInt()}%" } ?: "--"} · ΔP ${dpBefore?.let { String.format(java.util.Locale.US, "%.1f kPa", it) } ?: "--"}",
            snap = before,
        )

        // Step 2: Preconditions
        updateStep(1, CleanupStepStatus.RUNNING, "Checking speed, coolant, battery & critical DTCs…")
        val checks = DpfDecoder.evaluatePreconditions(
            coolantTempC = coolantTempC,
            speedKmh = speedKmh,
            batteryVoltageV = batteryVoltageV,
            activeDtcs = activeDtcs,
            sootLoadPct = sootBefore,
        )
        val failedBlockers = checks.filter { it.isBlocker && !it.passed }
        if (failedBlockers.isNotEmpty()) {
            val reason = failedBlockers.joinToString("; ") { "${it.label}: ${it.currentValue} (need ${it.requirement})" }
            updateStep(1, CleanupStepStatus.ERROR, reason)
            return DpfCleanupReport(
                outcome = DpfCleanupOutcome.BLOCKED_PRECONDITIONS,
                summary = "Regen blocked for safety: $reason",
                beforeSootPct = sootBefore,
                afterSootPct = sootBefore,
                beforeDiffPressureKpa = dpBefore,
                afterDiffPressureKpa = dpBefore,
                peakRegenTempC = before.outletTempC ?: before.inletTempC,
                steps = steps.toList(),
            )
        }
        updateStep(1, CleanupStepStatus.SUCCESS, "All safety preconditions passed.")

        var peakTemp = maxOf(before.inletTempC ?: 0.0, before.outletTempC ?: 0.0)
        var after = before
        try {
            // Step 3: Extended Diagnostic Session
            updateStep(2, CleanupStepStatus.RUNNING, "Switching to ECM extended session…")
            setEcmPhysicalHeader(timeoutMs = 1_000L)
            val sessResp = sendCommand("1003", timeoutMs = 2_000L, retries = 0).uppercase(java.util.Locale.US).replace(" ", "")
            if (!sessResp.contains("5003")) {
                updateStep(2, CleanupStepStatus.WARNING, "ECU rejected 1003 ($sessResp) — gateway/security seed may be required.")
                return DpfCleanupReport(
                    outcome = DpfCleanupOutcome.NOT_SUPPORTED_BY_ECU,
                    summary = "ECU did not grant Extended Diagnostic Session (response: $sessResp).",
                    beforeSootPct = sootBefore,
                    afterSootPct = sootBefore,
                    beforeDiffPressureKpa = dpBefore,
                    afterDiffPressureKpa = dpBefore,
                    peakRegenTempC = peakTemp.takeIf { it > 0.0 },
                    steps = steps.toList(),
                )
            }
            updateStep(2, CleanupStepStatus.SUCCESS, "Extended Diagnostic Session active (50 03).")

            // Step 4: Start & monitor routine
            updateStep(3, CleanupStepStatus.RUNNING, "Sending DPF regeneration routine (31 01 0F 01)…")
            val startResp = sendCommand("31010F01", timeoutMs = 2_500L, retries = 0, allowWrite = true).uppercase(java.util.Locale.US).replace(" ", "")
            if (!startResp.contains("7101")) {
                updateStep(3, CleanupStepStatus.ERROR, "Routine unsupported/rejected ($startResp).")
                return DpfCleanupReport(
                    outcome = DpfCleanupOutcome.NOT_SUPPORTED_BY_ECU,
                    summary = "This ECU does not expose generic UDS DPF regen routine 31010F01 (response: $startResp).",
                    beforeSootPct = sootBefore,
                    afterSootPct = sootBefore,
                    beforeDiffPressureKpa = dpBefore,
                    afterDiffPressureKpa = dpBefore,
                    peakRegenTempC = peakTemp.takeIf { it > 0.0 },
                    steps = steps.toList(),
                )
            }

            // Monitor active burn-down cycles
            var finished = false
            for (cycle in 1..6) {
                delay(280L)
                val pollResp = sendCommand("31030F01", timeoutMs = 1_500L, retries = 0).uppercase(java.util.Locale.US).replace(" ", "")
                if (pollResp == "DISCONNECTED" || pollResp.startsWith("7F")) {
                    break
                }
                val liveSnap = readDpfSnapshot(knownFuelTypeLabel = effFuelLabel, knownCompressionIgnition = effCI)
                after = liveSnap
                peakTemp = maxOf(peakTemp, liveSnap.inletTempC ?: 0.0, liveSnap.outletTempC ?: 0.0)
                val sTxt = liveSnap.sootLoadPct?.let { "${it.toInt()}%" } ?: "--"
                val tTxt = (liveSnap.outletTempC ?: liveSnap.inletTempC)?.let { "${it.toInt()} °C" } ?: "--"
                updateStep(3, CleanupStepStatus.RUNNING, "Cycle $cycle · Soot $sTxt · EGT $tTxt", snap = liveSnap)
                setEcmPhysicalHeader(timeoutMs = 800L)
                if (pollResp.endsWith("02") || (liveSnap.sootLoadPct != null && liveSnap.sootLoadPct <= 16.0)) {
                    finished = true
                    break
                }
            }
            updateStep(
                3,
                if (finished) CleanupStepStatus.SUCCESS else CleanupStepStatus.WARNING,
                if (finished) "Regeneration routine completed cleanly." else "Burn-down cycle still reducing soot.",
                snap = after,
            )
        } finally {
            restoreAdapterState(exitSession = true, restoreBroadcastHeader = true)
        }

        // Step 5: Post-cleanup verification
        updateStep(4, CleanupStepStatus.RUNNING, "Re-verifying actual soot & differential pressure…")
        after = readDpfSnapshot(knownFuelTypeLabel = effFuelLabel, knownCompressionIgnition = effCI)
        val sootAfter = after.sootLoadPct
        val dpAfter = after.diffPressureKpa
        val cleanOk = (sootAfter != null && sootAfter <= 25.0) ||
            (sootBefore != null && sootAfter != null && sootAfter < sootBefore - 20.0)
        val outcome = if (cleanOk) DpfCleanupOutcome.REGEN_VERIFIED_CLEAN else DpfCleanupOutcome.REGEN_PARTIAL
        val summary = buildString {
            append(if (cleanOk) "DPF regeneration verified clean! " else "DPF soot reduced partially. ")
            if (sootBefore != null && sootAfter != null) {
                append("Soot ${sootBefore.toInt()}% → ${sootAfter.toInt()}%. ")
            }
            if (dpBefore != null && dpAfter != null) {
                append(String.format(java.util.Locale.US, "ΔP %.1f → %.1f kPa.", dpBefore, dpAfter))
            }
        }.trim()
        updateStep(
            4,
            if (cleanOk) CleanupStepStatus.SUCCESS else CleanupStepStatus.WARNING,
            summary,
            snap = after,
        )

        return DpfCleanupReport(
            outcome = outcome,
            summary = summary,
            beforeSootPct = sootBefore,
            afterSootPct = sootAfter,
            beforeDiffPressureKpa = dpBefore,
            afterDiffPressureKpa = dpAfter,
            peakRegenTempC = peakTemp.takeIf { it > 0.0 },
            steps = steps.toList(),
        )
    }

    /**
     * Resets DPF differential pressure sensor / ash counter adaptation (UDS 31 01 0F 02).
     * Use ONLY after physical DPF cleaning or replacement.
     */
    suspend fun executeDpfAdaptationReset(settingsLocked: Boolean = true): Pair<Boolean, String> {
        if (settingsLocked) {
            return false to "Blocked by ECU Settings Safety Lock. Unlock in ECU Controls first."
        }
        return try {
            setEcmPhysicalHeader(timeoutMs = 1_000L)
            val sessResp = sendCommand("1003", timeoutMs = 1_500L, retries = 0).uppercase(java.util.Locale.US).replace(" ", "")
            if (!sessResp.contains("5003") || sessResp.startsWith("7F")) {
                return false to "ECU rejected Extended Session 1003 ($sessResp)."
            }
            val resp = sendCommand("31010F02", timeoutMs = 2_000L, retries = 0, allowWrite = true).uppercase(java.util.Locale.US).replace(" ", "")
            if (resp.contains("7101") && !resp.startsWith("7F")) {
                true to "DPF ash counter & differential pressure adaptation reset."
            } else {
                false to "Reset rejected or unsupported by ECU ($resp)."
            }
        } finally {
            restoreAdapterState(exitSession = true, restoreBroadcastHeader = true)
        }
    }

    /**
     * Discovers every responding ECU unit and queries ALL advertised Mode 01 PID bitmask pages
     * (`0100`..`01C0`) plus read-only UDS `0x22` DIDs across every module.
     * Decoded sensors show calibrated values; unmapped/proprietary or malformed responses are
     * preserved as `UNDECODED` records with raw hex bytes and candidate interpretations.
     */
    suspend fun scanAllUnitsAndSensors(
        vehicleLabel: String,
        protocolName: String,
        unitSystem: com.example.openobd.domain.anomaly.UnitSystem,
        modules: List<EcuModuleTarget> = MultiEcuScannerCatalog.DEFAULT_MODULES,
        onProgress: (AllUnitsSensorReport) -> Unit = {},
    ): AllUnitsSensorReport {
        val startedMs = System.currentTimeMillis()
        val unitSummaries = mutableListOf<UnitSensorScanSummary>()
        val sensors = mutableListOf<DiscoveredSensorRecord>()

        fun emit(isScanning: Boolean, progress: Float, label: String, completedMs: Long? = null) {
            onProgress(
                AllUnitsSensorReport(
                    startedAtMs = startedMs,
                    completedAtMs = completedMs,
                    isScanning = isScanning,
                    progressFraction = progress.coerceIn(0f, 1f),
                    currentStepLabel = label,
                    vehicleLabel = vehicleLabel,
                    protocolName = protocolName,
                    units = unitSummaries.toList(),
                    sensors = sensors.toList(),
                )
            )
        }

        emit(true, 0.02f, "Discovering Mode 01 PID bitmasks…")

        val ecmTarget = modules.firstOrNull { it.supportsObdModes }
            ?: EcuModuleTarget("ECM", "Engine Control Module", "Powertrain", "7E0", "7E8", supportsObdModes = true)

        try {
            restoreBroadcastHeader(timeoutMs = 1_200L)

            // 1. Discover ALL Mode 01 supported PID pages (0100, 0120, 0140, 0160, 0180, 01A0, 01C0)
            val advertisedPids = sortedSetOf<Int>()
            val pages = listOf(0x00, 0x20, 0x40, 0x60, 0x80, 0xA0, 0xC0)
            for (base in pages) {
                if (base > 0x00 && base !in advertisedPids) break
                val rawMask = sendCommand("01%02X".format(java.util.Locale.US, base), timeoutMs = 2_000L, retries = 0)
                val found = ObdPidRegistry.parseSupportedPidsBitmask(base, rawMask)
                advertisedPids.addAll(found)
            }
            // Fallback core PIDs if an older ECU omits bitmask frames
            if (advertisedPids.isEmpty()) {
                advertisedPids.addAll(PidId.entries.map { it.pidByte })
            }
            val queryPids = advertisedPids.filter { it !in ComprehensiveSensorCatalog.MODE_01_RANGE_MASKS }

            // 2. Discover extra responding CAN headers via ATH1 -> 0100 -> ATH0
            val extraModules = mutableListOf<EcuModuleTarget>()
            try {
                sendCommand("ATH1", timeoutMs = 1_000L, retries = 0)
                val hdrRaw = sendCommand("0100", timeoutMs = 2_000L, retries = 0)
                val detected = VinAndEcuDecoder.parseDetectedCanModules(hdrRaw)
                detected.forEach { entry ->
                    val parts = entry.split("·", limit = 2)
                    val headerId = parts.firstOrNull()?.trim()?.uppercase(java.util.Locale.US).orEmpty()
                    val labelName = parts.getOrNull(1)?.trim().takeUnless { it.isNullOrBlank() } ?: "Detected ECU $headerId"
                    val alreadyKnown = modules.any { it.rxHeader.equals(headerId, ignoreCase = true) }
                    if (!alreadyKnown && headerId.length == 3) {
                        val rxVal = headerId.toIntOrNull(16)
                        val txVal = if (rxVal != null && rxVal >= 8) "%03X".format(java.util.Locale.US, rxVal - 8) else headerId
                        extraModules.add(
                            EcuModuleTarget(
                                id = "ECU_$headerId",
                                name = labelName,
                                category = "Detected",
                                txHeader = txVal,
                                rxHeader = headerId,
                                supportsObdModes = false,
                            )
                        )
                    }
                }
            } finally {
                restoreAdapterState(headersOff = true)
            }

            val allTargets = modules + extraModules
            val totalSteps = queryPids.size + allTargets.sumOf { ComprehensiveSensorCatalog.udsProbeDidsForUnit(it.id).size } + 1
            var completedSteps = 0

            // 3. Query EVERY advertised Mode 01 PID (decoded OR undecoded!)
            val ecmStart = System.currentTimeMillis()
            var ecmDecoded = 0
            var ecmUndecoded = 0
            var linkLostDuringSensorScan = false
            for (pid in queryPids) {
                if (linkLostDuringSensorScan) break
                val cmd = "01%02X".format(java.util.Locale.US, pid)
                completedSteps++
                emit(true, completedSteps.toFloat() / totalSteps.coerceAtLeast(1), "ECM • $cmd")
                val raw = sendCommand(cmd, timeoutMs = 1_200L, retries = 0)
                if (raw.equals("DISCONNECTED", ignoreCase = true)) {
                    linkLostDuringSensorScan = true
                    break
                }
                val record = ComprehensiveSensorCatalog.decodeMode01(ecmTarget, pid, raw, unitSystem)
                if (record != null) {
                    sensors.add(record)
                    if (record.status == SensorDecodeStatus.DECODED) ecmDecoded++ else ecmUndecoded++
                }
            }

            // Include ATRV adapter battery voltage readout
            val atrvRaw = if (linkLostDuringSensorScan) "DISCONNECTED" else sendCommand("ATRV", timeoutMs = 1_200L, retries = 0)
            if (atrvRaw.equals("DISCONNECTED", ignoreCase = true)) linkLostDuringSensorScan = true
            val atrvVal = ObdPidRegistry.parseAtrvVoltage(atrvRaw)
            if (atrvVal != null) {
                sensors.add(
                    DiscoveredSensorRecord(
                        id = "${ecmTarget.id}:ATRV",
                        unitId = ecmTarget.id,
                        unitName = ecmTarget.name,
                        txHeader = "ELM",
                        rxHeader = "ELM",
                        command = "ATRV",
                        sourceType = SensorSourceType.AT,
                        category = SensorCategory.ELECTRICAL,
                        label = "Adapter Supply Voltage",
                        status = SensorDecodeStatus.DECODED,
                        decodedValue = String.format(java.util.Locale.US, "%.2f", atrvVal),
                        unit = "V",
                        rawResponse = atrvRaw.trim(),
                        payloadHex = "",
                        payloadBytes = emptyList(),
                        formulaNote = "ELM327 analog rail",
                    )
                )
                ecmDecoded++
            }

            // 4. Probe read-only UDS 0x22 DIDs on every module unit
            for (target in allTargets) {
                if (linkLostDuringSensorScan) break
                val unitStart = System.currentTimeMillis()
                var uDecoded = if (target.id == ecmTarget.id) ecmDecoded else 0
                var uUndecoded = if (target.id == ecmTarget.id) ecmUndecoded else 0
                var responded = target.id == ecmTarget.id && (ecmDecoded + ecmUndecoded) > 0

                val hdrRx = setCanHeader(target.txHeader, timeoutMs = 1_000L)
                if (hdrRx == "SKIPPED_29BIT") {
                    unitSummaries.add(
                        UnitSensorScanSummary(
                            unitId = target.id,
                            unitName = target.name,
                            txHeader = target.txHeader,
                            rxHeader = target.rxHeader,
                            responded = target.id == ecmTarget.id && (ecmDecoded + ecmUndecoded) > 0,
                            supportedPidCount = if (target.id == ecmTarget.id) queryPids.size else 0,
                            decodedCount = if (target.id == ecmTarget.id) ecmDecoded else 0,
                            undecodedCount = if (target.id == ecmTarget.id) ecmUndecoded else 0,
                            responseMs = 1L,
                            protocolNote = "11-bit header skipped on 29-bit CAN",
                        )
                    )
                    continue
                }
                if (hdrRx.equals("DISCONNECTED", ignoreCase = true)) {
                    linkLostDuringSensorScan = true
                    break
                }
                val dids = ComprehensiveSensorCatalog.udsProbeDidsForUnit(target.id)
                for (did in dids) {
                    completedSteps++
                    emit(true, completedSteps.toFloat() / totalSteps.coerceAtLeast(1), "${target.id} • 22$did")
                    val raw = sendCommand("22$did", timeoutMs = 1_100L, retries = 0)
                    if (raw.equals("DISCONNECTED", ignoreCase = true)) {
                        linkLostDuringSensorScan = true
                        break
                    }
                    val rec = ComprehensiveSensorCatalog.decodeUdsDid(target, did, raw, unitSystem)
                    if (rec != null) {
                        responded = true
                        sensors.add(rec)
                        if (rec.status == SensorDecodeStatus.DECODED) uDecoded++ else uUndecoded++
                    }
                }

                val elapsed = if (target.id == ecmTarget.id) {
                    (System.currentTimeMillis() - ecmStart).coerceAtLeast(1L)
                } else {
                    (System.currentTimeMillis() - unitStart).coerceAtLeast(1L)
                }

                unitSummaries.add(
                    UnitSensorScanSummary(
                        unitId = target.id,
                        unitName = target.name,
                        txHeader = target.txHeader,
                        rxHeader = target.rxHeader,
                        responded = responded,
                        supportedPidCount = if (target.id == ecmTarget.id) queryPids.size else 0,
                        decodedCount = uDecoded,
                        undecodedCount = uUndecoded,
                        responseMs = elapsed,
                        protocolNote = if (target.id == ecmTarget.id) {
                            "Mode 01 (${queryPids.size} PIDs) + UDS 22"
                        } else if (responded) {
                            "UDS 0x22 responding"
                        } else {
                            "No positive response"
                        },
                    )
                )
            }
        } finally {
            restoreAdapterState(headersOff = true, restoreBroadcastHeader = true)
        }

        val finalReport = AllUnitsSensorReport(
            startedAtMs = startedMs,
            completedAtMs = System.currentTimeMillis(),
            isScanning = false,
            progressFraction = 1f,
            currentStepLabel = "Scan complete",
            vehicleLabel = vehicleLabel,
            protocolName = protocolName,
            units = unitSummaries.toList(),
            sensors = sensors.toList(),
        )
        onProgress(finalReport)
        return finalReport
    }

    internal fun isUdsNegativeResponse(raw: String, serviceHex: String = "22"): Boolean {
        val svc = serviceHex.uppercase(java.util.Locale.US)
        val negPattern = Regex("""^(?:7[0-9A-F]{2}|18DAF1[0-9A-F]{2})?(?:03)?7F$svc[0-9A-F]{2}""")
        return raw.uppercase(java.util.Locale.US)
            .replace('\r', '\n')
            .lines()
            .any { line ->
                val compact = line.trim().replace(Regex("\\s+"), "")
                compact.isNotEmpty() && negPattern.containsMatchIn(compact)
            }
    }

    private suspend fun decodeUdsDidAscii(cmd: String, expectedPrefix: String): String? {
        val raw = sendCommand(cmd, timeoutMs = 2_000L, retries = 0).uppercase(java.util.Locale.US)
        if (raw.contains("NO DATA") || raw.contains("ERROR") || raw.contains("TIMEOUT") || isUdsNegativeResponse(raw, "22")) return null
        val resp = VinAndEcuDecoder.stripIsoTpAndCanFraming(raw)
        val idx = resp.indexOf(expectedPrefix)
        if (idx < 0) return null
        val hex = resp.substring(idx + expectedPrefix.length)
        val sb = StringBuilder()
        var i = 0
        while (i + 1 < hex.length) {
            val b = hex.substring(i, i + 2).toIntOrNull(16)
            if (b != null && b in 0x20..0x7E) sb.append(b.toChar())
            i += 2
        }
        return sb.toString().trim().takeIf { it.length >= 2 }
    }

    /**
     * Read-only Honda/Acura 29-bit VCAN probe (ATSP7 = ISO 15765-4 CAN 29-bit 500 kbps).
     * Strictly uses HondaUdsAllowlist commands (`3E 00`, `22 F1 90`, `19 02 FF`) and always restores
     * standard OBD-II ELM327 settings (`ATSP0`, `ATSH7DF`, `ATH0`, `ATS0`, `ATCRA`) in `finally`.
     */
    suspend fun probeHondaVcanReadOnly(
        addresses: List<Int> = com.example.openobd.domain.honda.HondaVcan.COMMON_PROBE_ADDRESSES,
    ): com.example.openobd.domain.honda.HondaLiveProbeReport {
        val results = mutableListOf<com.example.openobd.domain.honda.HondaLiveEcuResult>()
        var usedFunctional = false
        val protocol = "ISO 15765-4 CAN 29-bit (ATSP7)"

        return try {
            sendCommand("ATSP7", timeoutMs = 1_500L, retries = 0)
            sendCommand("ATH1", timeoutMs = 1_000L, retries = 0)
            sendCommand("ATS0", timeoutMs = 1_000L, retries = 0)

            for (addr in addresses) {
                val txHeader = com.example.openobd.domain.honda.HondaVcan.txHeaderHex(addr)
                val rxFilter = com.example.openobd.domain.honda.HondaVcan.rxHeaderHex(addr)
                setCanHeader(txHeader, timeoutMs = 1_000L)
                sendCommand("ATCRA$rxFilter", timeoutMs = 1_000L, retries = 0)

                val tp = sendCommand("3E00", timeoutMs = 500L, retries = 0)
                if (!com.example.openobd.domain.honda.HondaVcan.isTesterPresentResponse(tp)) continue

                results.add(readSingleHondaEcuReadOnly(addr, answeredPhysical = true))
            }

            if (results.isEmpty()) {
                // GD101-style fallback: functional OBD broadcast (0x18DB33F1)
                usedFunctional = true
                val fnHeader = String.format(java.util.Locale.US, "%08X", com.example.openobd.domain.honda.HondaVcan.OBD_FUNCTIONAL_ID)
                sendCommand("ATCRA", timeoutMs = 1_000L, retries = 0)
                setCanHeader(fnHeader, timeoutMs = 1_000L)
                val tpFn = sendCommand("3E00", timeoutMs = 700L, retries = 0)
                if (com.example.openobd.domain.honda.HondaVcan.isTesterPresentResponse(tpFn)) {
                    val replyAddrs = com.example.openobd.domain.honda.HondaVcan.extractRespondingAddresses(tpFn)
                    val targetAddr = replyAddrs.firstOrNull() ?: 0x0E
                    results.add(readSingleHondaEcuReadOnly(targetAddr, answeredPhysical = false))
                }
            }

            val summary = if (results.isEmpty()) {
                "No 29-bit Honda VCAN ECU answered 3E 00. Check ignition ON and ELM327 CAN-29 support, or use the offline decoders below."
            } else {
                "Read-only probe found ${results.size} responding Honda VCAN target(s)" +
                    if (usedFunctional) " via functional fallback (0x18DB33F1)." else "."
            }
            com.example.openobd.domain.honda.HondaLiveProbeReport(
                usedFunctionalFallback = usedFunctional,
                protocolUsed = protocol,
                ecus = results,
                summary = summary,
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            com.example.openobd.domain.honda.HondaLiveProbeReport(
                usedFunctionalFallback = usedFunctional,
                protocolUsed = protocol,
                ecus = results,
                summary = "Honda VCAN probe failed: ${e.message ?: "unknown error"}",
                error = e.message,
            )
        } finally {
            restoreAdapterState(
                clearCanFilter = true,
                headersOff = true,
                spacesOff = true,
                restoreBroadcastHeader = true,
                restoreProtocol = true,
            )
        }
    }

    private suspend fun readSingleHondaEcuReadOnly(
        addr: Int,
        answeredPhysical: Boolean,
    ): com.example.openobd.domain.honda.HondaLiveEcuResult {
        val notes = mutableListOf<String>()
        val sourceFilter = if (answeredPhysical) addr else null
        val f190Raw = sendCommand("22F190", timeoutMs = 1_200L, retries = 0)
        val f190Payload = com.example.openobd.domain.honda.HondaVcan.extractIsoTp29BitPayload(f190Raw, "62F190", sourceFilter)
        val vin = f190Payload?.let { com.example.openobd.domain.honda.HondaIdentityDecoder.vinOf(it) }
        val chassis = if (vin == null) {
            f190Payload?.let { com.example.openobd.domain.honda.HondaIdentityDecoder.chassisOf(it) }
        } else {
            null
        }
        if (f190Payload != null) notes.add("22 F1 90 returned ${f190Payload.size} byte(s)")

        val dtcRaw = sendCommand("1902FF", timeoutMs = 1_200L, retries = 0)
        val dtcPayload = com.example.openobd.domain.honda.HondaVcan.extractIsoTp29BitPayload(dtcRaw, "5902", sourceFilter)
        val dtcs = if (dtcPayload != null && dtcPayload.size >= 5) {
            com.example.openobd.domain.honda.HondaUdsAllowlist.parseDtcRecords(
                dtcPayload.copyOfRange(1, dtcPayload.size),
            )
        } else {
            emptyList()
        }
        if (dtcPayload != null) notes.add("19 02 FF parsed ${dtcs.size} DTC record(s)")

        return com.example.openobd.domain.honda.HondaLiveEcuResult(
            address = addr,
            answeredPhysical = answeredPhysical,
            vin = vin,
            jdmChassis = chassis,
            dtcs = dtcs,
            matchedSystemTypes = emptyList(),
            rawNotes = notes,
        )
    }

    /**
     * Executes a single read-only OBDb v3 command (`01`, `21`, or `22`) on the connected ELM327,
     * switches 11-bit (`ATSP6`) or 29-bit (`ATSP7`) headers as required, decodes every signal in
     * the command, and always restores `ATSP0`/`ATSH7DF`/`ATH0`/`ATS0`/`ATCRA` in `finally`.
     */
    suspend fun executeObdbCommandReadOnly(
        command: com.example.openobd.domain.obdb.ObdbCommandDef,
    ): com.example.openobd.domain.obdb.ObdbLiveReadResult {
        if (!com.example.openobd.domain.obdb.ObdbSignalDecoder.isAllowedReadService(command.service)) {
            return com.example.openobd.domain.obdb.ObdbLiveReadResult(
                command = command,
                rawResponse = "",
                payloadHex = null,
                readings = emptyList(),
                error = "Blocked: service 0x${command.service} is not in the read-only OBDb allowlist (01/21/22).",
            )
        }
        val (txHeader, rxHeader) = com.example.openobd.domain.obdb.ObdbSignalDecoder.resolveCanHeaders(command)
        return try {
            sendCommand(if (command.is29Bit) "ATSP7" else "ATSP6", timeoutMs = 1_500L, retries = 0)
            sendCommand(if (command.is29Bit) "ATH1" else "ATH0", timeoutMs = 1_000L, retries = 0)
            sendCommand("ATS0", timeoutMs = 1_000L, retries = 0)
            setCanHeader(txHeader, timeoutMs = 1_000L)
            if (rxHeader != null) {
                sendCommand("ATCRA$rxHeader", timeoutMs = 1_000L, retries = 0)
            } else {
                sendCommand("ATCRA", timeoutMs = 800L, retries = 0)
            }
            val raw = sendCommand(command.requestHex, timeoutMs = 1_500L, retries = 0)
            val payload = com.example.openobd.domain.obdb.ObdbSignalDecoder.extractObdbPayload(raw, command)
            if (payload == null) {
                com.example.openobd.domain.obdb.ObdbLiveReadResult(
                    command = command,
                    rawResponse = raw,
                    payloadHex = null,
                    readings = emptyList(),
                    error = "No positive reply for ${command.requestHex} (raw: ${raw.take(80)})",
                )
            } else {
                val payloadHex = payload.joinToString(" ") { String.format(java.util.Locale.US, "%02X", it.toInt() and 0xFF) }
                val readings = command.signals.map { sig ->
                    com.example.openobd.domain.obdb.ObdbSignalDecoder.decodeSignal(sig, payload)
                }
                com.example.openobd.domain.obdb.ObdbLiveReadResult(
                    command = command,
                    rawResponse = raw,
                    payloadHex = payloadHex,
                    readings = readings,
                )
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            com.example.openobd.domain.obdb.ObdbLiveReadResult(
                command = command,
                rawResponse = "",
                payloadHex = null,
                readings = emptyList(),
                error = e.message ?: "OBDb read failed",
            )
        } finally {
            restoreAdapterState(
                clearCanFilter = true,
                headersOff = true,
                spacesOff = true,
                restoreBroadcastHeader = true,
                restoreProtocol = true,
            )
        }
    }

    /**
     * Read-only Mode 01 oil-health sensor probe. Checks only PIDs advertised by the ECU
     * (or core safe Mode 01 PIDs if no bitmask is present) and returns honest nulls for
     * anything unsupported or timed out.
     */
    suspend fun probeOilHealthSensors(
        supportedPids: Set<Int>,
        activeDtcCodes: List<String>,
        vehicleMakeHint: String = "",
        dpfSnapshot: DpfSnapshot? = null,
    ): com.example.openobd.domain.oil.OilSensorProbeResult {
        val transport = activeTransport
        val isConnected = transport != null
        val isSim = transport?.device?.transportType == TransportType.SIMULATOR
        val timeoutMs = if (isRealHardware()) 1_500L else defaultTimeoutMs

        fun canPoll(pidByte: Int): Boolean {
            if (!isConnected) return false
            if (supportedPids.isEmpty()) return true
            return pidByte in supportedPids
        }

        var linkLostDuringOilProbe = false
        suspend fun query(cmd: String, pidByte: Int): String? {
            if (linkLostDuringOilProbe || !canPoll(pidByte)) return null
            val raw = sendCommand(cmd, timeoutMs = timeoutMs, retries = 0)
            val upper = raw.uppercase(java.util.Locale.US)
            if (upper == "DISCONNECTED") {
                linkLostDuringOilProbe = true
                return null
            }
            if (upper == "TIMEOUT" || upper == "NO DATA" || upper.contains("UNABLE") || upper.startsWith("7F")) {
                return null
            }
            return raw
        }

        val libSources = mutableListOf<String>()
        if (isConnected) libSources += "OBD-II Mode 01"

        var oilTempSource = "015C"
        var oilTemp = query("015C", 0x5C)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseOilTempC)
        // Verified read-only Ford Mode 22 oil temp fallback when Mode 015C is absent
        if (oilTemp == null && isConnected && !linkLostDuringOilProbe &&
            vehicleMakeHint.contains("ford", ignoreCase = true)
        ) {
            val raw22 = sendCommand("22F45C", timeoutMs = timeoutMs, retries = 0)
            val upper22 = raw22.uppercase(java.util.Locale.US)
            if (upper22 == "DISCONNECTED") {
                linkLostDuringOilProbe = true
            } else if (!upper22.startsWith("7F") && upper22 != "NO DATA" && upper22 != "TIMEOUT") {
                com.example.openobd.domain.oil.OilSensorParsers.parseFordMode22OilTempC(raw22)?.let {
                    oilTemp = it
                    oilTempSource = "22F45C"
                    libSources += "Ford Mode 22F45C"
                }
            }
        }

        val coolant = query("0105", 0x05)?.let { ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, it) }
        val runTime = query("011F", 0x1F)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseRunTimeSec)
        val minMil = query("014D", 0x4D)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseMinutesWithMil)
        val minClear = query("014E", 0x4E)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseMinutesSinceClear)
        val distClear = query("0131", 0x31)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseDistanceSinceClearKm)
        val distMil = query("0121", 0x21)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseDistanceWithMilKm)
        val odo = query("01A6", 0xA6)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseOdometerKm)
        val ambient = query("0146", 0x46)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseAmbientTempC)
        val fuel = query("012F", 0x2F)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseFuelLevelPercent)
        val fuelTypeLabel = query("0151", 0x51)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseFuelTypeLabel)
        val ethanolPct = query("0152", 0x52)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseEthanolPercent)
        val hvSoc = query("015B", 0x5B)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseHybridBatteryPercent)
        val egt = query("0178", 0x78)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseEgtTempC)
            ?: dpfSnapshot?.egtBank1TempC
        val modVolt = query("0142", 0x42)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseControlModuleVoltageV)
        val rpm = query("010C", 0x0C)?.let { ObdPidRegistry.parseDouble(PidId.RPM, it) }
        val load = query("0104", 0x04)?.let { ObdPidRegistry.parseDouble(PidId.ENGINE_LOAD, it) }
        val stft = query("0106", 0x06)?.let { ObdPidRegistry.parseDouble(PidId.STFT_BANK1, it) }
        val ltft = query("0107", 0x07)?.let { ObdPidRegistry.parseDouble(PidId.LTFT_BANK1, it) }
        val baro = query("0133", 0x33)?.let(com.example.openobd.domain.oil.OilSensorParsers::parseBarometricKpa)

        if (dpfSnapshot != null && (dpfSnapshot.sootLoadPct != null || dpfSnapshot.computedAshLoadPct != null)) {
            libSources += "DPF Monitor"
        }
        val upperDtcs = activeDtcCodes.map { it.trim().uppercase(java.util.Locale.US) }.filter { it.isNotEmpty() }.distinct()
        if (upperDtcs.isNotEmpty()) libSources += "DTC Screen (${upperDtcs.size})"
        val critical = upperDtcs.filter { it in com.example.openobd.domain.oil.OilHealthEngine.CRITICAL_OIL_DTCS }
        val misfire = upperDtcs.filter { it in com.example.openobd.domain.oil.OilHealthEngine.MISFIRE_DTCS }
        val thermostat = upperDtcs.filter { it in com.example.openobd.domain.oil.OilHealthEngine.THERMOSTAT_DTCS }
        val dpfDtcs = upperDtcs.filter { it in com.example.openobd.domain.oil.OilHealthEngine.DPF_OIL_DTCS }
        val related = upperDtcs.filter {
            it in com.example.openobd.domain.oil.OilHealthEngine.RELATED_OIL_DTCS ||
                it in com.example.openobd.domain.oil.OilHealthEngine.CRITICAL_OIL_DTCS
        }

        val source = when {
            !isConnected -> "Offline / Manual"
            isSim -> "Simulator Sensors"
            else -> "Live ECU (${transport.device.name})"
        }
        return com.example.openobd.domain.oil.OilSensorProbeResult(
            oilTempC = oilTemp,
            oilTempSource = oilTempSource,
            coolantTempC = coolant,
            engineRunTimeSec = runTime,
            minutesSinceClear = minClear,
            minutesWithMil = minMil,
            distanceSinceClearKm = distClear,
            distanceWithMilKm = distMil,
            odometerKm = odo,
            ambientTempC = ambient,
            fuelLevelPercent = fuel,
            fuelTypeLabel = fuelTypeLabel,
            ethanolPercent = ethanolPct,
            hybridBatteryPercent = hvSoc,
            egtTempC = egt,
            controlModuleVoltageV = modVolt,
            rpm = rpm,
            engineLoadPercent = load,
            stftPercent = stft,
            ltftPercent = ltft,
            barometricKpa = baro,
            dpfSootLoadPct = dpfSnapshot?.sootLoadPct,
            dpfAshLoadPct = dpfSnapshot?.computedAshLoadPct,
            dpfRegenActive = dpfSnapshot?.regenActive ?: false,
            dpfDiffPressureKpa = dpfSnapshot?.diffPressureKpa,
            activeOilDtcs = related,
            criticalOilDtcs = critical,
            misfireDtcs = misfire,
            thermostatDtcs = thermostat,
            dpfDtcs = dpfDtcs,
            sourceLabel = source,
            libSources = libSources.distinct(),
            readTimestampMs = System.currentTimeMillis(),
        )
    }
}
