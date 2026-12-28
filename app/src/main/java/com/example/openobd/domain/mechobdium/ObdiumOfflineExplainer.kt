package com.example.openobd.domain.mechobdium

import java.util.Locale

/**
 * Pure-Kotlin offline DTC structural explainer (ported from `provrb/obdium` `explain.rs`, GPL-3.0)
 * paired with conservative diagnostic severity & AI schema rules (adapted from
 * `speed785/open-mechanic` `prompts.py`, MIT).
 */
object ObdiumOfflineExplainer {

    /**
     * Reads a 5-character SAE J2012 trouble code (`P0300`, `B1201`, `C1095`, `U0100`, etc.)
     * completely offline without relying on any database hit.
     */
    fun explainCodeStructure(rawCode: String): ObdiumOfflineExplanation? {
        val code = rawCode.trim().uppercase(Locale.US)
        if (code.length != 5) return null
        val c0 = code[0]
        val c1 = code[1]
        val c2 = code[2]
        if (!code.substring(1).all { it in '0'..'9' || it in 'A'..'F' }) return null

        val system = when (c0) {
            'P' -> "Powertrain"
            'C' -> "Chassis"
            'B' -> "Body"
            'U' -> "Network"
            else -> return null
        }

        val isGeneric = when {
            c0 == 'P' && c1 == '1' -> false
            c0 == 'P' && c1 == '3' -> c2 !in '0'..'3'
            (c0 == 'B' || c0 == 'C' || c0 == 'U') && (c1 == '1' || c1 == '2') -> false
            c1 in '0'..'3' -> true
            else -> false
        }

        val area = when {
            c0 == 'P' && c1 == '0' && c2 == '0' -> "fuel and air metering, auxiliary emission controls"
            c0 == 'P' && (c1 == '0' || c1 == '2') && (c2 == '1' || c2 == '2') -> "fuel and air metering"
            c0 == 'P' && (c1 == '0' || c1 == '2') && c2 == '3' -> "ignition system or misfire"
            c0 == 'P' && (c1 == '0' || c1 == '2') && c2 == '4' -> "auxiliary emission controls"
            c0 == 'P' && c1 == '0' && c2 == '5' -> "vehicle speed, idle control and auxiliary inputs"
            c0 == 'P' && c1 == '2' && c2 == '5' -> "auxiliary inputs"
            c0 == 'P' && (c1 == '0' || c1 == '2') && c2 == '6' -> "computer and output circuits"
            c0 == 'P' && ((c1 == '0' && c2 in '7'..'9') || (c1 == '2' && c2 == '7')) -> "transmission"
            c0 == 'P' && c1 == '0' && c2 == 'A' -> "hybrid propulsion"
            c0 == 'P' && c1 == '2' && c2 == '0' -> "fuel and air metering, auxiliary emission controls"
            c0 == 'C' -> "braking, steering, traction or suspension"
            c0 == 'B' -> "airbag, lighting, cabin or comfort electronics"
            c0 == 'U' -> "CAN/LIN communication bus & control modules"
            else -> null
        }

        return ObdiumOfflineExplanation(
            code = code,
            system = system,
            isGeneric = isGeneric,
            area = area,
        )
    }

    /** Plain-English meaning of OBD-II DTC lifecycle status (from `provrb/obdium`). */
    fun statusMeaning(status: String): String = when (status.trim().uppercase(Locale.US)) {
        "STORED", "CONFIRMED" ->
            "Confirmed fault. For emissions faults it turns on the check engine light, and stays stored until repaired and cleared."
        "PENDING" ->
            "Seen once but not confirmed yet. If the fault repeats on a later drive it promotes to stored; otherwise it usually clears itself."
        "PERMANENT" ->
            "Cannot be erased with a scan tool. Clears automatically only after the ECU re-runs the monitor and passes."
        else -> ""
    }

    /** Open-Mechanic conservative severity ranking: `info(0) < warning(1) < critical(2) < do_not_drive(3)`. */
    fun severityRank(severity: String): Int = when (severity.trim().lowercase(Locale.US)) {
        "do_not_drive", "stop_now" -> 3
        "critical" -> 2
        "warning", "caution" -> 1
        "info", "ok" -> 0
        else -> 1
    }

    /** Escalates severity conservatively across multiple active sources or codes. */
    fun combineMaxSeverity(severities: Iterable<String>): String {
        val maxRank = severities.maxOfOrNull(::severityRank) ?: 0
        return when (maxRank) {
            3 -> "do_not_drive"
            2 -> "critical"
            1 -> "warning"
            else -> "info"
        }
    }

    /** Maps Open-Mechanic severity to a recommended urgency window. */
    fun urgencyForSeverity(severity: String): String = when (severityRank(severity)) {
        3 -> "immediate"
        2 -> "soon"
        1 -> "next_service"
        else -> "monitor"
    }

    /** Standard safety disclaimer from `speed785/open-mechanic`. */
    const val SAFETY_DISCLAIMER =
        "This diagnosis is informational only and does not constitute professional mechanical advice. Consult a qualified mechanic before making safety-critical repairs."
}
