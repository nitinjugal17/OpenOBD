package com.example.openobd.domain.obdex

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.car3d.Car3dPartId
import java.util.Locale

/**
 * Pure-Kotlin models for `foerbsnavi/OBDex` (`CC0 1.0` data / `MIT` code, commit `9ba1ffa`):
 * 9,533 individually reviewed generic OBD-II codes + 132 Mode-01/Mode-09 PID specifications.
 */

enum class ObdexFilter(val label: String) {
    ALL("All"),
    DIY("DIY OK"),
    LIMP("Limp Mode"),
    POWERTRAIN("P"),
    CHASSIS("C"),
    BODY("B"),
    NETWORK("U"),
}

data class ObdexIndexEntry(
    val code: String,
    val categoryCode: String, // p / b / c / n
    val title: String,
    val difficulty: String, // easy / medium / hard / shop_only / ""
    val diyPossible: Boolean,
    val costMinEur: Double?,
    val costMaxEur: Double?,
    val hoursMin: Double?,
    val hoursMax: Double?,
    val flagsMask: Int,
) {
    val categoryLabel: String
        get() = when (categoryCode) {
            "b" -> "Body"
            "c" -> "Chassis"
            "n" -> "Network"
            else -> "Powertrain"
        }

    val milFlag: Boolean get() = (flagsMask and 1) != 0
    val emissionsRelevant: Boolean get() = (flagsMask and 2) != 0
    val driveCycleRequired: Boolean get() = (flagsMask and 4) != 0
    val limpModePossible: Boolean get() = (flagsMask and 8) != 0

    val costRangeLabel: String
        get() = if (costMinEur != null && costMaxEur != null && costMaxEur > 0) {
            "€${costMinEur.toInt()}–€${costMaxEur.toInt()}"
        } else ""

    val hoursRangeLabel: String
        get() = if (hoursMin != null && hoursMax != null && hoursMax > 0) {
            "${formatNum(hoursMin)}–${formatNum(hoursMax)} h"
        } else ""

    val repairBadge: String
        get() = buildList {
            if (diyPossible) add("DIY")
            if (difficulty.isNotBlank()) add(difficulty.replace('_', ' ').uppercase(Locale.US))
        }.joinToString(" · ")

    private fun formatNum(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%.1f", v)
}

data class ObdexCause(
    val likelihood: String, // high / medium / low
    val label: String,
)

data class ObdexDetail(
    val index: ObdexIndexEntry,
    val description: String,
    val affectedComponents: List<String>,
    val causes: List<ObdexCause>,
    val symptoms: List<String>,
    val relatedCodes: List<String>,
    val sources: List<String>,
    val reviewedDate: String,
) {
    val affectedCar3dParts: List<Car3dPartId>
        get() = ObdexMapper.mapComponentsToCar3dParts(index.code, affectedComponents)
}

data class ObdexPidSpec(
    val mode: String,
    val pid: String,
    val bytes: Int,
    val formula: String,
    val unit: String,
    val minValue: Double?,
    val maxValue: Double?,
    val name: String,
) {
    val key: String get() = "${mode.uppercase(Locale.US)}${pid.uppercase(Locale.US)}"
}

data class ObdexPidValidationFinding(
    val modePid: String,
    val name: String,
    val value: Double,
    val unit: String,
    val minValue: Double,
    val maxValue: Double,
    val inRange: Boolean,
    val note: String,
)

data class ObdexCoverageStats(
    val loaded: Boolean = false,
    val totalCodes: Int = 0,
    val diyCodes: Int = 0,
    val limpCodes: Int = 0,
    val pidCount: Int = 0,
    val loadedShards: Int = 0,
)

object ObdexMapper {

    /** Resolves which lazy family `.bin` shard holds the full prose for [code]. */
    fun shardPrefixForCode(rawCode: String): String? {
        val c = rawCode.trim().uppercase(Locale.US)
        if (c.length < 2) return null
        val p = c.substring(0, 2)
        return if (p in VALID_SHARDS) p else null
    }

    val VALID_SHARDS: Set<String> = setOf("P0", "P2", "P3", "B0", "C0", "U0", "U3")

    /** Maps OBDex `affected_components` tokens + DTC prefix directly onto 3D Car X-Ray hardware pins. */
    fun mapComponentsToCar3dParts(code: String, components: List<String>): List<Car3dPartId> {
        val out = linkedSetOf<Car3dPartId>()
        for (raw in components) {
            val k = raw.lowercase(Locale.US)
            when {
                k.contains("fuel") || k.contains("injector") || k.contains("rail") -> out += Car3dPartId.FUEL_INJECTION
                k.contains("turbo") || k.contains("wastegate") || k.contains("boost") || k.contains("maf") || k.contains("intake") || k.contains("throttle") -> out += Car3dPartId.INTAKE_TURBO
                k.contains("coolant") || k.contains("thermostat") || k.contains("radiator") || k.contains("fan") -> out += Car3dPartId.COOLING_RADIATOR
                k.contains("catalyst") || k.contains("oxygen") || k.contains("o2") || k.contains("dpf") || k.contains("nox") || k.contains("exhaust") || k.contains("egr") -> out += Car3dPartId.EXHAUST_CAT_DPF
                k.contains("alternator") || k.contains("battery") || k.contains("charging") || k.contains("voltage") -> out += Car3dPartId.BATTERY_12V_ALT
                k.contains("steer") || k.contains("eps") -> out += Car3dPartId.EPS_STEERING
                k.contains("abs") || k.contains("wheel_speed") || k.contains("brake") || k.contains("esp") -> out += Car3dPartId.ABS_ESP_MODULE
                k.contains("airbag") || k.contains("srs") || k.contains("seatbelt") || k.contains("pretensioner") -> out += Car3dPartId.SRS_AIRBAG
                k.contains("trans") || k.contains("clutch") || k.contains("gear") || k.contains("shift") || k.contains("solenoid") -> out += Car3dPartId.TRANSMISSION_TCM
                k.contains("tpms") || k.contains("tire") -> out += Car3dPartId.WHEEL_FL
                k.contains("lamp") || k.contains("light") || k.contains("headlight") -> out += Car3dPartId.EXTERIOR_LIGHTING_LCM
                k.contains("can") || k.contains("network") || k.contains("gateway") || k.contains("bus") -> out += Car3dPartId.GATEWAY_CAN_GW
                k.contains("ecm") || k.contains("pcm") || k.contains("ecu") -> out += Car3dPartId.ECU_POWERTRAIN_ECM
                k.contains("ignition") || k.contains("coil") || k.contains("spark") || k.contains("cam") || k.contains("crank") || k.contains("cylinder") || k.contains("piston") -> out += Car3dPartId.ENGINE_BLOCK
            }
        }
        if (out.isEmpty()) {
            val upper = code.uppercase(Locale.US)
            when {
                upper.startsWith("U") -> out += Car3dPartId.GATEWAY_CAN_GW
                upper.startsWith("C00") -> out += Car3dPartId.ABS_ESP_MODULE
                upper.startsWith("B00") -> out += Car3dPartId.SRS_AIRBAG
                upper.startsWith("P07") || upper.startsWith("P08") -> out += Car3dPartId.TRANSMISSION_TCM
                upper.startsWith("P04") || upper.startsWith("P20") || upper.startsWith("P24") -> out += Car3dPartId.EXHAUST_CAT_DPF
                else -> out += Car3dPartId.ENGINE_BLOCK
            }
        }
        return out.take(3).toList()
    }

    /**
     * Live Data Sync validation: checks current OBD snapshot values against official
     * `OBDex` Mode-01 physical ranges (`mode01.yaml`). Returns only measured fields (never fabricates!).
     */
    fun validateLiveSnapshot(
        snapshot: VehicleHealthSnapshot?,
        pidSpecsByKey: Map<String, ObdexPidSpec>,
    ): List<ObdexPidValidationFinding> {
        if (snapshot == null) return emptyList()
        val checks = listOf(
            "0104" to snapshot.engineLoadPercent,
            "0105" to snapshot.coolantTempC,
            "0106" to snapshot.stftPercent,
            "0107" to snapshot.ltftPercent,
            "010B" to snapshot.mapKpa,
            "010C" to snapshot.rpm,
            "010D" to snapshot.speedKmh,
            "010F" to snapshot.intakeAirTempC,
            "0110" to snapshot.mafGramsPerSec,
            "0111" to snapshot.throttlePercent,
            "0142" to snapshot.voltageV,
        )
        return checks.mapNotNull { (key, rawVal) ->
            val v = rawVal?.takeIf { it.isFinite() } ?: return@mapNotNull null
            val spec = pidSpecsByKey[key] ?: return@mapNotNull null
            val minV = spec.minValue ?: return@mapNotNull null
            val maxV = spec.maxValue ?: return@mapNotNull null
            val inRange = v in minV..maxV
            val note = if (inRange) {
                "Within OBDex Mode-01 range (${formatRange(minV)}..${formatRange(maxV)} ${spec.unit})"
            } else {
                "OUT OF RANGE vs OBDex spec (${formatRange(minV)}..${formatRange(maxV)} ${spec.unit}) — check sensor/scaling!"
            }
            ObdexPidValidationFinding(
                modePid = key,
                name = spec.name,
                value = v,
                unit = spec.unit,
                minValue = minV,
                maxValue = maxV,
                inRange = inRange,
                note = note,
            )
        }
    }

    private fun formatRange(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%.1f", v)
}
