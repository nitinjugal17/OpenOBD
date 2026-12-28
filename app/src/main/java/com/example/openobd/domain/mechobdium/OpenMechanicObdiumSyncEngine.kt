package com.example.openobd.domain.mechobdium

import com.example.openobd.domain.obd.CustomPidDefinition
import java.util.Locale

/**
 * Stateless synchronization bridge merging `open-mechanic` (`MIT`) and `obdium` (`GPL-3.0`)
 * data cleanly with OpenOBD AI's existing DTC, Custom PID, Mode-01 sensor, and replay modules.
 */
object OpenMechanicObdiumSyncEngine {

    /**
     * Merges Open-Mechanic (`522` curated severity+category codes) and OBDium (`4,655` codes)
     * into a single lookup map keyed by normalized uppercase code.
     */
    fun buildUnifiedDtcMap(
        openMechanicList: List<OpenMechanicDtc>,
        obdiumList: List<ObdiumDtc>,
    ): Map<String, SyncedMechObdiumDtc> {
        val omByCode = openMechanicList.associateBy { it.code.trim().uppercase(Locale.US) }
        val obByCode = obdiumList.associateBy { it.code.trim().uppercase(Locale.US) }
        val allCodes = (omByCode.keys + obByCode.keys).sorted()
        val result = LinkedHashMap<String, SyncedMechObdiumDtc>(allCodes.size)
        for (code in allCodes) {
            val om = omByCode[code]
            val ob = obByCode[code]
            val explain = ObdiumOfflineExplainer.explainCodeStructure(code)
            val title = when {
                om != null && ob != null -> if (om.description.length >= ob.description.length * 0.7) om.description else ob.description
                om != null -> om.description
                ob != null -> ob.description
                else -> "Fault code $code"
            }
            val severity = om?.severity?.lowercase(Locale.US) ?: inferSeverityFromCode(code, title)
            val category = om?.category?.lowercase(Locale.US) ?: inferCategoryFromExplanation(explain)
            val sources = buildList {
                if (om != null) add("Open-Mechanic")
                if (ob != null) add("OBDium")
            }
            result[code] = SyncedMechObdiumDtc(
                code = code,
                title = title,
                severity = severity,
                category = category,
                openMechanic = om,
                obdiumDescription = ob?.description,
                offlineExplanation = explain,
                sources = sources,
            )
        }
        return result
    }

    /**
     * Converts an OBDium `GME` Mode-22 PID into OpenOBD AI's native [CustomPidDefinition]
     * (evaluated via the existing `TorqueExpressionEvaluator`).
     */
    fun toCustomPidDefinition(pid: ObdiumModelPid): CustomPidDefinition {
        val cleanCmd = pid.pid.trim().uppercase(Locale.US)
        val shortTag = pid.description
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(3)
            .joinToString("") { it.take(1) }
            .uppercase(Locale.US)
            .ifBlank { cleanCmd.takeLast(4) }
        return CustomPidDefinition(
            name = pid.description,
            shortName = shortTag,
            manufacturer = "GM (${pid.model})",
            commandHex = cleanCmd,
            headerHex = "7E0",
            equation = pid.equation,
            unit = pid.unit,
            notes = "Imported offline from provrb/obdium model-pids.sqlite (GPL-3.0).",
        )
    }

    /** Merges OBDium Mode-22 PIDs into an existing Custom PID list without creating duplicates. */
    fun mergeCustomPids(
        existing: List<CustomPidDefinition>,
        toAdd: List<ObdiumModelPid>,
    ): Pair<List<CustomPidDefinition>, Int> {
        val seen = existing.map { it.normalizedCommand }.toMutableSet()
        var added = 0
        val merged = existing.toMutableList()
        var nextId = (existing.maxOfOrNull { it.id } ?: 0L) + 1L
        for (pid in toAdd) {
            val norm = pid.pid.trim().uppercase(Locale.US)
            if (norm.isNotEmpty() && seen.add(norm)) {
                merged.add(toCustomPidDefinition(pid).copy(id = nextId++))
                added++
            }
        }
        return merged to added
    }

    /** Normalizes a hex request (`"01 0C"` -> `"010C"`) for replay fixture lookup. */
    fun normalizeRequestHex(raw: String): String =
        raw.trim().uppercase(Locale.US).replace(Regex("\\s+"), "")

    /** Finds a matching recorded fixture response in `requests.json` (labeled `REPLAY`). */
    fun findReplayResponse(entries: List<ObdiumReplayEntry>, requestHex: String): ObdiumReplayEntry? {
        val norm = normalizeRequestHex(requestHex)
        if (norm.isEmpty()) return null
        return entries.firstOrNull { normalizeRequestHex(it.request) == norm }
    }

    private fun inferSeverityFromCode(code: String, desc: String): String {
        val low = desc.lowercase(Locale.US)
        return when {
            "airbag" in low || "deployment" in low || "brake pressure" in low || "steering" in low ||
                "misfire" in low || "fuel rail" in low && "low" in low || "overtemp" in low || "overheat" in low -> "critical"
            code.startsWith("U") || code.startsWith("C") -> "warning"
            "sensor" in low || "circuit" in low || "heater" in low -> "warning"
            else -> "info"
        }
    }

    private fun inferCategoryFromExplanation(exp: ObdiumOfflineExplanation?): String = when {
        exp == null -> "general"
        exp.system == "Network" -> "network"
        exp.system == "Chassis" -> "chassis"
        exp.system == "Body" -> "body"
        exp.area?.contains("transmission") == true -> "transmission"
        exp.area?.contains("ignition") == true -> "ignition"
        exp.area?.contains("fuel") == true -> "fuel"
        exp.area?.contains("emission") == true -> "emissions"
        else -> "engine"
    }
}
