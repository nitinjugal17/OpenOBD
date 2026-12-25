package com.example.openobd.domain.pro

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID

@Serializable
enum class CustomWidgetKind(val label: String) {
    VALUE("Readout"),
    BAR("Bar Graph"),
    GAUGE("Dial"),
    BIT_FLAG("Status Flag"),
}

@Serializable
data class CustomEcuParameter(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val requestHex: String, // e.g., "010C", "222014"
    val byteOffset: Int = 0, // byte index after positive response header
    val byteLength: Int = 1, // 1 or 2 bytes
    val bitMask: Int = 0xFF, // used for BIT_FLAG
    val signed: Boolean = false,
    val factor: Double = 1.0,
    val offset: Double = 0.0,
    val unit: String = "",
    val minValue: Double = 0.0,
    val maxValue: Double = 100.0,
    val widgetKind: CustomWidgetKind = CustomWidgetKind.BAR,
    val description: String = "",
    val writeEnabled: Boolean = false,
) {
    /**
     * Decodes a raw OBD/UDS hex response frame into an engineering value using
     * linear scaling: ((raw * factor) + offset).
     */
    fun decodeRawResponse(rawHex: String): Double? {
        val cleaned = rawHex.uppercase().replace(Regex("[^0-9A-F]"), "")
        if (cleaned.length < 4) return null
        val req = requestHex.uppercase().replace(Regex("[^0-9A-F]"), "")
        val headerPrefix = if (req.startsWith("01") && req.length >= 4) {
            "41${req.substring(2, 4)}"
        } else if (req.startsWith("22") && req.length >= 6) {
            "62${req.substring(2, 6)}"
        } else {
            ""
        }
        val payload = if (headerPrefix.isNotEmpty() && cleaned.contains(headerPrefix)) {
            cleaned.substring(cleaned.indexOf(headerPrefix) + headerPrefix.length)
        } else {
            cleaned
        }
        val startChar = byteOffset * 2
        val neededChars = byteLength.coerceIn(1, 2) * 2
        if (payload.length < startChar + neededChars) return null
        var raw = payload.substring(startChar, startChar + neededChars).toIntOrNull(16) ?: return null
        if (byteLength == 1 && bitMask != 0xFF) {
            raw = raw and bitMask
        }
        if (signed) {
            raw = when (byteLength) {
                1 -> if (raw >= 0x80) raw - 0x100 else raw
                else -> if (raw >= 0x8000) raw - 0x10000 else raw
            }
        }
        return raw * factor + offset
    }

    /**
     * Resolves a live value directly from the active VehicleHealthSnapshot for standard SAE Mode 01 PIDs.
     */
    fun resolveFromSnapshot(snapshot: VehicleHealthSnapshot?): Double? {
        if (snapshot == null) return null
        return when (requestHex.uppercase(java.util.Locale.US).trim()) {
            "010C" -> snapshot.rpm
            "010D" -> snapshot.speedKmh
            "0105" -> snapshot.coolantTempC
            "0104" -> snapshot.engineLoadPercent
            "0111" -> snapshot.throttlePercent
            "010B" -> snapshot.mapKpa
            "010F" -> snapshot.intakeAirTempC
            "0106" -> snapshot.stftPercent
            "0107" -> snapshot.ltftPercent
            "0110" -> snapshot.mafGramsPerSec
            "0142" -> snapshot.voltageV
            else -> null
        }
    }

    fun formatValue(value: Double?): String {
        if (value == null) return "--"
        if (widgetKind == CustomWidgetKind.BIT_FLAG) return if (value > 0.0) "ACTIVE" else "OFF"
        val formatted = if (factor < 0.5 || value % 1.0 != 0.0) {
            String.format(Locale.US, "%.1f", value)
        } else {
            value.toInt().toString()
        }
        return if (unit.isBlank()) formatted else "$formatted $unit"
    }

    /** Builds a preview UDS WriteDataByIdentifier (0x2E) frame for inspection in the Data Editor. */
    fun buildWritePreviewHex(targetValue: Double): String? {
        val req = requestHex.uppercase(java.util.Locale.US).replace(Regex("[^0-9A-F]"), "")
        if (!req.startsWith("22") || req.length < 6 || factor == 0.0) return null
        val did = req.substring(2, 6)
        val rawInt = ((targetValue - offset) / factor).toInt()
        val masked = if (byteLength == 2) rawInt and 0xFFFF else rawInt and 0xFF
        val dataHex = if (byteLength == 2) "%04X".format(java.util.Locale.US, masked) else "%02X".format(java.util.Locale.US, masked)
        return "2E$did$dataHex"
    }
}

@Serializable
data class CustomParameterScreen(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String,
    val description: String = "",
    val parameters: List<CustomEcuParameter> = emptyList(),
)

object CustomScreenCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun encodeScreens(screens: List<CustomParameterScreen>): String =
        runCatching { json.encodeToString(screens) }.getOrDefault("[]")

    fun decodeScreens(raw: String?): List<CustomParameterScreen> {
        if (raw.isNullOrBlank()) return defaultScreens()
        return runCatching { json.decodeFromString<List<CustomParameterScreen>>(raw) }
            .getOrElse { defaultScreens() }
            .ifEmpty { defaultScreens() }
    }

    fun defaultScreens(): List<CustomParameterScreen> = listOf(
        CustomParameterScreen(
            id = "scr_powertrain",
            title = "Powertrain Core",
            description = "Key engine load, RPM, cooling & air/fuel trims",
            parameters = listOf(
                CustomEcuParameter("p_rpm", "Engine Speed", "010C", 0, 2, factor = 0.25, unit = "RPM", minValue = 0.0, maxValue = 8000.0, widgetKind = CustomWidgetKind.GAUGE, description = "SAE J1979 PID 0x0C"),
                CustomEcuParameter("p_spd", "Vehicle Speed", "010D", 0, 1, factor = 1.0, unit = "km/h", minValue = 0.0, maxValue = 260.0, widgetKind = CustomWidgetKind.VALUE, description = "SAE J1979 PID 0x0D"),
                CustomEcuParameter("p_ect", "Coolant Temp", "0105", 0, 1, factor = 1.0, offset = -40.0, unit = "°C", minValue = -40.0, maxValue = 130.0, widgetKind = CustomWidgetKind.BAR, description = "SAE J1979 PID 0x05"),
                CustomEcuParameter("p_load", "Engine Load", "0104", 0, 1, factor = 100.0 / 255.0, unit = "%", minValue = 0.0, maxValue = 100.0, widgetKind = CustomWidgetKind.BAR, description = "Calculated load value"),
                CustomEcuParameter("p_stft", "STFT Bank 1", "0106", 0, 1, factor = 100.0 / 128.0, offset = -100.0, unit = "%", minValue = -25.0, maxValue = 25.0, widgetKind = CustomWidgetKind.BAR, description = "Short-term fuel trim"),
                CustomEcuParameter("p_volt", "Battery Voltage", "0142", 0, 2, factor = 0.001, unit = "V", minValue = 10.0, maxValue = 15.5, widgetKind = CustomWidgetKind.VALUE, description = "Control module voltage"),
            ),
        ),
        CustomParameterScreen(
            id = "scr_diesel_dpf",
            title = "Diesel & Aftertreatment",
            description = "UDS DIDs for DPF soot, ash & boost checks",
            parameters = listOf(
                CustomEcuParameter("p_map", "Manifold Pressure", "010B", 0, 1, factor = 1.0, unit = "kPa", minValue = 0.0, maxValue = 255.0, widgetKind = CustomWidgetKind.GAUGE, description = "Intake boost / MAP"),
                CustomEcuParameter("p_iat", "Intake Air Temp", "010F", 0, 1, factor = 1.0, offset = -40.0, unit = "°C", minValue = -20.0, maxValue = 100.0, widgetKind = CustomWidgetKind.BAR, description = "IAT sensor"),
                CustomEcuParameter("p_maf", "Mass Air Flow", "0110", 0, 2, factor = 0.01, unit = "g/s", minValue = 0.0, maxValue = 220.0, widgetKind = CustomWidgetKind.VALUE, description = "MAF sensor flow"),
                CustomEcuParameter("p_soot", "DPF Soot Load", "222014", 0, 1, factor = 100.0 / 255.0, unit = "%", minValue = 0.0, maxValue = 100.0, widgetKind = CustomWidgetKind.BAR, description = "UDS DID 2014 soot estimate", writeEnabled = false),
            ),
        ),
    )
}

@Serializable
data class RecordedParameterFrame(
    val timestampMs: Long,
    val screenId: String,
    val values: Map<String, Double>,
)

@Serializable
data class ScreenRecordingSession(
    val screenTitle: String,
    val startedAtMs: Long,
    val frames: List<RecordedParameterFrame>,
) {
    val durationSec: Double
        get() = if (frames.size < 2) 0.0 else ((frames.last().timestampMs - frames.first().timestampMs) / 1000.0).coerceAtLeast(0.0)

    fun toJson(): String = prettyJson.encodeToString(this)

    companion object {
        private val prettyJson = Json { prettyPrint = true }
    }

    fun toCsv(): String {
        val keys = frames.flatMap { it.values.keys }.distinct().sorted()
        val sb = StringBuilder()
        sb.appendLine("timestamp_ms," + keys.joinToString(","))
        frames.forEach { frame ->
            val row = keys.joinToString(",") { k ->
                frame.values[k]?.let { String.format(Locale.US, "%.2f", it) } ?: ""
            }
            sb.appendLine("${frame.timestampMs},$row")
        }
        return sb.toString().trimEnd()
    }
}

class ScreenRecorderBuffer(private val maxFrames: Int = 600) {
    private val frames = ArrayDeque<RecordedParameterFrame>()
    private var startedAtMs: Long = 0L
    private var activeScreenTitle: String = ""

    fun start(screenTitle: String) {
        frames.clear()
        startedAtMs = System.currentTimeMillis()
        activeScreenTitle = screenTitle
    }

    fun recordFrame(screenId: String, values: Map<String, Double>): Int {
        if (values.isEmpty()) return frames.size
        if (frames.size >= maxFrames) frames.removeFirst()
        frames.addLast(RecordedParameterFrame(System.currentTimeMillis(), screenId, values))
        return frames.size
    }

    fun snapshot(): ScreenRecordingSession = ScreenRecordingSession(
        screenTitle = activeScreenTitle.ifBlank { "Custom Screen" },
        startedAtMs = startedAtMs,
        frames = frames.toList(),
    )

    fun frameCount(): Int = frames.size

    fun clear() {
        frames.clear()
    }
}
