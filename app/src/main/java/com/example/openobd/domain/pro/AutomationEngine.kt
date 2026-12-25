package com.example.openobd.domain.pro

import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PluginStep(
    val title: String,
    val command: String,
    val expectedSubstring: String = "",
    val note: String = "",
)

@Serializable
data class DiagnosticPlugin(
    val id: String,
    val name: String,
    val vehicleScope: String,
    val description: String,
    val author: String = "OpenOBD Built-in",
    val version: String = "1.0",
    val steps: List<PluginStep>,
) {
    fun toJson(): String = AutomationEngine.jsonCodec.encodeToString(this)
}

data class PluginStepResult(
    val step: PluginStep,
    val response: String,
    val passed: Boolean,
    val elapsedMs: Long,
)

data class PluginExecutionReport(
    val plugin: DiagnosticPlugin,
    val results: List<PluginStepResult>,
    val completedAtMs: Long = System.currentTimeMillis(),
) {
    val passedCount: Int get() = results.count { it.passed }
    val allPassed: Boolean get() = results.isNotEmpty() && results.all { it.passed }
}

data class PyCliLogLine(
    val text: String,
    val isError: Boolean = false,
    val isInput: Boolean = false,
    val isOutput: Boolean = false,
)

interface ObdScriptBridge {
    suspend fun sendCommand(hexOrAt: String): String
    suspend fun readDtcsSummary(): String
    suspend fun clearDtcsGuarded(): String
    suspend fun readEcuInfoSummary(): String
}

object AutomationEngine {

    internal val jsonCodec = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    val builtInPlugins: List<DiagnosticPlugin> = listOf(
        DiagnosticPlugin(
            id = "bs6_dpf_audit",
            name = "BS6 Diesel DPF Audit",
            vehicleScope = "Tata / Mahindra / Hyundai / VAG / BMW CRDi",
            description = "Checks compression-ignition fuel flag, DPF differential pressure, inlet/outlet temps, soot load & ash counter.",
            steps = listOf(
                PluginStep("Check Fuel Type (0151)", "0151", "4151", "Verify Diesel (0x04)"),
                PluginStep("DPF Diff Pressure (017A)", "017A", "417A", "Confirm pressure sensor active"),
                PluginStep("DPF Inlet/Outlet Temps (017C)", "017C", "417C", "Check sensor plausibility"),
                PluginStep("Select ECM Header", "ATSH7E0", "OK", "Target primary engine ECU"),
                PluginStep("Read Soot Load DID", "222014", "622014", "Read actual soot percentage"),
                PluginStep("Read Oil Ash & Distance", "222015", "622015", "Check ash headroom"),
                PluginStep("Restore Broadcast Header", "ATSH7DF", "OK", "Leave bus clean"),
            ),
        ),
        DiagnosticPlugin(
            id = "battery_charging_audit",
            name = "Battery & Charging Check",
            vehicleScope = "All OBD-II Vehicles (12 V)",
            description = "Reads adapter bus voltage, control module PID 0142, readiness monitors, and stored power DTCs.",
            steps = listOf(
                PluginStep("Adapter Voltage (ATRV)", "ATRV", "V", "Resting ≥ 12.2 V, Charging 13.8–14.6 V"),
                PluginStep("Module Voltage (0142)", "0142", "4142", "Compare against ATRV"),
                PluginStep("MIL & Readiness (0101)", "0101", "4101", "Check emissions readiness"),
                PluginStep("Stored Powertrain DTCs", "03", "43", "Look for P0562/P0563"),
            ),
        ),
        DiagnosticPlugin(
            id = "fuel_trim_air_audit",
            name = "Fuel Trim & Airflow Audit",
            vehicleScope = "Petrol / Turbo / Flex-Fuel",
            description = "Captures RPM, coolant temp, STFT/LTFT trims, MAP, and MAF to spot vacuum leaks or weak sensors.",
            steps = listOf(
                PluginStep("Engine RPM (010C)", "010C", "410C", "Confirm idle or load RPM"),
                PluginStep("Coolant Temp (0105)", "0105", "4105", "Verify warmed up ≥ 80 °C"),
                PluginStep("Short-Term Fuel Trim", "0106", "4106", "Target ±5%"),
                PluginStep("Long-Term Fuel Trim", "0107", "4107", "Target ±8%"),
                PluginStep("MAP Sensor (010B)", "010B", "410B", "Idle ~25–40 kPa NA"),
                PluginStep("MAF Sensor (0110)", "0110", "4110", "Check plausibility vs displacement"),
            ),
        ),
    )

    fun parsePluginJson(rawJson: String): Result<DiagnosticPlugin> =
        runCatching { jsonCodec.decodeFromString<DiagnosticPlugin>(rawJson) }

    suspend fun runPlugin(
        plugin: DiagnosticPlugin,
        bridge: ObdScriptBridge,
        onStep: (PluginStepResult) -> Unit = {},
    ): PluginExecutionReport {
        val results = mutableListOf<PluginStepResult>()
        for (step in plugin.steps) {
            val t0 = System.currentTimeMillis()
            val resp = try {
                bridge.sendCommand(step.command)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                "ERR: ${e.message}"
            }
            val elapsed = System.currentTimeMillis() - t0
            val compactResp = resp.uppercase(java.util.Locale.US).replace(" ", "")
            val expected = step.expectedSubstring.uppercase(java.util.Locale.US).replace(" ", "")
            val hasHardErr = compactResp.contains("ERROR") || compactResp.contains("NODATA") ||
                compactResp.contains("UNABLE") || compactResp.contains("ERR:")
            val passed = !hasHardErr && (expected.isEmpty() || compactResp.contains(expected))
            val result = PluginStepResult(step, resp.trim().ifBlank { "(empty)" }, passed, elapsed)
            results.add(result)
            onStep(result)
        }
        return PluginExecutionReport(plugin, results)
    }

    /**
     * Lightweight, extensible on-device Python-syntax CLI runner.
     * Supports variables, print(), basic for-in-range loops, obd.send/read_pid/read_dtc/clear_dtc/
     * ecu_info/can_filter/sleep commands, comments (#), and help().
     */
    suspend fun executePyScript(
        script: String,
        bridge: ObdScriptBridge,
        initialVars: Map<String, String> = emptyMap(),
    ): List<PyCliLogLine> {
        val logs = mutableListOf<PyCliLogLine>()
        val vars = initialVars.toMutableMap()
        val rawLines = script.lines()

        var i = 0
        while (i < rawLines.size) {
            val line = rawLines[i]
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                i++
                continue
            }
            // Simple `for var in range(N):` loop supporting indented body
            val forMatch = Regex("""^for\s+(\w+)\s+in\s+range\((\d+)\)\s*:$""").matchEntire(trimmed)
            if (forMatch != null) {
                val loopVar = forMatch.groupValues[1]
                val count = forMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 12) ?: 0
                val body = mutableListOf<String>()
                var j = i + 1
                while (j < rawLines.size && (rawLines[j].startsWith(" ") || rawLines[j].startsWith("\t"))) {
                    body.add(rawLines[j].trim())
                    j++
                }
                for (idx in 0 until count) {
                    vars[loopVar] = idx.toString()
                    for (bodyLine in body) {
                        if (bodyLine.isNotBlank() && !bodyLine.startsWith("#")) {
                            evalSingleStatement(bodyLine, vars, bridge, logs)
                        }
                    }
                }
                i = j
                continue
            }
            evalSingleStatement(trimmed, vars, bridge, logs)
            i++
        }
        return logs
    }

    private suspend fun evalSingleStatement(
        stmt: String,
        vars: MutableMap<String, String>,
        bridge: ObdScriptBridge,
        logs: MutableList<PyCliLogLine>,
    ) {
        if (stmt == "help()" || stmt == "help") {
            logs.add(
                PyCliLogLine(
                    text = "OpenOBD PyCLI Commands:\n" +
                        "  obd.send(\"010C\")      Send raw OBD/AT/UDS hex\n" +
                        "  obd.read_pid(\"0105\")  Shortcut Mode 01 read\n" +
                        "  obd.read_dtc()         Read stored/pending DTCs\n" +
                        "  obd.clear_dtc()        Clear DTCs (respects lock)\n" +
                        "  obd.ecu_info()         Summarize VIN / ECU\n" +
                        "  obd.can_filter(\"7E8\") Set CAN receive filter (ATCRA)\n" +
                        "  obd.sleep(250)         Pause execution (ms)\n" +
                        "  x = obd.send(\"010C\")  Assign result to variable\n" +
                        "  print(x)               Print variable or text\n" +
                        "  for i in range(3):     Repeat indented block",
                    isOutput = true,
                )
            )
            return
        }

        // Variable assignment: name = expr
        val assignMatch = Regex("""^([A-Za-z_]\w*)\s*=\s*(.+)$""").matchEntire(stmt)
        if (assignMatch != null && !stmt.startsWith("obd.") && !stmt.startsWith("print(")) {
            val varName = assignMatch.groupValues[1]
            val rhs = assignMatch.groupValues[2].trim()
            val value = evalExpr(rhs, vars, bridge)
            vars[varName] = value
            return
        }

        // print(expr)
        val printMatch = Regex("""^print\((.*)\)$""").matchEntire(stmt)
        if (printMatch != null) {
            val inner = printMatch.groupValues[1].trim()
            val out = if (inner.contains(",")) {
                val pieces = mutableListOf<String>()
                for (arg in splitTopLevelArgs(inner)) {
                    pieces.add(evalExprBlockingFree(arg.trim(), vars, bridge))
                }
                pieces.joinToString(" ")
            } else {
                evalExpr(inner, vars, bridge)
            }
            logs.add(PyCliLogLine(text = out, isOutput = true))
            return
        }

        // Direct obd.* call
        if (stmt.startsWith("obd.")) {
            val res = evalExpr(stmt, vars, bridge)
            if (res.isNotEmpty()) logs.add(PyCliLogLine(text = res, isOutput = true))
            return
        }

        logs.add(PyCliLogLine(text = "SyntaxError: unsupported statement '$stmt' (type help() for API)", isError = true))
    }

    private suspend fun evalExpr(expr: String, vars: Map<String, String>, bridge: ObdScriptBridge): String {
        val clean = expr.trim()
        // String literal
        if ((clean.startsWith("\"") && clean.endsWith("\"")) || (clean.startsWith("'") && clean.endsWith("'"))) {
            return clean.substring(1, clean.length - 1)
        }
        // Known variable
        if (vars.containsKey(clean)) return vars[clean].orEmpty()

        // obd.send("...")
        Regex("""^obd\.send\((.+)\)$""").matchEntire(clean)?.let { m ->
            val arg = evalExpr(m.groupValues[1], vars, bridge)
            return bridge.sendCommand(arg)
        }
        Regex("""^obd\.read_pid\((.+)\)$""").matchEntire(clean)?.let { m ->
            val arg = evalExpr(m.groupValues[1], vars, bridge)
            val pid = if (arg.startsWith("01")) arg else "01$arg"
            return bridge.sendCommand(pid)
        }
        if (clean == "obd.read_dtc()") return bridge.readDtcsSummary()
        if (clean == "obd.clear_dtc()") return bridge.clearDtcsGuarded()
        if (clean == "obd.ecu_info()") return bridge.readEcuInfoSummary()
        Regex("""^obd\.can_filter\((.+)\)$""").matchEntire(clean)?.let { m ->
            val id = evalExpr(m.groupValues[1], vars, bridge).uppercase()
            return bridge.sendCommand("ATCRA$id")
        }
        Regex("""^obd\.sleep\((\d+)\)$""").matchEntire(clean)?.let { m ->
            val ms = m.groupValues[1].toLongOrNull()?.coerceIn(0L, 5000L) ?: 0L
            delay(ms)
            return ""
        }
        return clean
    }

    private suspend fun evalExprBlockingFree(expr: String, vars: Map<String, String>, bridge: ObdScriptBridge): String =
        evalExpr(expr, vars, bridge)

    private fun splitTopLevelArgs(argStr: String): List<String> {
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        var inQuote: Char? = null
        for (ch in argStr) {
            when {
                inQuote != null -> {
                    current.append(ch)
                    if (ch == inQuote) inQuote = null
                }
                ch == '"' || ch == '\'' -> {
                    inQuote = ch
                    current.append(ch)
                }
                ch == ',' -> {
                    parts.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) parts.add(current.toString())
        return parts
    }
}
