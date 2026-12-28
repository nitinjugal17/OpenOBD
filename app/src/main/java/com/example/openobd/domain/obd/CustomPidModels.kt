package com.example.openobd.domain.obd

import com.example.openobd.domain.caruspex.TorqueExpressionEvaluator
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
data class CustomPidDefinition(
    val id: Long = 0L,
    val name: String,
    val shortName: String = "",
    val manufacturer: String = "Generic",
    val commandHex: String,
    val headerHex: String = "",
    val expectedResponseHeader: String = "",
    val equation: String,
    val unit: String = "",
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val pollingIntervalMs: Long = 1_000L,
    val enabled: Boolean = true,
    val notes: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    val displayShort: String
        get() = shortName.trim().ifBlank {
            name.trim().split(Regex("\\s+")).take(3).joinToString("") { it.take(1) }.uppercase(Locale.US)
        }.ifBlank { "PID" }

    val normalizedCommand: String
        get() = CustomPidProtocolParser.normalizeHex(commandHex)

    val normalizedHeader: String
        get() = CustomPidProtocolParser.normalizeHex(headerHex)

    val resolvedResponseHeader: String
        get() = CustomPidProtocolParser.normalizeHex(expectedResponseHeader)
            .ifBlank { CustomPidProtocolParser.computeExpectedResponseHeader(commandHex).orEmpty() }

    val isWriteService: Boolean
        get() = CustomPidProtocolParser.isWriteCommand(commandHex)
}

data class CustomPidReading(
    val pidId: Long,
    val rawResponse: String,
    val extractedBytesHex: String,
    val value: Double?,
    val formattedValue: String,
    val errorMessage: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    val history: List<Double> = emptyList(),
)

data class CustomPidPreset(
    val name: String,
    val shortName: String,
    val manufacturer: String,
    val commandHex: String,
    val headerHex: String,
    val equation: String,
    val unit: String,
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val sampleBytesHex: String = "",
    val notes: String = "",
    val simulatorReady: Boolean = false,
) {
    fun toDefinition(): CustomPidDefinition = CustomPidDefinition(
        name = name,
        shortName = shortName,
        manufacturer = manufacturer,
        commandHex = commandHex,
        headerHex = headerHex,
        equation = equation,
        unit = unit,
        minValue = minValue,
        maxValue = maxValue,
        pollingIntervalMs = 1_000L,
        enabled = true,
        notes = notes,
    )
}

object CustomPidProtocolParser {

    private val HEX_CLEAN_REGEX = Regex("[^0-9A-F]")
    private val FRAME_INDEX_REGEX = Regex("""(?m)^\s*[0-9A-F]+:\s*""")
    private val WRITE_OR_SENSITIVE_SERVICES = setOf(
        "04", "08", "10", "11", "14", "27", "28", "2E", "2F", "31", "34", "35", "36", "37", "3D", "85",
    )

    fun normalizeHex(raw: String): String {
        return raw.trim()
            .replace(Regex("0[xX]"), "")
            .uppercase(Locale.US)
            .replace(HEX_CLEAN_REGEX, "")
    }

    fun formatSpacedHex(compactHex: String): String {
        val clean = normalizeHex(compactHex)
        return clean.chunked(2).joinToString(" ")
    }

    fun isWriteCommand(commandHex: String): Boolean {
        val cmd = normalizeHex(commandHex)
        if (cmd.length < 2) return false
        return cmd.substring(0, 2) in WRITE_OR_SENSITIVE_SERVICES
    }

    /**
     * Standard ISO 15765 / SAE J1979 / UDS positive response header rule:
     * response service = request service + 0x40, followed by the PID/DID bytes.
     * Example: `221234` -> `621234`, `2182` -> `6182`, `010C` -> `410C`.
     */
    fun computeExpectedResponseHeader(commandHex: String): String? {
        val cmd = normalizeHex(commandHex)
        if (cmd.length < 2 || cmd.length % 2 != 0) return null
        val service = cmd.substring(0, 2).toIntOrNull(16) ?: return null
        if (service !in 0x01..0x3F) return null
        val positiveService = service + 0x40
        val pidPart = cmd.substring(2)
        return String.format(Locale.US, "%02X%s", positiveService, pidPart)
    }

    fun validate(def: CustomPidDefinition): List<String> {
        val errors = mutableListOf<String>()
        if (def.name.trim().isEmpty()) {
            errors.add("Enter a descriptive PID name.")
        }
        val cmd = normalizeHex(def.commandHex)
        if (cmd.isEmpty()) {
            errors.add("Enter a hex OBD/UDS command (e.g. 221234 or 2182).")
        } else if (cmd.length < 2 || cmd.length > 16 || cmd.length % 2 != 0) {
            errors.add("Command hex must be an even length between 2 and 16 hex chars (e.g. 221234).")
        }
        val hdr = normalizeHex(def.headerHex)
        if (hdr.isNotEmpty() && hdr.length != 3 && hdr.length != 8) {
            errors.add("CAN TX header must be 3 hex chars (11-bit, e.g. 7E0) or 8 hex chars (29-bit).")
        }
        val respHdr = normalizeHex(def.expectedResponseHeader)
        if (respHdr.isNotEmpty() && (respHdr.length < 2 || respHdr.length % 2 != 0)) {
            errors.add("Expected response header must be even-length hex (e.g. 621234).")
        }
        if (def.equation.trim().isEmpty()) {
            errors.add("Enter a decoding formula (e.g. (A*256+B)/100 or A-40).")
        } else {
            val probe = TorqueExpressionEvaluator.evaluate(def.equation, ByteArray(8) { 0x10 })
            if (probe.isFailure) {
                errors.add("Formula error: ${probe.exceptionOrNull()?.message ?: "invalid syntax"}")
            }
        }
        if (def.minValue != null && def.maxValue != null && def.minValue >= def.maxValue) {
            errors.add("Min value must be less than Max value.")
        }
        return errors
    }

    fun parseSampleBytes(sampleHex: String): ByteArray {
        val clean = normalizeHex(sampleHex)
        if (clean.length < 2) return ByteArray(0)
        val count = clean.length / 2
        return ByteArray(count) { idx ->
            (clean.substring(idx * 2, idx * 2 + 2).toIntOrNull(16) ?: 0).toByte()
        }
    }

    fun evaluateTestSample(
        equation: String,
        sampleBytesHex: String,
        unit: String,
    ): Result<Pair<Double, String>> {
        val bytes = parseSampleBytes(sampleBytesHex)
        return TorqueExpressionEvaluator.evaluate(equation, bytes).map { value ->
            value to TorqueExpressionEvaluator.formatValue(value, unit)
        }
    }

    fun describeUdsNrc(rawResponse: String, commandHex: String): String? {
        val cmd = normalizeHex(commandHex)
        if (cmd.length < 2) return null
        val svc = cmd.substring(0, 2)
        val sanitized = ObdPidRegistry.sanitizeResponse(rawResponse)
        val compact = sanitized.replace(HEX_CLEAN_REGEX, "")
        val match = Regex("7F$svc([0-9A-F]{2})").find(compact) ?: return null
        val nrc = match.groupValues[1]
        val desc = when (nrc) {
            "10" -> "General reject"
            "11" -> "Service not supported"
            "12" -> "Sub-function not supported"
            "13" -> "Incorrect message length/format"
            "14" -> "Response too long"
            "22" -> "Conditions not correct"
            "24" -> "Request sequence error"
            "31" -> "Request out of range (PID/DID unsupported on this ECU)"
            "33" -> "Security access denied"
            "35" -> "Invalid key"
            "72" -> "General programming failure"
            "78" -> "Response pending"
            "7E" -> "Sub-function not supported in active session"
            "7F" -> "Service not supported in active session"
            else -> "Negative ECU response"
        }
        return "NRC 0x$nrc: $desc"
    }

    /**
     * Extracts payload bytes following the expected positive response header from single-frame,
     * CAN-headered, echoed, or ISO-TP multi-frame ELM327 responses.
     */
    fun extractPayloadBytes(
        rawResponse: String,
        commandHex: String,
        explicitResponseHeader: String = "",
    ): ByteArray? {
        val upperRaw = rawResponse.trim().uppercase(Locale.US)
        if (upperRaw.isEmpty() ||
            upperRaw == "TIMEOUT" ||
            upperRaw == "DISCONNECTED" ||
            upperRaw.contains("NO DATA") ||
            upperRaw.contains("UNABLE TO CONNECT") ||
            upperRaw.contains("CAN ERROR") ||
            upperRaw.contains("BUS ERROR")
        ) {
            return null
        }
        val expectedHeader = normalizeHex(explicitResponseHeader)
            .ifBlank { computeExpectedResponseHeader(commandHex).orEmpty() }
        if (expectedHeader.isEmpty()) return null

        // Handle ISO-TP multi-frame line prefixes (`0: 62 12 34 ...`, `1: ...`)
        val sanitized = ObdPidRegistry.sanitizeResponse(
            FRAME_INDEX_REGEX.replace(upperRaw, "")
        )
        if (sanitized.isBlank()) return null

        val cmdNorm = normalizeHex(commandHex)
        val cmdSvc = if (cmdNorm.length >= 2) cmdNorm.substring(0, 2) else ""
        val nrcRegex = if (cmdSvc.isNotEmpty()) Regex("7F$cmdSvc([0-9A-F]{2})") else null

        val rawHexLines = sanitized.split(Regex("[\r\n]+"))
            .map { it.replace(HEX_CLEAN_REGEX, "") }
            .filter { it.isNotEmpty() && !Regex("^[0-9A-F]{3}$").matches(it) }
        if (rawHexLines.isEmpty()) return null

        val positiveLines = rawHexLines.filterNot { line ->
            nrcRegex != null && nrcRegex.containsMatchIn(line) && !line.contains(expectedHeader)
        }
        if (positiveLines.isEmpty()) return null

        val orderedLines = positiveLines.sortedBy { line ->
            when {
                line.startsWith("7E8") || line.startsWith("18DAF110") -> 0
                line.startsWith(expectedHeader) -> 1
                else -> 2
            }
        }

        // Stitch subsequent continuation lines for multi-frame ISO-TP replies when no separate CAN headers split ECUs.
        val candidates = if (orderedLines.size > 1 && orderedLines.any { it.contains(expectedHeader) }) {
            val hasMultiEcuHeaders = orderedLines.count { it.startsWith("7") || it.startsWith("18DA") } > 1
            if (hasMultiEcuHeaders) orderedLines else listOf(orderedLines.joinToString("")) + orderedLines
        } else {
            orderedLines
        }

        for (hexOnly in candidates) {
            if (hexOnly.length < expectedHeader.length) continue
            var searchFrom = 0
            while (searchFrom <= hexOnly.length - expectedHeader.length) {
                val idx = hexOnly.indexOf(expectedHeader, searchFrom)
                if (idx < 0) break
                val aligned = isValidHeaderIndex(hexOnly, idx)
                if (aligned) {
                    val tail = hexOnly.substring(idx + expectedHeader.length)
                    if (tail.length >= 2) {
                        val byteCount = tail.length / 2
                        return ByteArray(byteCount) { b ->
                            (tail.substring(b * 2, b * 2 + 2).toIntOrNull(16) ?: 0).toByte()
                        }
                    }
                    searchFrom = idx + expectedHeader.length
                } else {
                    searchFrom = idx + 1
                }
            }
        }
        return null
    }

    private fun isValidHeaderIndex(hexOnly: String, idx: Int): Boolean {
        if (idx == 0 || idx % 2 == 0) return true
        // 11-bit CAN header (3 chars e.g. 7E8/7E9/7C8) + PCI length (2 chars) -> offset 5 (odd)
        if (idx >= 5) {
            val canPrefix = hexOnly.substring(idx - 5, idx - 2)
            if (canPrefix.length == 3 && canPrefix.startsWith("7")) return true
        }
        // 11-bit CAN header without PCI byte -> offset 3 (odd)
        if (idx >= 3) {
            val shortPrefix = hexOnly.substring(idx - 3, idx)
            if (shortPrefix.length == 3 && shortPrefix.startsWith("7")) return true
        }
        return false
    }

    fun decodeResponse(
        def: CustomPidDefinition,
        rawResponse: String,
        previousHistory: List<Double> = emptyList(),
        timestampMs: Long = System.currentTimeMillis(),
    ): CustomPidReading {
        val upper = rawResponse.trim().uppercase(Locale.US)
        if (upper == "DISCONNECTED") {
            return CustomPidReading(
                pidId = def.id,
                rawResponse = rawResponse,
                extractedBytesHex = "",
                value = null,
                formattedValue = "--",
                errorMessage = "Adapter disconnected",
                timestampMs = timestampMs,
                history = previousHistory,
            )
        }
        if (upper == "TIMEOUT" || upper.isEmpty()) {
            return CustomPidReading(
                pidId = def.id,
                rawResponse = rawResponse.ifBlank { "TIMEOUT" },
                extractedBytesHex = "",
                value = null,
                formattedValue = "--",
                errorMessage = "No reply (timeout)",
                timestampMs = timestampMs,
                history = previousHistory,
            )
        }
        if (upper.contains("NO DATA")) {
            return CustomPidReading(
                pidId = def.id,
                rawResponse = rawResponse,
                extractedBytesHex = "",
                value = null,
                formattedValue = "--",
                errorMessage = "ECU returned NO DATA",
                timestampMs = timestampMs,
                history = previousHistory,
            )
        }

        val payload = extractPayloadBytes(rawResponse, def.commandHex, def.expectedResponseHeader)
            ?: return CustomPidReading(
                pidId = def.id,
                rawResponse = rawResponse,
                extractedBytesHex = "",
                value = null,
                formattedValue = "--",
                errorMessage = describeUdsNrc(upper, def.commandHex)
                    ?: "Header ${def.resolvedResponseHeader} not found in reply",
                timestampMs = timestampMs,
                history = previousHistory,
            )

        val bytesHex = payload.joinToString(" ") { String.format(Locale.US, "%02X", it.toInt() and 0xFF) }
        val eval = TorqueExpressionEvaluator.evaluate(def.equation, payload)
        return eval.fold(
            onSuccess = { v ->
                CustomPidReading(
                    pidId = def.id,
                    rawResponse = rawResponse,
                    extractedBytesHex = bytesHex,
                    value = v,
                    formattedValue = TorqueExpressionEvaluator.formatValue(v, def.unit),
                    errorMessage = null,
                    timestampMs = timestampMs,
                    history = (previousHistory + v).takeLast(24),
                )
            },
            onFailure = { err ->
                CustomPidReading(
                    pidId = def.id,
                    rawResponse = rawResponse,
                    extractedBytesHex = bytesHex,
                    value = null,
                    formattedValue = "--",
                    errorMessage = "Formula error: ${err.message ?: "invalid"}",
                    timestampMs = timestampMs,
                    history = previousHistory,
                )
            },
        )
    }
}

object CustomPidPresets {
    val ALL: List<CustomPidPreset> = listOf(
        CustomPidPreset(
            name = "ECM Enhanced Pressure Ref",
            shortName = "ECM",
            manufacturer = "Generic / Sim",
            commandHex = "221234",
            headerHex = "7E0",
            equation = "(A*256+B)/100",
            unit = "bar",
            minValue = 0.0,
            maxValue = 40.0,
            sampleBytesHex = "0A 4F",
            notes = "Matches OpenOBD Virtual Simulator ECM DID 0x1234 (26.39 bar).",
            simulatorReady = true,
        ),
        CustomPidPreset(
            name = "TCM Fluid Temperature",
            shortName = "TFT",
            manufacturer = "Generic / Sim",
            commandHex = "222101",
            headerHex = "7E1",
            equation = "(A*256+B)/10",
            unit = "°C",
            minValue = -20.0,
            maxValue = 140.0,
            sampleBytesHex = "01 5A",
            notes = "Matches OpenOBD Virtual Simulator TCM DID 0x2101 (34.6 °C).",
            simulatorReady = true,
        ),
        CustomPidPreset(
            name = "ABS Wheel Ref Counter",
            shortName = "ABS",
            manufacturer = "Generic / Sim",
            commandHex = "223001",
            headerHex = "7E2",
            equation = "INT16(A,B)",
            unit = "cnt",
            minValue = 0.0,
            maxValue = 100.0,
            sampleBytesHex = "00 0F",
            notes = "Matches OpenOBD Virtual Simulator ABS DID 0x3001.",
            simulatorReady = true,
        ),
        CustomPidPreset(
            name = "BCM Door Lock State",
            shortName = "LOCK",
            manufacturer = "Generic / Sim",
            commandHex = "22F010",
            headerHex = "7C0",
            equation = "A",
            unit = "",
            minValue = 0.0,
            maxValue = 1.0,
            sampleBytesHex = "01",
            notes = "0 = Unlocked, 1 = Locked. Works on Virtual Simulator BCM 7C0.",
            simulatorReady = true,
        ),
        CustomPidPreset(
            name = "DPF Soot Mass Load",
            shortName = "SOOT",
            manufacturer = "Diesel / Sim",
            commandHex = "222014",
            headerHex = "7E0",
            equation = "A*100/255",
            unit = "%",
            minValue = 0.0,
            maxValue = 100.0,
            sampleBytesHex = "C7",
            notes = "Works in Diesel DPF High Soot Simulator scenario.",
            simulatorReady = true,
        ),
        CustomPidPreset(
            name = "Toyota / Lexus ATF Pan Temp",
            shortName = "ATF",
            manufacturer = "Toyota",
            commandHex = "2182",
            headerHex = "7E1",
            equation = "((A*256+B)/100)-40",
            unit = "°C",
            minValue = -20.0,
            maxValue = 140.0,
            sampleBytesHex = "27 10",
            notes = "Common Mode 21 PID on Toyota/Lexus CAN transmissions (verify per model).",
        ),
        CustomPidPreset(
            name = "Ford / Mazda Trans Fluid Temp",
            shortName = "TFT",
            manufacturer = "Ford",
            commandHex = "221E1C",
            headerHex = "7E1",
            equation = "((A*256+B)/16)-40",
            unit = "°C",
            minValue = -20.0,
            maxValue = 150.0,
            sampleBytesHex = "07 D0",
            notes = "Common Ford 6R80/10R80 & Mazda Skyactiv DID (verify per model).",
        ),
        CustomPidPreset(
            name = "GM Transmission Fluid Temp",
            shortName = "TFT",
            manufacturer = "GM",
            commandHex = "221940",
            headerHex = "7E0",
            equation = "A-40",
            unit = "°C",
            minValue = -40.0,
            maxValue = 160.0,
            sampleBytesHex = "78",
            notes = "Common GM enhanced transmission fluid temperature DID.",
        ),
        CustomPidPreset(
            name = "VAG Engine Oil Temperature",
            shortName = "OIL",
            manufacturer = "VW / Audi",
            commandHex = "221156",
            headerHex = "7E0",
            equation = "((A*256+B)/10)-273.15",
            unit = "°C",
            minValue = -20.0,
            maxValue = 150.0,
            sampleBytesHex = "0E 74",
            notes = "Common UDS oil temp DID on MQB/MLB VW & Audi engines.",
        ),
        CustomPidPreset(
            name = "BMW 12V Battery SoC",
            shortName = "SOC",
            manufacturer = "BMW",
            commandHex = "224029",
            headerHex = "7E0",
            equation = "(A*256+B)/100",
            unit = "%",
            minValue = 0.0,
            maxValue = 100.0,
            sampleBytesHex = "1F 40",
            notes = "Common BMW DME IBS state-of-charge DID (verify per chassis).",
        ),
        CustomPidPreset(
            name = "Honda Engine Oil Temp Est.",
            shortName = "OIL",
            manufacturer = "Honda",
            commandHex = "22F446",
            headerHex = "7E0",
            equation = "A-40",
            unit = "°C",
            minValue = -40.0,
            maxValue = 150.0,
            sampleBytesHex = "7D",
            notes = "Sample UDS read-only temperature DID format for Honda/Acura ECM.",
        ),
    )
}

object CustomPidJsonCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun encode(pids: List<CustomPidDefinition>): String {
        val portable = pids.map { it.copy(id = 0L) }
        return json.encodeToString(portable)
    }

    fun decode(raw: String): Result<List<CustomPidDefinition>> = runCatching {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "JSON input is empty." }
        val decoded = json.decodeFromString<List<CustomPidDefinition>>(trimmed)
        require(decoded.isNotEmpty()) { "No custom PIDs found in JSON." }
        decoded.map { it.copy(id = 0L) }
    }
}
