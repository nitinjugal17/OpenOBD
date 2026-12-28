package com.example.openobd.domain.mechobdium

import kotlinx.serialization.Serializable

/**
 * Curated fault code entry from `speed785/open-mechanic` (`MIT`, `data/dtc_codes.json`).
 */
@Serializable
data class OpenMechanicDtc(
    val code: String,
    val description: String,
    val severity: String = "warning", // info | warning | critical
    val category: String = "general",
)

/**
 * Fault code description entry from `provrb/obdium` (`GPL-3.0`, `code-descriptions.sqlite`).
 */
@Serializable
data class ObdiumDtc(
    val code: String,
    val description: String,
)

/**
 * GM Extended (`GME`) Mode-22 PID definition from `provrb/obdium` (`GPL-3.0`, `model-pids.sqlite`).
 */
@Serializable
data class ObdiumModelPid(
    val model: String,
    val pid: String,
    val equation: String,
    val unit: String = "",
    val description: String,
)

/**
 * Standard Mode-01 PID reference metadata from `provrb/obdium` (`GPL-3.0`, `backend/src/dicts.rs`).
 */
@Serializable
data class ObdiumPidInfo(
    val mode: String,
    val pid: String,
    val unit: String = "",
    val name: String,
    val formula: String = "",
)

/**
 * Real recorded OBD-II response fixture from `provrb/obdium` (`GPL-3.0`, `requests.json`).
 * Always displayed and treated as `REPLAY` — never presented as live vehicle telemetry.
 */
@Serializable
data class ObdiumReplayEntry(
    val request: String,
    val requestType: String = "",
    val response: String,
)

/**
 * SAE J2012 structural explanation (ported from OBDium's `offline_explanation`).
 */
data class ObdiumOfflineExplanation(
    val code: String,
    val system: String, // Powertrain | Chassis | Body | Network
    val isGeneric: Boolean,
    val area: String?,
)

/**
 * Unified cross-dataset DTC view synced between Open-Mechanic, OBDium, and existing OpenOBD catalogs.
 */
data class SyncedMechObdiumDtc(
    val code: String,
    val title: String,
    val severity: String, // info | warning | critical | do_not_drive
    val category: String,
    val openMechanic: OpenMechanicDtc?,
    val obdiumDescription: String?,
    val offlineExplanation: ObdiumOfflineExplanation?,
    val sources: List<String>,
)

/**
 * Exact counts of offline synced data loaded from Open-Mechanic & OBDium.
 */
data class MechObdiumCoverageStats(
    val openMechanicDtcCount: Int,
    val obdiumDtcCount: Int,
    val unionUniqueDtcCount: Int,
    val obdiumModelPidCount: Int,
    val obdiumMode01PidInfoCount: Int,
    val obdiumReplayFrameCount: Int,
    val totalAssetBytesGz: Long = 52_122L,
)

enum class MechObdiumDtcFilter(val label: String) {
    ALL("All"),
    OPEN_MECHANIC("Open-Mech"),
    OBDIUM("OBDium"),
    CRITICAL("Critical"),
    POWERTRAIN("P"),
    CHASSIS("C"),
    BODY("B"),
    NETWORK("U"),
}
