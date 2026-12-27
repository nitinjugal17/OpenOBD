package com.example.openobd.domain.obd

import com.example.openobd.domain.anomaly.UnitSystem
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SensorDecodeStatus(val label: String) {
    DECODED("DECODED"),
    UNDECODED("UNDECODED"),
    NO_DATA("NO DATA"),
}

enum class SensorSourceType(val label: String) {
    MODE_01("Mode 01"),
    MODE_09("Mode 09"),
    UDS_22("UDS 22"),
    AT("AT"),
}

enum class SensorCategory(val label: String) {
    POWERTRAIN("Powertrain"),
    FUEL_AIR("Fuel & Air"),
    EMISSIONS("Emissions"),
    THERMAL("Thermal"),
    IGNITION("Ignition"),
    ELECTRICAL("Electrical"),
    CHASSIS("Chassis / Body"),
    IDENTITY("Identity"),
    RAW_UNKNOWN("Unmapped"),
}

data class DecodedReading(
    val valueText: String,
    val unit: String,
)

data class SensorSpec(
    val command: String,
    val label: String,
    val category: SensorCategory,
    val sourceType: SensorSourceType,
    val minBytes: Int,
    val formulaNote: String,
    val decoder: (bytes: List<Int>, units: UnitSystem) -> DecodedReading?,
)

data class DiscoveredSensorRecord(
    val id: String,
    val unitId: String,
    val unitName: String,
    val txHeader: String,
    val rxHeader: String,
    val command: String,
    val sourceType: SensorSourceType,
    val category: SensorCategory,
    val label: String,
    val status: SensorDecodeStatus,
    val decodedValue: String?,
    val unit: String,
    val rawResponse: String,
    val payloadHex: String,
    val payloadBytes: List<Int>,
    val formulaNote: String,
    val undecodedReason: String? = null,
    val candidateInterpretations: List<String> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis(),
) {
    val byteCount: Int get() = payloadBytes.size
}

data class UnitSensorScanSummary(
    val unitId: String,
    val unitName: String,
    val txHeader: String,
    val rxHeader: String,
    val responded: Boolean,
    val supportedPidCount: Int,
    val decodedCount: Int,
    val undecodedCount: Int,
    val responseMs: Long,
    val protocolNote: String,
)

data class AllUnitsSensorReport(
    val startedAtMs: Long = System.currentTimeMillis(),
    val completedAtMs: Long? = null,
    val isScanning: Boolean = false,
    val progressFraction: Float = 0f,
    val currentStepLabel: String = "",
    val vehicleLabel: String = "Vehicle",
    val protocolName: String = "AUTO",
    val units: List<UnitSensorScanSummary> = emptyList(),
    val sensors: List<DiscoveredSensorRecord> = emptyList(),
) {
    val respondingUnits: List<UnitSensorScanSummary> get() = units.filter { it.responded }
    val decodedSensors: List<DiscoveredSensorRecord> get() = sensors.filter { it.status == SensorDecodeStatus.DECODED }
    val undecodedSensors: List<DiscoveredSensorRecord> get() = sensors.filter { it.status == SensorDecodeStatus.UNDECODED }
    val totalSensorsDetected: Int get() = sensors.size
    val decodeCoveragePct: Int
        get() = if (sensors.isEmpty()) 0 else ((decodedSensors.size * 100.0) / sensors.size).toInt().coerceIn(0, 100)

    fun buildAiAnalysisPrompt(record: DiscoveredSensorRecord): String = buildString {
        appendLine("Analyze this OBD-II / UDS sensor reading from my $vehicleLabel ($protocolName):")
        appendLine("- ECU Unit: ${record.unitName} (${record.unitId}, TX ${record.txHeader} → RX ${record.rxHeader})")
        appendLine("- Command: ${record.command} (${record.sourceType.label})")
        appendLine("- Status: ${record.status.label} (${record.label})")
        if (record.decodedValue != null) {
            appendLine("- Decoded Value: ${record.decodedValue} ${record.unit}")
        }
        appendLine("- Raw Response: ${record.rawResponse}")
        appendLine("- Payload Hex (${record.byteCount} bytes): ${record.payloadHex.ifBlank { "(empty)" }}")
        record.undecodedReason?.let { appendLine("- Why undecoded: $it") }
        if (record.candidateInterpretations.isNotEmpty()) {
            appendLine("- Candidate decodings: ${record.candidateInterpretations.joinToString("; ")}")
        }
        append("Please identify what this sensor/DID likely measures for this vehicle family, its expected scaling formula, and normal operating range.")
    }

    fun buildShareReportText(): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(completedAtMs ?: startedAtMs))
        return buildString {
            appendLine("=== OPENOBD AI ALL-UNITS SENSOR REPORT ===")
            appendLine("Vehicle : $vehicleLabel")
            appendLine("Date    : $dateStr")
            appendLine("Protocol: $protocolName")
            appendLine("Units   : ${respondingUnits.size}/${units.size} responded")
            appendLine("Sensors : ${decodedSensors.size} decoded · ${undecodedSensors.size} undecoded ($decodeCoveragePct% coverage)")
            appendLine("-----------------------------------------")
            if (undecodedSensors.isNotEmpty()) {
                appendLine("UNDECODED SENSORS FOR FURTHER ANALYSIS:")
                undecodedSensors.forEach { s ->
                    appendLine("• [${s.unitId}] ${s.command} (${s.sourceType.label}) | HEX: ${s.payloadHex} | ${s.undecodedReason ?: "Unmapped"}")
                }
                appendLine("-----------------------------------------")
            }
            appendLine("DECODED SENSORS:")
            decodedSensors.forEach { s ->
                val u = if (s.unit.isNotBlank()) " ${s.unit}" else ""
                appendLine("• [${s.unitId}] ${s.command} ${s.label}: ${s.decodedValue}$u  [HEX: ${s.payloadHex}]")
            }
        }.trimEnd()
    }

    fun buildExportJson(): String {
        val root = JSONObject()
        root.put("vehicle", vehicleLabel)
        root.put("protocol", protocolName)
        root.put("startedAtMs", startedAtMs)
        root.put("completedAtMs", completedAtMs ?: JSONObject.NULL)
        root.put("respondingUnits", respondingUnits.size)
        root.put("decodedCount", decodedSensors.size)
        root.put("undecodedCount", undecodedSensors.size)
        root.put("decodeCoveragePct", decodeCoveragePct)

        val unitsArr = JSONArray()
        units.forEach { u ->
            unitsArr.put(
                JSONObject().apply {
                    put("unitId", u.unitId)
                    put("unitName", u.unitName)
                    put("txHeader", u.txHeader)
                    put("rxHeader", u.rxHeader)
                    put("responded", u.responded)
                    put("supportedPidCount", u.supportedPidCount)
                    put("decodedCount", u.decodedCount)
                    put("undecodedCount", u.undecodedCount)
                    put("responseMs", u.responseMs)
                }
            )
        }
        root.put("units", unitsArr)

        val sensorsArr = JSONArray()
        sensors.forEach { s ->
            sensorsArr.put(
                JSONObject().apply {
                    put("unitId", s.unitId)
                    put("txHeader", s.txHeader)
                    put("command", s.command)
                    put("sourceType", s.sourceType.name)
                    put("category", s.category.name)
                    put("status", s.status.name)
                    put("label", s.label)
                    put("decodedValue", s.decodedValue ?: JSONObject.NULL)
                    put("unit", s.unit)
                    put("rawResponse", s.rawResponse)
                    put("payloadHex", s.payloadHex)
                    put("byteCount", s.byteCount)
                    put("undecodedReason", s.undecodedReason ?: JSONObject.NULL)
                    put("candidates", JSONArray(s.candidateInterpretations))
                }
            )
        }
        root.put("sensors", sensorsArr)
        return root.toString(2)
    }

    fun buildExportCsv(): String = buildString {
        appendLine("unit_id,tx_header,rx_header,source,command,status,category,label,value,unit,payload_hex,byte_count,undecoded_reason,candidates,raw_response")
        sensors.forEach { s ->
            fun esc(v: String): String = "\"" + v.replace("\"", "\"\"") + "\""
            appendLine(
                listOf(
                    esc(s.unitId),
                    esc(s.txHeader),
                    esc(s.rxHeader),
                    esc(s.sourceType.label),
                    esc(s.command),
                    esc(s.status.label),
                    esc(s.category.label),
                    esc(s.label),
                    esc(s.decodedValue.orEmpty()),
                    esc(s.unit),
                    esc(s.payloadHex),
                    s.byteCount.toString(),
                    esc(s.undecodedReason.orEmpty()),
                    esc(s.candidateInterpretations.joinToString(" | ")),
                    esc(s.rawResponse),
                ).joinToString(",")
            )
        }
    }.trimEnd()
}

/**
 * Comprehensive SAE J1979 Mode 01, Mode 09, and ISO 14229 UDS DID decoder registry.
 * Attempts to decode every responding frame from every detected ECU unit, and preserves
 * all unmapped/malformed responses as UNDECODED records with candidate interpretations
 * for reverse-engineering and further analysis.
 */
object ComprehensiveSensorCatalog {

    val MODE_01_RANGE_MASKS: Set<Int> = setOf(0x00, 0x20, 0x40, 0x60, 0x80, 0xA0, 0xC0, 0xE0)

    private fun fmt(v: Double, decimals: Int = 1): String = String.format(Locale.US, "%.${decimals}f", v)

    private fun tempReading(rawC: Double, units: UnitSystem): DecodedReading =
        if (units == UnitSystem.METRIC) DecodedReading(fmt(rawC, 0), "°C")
        else DecodedReading(fmt(rawC * 9.0 / 5.0 + 32.0, 0), "°F")

    private fun pressureReading(rawKpa: Double, units: UnitSystem): DecodedReading =
        if (units == UnitSystem.METRIC) DecodedReading(fmt(rawKpa, 0), "kPa")
        else DecodedReading(fmt(rawKpa * 0.145038, 1), "psi")

    private fun distanceReading(rawKm: Double, units: UnitSystem): DecodedReading =
        if (units == UnitSystem.METRIC) DecodedReading(fmt(rawKm, 0), "km")
        else DecodedReading(fmt(rawKm * 0.621371, 0), "mi")

    private fun speedReading(rawKmh: Double, units: UnitSystem): DecodedReading =
        if (units == UnitSystem.METRIC) DecodedReading(fmt(rawKmh, 0), "km/h")
        else DecodedReading(fmt(rawKmh * 0.621371, 0), "mph")

    private fun pct(byte: Int): DecodedReading = DecodedReading(fmt(byte * 100.0 / 255.0, 1), "%")
    private fun trim(byte: Int): DecodedReading = DecodedReading(String.format(Locale.US, "%+.1f", (byte - 128) * 100.0 / 128.0), "%")
    private fun u16(b: List<Int>, offset: Int = 0): Int = (b[offset] shl 8) or b[offset + 1]
    private fun o2Narrow(b: List<Int>): DecodedReading {
        val v = b[0] / 200.0
        return if (b.size >= 2 && b[1] != 0xFF) {
            DecodedReading("${fmt(v, 3)} V / ${String.format(Locale.US, "%+.1f%%", (b[1] - 128) * 100.0 / 128.0)}", "")
        } else {
            DecodedReading(fmt(v, 3), "V")
        }
    }
    private fun o2WideVolt(b: List<Int>): DecodedReading {
        val lambda = u16(b, 0) * (2.0 / 65536.0)
        val volt = if (b.size >= 4) u16(b, 2) * (8.0 / 65536.0) else null
        return if (volt != null) DecodedReading("λ${fmt(lambda, 3)} / ${fmt(volt, 2)} V", "")
        else DecodedReading(fmt(lambda, 3), "λ")
    }
    private fun o2WideCurr(b: List<Int>): DecodedReading {
        val lambda = u16(b, 0) * (2.0 / 65536.0)
        val mA = if (b.size >= 4) (u16(b, 2) / 256.0) - 128.0 else null
        return if (mA != null) DecodedReading("λ${fmt(lambda, 3)} / ${String.format(Locale.US, "%+.2f mA", mA)}", "")
        else DecodedReading(fmt(lambda, 3), "λ")
    }

    val MODE_01_SPECS: Map<Int, SensorSpec> = listOf(
        SensorSpec("0101", "MIL & Readiness Status", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 4, "Bitfield A..D") { b, _ ->
            val mil = if ((b[0] and 0x80) != 0) "MIL ON" else "MIL OFF"
            val cnt = b[0] and 0x7F
            DecodedReading("$mil · $cnt DTC", "")
        },
        SensorSpec("0103", "Fuel System Status", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 1, "Enum byte A") { b, _ ->
            val s = when (b[0]) {
                1 -> "Open Loop (cold)"
                2 -> "Closed Loop (O2)"
                4 -> "Open Loop (load/cut)"
                8 -> "Open Loop (fault)"
                16 -> "Closed Loop (fault)"
                else -> "State 0x${"%02X".format(java.util.Locale.US, b[0])}"
            }
            DecodedReading(s, "")
        },
        SensorSpec("0104", "Calculated Engine Load", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("0105", "Engine Coolant Temp", SensorCategory.THERMAL, SensorSourceType.MODE_01, 1, "A − 40") { b, u -> tempReading((b[0] - 40).toDouble(), u) },
        SensorSpec("0106", "STFT Bank 1", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 1, "(A−128) × 100/128") { b, _ -> trim(b[0]) },
        SensorSpec("0107", "LTFT Bank 1", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 1, "(A−128) × 100/128") { b, _ -> trim(b[0]) },
        SensorSpec("0108", "STFT Bank 2", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 1, "(A−128) × 100/128") { b, _ -> trim(b[0]) },
        SensorSpec("0109", "LTFT Bank 2", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 1, "(A−128) × 100/128") { b, _ -> trim(b[0]) },
        SensorSpec("010A", "Fuel Pressure (Gauge)", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 1, "A × 3 kPa") { b, u -> pressureReading(b[0] * 3.0, u) },
        SensorSpec("010B", "Intake Manifold MAP", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 1, "A kPa") { b, u -> pressureReading(b[0].toDouble(), u) },
        SensorSpec("010C", "Engine RPM", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 2, "(256A + B) / 4") { b, _ -> DecodedReading(fmt(u16(b) / 4.0, 0), "rpm") },
        SensorSpec("010D", "Vehicle Speed", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A km/h") { b, u -> speedReading(b[0].toDouble(), u) },
        SensorSpec("010E", "Timing Advance", SensorCategory.IGNITION, SensorSourceType.MODE_01, 1, "A / 2 − 64") { b, _ -> DecodedReading(String.format(Locale.US, "%+.1f", b[0] / 2.0 - 64.0), "°") },
        SensorSpec("010F", "Intake Air Temp (IAT)", SensorCategory.THERMAL, SensorSourceType.MODE_01, 1, "A − 40") { b, u -> tempReading((b[0] - 40).toDouble(), u) },
        SensorSpec("0110", "MAF Air Flow Rate", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 2, "(256A + B) / 100") { b, _ -> DecodedReading(fmt(u16(b) / 100.0, 2), "g/s") },
        SensorSpec("0111", "Throttle Position", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("0112", "Secondary Air Status", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 1, "Bitmask A") { b, _ ->
            DecodedReading(
                when (b[0]) {
                    1 -> "Upstream"
                    2 -> "Downstream"
                    4 -> "Outside / Off"
                    8 -> "Pump ON"
                    else -> "Mask 0x${"%02X".format(java.util.Locale.US, b[0])}"
                },
                "",
            )
        },
        SensorSpec("0113", "O2 Sensors Present (2-Bank)", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 1, "Bitmask A") { b, _ ->
            DecodedReading("0b${b[0].toString(2).padStart(8, '0')}", "")
        },
        SensorSpec("0114", "O2 Sensor B1S1", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "A/200 V, (B−128)×100/128%") { b, _ -> o2Narrow(b) },
        SensorSpec("0115", "O2 Sensor B1S2", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "A/200 V, (B−128)×100/128%") { b, _ -> o2Narrow(b) },
        SensorSpec("0116", "O2 Sensor B1S3", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "A/200 V, (B−128)×100/128%") { b, _ -> o2Narrow(b) },
        SensorSpec("0117", "O2 Sensor B1S4", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "A/200 V, (B−128)×100/128%") { b, _ -> o2Narrow(b) },
        SensorSpec("0118", "O2 Sensor B2S1", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "A/200 V, (B−128)×100/128%") { b, _ -> o2Narrow(b) },
        SensorSpec("0119", "O2 Sensor B2S2", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "A/200 V, (B−128)×100/128%") { b, _ -> o2Narrow(b) },
        SensorSpec("011A", "O2 Sensor B2S3", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "A/200 V, (B−128)×100/128%") { b, _ -> o2Narrow(b) },
        SensorSpec("011B", "O2 Sensor B2S4", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "A/200 V, (B−128)×100/128%") { b, _ -> o2Narrow(b) },
        SensorSpec("011C", "OBD Standard", SensorCategory.IDENTITY, SensorSourceType.MODE_01, 1, "Enum A") { b, _ ->
            DecodedReading(VinAndEcuDecoder.decodeObdStandard("411C${"%02X".format(java.util.Locale.US, b[0])}") ?: "Std 0x${"%02X".format(java.util.Locale.US, b[0])}", "")
        },
        SensorSpec("011D", "O2 Sensors Present (4-Bank)", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 1, "Bitmask A") { b, _ ->
            DecodedReading("0b${b[0].toString(2).padStart(8, '0')}", "")
        },
        SensorSpec("011E", "Auxiliary Input / PTO", SensorCategory.CHASSIS, SensorSourceType.MODE_01, 1, "Bit 0") { b, _ ->
            DecodedReading(if ((b[0] and 1) != 0) "Active" else "Inactive", "")
        },
        SensorSpec("011F", "Engine Runtime Since Start", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 2, "256A + B s") { b, _ -> DecodedReading("${u16(b)}", "s") },
        SensorSpec("0121", "Distance w/ MIL ON", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "256A + B km") { b, u -> distanceReading(u16(b).toDouble(), u) },
        SensorSpec("0122", "Fuel Rail Press (Rel Man.)", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 2, "0.079 × (256A+B) kPa") { b, u -> pressureReading(u16(b) * 0.079, u) },
        SensorSpec("0123", "Fuel Rail Gauge Press (CRDi)", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 2, "10 × (256A+B) kPa") { b, u -> pressureReading(u16(b) * 10.0, u) },
        SensorSpec("0124", "Wideband O2 B1S1 (V)", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 4, "AB×2/65536 λ, CD×8/65536 V") { b, _ -> o2WideVolt(b) },
        SensorSpec("0125", "Wideband O2 B1S2 (V)", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 4, "AB×2/65536 λ, CD×8/65536 V") { b, _ -> o2WideVolt(b) },
        SensorSpec("0126", "Wideband O2 B1S3 (V)", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 4, "AB×2/65536 λ, CD×8/65536 V") { b, _ -> o2WideVolt(b) },
        SensorSpec("0127", "Wideband O2 B1S4 (V)", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 4, "AB×2/65536 λ, CD×8/65536 V") { b, _ -> o2WideVolt(b) },
        SensorSpec("012C", "Commanded EGR", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("012D", "EGR Error", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 1, "(A−128) × 100/128") { b, _ -> trim(b[0]) },
        SensorSpec("012E", "Commanded EVAP Purge", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("012F", "Fuel Tank Level", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("0130", "Warm-ups Since Clear", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 1, "A count") { b, _ -> DecodedReading("${b[0]}", "cycles") },
        SensorSpec("0131", "Distance Since Clear", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "256A + B km") { b, u -> distanceReading(u16(b).toDouble(), u) },
        SensorSpec("0132", "EVAP System Vapor Press", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "Int16(AB) / 4 Pa") { b, _ ->
            val raw = u16(b).toShort().toDouble() / 4.0
            DecodedReading(fmt(raw, 1), "Pa")
        },
        SensorSpec("0133", "Barometric Pressure", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 1, "A kPa") { b, u -> pressureReading(b[0].toDouble(), u) },
        SensorSpec("0134", "Wideband O2 B1S1 (mA)", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 4, "AB×2/65536 λ, CD/256−128 mA") { b, _ -> o2WideCurr(b) },
        SensorSpec("0135", "Wideband O2 B1S2 (mA)", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 4, "AB×2/65536 λ, CD/256−128 mA") { b, _ -> o2WideCurr(b) },
        SensorSpec("013C", "Catalyst Temp B1S1", SensorCategory.THERMAL, SensorSourceType.MODE_01, 2, "(256A+B)/10 − 40") { b, u -> tempReading(u16(b) / 10.0 - 40.0, u) },
        SensorSpec("013D", "Catalyst Temp B2S1", SensorCategory.THERMAL, SensorSourceType.MODE_01, 2, "(256A+B)/10 − 40") { b, u -> tempReading(u16(b) / 10.0 - 40.0, u) },
        SensorSpec("013E", "Catalyst Temp B1S2", SensorCategory.THERMAL, SensorSourceType.MODE_01, 2, "(256A+B)/10 − 40") { b, u -> tempReading(u16(b) / 10.0 - 40.0, u) },
        SensorSpec("013F", "Catalyst Temp B2S2", SensorCategory.THERMAL, SensorSourceType.MODE_01, 2, "(256A+B)/10 − 40") { b, u -> tempReading(u16(b) / 10.0 - 40.0, u) },
        SensorSpec("0141", "Monitor Status (This Cycle)", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 4, "Bitfield A..D") { b, _ ->
            DecodedReading(b.take(4).joinToString(" ") { "%02X".format(java.util.Locale.US, it) }, "hex")
        },
        SensorSpec("0142", "Control Module Voltage", SensorCategory.ELECTRICAL, SensorSourceType.MODE_01, 2, "(256A + B) / 1000 V") { b, _ -> DecodedReading(fmt(u16(b) / 1000.0, 2), "V") },
        SensorSpec("0143", "Absolute Load Value", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 2, "(256A+B)×100/255") { b, _ -> DecodedReading(fmt(u16(b) * 100.0 / 255.0, 1), "%") },
        SensorSpec("0144", "Commanded AFR Equiv (λ)", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 2, "(256A+B) × 2 / 65536") { b, _ -> DecodedReading(fmt(u16(b) * 2.0 / 65536.0, 3), "λ") },
        SensorSpec("0145", "Relative Throttle Position", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("0146", "Ambient Air Temp", SensorCategory.THERMAL, SensorSourceType.MODE_01, 1, "A − 40") { b, u -> tempReading((b[0] - 40).toDouble(), u) },
        SensorSpec("0147", "Absolute Throttle Pos B", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("0148", "Absolute Throttle Pos C", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("0149", "Accel Pedal Pos D", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("014A", "Accel Pedal Pos E", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("014B", "Accel Pedal Pos F", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("014C", "Commanded Throttle Actuator", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("014D", "Time Run w/ MIL ON", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "256A + B min") { b, _ -> DecodedReading("${u16(b)}", "min") },
        SensorSpec("014E", "Time Since Clear", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 2, "256A + B min") { b, _ -> DecodedReading("${u16(b)}", "min") },
        SensorSpec("0151", "Fuel Type", SensorCategory.IDENTITY, SensorSourceType.MODE_01, 1, "Enum A") { b, _ ->
            DecodedReading(VinAndEcuDecoder.decodeFuelType("4151${"%02X".format(java.util.Locale.US, b[0])}") ?: "Type 0x${"%02X".format(java.util.Locale.US, b[0])}", "")
        },
        SensorSpec("0152", "Ethanol Fuel %", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("015A", "Relative Accel Pedal Pos", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("015B", "Hybrid Battery Remaining", SensorCategory.ELECTRICAL, SensorSourceType.MODE_01, 1, "A × 100 / 255") { b, _ -> pct(b[0]) },
        SensorSpec("015C", "Engine Oil Temp", SensorCategory.THERMAL, SensorSourceType.MODE_01, 1, "A − 40") { b, u -> tempReading((b[0] - 40).toDouble(), u) },
        SensorSpec("015D", "Fuel Injection Timing", SensorCategory.IGNITION, SensorSourceType.MODE_01, 2, "(256A+B)/128 − 210") { b, _ -> DecodedReading(fmt(u16(b) / 128.0 - 210.0, 1), "°") },
        SensorSpec("015E", "Engine Fuel Rate", SensorCategory.FUEL_AIR, SensorSourceType.MODE_01, 2, "(256A + B) / 20 L/h") { b, _ -> DecodedReading(fmt(u16(b) / 20.0, 2), "L/h") },
        SensorSpec("0161", "Driver Demand Torque", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A − 125%") { b, _ -> DecodedReading("${b[0] - 125}", "%") },
        SensorSpec("0162", "Actual Engine Torque", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 1, "A − 125%") { b, _ -> DecodedReading("${b[0] - 125}", "%") },
        SensorSpec("0163", "Engine Reference Torque", SensorCategory.POWERTRAIN, SensorSourceType.MODE_01, 2, "256A + B Nm") { b, _ -> DecodedReading("${u16(b)}", "Nm") },
        SensorSpec("0178", "EGT Bank 1", SensorCategory.THERMAL, SensorSourceType.MODE_01, 3, "(256B+C)/10 − 40") { b, u -> tempReading(((b[1] shl 8) or b[2]) / 10.0 - 40.0, u) },
        SensorSpec("017A", "DPF Differential Pressure", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 3, "(256B+C)/100 − 327.68") { b, u -> pressureReading(((b[1] shl 8) or b[2]) / 100.0 - 327.68, u) },
        SensorSpec("017C", "DPF Temp Inlet/Outlet", SensorCategory.THERMAL, SensorSourceType.MODE_01, 3, "(256B+C)/10 − 40") { b, u -> tempReading(((b[1] shl 8) or b[2]) / 10.0 - 40.0, u) },
        SensorSpec("018B", "Diesel Soot / Regen", SensorCategory.EMISSIONS, SensorSourceType.MODE_01, 1, "A×100/255 %, B=regen") { b, _ ->
            val regen = if (b.size >= 2 && b[1] == 1) " · REGEN" else ""
            DecodedReading("${fmt(b[0] * 100.0 / 255.0, 1)}%$regen", "")
        },
        SensorSpec("01A6", "Vehicle Odometer", SensorCategory.CHASSIS, SensorSourceType.MODE_01, 4, "UInt32(ABCD) / 10 km") { b, u ->
            val km = ((b[0].toLong() shl 24) or (b[1].toLong() shl 16) or (b[2].toLong() shl 8) or b[3].toLong()) / 10.0
            distanceReading(km, u)
        },
    ).associateBy { it.command.substring(2).toInt(16) }

    val UDS_DID_LABELS: Map<String, Triple<String, SensorCategory, String>> = mapOf(
        "F186" to Triple("Active Diagnostic Session", SensorCategory.IDENTITY, "ISO 14229"),
        "F187" to Triple("OEM Spare Part Number", SensorCategory.IDENTITY, "ASCII"),
        "F188" to Triple("ECU Software Number", SensorCategory.IDENTITY, "ASCII"),
        "F189" to Triple("ECU Software / Arch Version", SensorCategory.IDENTITY, "ASCII"),
        "F190" to Triple("VIN (UDS)", SensorCategory.IDENTITY, "ASCII-17"),
        "F191" to Triple("ECU Hardware Version", SensorCategory.IDENTITY, "ASCII"),
        "F192" to Triple("Supplier Hardware Number", SensorCategory.IDENTITY, "ASCII"),
        "F193" to Triple("Supplier Hardware Version", SensorCategory.IDENTITY, "ASCII"),
        "F194" to Triple("Supplier Software Number", SensorCategory.IDENTITY, "ASCII"),
        "F195" to Triple("Supplier Software Version", SensorCategory.IDENTITY, "ASCII"),
        "F197" to Triple("System / ECU Name", SensorCategory.IDENTITY, "ASCII"),
        "F199" to Triple("Last Programming Date", SensorCategory.IDENTITY, "BCD"),
        "F010" to Triple("Door Lock State (BCM)", SensorCategory.CHASSIS, "01=Locked"),
        "2014" to Triple("DPF Soot Load", SensorCategory.EMISSIONS, "A × 100 / 255 %"),
        "2015" to Triple("DPF Ash / Dist Since Regen", SensorCategory.EMISSIONS, "AB/10 g, CD km"),
        "2016" to Triple("AdBlue / DEF Tank Level", SensorCategory.EMISSIONS, "A × 100 / 255 %"),
        "F47A" to Triple("DPF ΔP (UDS mirror)", SensorCategory.EMISSIONS, "017A mirror"),
        "F47C" to Triple("DPF Temp (UDS mirror)", SensorCategory.THERMAL, "017C mirror"),
    )

    fun udsProbeDidsForUnit(moduleId: String): List<String> = when (moduleId.uppercase(Locale.US)) {
        "ECM" -> listOf("F187", "F188", "F189", "F190", "F191", "F197", "2014", "2015", "2016", "1234", "3456")
        "TCM" -> listOf("F187", "F188", "F191", "F197", "2101")
        "ABS" -> listOf("F187", "F188", "F191", "3001")
        "BCM" -> listOf("F187", "F188", "F010", "4010")
        else -> listOf("F187", "F188", "F191")
    }

    private val NEGATIVE_FRAME_REGEX = Regex("""(?:^|7[0-9A-F]{2}(?:[0-9A-F]{2})?|0[0-7])7F[0-9A-F]{4}""")
    private val ISOTP_LENGTH_LINE_REGEX = Regex("""^[0-9A-F]{3}$""")
    private val ISOTP_FRAME_INDEX_REGEX = Regex("""(?m)^\s*[0-9A-F]+:\s*""")
    private val ELM_STATUS_REGEX = Regex(
        """(SEARCHING\.{0,3}|BUS\s*INIT:[^0-9A-F]{0,6}(?:\.{3})?(?:OK|ERROR)?|UNABLE\s+TO\s+CONNECT|NO\s+DATA|BUFFER\s+FULL|FB\s+ERROR|CAN\s+ERROR|DATA\s+ERROR|RX\s+ERROR|ACT\s+ALERT|LP\s+ALERT|LV\s+RESET|STOPPED|DISCONNECTED|TIMEOUT|CONNECTING|OK|\?)""",
        RegexOption.IGNORE_CASE,
    )

    private fun isNegativeHexLine(hex: String): Boolean {
        return hex.startsWith("7F") || NEGATIVE_FRAME_REGEX.containsMatchIn(hex)
    }

    fun isNegativeOrEmpty(rawResponse: String): Boolean {
        val up = rawResponse.replace('\u0000', ' ').trim().uppercase(Locale.US)
        if (up.isEmpty()) return true
        // Evaluate per line so a secondary ECU replying "NO DATA" never discards a valid 7E8/41xx reply.
        val lines = up.split(Regex("[\r\n]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (lines.isEmpty()) return true
        return lines.all { line ->
            val compact = line.replace(" ", "")
            val statusOnly = compact.contains("NODATA") ||
                compact.contains("TIMEOUT") ||
                compact.contains("DISCONNECTED") ||
                compact.contains("ERROR") ||
                compact.contains("UNABLE") ||
                compact.contains("STOPPED") ||
                compact.contains("BUFFERFULL") ||
                compact.contains("BUSINIT") ||
                compact.contains("ACTALERT") ||
                compact.contains("LVRESET") ||
                compact == "?"
            if (statusOnly) return@all true
            val hex = compact.replace(Regex("[^0-9A-F]"), "")
            hex.isEmpty() || isNegativeHexLine(hex)
        }
    }

    fun extractPayloadBytes(command: String, rawResponse: String, expectedPositivePrefix: String): List<Int>? {
        if (isNegativeOrEmpty(rawResponse)) return null
        val target = expectedPositivePrefix.uppercase(Locale.US)
        val normalizedRaw = ISOTP_FRAME_INDEX_REGEX.replace(
            rawResponse.replace('\u0000', ' ').uppercase(Locale.US),
            "",
        )
        val sanitized = normalizedRaw.replace(ELM_STATUS_REGEX, " ")
        val rawLines = sanitized.split(Regex("[\r\n]+"))
            .map { it.replace(Regex("[^0-9A-F]"), "") }
            .filter { it.isNotEmpty() && !ISOTP_LENGTH_LINE_REGEX.matches(it) }
        if (rawLines.isEmpty()) return null

        val sortedLines = rawLines
            .filterNot { isNegativeHexLine(it) }
            .sortedBy { line ->
                when {
                    line.startsWith("7E8") || line.startsWith("18DAF110") -> 0
                    line.startsWith(target) -> 1
                    else -> 2
                }
            }
        if (sortedLines.isEmpty()) return null

        // Check single lines first so multi-ECU replies (7E8... \n 7E9...) never concatenate into one payload.
        val candidates = if (sortedLines.size > 1 && sortedLines.none { it.startsWith("7") || it.startsWith("18DA") }) {
            sortedLines + listOf(sortedLines.joinToString(""))
        } else {
            sortedLines
        }

        for (cleaned in candidates) {
            var searchFrom = 0
            while (searchFrom <= cleaned.length - target.length) {
                val found = cleaned.indexOf(target, searchFrom)
                if (found < 0) break
                val aligned = found == 0 ||
                    found % 2 == 0 ||
                    (found >= 5 && cleaned.substring(found - 5, found - 2).startsWith("7")) ||
                    (found >= 3 && cleaned.substring(found - 3, found).startsWith("7"))
                if (aligned) {
                    val payloadHex = cleaned.substring(found + target.length)
                    if (payloadHex.length >= 2) {
                        val out = mutableListOf<Int>()
                        var i = 0
                        while (i + 1 < payloadHex.length) {
                            payloadHex.substring(i, i + 2).toIntOrNull(16)?.let(out::add)
                            i += 2
                        }
                        return out
                    }
                    searchFrom = found + target.length
                } else {
                    searchFrom = found + 1
                }
            }
        }
        return null
    }

    fun decodeMode01(
        unit: EcuModuleTarget,
        pidByte: Int,
        rawResponse: String,
        unitSystem: UnitSystem = UnitSystem.METRIC,
        timestampMs: Long = System.currentTimeMillis(),
    ): DiscoveredSensorRecord? {
        val cmd = String.format(Locale.US, "01%02X", pidByte)
        val prefix = String.format(Locale.US, "41%02X", pidByte)
        val bytes = extractPayloadBytes(cmd, rawResponse, prefix) ?: return null
        val payloadHex = bytes.joinToString(" ") { "%02X".format(Locale.US, it) }
        val spec = MODE_01_SPECS[pidByte]

        if (spec == null) {
            return DiscoveredSensorRecord(
                id = "${unit.id}:$cmd",
                unitId = unit.id,
                unitName = unit.name,
                txHeader = unit.txHeader,
                rxHeader = unit.rxHeader,
                command = cmd,
                sourceType = SensorSourceType.MODE_01,
                category = SensorCategory.RAW_UNKNOWN,
                label = "Unmapped PID $cmd",
                status = SensorDecodeStatus.UNDECODED,
                decodedValue = null,
                unit = "",
                rawResponse = rawResponse.trim(),
                payloadHex = payloadHex,
                payloadBytes = bytes,
                formulaNote = "Not yet mapped in decoder catalog",
                undecodedReason = "Standard/vendor Mode 01 PID $cmd has no decoder formula installed yet.",
                candidateInterpretations = buildCandidateInterpretations(bytes, unitSystem),
                timestampMs = timestampMs,
            )
        }

        if (bytes.size < spec.minBytes) {
            return DiscoveredSensorRecord(
                id = "${unit.id}:$cmd",
                unitId = unit.id,
                unitName = unit.name,
                txHeader = unit.txHeader,
                rxHeader = unit.rxHeader,
                command = cmd,
                sourceType = SensorSourceType.MODE_01,
                category = spec.category,
                label = spec.label,
                status = SensorDecodeStatus.UNDECODED,
                decodedValue = null,
                unit = "",
                rawResponse = rawResponse.trim(),
                payloadHex = payloadHex,
                payloadBytes = bytes,
                formulaNote = spec.formulaNote,
                undecodedReason = "Short payload (${bytes.size} byte(s), expected ≥${spec.minBytes}).",
                candidateInterpretations = buildCandidateInterpretations(bytes, unitSystem),
                timestampMs = timestampMs,
            )
        }

        val reading = runCatching { spec.decoder(bytes, unitSystem) }.getOrNull()
        return if (reading != null) {
            DiscoveredSensorRecord(
                id = "${unit.id}:$cmd",
                unitId = unit.id,
                unitName = unit.name,
                txHeader = unit.txHeader,
                rxHeader = unit.rxHeader,
                command = cmd,
                sourceType = SensorSourceType.MODE_01,
                category = spec.category,
                label = spec.label,
                status = SensorDecodeStatus.DECODED,
                decodedValue = reading.valueText,
                unit = reading.unit,
                rawResponse = rawResponse.trim(),
                payloadHex = payloadHex,
                payloadBytes = bytes,
                formulaNote = spec.formulaNote,
                timestampMs = timestampMs,
            )
        } else {
            DiscoveredSensorRecord(
                id = "${unit.id}:$cmd",
                unitId = unit.id,
                unitName = unit.name,
                txHeader = unit.txHeader,
                rxHeader = unit.rxHeader,
                command = cmd,
                sourceType = SensorSourceType.MODE_01,
                category = spec.category,
                label = spec.label,
                status = SensorDecodeStatus.UNDECODED,
                decodedValue = null,
                unit = "",
                rawResponse = rawResponse.trim(),
                payloadHex = payloadHex,
                payloadBytes = bytes,
                formulaNote = spec.formulaNote,
                undecodedReason = "Decoder returned null for payload format.",
                candidateInterpretations = buildCandidateInterpretations(bytes, unitSystem),
                timestampMs = timestampMs,
            )
        }
    }

    fun decodeUdsDid(
        unit: EcuModuleTarget,
        didHex: String,
        rawResponse: String,
        unitSystem: UnitSystem = UnitSystem.METRIC,
        timestampMs: Long = System.currentTimeMillis(),
    ): DiscoveredSensorRecord? {
        val cleanDid = didHex.uppercase(Locale.US)
        val cmd = "22$cleanDid"
        val prefix = "62$cleanDid"
        val bytes = extractPayloadBytes(cmd, rawResponse, prefix) ?: return null
        val payloadHex = bytes.joinToString(" ") { "%02X".format(java.util.Locale.US, it) }
        val meta = UDS_DID_LABELS[cleanDid]

        // Mirror F4xx DIDs back into standard Mode 01 decoders when applicable
        if (cleanDid.startsWith("F4") && cleanDid.length == 4) {
            val mirroredPid = cleanDid.substring(2).toIntOrNull(16)
            val spec = mirroredPid?.let { MODE_01_SPECS[it] }
            if (spec != null && bytes.size >= spec.minBytes) {
                val reading = runCatching { spec.decoder(bytes, unitSystem) }.getOrNull()
                if (reading != null) {
                    return DiscoveredSensorRecord(
                        id = "${unit.id}:$cmd",
                        unitId = unit.id,
                        unitName = unit.name,
                        txHeader = unit.txHeader,
                        rxHeader = unit.rxHeader,
                        command = cmd,
                        sourceType = SensorSourceType.UDS_22,
                        category = spec.category,
                        label = "${spec.label} (UDS)",
                        status = SensorDecodeStatus.DECODED,
                        decodedValue = reading.valueText,
                        unit = reading.unit,
                        rawResponse = rawResponse.trim(),
                        payloadHex = payloadHex,
                        payloadBytes = bytes,
                        formulaNote = spec.formulaNote,
                        timestampMs = timestampMs,
                    )
                }
            }
        }

        val decoded: Pair<String, String>? = when (cleanDid) {
            "F187", "F188", "F189", "F190", "F191", "F192", "F193", "F194", "F195", "F197" ->
                bytesToPrintableAscii(bytes)?.let { it to "" }
            "F186" -> bytes.firstOrNull()?.let { b ->
                val name = when (b) {
                    1 -> "Default (0x01)"
                    2 -> "Programming (0x02)"
                    3 -> "Extended (0x03)"
                    else -> "Session 0x${"%02X".format(java.util.Locale.US, b)}"
                }
                name to ""
            }
            "F010" -> bytes.lastOrNull()?.let { b -> (if (b == 1) "Locked" else "Unlocked") to "" }
            "2014", "2016" -> bytes.firstOrNull()?.let { fmt(it * 100.0 / 255.0, 1) to "%" }
            "2015" -> if (bytes.size >= 4) {
                val ash = ((bytes[0] shl 8) or bytes[1]) / 10.0
                val dist = ((bytes[2] shl 8) or bytes[3]).toDouble()
                val d = distanceReading(dist, unitSystem)
                "${fmt(ash, 1)} g / ${d.valueText} ${d.unit}" to ""
            } else null
            else -> null
        }

        if (meta != null && decoded != null) {
            return DiscoveredSensorRecord(
                id = "${unit.id}:$cmd",
                unitId = unit.id,
                unitName = unit.name,
                txHeader = unit.txHeader,
                rxHeader = unit.rxHeader,
                command = cmd,
                sourceType = SensorSourceType.UDS_22,
                category = meta.second,
                label = meta.first,
                status = SensorDecodeStatus.DECODED,
                decodedValue = decoded.first,
                unit = decoded.second,
                rawResponse = rawResponse.trim(),
                payloadHex = payloadHex,
                payloadBytes = bytes,
                formulaNote = meta.third,
                timestampMs = timestampMs,
            )
        }

        return DiscoveredSensorRecord(
            id = "${unit.id}:$cmd",
            unitId = unit.id,
            unitName = unit.name,
            txHeader = unit.txHeader,
            rxHeader = unit.rxHeader,
            command = cmd,
            sourceType = SensorSourceType.UDS_22,
            category = meta?.second ?: SensorCategory.RAW_UNKNOWN,
            label = meta?.first ?: "Undecoded DID $cleanDid",
            status = SensorDecodeStatus.UNDECODED,
            decodedValue = null,
            unit = "",
            rawResponse = rawResponse.trim(),
            payloadHex = payloadHex,
            payloadBytes = bytes,
            formulaNote = meta?.third ?: "OEM-specific UDS DID",
            undecodedReason = if (meta == null) {
                "Vendor-specific UDS DID 0x$cleanDid on ${unit.id} has no local definition."
            } else {
                "Payload bytes could not be parsed cleanly as ${meta.third}."
            },
            candidateInterpretations = buildCandidateInterpretations(bytes, unitSystem),
            timestampMs = timestampMs,
        )
    }

    /**
     * Generates practical reverse-engineering hints for undecoded raw byte payloads so
     * users can immediately spot percentages, temperatures, counters, bitfields, or ASCII IDs.
     */
    fun buildCandidateInterpretations(
        bytes: List<Int>,
        unitSystem: UnitSystem = UnitSystem.METRIC,
    ): List<String> {
        if (bytes.isEmpty()) return emptyList()
        val hints = mutableListOf<String>()

        bytesToPrintableAscii(bytes)?.let { ascii ->
            if (ascii.length >= 2) hints.add("ASCII: \"$ascii\"")
        }

        val b0 = bytes[0]
        hints.add("UInt8[0]: $b0 (${fmt(b0 * 100.0 / 255.0, 1)}%)")

        val tempA = tempReading((b0 - 40).toDouble(), unitSystem)
        hints.add("Temp(A−40): ${tempA.valueText}${tempA.unit}")

        if (bytes.size >= 2) {
            val be16 = (bytes[0] shl 8) or bytes[1]
            val le16 = (bytes[1] shl 8) or bytes[0]
            val s16 = be16.toShort().toInt()
            hints.add("UInt16BE: $be16 (LE: $le16)")
            if (s16 < 0) hints.add("Int16BE: $s16")
            hints.add("Div100: ${fmt(be16 / 100.0, 2)}")
        }
        if (bytes.size <= 2) {
            val bits = bytes.joinToString(" ") { it.toString(2).padStart(8, '0') }
            hints.add("Bits: $bits")
        }
        return hints
    }

    private fun bytesToPrintableAscii(bytes: List<Int>): String? {
        if (bytes.isEmpty()) return null
        val sb = StringBuilder()
        var printable = 0
        for (b in bytes) {
            if (b in 0x20..0x7E) {
                sb.append(b.toChar())
                printable++
            } else if (b == 0x00) {
                continue
            } else {
                return null
            }
        }
        val clean = sb.toString().trim()
        return if (clean.isNotEmpty() && printable >= 2) clean else null
    }
}
