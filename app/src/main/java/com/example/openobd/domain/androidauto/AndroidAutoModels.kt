package com.example.openobd.domain.androidauto

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

/**
 * Resolution presets negotiated during AAP ServiceDiscovery.
 * Wire codes match `aap_protobuf.service.media.sink.message.VideoCodecResolutionType`.
 */
@Serializable
enum class AaVideoResolution(
    val wireCode: Int,
    val width: Int,
    val height: Int,
    val label: String,
) {
    R_800x480(1, 800, 480, "800×480 (480p)"),
    R_1280x720(2, 1280, 720, "1280×720 (720p)"),
    R_1920x1080(3, 1920, 1080, "1920×1080 (1080p)"),
}

/**
 * Frame-rate presets matching `VideoFrameRateType`.
 */
@Serializable
enum class AaFrameRate(
    val wireCode: Int,
    val fps: Int,
    val label: String,
) {
    FPS_30(2, 30, "30 FPS"),
    FPS_60(1, 60, "60 FPS"),
}

/**
 * Driver position matching `DriverPosition` proto enum.
 */
@Serializable
enum class AaDriverPosition(
    val wireCode: Int,
    val label: String,
    val shortLabel: String,
) {
    RHD(1, "Right-Hand Drive (India / UK)", "RHD"),
    LHD(0, "Left-Hand Drive (US / EU)", "LHD"),
    CENTER(2, "Center Driver", "CTR"),
}

/**
 * Crankshaft-style Day/Night switching mode.
 */
@Serializable
enum class AaDayNightMode(val label: String, val description: String) {
    AUTO_TIME("Auto (Time)", "Night mode between 18:30 and 06:00 local time"),
    AUTO_LIGHT("Auto (Light)", "Night mode when ambient light < 40 lux or headlights on"),
    DAY("Always Day", "Force bright daytime map & UI theme"),
    NIGHT("Always Night", "Force dark nighttime cockpit theme"),
}

/**
 * Active transport mode for the Android Auto Head Unit receiver.
 */
@Serializable
enum class AaTransportMode(val label: String) {
    IDLE("Idle"),
    USB_AOAP("USB Host AOAP"),
    WIRELESS_CLIENT("Wireless TCP Client"),
    WIRELESS_SERVER("Wireless TCP Server (:5277)"),
    BT_RFCOMM("BT RFCOMM Bootstrap"),
    LOOPBACK_TEST("Loopback Self-Test"),
}

/**
 * High-level session lifecycle state shown in the Crankshaft head unit UI.
 */
enum class AaSessionPhase(val label: String) {
    DISCONNECTED("Disconnected"),
    WAITING("Listening / Waiting"),
    CONNECTING("Connecting"),
    VERSION_NEGOTIATION("Version Handshake"),
    TLS_HANDSHAKE("TLS Handshake"),
    SERVICE_DISCOVERY("Service Discovery"),
    PROJECTION_ACTIVE("Projection Active"),
    STOPPING("Stopping"),
    ERROR("Error"),
}

/**
 * Persisted Crankshaft / Android Auto Head Unit configuration.
 */
@Serializable
data class AndroidAutoConfig(
    val resolution: AaVideoResolution = AaVideoResolution.R_1280x720,
    val frameRate: AaFrameRate = AaFrameRate.FPS_30,
    val dpi: Int = 160,
    val driverPosition: AaDriverPosition = AaDriverPosition.RHD,
    val dayNightMode: AaDayNightMode = AaDayNightMode.AUTO_TIME,
    val audioMediaEnabled: Boolean = true,
    val audioGuidanceEnabled: Boolean = true,
    val audioSystemEnabled: Boolean = true,
    val micEnabled: Boolean = true,
    val autoLaunchOnUsb: Boolean = true,
    val keepScreenAwake: Boolean = true,
    val reverseCamMirror: Boolean = true,
    val reverseCamGuidelines: Boolean = true,
    val wirelessHost: String = "127.0.0.1",
    val wirelessPort: Int = DEFAULT_AAP_PORT,
    val wifiHotspotSsid: String = "",
    val wifiHotspotPassword: String = "",
    val customCertLabel: String = "",
    val showDiagnosticHud: Boolean = false,
) {
    fun normalized(): AndroidAutoConfig = copy(
        dpi = dpi.coerceIn(120, 320),
        wirelessHost = wirelessHost.trim().ifBlank { "127.0.0.1" },
        wirelessPort = wirelessPort.takeIf { it in 1..65535 } ?: DEFAULT_AAP_PORT,
        wifiHotspotSsid = wifiHotspotSsid.trim().take(64),
        wifiHotspotPassword = wifiHotspotPassword.take(64),
        customCertLabel = customCertLabel.trim().take(80),
    )

    companion object {
        const val DEFAULT_AAP_PORT = 5277
        val DEFAULT = AndroidAutoConfig()
    }
}

object AndroidAutoConfigCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    fun encode(config: AndroidAutoConfig): String =
        json.encodeToString(config.normalized())

    fun decode(raw: String?): AndroidAutoConfig {
        if (raw.isNullOrBlank()) return AndroidAutoConfig.DEFAULT
        return runCatching { json.decodeFromString<AndroidAutoConfig>(raw).normalized() }
            .getOrDefault(AndroidAutoConfig.DEFAULT)
    }
}

/**
 * Live vehicle telemetry mapped into AAP `SensorBatch` messages.
 */
data class AaSensorSnapshot(
    val speedKmh: Double? = null,
    val rpm: Double? = null,
    val fuelLevelPct: Double? = null,
    val ambientTempC: Double? = null,
    val parkingBrake: Boolean = false,
    val gearCode: Int = AapConstants.GEAR_DRIVE,
    val nightMode: Boolean = false,
    val drivingStatus: Int = AapConstants.DRIVE_STATUS_UNRESTRICTED,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyM: Float? = null,
    val altitudeM: Double? = null,
    val bearingDeg: Float? = null,
    val obdConnected: Boolean = false,
    val headlightsOn: Boolean? = null,
    val sourceLabel: String = "No live vehicle",
) {
    fun speedLabel(): String = speedKmh?.let { String.format(Locale.US, "%.0f km/h", it) } ?: "--"
    fun rpmLabel(): String = rpm?.let { String.format(Locale.US, "%.0f RPM", it) } ?: "--"
    fun fuelLabel(): String = fuelLevelPct?.let { String.format(Locale.US, "%.0f%%", it) } ?: "--"
}

/**
 * Single protocol frame event displayed in the Diagnostics / Frame Log tab.
 */
data class AaFrameLogEntry(
    val timestampMs: Long,
    val direction: String, // "TX" or "RX"
    val channelId: Int,
    val channelName: String,
    val encrypted: Boolean,
    val frameType: String,
    val messageId: Int,
    val summary: String,
    val byteCount: Int,
)

/**
 * Rolling session metrics.
 */
data class AaSessionStats(
    val framesTx: Long = 0L,
    val framesRx: Long = 0L,
    val bytesTx: Long = 0L,
    val bytesRx: Long = 0L,
    val videoFramesDecoded: Long = 0L,
    val audioChunksPlayed: Long = 0L,
    val pingLatencyMs: Long? = null,
    val protocolMajor: Int = 0,
    val protocolMinor: Int = 0,
    val activeChannels: List<Int> = emptyList(),
    val phoneName: String = "",
    val phoneInfo: String = "",
    val lastError: String? = null,
    val isTestMode: Boolean = false,
)

/**
 * Step entry reported by the on-device TCP+TLS+AAP Loopback Self-Test.
 */
data class AaLoopbackStep(
    val name: String,
    val passed: Boolean,
    val detail: String,
)

/**
 * Result of a real socket+TLS+AAP loopback protocol test.
 */
data class AaLoopbackReport(
    val passed: Boolean,
    val elapsedMs: Long,
    val steps: List<AaLoopbackStep>,
    val summary: String,
)

/**
 * Complete UI state exposed by `AndroidAutoController`.
 */
data class AaHeadUnitState(
    val phase: AaSessionPhase = AaSessionPhase.DISCONNECTED,
    val transportMode: AaTransportMode = AaTransportMode.IDLE,
    val statusText: String = "Ready — connect phone via USB AOAP or Wireless :5277",
    val isNightActive: Boolean = true,
    val isReverseCamVisible: Boolean = false,
    val isVideoFocused: Boolean = true,
    val stats: AaSessionStats = AaSessionStats(),
    val sensorSnapshot: AaSensorSnapshot = AaSensorSnapshot(),
    val frameLog: List<AaFrameLogEntry> = emptyList(),
    val certSummary: String = "Generating session certificate…",
    val certIsCustom: Boolean = false,
    val btRfcommListening: Boolean = false,
    val btRfcommStatus: String = "Stopped",
    val tcpServerListening: Boolean = false,
    val loopbackRunning: Boolean = false,
    val loopbackReport: AaLoopbackReport? = null,
    val negotiatedWidth: Int = 1280,
    val negotiatedHeight: Int = 720,
    val attachedUsbPhones: List<String> = emptyList(),
    val audioFocusState: String = "IDLE",
    val navFocusActive: Boolean = false,
    val voiceSessionActive: Boolean = false,
    val ambientLux: Float? = null,
    val videoStreamConfigured: Boolean = false,
)
