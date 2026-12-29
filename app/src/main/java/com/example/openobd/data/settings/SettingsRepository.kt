package com.example.openobd.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.openobd.data.transport.WifiObdTransport
import com.example.openobd.domain.ai.CloudAiConfig
import com.example.openobd.domain.ai.CloudAiProvider
import com.example.openobd.domain.ai.LocalLlmBackend
import com.example.openobd.domain.alerts.TelemetryAlertConfig
import com.example.openobd.domain.alerts.TelemetryAlertConfigCodec
import com.example.openobd.domain.androidauto.AndroidAutoConfig
import com.example.openobd.domain.androidauto.AndroidAutoConfigCodec
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.dashboard.DashboardLayoutCodec
import com.example.openobd.domain.dashboard.DashboardLayoutConfig
import com.example.openobd.domain.dyno.DynoConfigCodec
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.fogvision.FogVisionConfig
import com.example.openobd.domain.fogvision.FogVisionConfigCodec
import com.example.openobd.domain.oil.OilServiceProfile
import com.example.openobd.domain.oil.OilServiceProfileCodec
import com.example.openobd.domain.toll.TollCorridor
import com.example.openobd.domain.toll.TollSessionState
import com.example.openobd.domain.toll.TollStorageCodec
import com.example.openobd.domain.tpms.SavedTpmsSensor
import com.example.openobd.domain.tpms.SavedTpmsSensorsCodec
import com.example.openobd.domain.tpms.TireLoadConfig
import com.example.openobd.domain.tpms.TpmsMonitoringConfig
import com.example.openobd.domain.vitals.VitalLogRetentionConfig
import com.example.openobd.domain.vitals.VitalLogRetentionConfigCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UserSettings(
    val cloudProvider: CloudAiProvider = CloudAiProvider.GEMINI,
    val cloudApiKey: String = "",
    val cloudBaseUrl: String = CloudAiProvider.GEMINI.defaultBaseUrl,
    val cloudModelName: String = CloudAiProvider.GEMINI.defaultModel,
    val forceOfflineMode: Boolean = false,
    val localModelPath: String = "",
    val localModelDisplayName: String = "",
    val localModelSizeBytes: Long = 0L,
    val localModelBackend: LocalLlmBackend = LocalLlmBackend.AUTO,
    val localModelMaxTokens: Int = 1024,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val wifiHost: String = WifiObdTransport.DEFAULT_HOST,
    val wifiPort: Int = WifiObdTransport.DEFAULT_PORT,
    val usbBaudRate: Int = com.example.openobd.domain.transport.UsbElmCatalog.BAUD_AUTO,
    val checkOfficialSourcesDefault: Boolean = true,
    val searchManualsDefault: Boolean = true,
    val isKeyStorageEncrypted: Boolean = true,
    val dashboardLayout: DashboardLayoutConfig = DashboardLayoutConfig.DEFAULT,
    val dynoConfig: DynoVehicleConfig = DynoVehicleConfig.DEFAULT,
    val selectedLanguageCode: String = "en",
    val customScreensJson: String = "",
    val alertConfig: TelemetryAlertConfig = TelemetryAlertConfig.DEFAULT,
    val immersiveFullScreen: Boolean = false,
    val keepScreenAwake: Boolean = true,
    val showOverLockScreen: Boolean = false,
    val touchLockHoldMs: Int = 1500,
    val simpleModeEnabled: Boolean = true,
    val dtcClearLocked: Boolean = true,
    val savedTpmsSensors: List<SavedTpmsSensor> = emptyList(),
    val tpmsMonitoringConfig: TpmsMonitoringConfig = TpmsMonitoringConfig(),
    val tpmsLoadConfig: TireLoadConfig? = null,
    val oilServiceProfile: OilServiceProfile = OilServiceProfile(),
    val tollSessionState: TollSessionState = TollSessionState(),
    val customTollCorridors: List<TollCorridor> = emptyList(),
    val fogVisionConfig: FogVisionConfig = FogVisionConfig.DEFAULT,
    val vitalSnapshotConfig: VitalLogRetentionConfig = VitalLogRetentionConfig.DEFAULT,
    val androidAutoConfig: AndroidAutoConfig = AndroidAutoConfig.DEFAULT,
    val repairGuideApiKey: String = "",
    val repairGuideBaseUrl: String = com.example.openobd.domain.vpic.RepairGuideParser.DEFAULT_IFIXIT_BASE_URL,
    val nexarAccessToken: String = "",
    val digikeyClientId: String = "",
    val digikeyAccessToken: String = "",
    val obscuraConfig: com.example.openobd.domain.obscura.ObscuraConfig =
        com.example.openobd.domain.obscura.ObscuraConfig(),
    val embeddedObscuraConfig: com.example.openobd.domain.obscura.EmbeddedObscuraConfig =
        com.example.openobd.domain.obscura.EmbeddedObscuraConfig(),
) {
    fun toCloudAiConfig() = CloudAiConfig(
        provider = cloudProvider,
        apiKey = cloudApiKey,
        baseUrl = cloudBaseUrl,
        modelName = cloudModelName,
    )
}

/**
 * Stores user-supplied Cloud AI API keys securely using EncryptedSharedPreferences
 * (AES-256-GCM MasterKey). Falls back safely only if Android Keystore is unavailable.
 */
class SettingsRepository(context: Context) {

    private var encryptedOk = true
    private val prefs: SharedPreferences = createSecurePrefs(context.applicationContext)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    @Suppress("DEPRECATION")
    private fun createSecurePrefs(appContext: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (_: Throwable) {
            encryptedOk = false
            appContext.getSharedPreferences(FALLBACK_PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    private fun load(): UserSettings {
        val providerName = prefs.getString(KEY_PROVIDER, CloudAiProvider.GEMINI.name)
        val provider = runCatching { CloudAiProvider.valueOf(providerName ?: "") }
            .getOrDefault(CloudAiProvider.GEMINI)
        val legacyKey = prefs.getString(KEY_API_KEY, "").orEmpty()
        val activeApiKey = readKeyForProvider(provider, legacyKey, migrateLegacy = true)
        val unitName = prefs.getString(KEY_UNIT_SYSTEM, UnitSystem.METRIC.name)
        val unit = runCatching { UnitSystem.valueOf(unitName ?: "") }
            .getOrDefault(UnitSystem.METRIC)
        val layoutRaw = prefs.getString(KEY_DASHBOARD_LAYOUT, null)
        val localBackendName = prefs.getString(KEY_LOCAL_MODEL_BACKEND, LocalLlmBackend.AUTO.name)
        val localBackend = runCatching { LocalLlmBackend.valueOf(localBackendName ?: "") }
            .getOrDefault(LocalLlmBackend.AUTO)
        val localMaxTokens = prefs.getInt(KEY_LOCAL_MODEL_MAX_TOKENS, 1024).coerceIn(512, 2048)
        return UserSettings(
            cloudProvider = provider,
            cloudApiKey = activeApiKey,
            cloudBaseUrl = prefs.getString(KEY_BASE_URL, provider.defaultBaseUrl).orEmpty()
                .ifBlank { provider.defaultBaseUrl },
            cloudModelName = prefs.getString(KEY_MODEL_NAME, provider.defaultModel).orEmpty()
                .ifBlank { provider.defaultModel },
            forceOfflineMode = prefs.getBoolean(KEY_FORCE_OFFLINE, false),
            localModelPath = prefs.getString(KEY_LOCAL_MODEL_PATH, "").orEmpty(),
            localModelDisplayName = prefs.getString(KEY_LOCAL_MODEL_NAME, "").orEmpty(),
            localModelSizeBytes = prefs.getLong(KEY_LOCAL_MODEL_SIZE, 0L).coerceAtLeast(0L),
            localModelBackend = localBackend,
            localModelMaxTokens = localMaxTokens,
            unitSystem = unit,
            wifiHost = prefs.getString(KEY_WIFI_HOST, WifiObdTransport.DEFAULT_HOST)
                .orEmpty().ifBlank { WifiObdTransport.DEFAULT_HOST },
            wifiPort = prefs.getInt(KEY_WIFI_PORT, WifiObdTransport.DEFAULT_PORT),
            usbBaudRate = prefs.getInt(KEY_USB_BAUD_RATE, com.example.openobd.domain.transport.UsbElmCatalog.BAUD_AUTO),
            checkOfficialSourcesDefault = prefs.getBoolean(KEY_CHECK_OFFICIAL, true),
            searchManualsDefault = prefs.getBoolean(KEY_SEARCH_MANUALS, true),
            isKeyStorageEncrypted = encryptedOk,
            dashboardLayout = DashboardLayoutCodec.decode(layoutRaw),
            dynoConfig = DynoConfigCodec.decode(prefs.getString(KEY_DYNO_CONFIG, null)),
            selectedLanguageCode = prefs.getString(KEY_LANGUAGE_CODE, "en").orEmpty().ifBlank { "en" },
            customScreensJson = prefs.getString(KEY_CUSTOM_SCREENS, "").orEmpty(),
            alertConfig = TelemetryAlertConfigCodec.decode(prefs.getString(KEY_ALERT_CONFIG, null)),
            immersiveFullScreen = prefs.getBoolean(KEY_IMMERSIVE_FULLSCREEN, false),
            keepScreenAwake = prefs.getBoolean(KEY_KEEP_SCREEN_AWAKE, true),
            showOverLockScreen = prefs.getBoolean(KEY_SHOW_OVER_LOCKSCREEN, false),
            touchLockHoldMs = prefs.getInt(KEY_TOUCH_LOCK_HOLD_MS, 1500).coerceIn(1000, 3000),
            simpleModeEnabled = prefs.getBoolean(KEY_SIMPLE_MODE, true),
            dtcClearLocked = prefs.getBoolean(KEY_DTC_CLEAR_LOCKED, true),
            savedTpmsSensors = SavedTpmsSensorsCodec.decode(prefs.getString(KEY_SAVED_TPMS_SENSORS, null)),
            tpmsMonitoringConfig = SavedTpmsSensorsCodec.decodeMonitoringConfig(prefs.getString(KEY_TPMS_MONITORING_CONFIG, null)),
            tpmsLoadConfig = SavedTpmsSensorsCodec.decodeLoadConfig(prefs.getString(KEY_TPMS_LOAD_CONFIG, null)),
            oilServiceProfile = OilServiceProfileCodec.decode(prefs.getString(KEY_OIL_SERVICE_PROFILE, null)),
            tollSessionState = TollStorageCodec.decodeSession(prefs.getString(KEY_TOLL_SESSION, null)),
            customTollCorridors = TollStorageCodec.decodeCorridors(prefs.getString(KEY_TOLL_CUSTOM_CORRIDORS, null)),
            fogVisionConfig = FogVisionConfigCodec.decode(prefs.getString(KEY_FOG_VISION_CONFIG, null)),
            vitalSnapshotConfig = VitalLogRetentionConfigCodec.decode(prefs.getString(KEY_VITAL_SNAPSHOT_CONFIG, null)),
            androidAutoConfig = AndroidAutoConfigCodec.decode(prefs.getString(KEY_ANDROID_AUTO_CONFIG, null)),
            repairGuideApiKey = prefs.getString(KEY_REPAIR_GUIDE_API_KEY, "").orEmpty(),
            repairGuideBaseUrl = prefs.getString(KEY_REPAIR_GUIDE_BASE_URL, com.example.openobd.domain.vpic.RepairGuideParser.DEFAULT_IFIXIT_BASE_URL)
                .orEmpty().ifBlank { com.example.openobd.domain.vpic.RepairGuideParser.DEFAULT_IFIXIT_BASE_URL },
            nexarAccessToken = prefs.getString(KEY_NEXAR_ACCESS_TOKEN, "").orEmpty(),
            digikeyClientId = prefs.getString(KEY_DIGIKEY_CLIENT_ID, "").orEmpty(),
            digikeyAccessToken = prefs.getString(KEY_DIGIKEY_ACCESS_TOKEN, "").orEmpty(),
            obscuraConfig = com.example.openobd.domain.obscura.ObscuraConfigCodec.decode(
                prefs.getString(KEY_OBSCURA_CONFIG, null)
            ),
            embeddedObscuraConfig = com.example.openobd.domain.obscura.EmbeddedObscuraConfigCodec.decode(
                prefs.getString(KEY_EMBEDDED_OBSCURA_CONFIG, null)
            ),
        )
    }

    fun updateProvider(provider: CloudAiProvider) {
        val current = _settings.value
        if (current.cloudProvider == provider) return
        val newBase = provider.defaultBaseUrl
        val newModel = provider.defaultModel
        val providerKey = readKeyForProvider(provider, legacyKey = "", migrateLegacy = false)
        prefs.edit {
            putString(KEY_PROVIDER, provider.name)
            putString(KEY_BASE_URL, newBase)
            putString(KEY_MODEL_NAME, newModel)
            putString(KEY_API_KEY, providerKey)
        }
        _settings.value = current.copy(
            cloudProvider = provider,
            cloudApiKey = providerKey,
            cloudBaseUrl = newBase,
            cloudModelName = newModel,
        )
    }

    fun updateCloudCredentials(apiKey: String, baseUrl: String, modelName: String) {
        val current = _settings.value
        val cleanBase = baseUrl.trim().ifBlank { current.cloudProvider.defaultBaseUrl }
        val cleanModel = modelName.trim().ifBlank { current.cloudProvider.defaultModel }
        val cleanKey = apiKey.trim()
        prefs.edit {
            putString(apiKeyPrefFor(current.cloudProvider), cleanKey)
            putString(KEY_API_KEY, cleanKey)
            putString(KEY_BASE_URL, cleanBase)
            putString(KEY_MODEL_NAME, cleanModel)
        }
        _settings.value = current.copy(
            cloudApiKey = cleanKey,
            cloudBaseUrl = cleanBase,
            cloudModelName = cleanModel,
        )
    }

    fun clearApiKey() {
        val current = _settings.value
        prefs.edit {
            remove(apiKeyPrefFor(current.cloudProvider))
            remove(KEY_API_KEY)
        }
        _settings.value = current.copy(cloudApiKey = "")
    }

    private fun apiKeyPrefFor(provider: CloudAiProvider): String = when (provider) {
        CloudAiProvider.GEMINI -> KEY_API_KEY_GEMINI
        CloudAiProvider.OPENAI_COMPATIBLE -> KEY_API_KEY_OPENAI
    }

    private fun readKeyForProvider(
        provider: CloudAiProvider,
        legacyKey: String,
        migrateLegacy: Boolean,
    ): String {
        val scopedPref = apiKeyPrefFor(provider)
        val scoped = prefs.getString(scopedPref, null)
        if (scoped != null) return scoped
        if (migrateLegacy && legacyKey.isNotBlank()) {
            prefs.edit { putString(scopedPref, legacyKey) }
            return legacyKey
        }
        return ""
    }

    fun setForceOfflineMode(offline: Boolean) {
        prefs.edit { putBoolean(KEY_FORCE_OFFLINE, offline) }
        _settings.value = _settings.value.copy(forceOfflineMode = offline)
    }

    fun setLocalModel(path: String, displayName: String, sizeBytes: Long = 0L) {
        val safeSize = sizeBytes.coerceAtLeast(0L)
        prefs.edit {
            putString(KEY_LOCAL_MODEL_PATH, path)
            putString(KEY_LOCAL_MODEL_NAME, displayName)
            putLong(KEY_LOCAL_MODEL_SIZE, safeSize)
        }
        _settings.value = _settings.value.copy(
            localModelPath = path,
            localModelDisplayName = displayName,
            localModelSizeBytes = safeSize,
        )
    }

    fun setLocalModelBackend(backend: LocalLlmBackend) {
        prefs.edit { putString(KEY_LOCAL_MODEL_BACKEND, backend.name) }
        _settings.value = _settings.value.copy(localModelBackend = backend)
    }

    fun setLocalModelMaxTokens(maxTokens: Int) {
        val safe = maxTokens.coerceIn(512, 2048)
        prefs.edit { putInt(KEY_LOCAL_MODEL_MAX_TOKENS, safe) }
        _settings.value = _settings.value.copy(localModelMaxTokens = safe)
    }

    fun clearLocalModel() {
        prefs.edit {
            remove(KEY_LOCAL_MODEL_PATH)
            remove(KEY_LOCAL_MODEL_NAME)
            remove(KEY_LOCAL_MODEL_SIZE)
        }
        _settings.value = _settings.value.copy(
            localModelPath = "",
            localModelDisplayName = "",
            localModelSizeBytes = 0L,
        )
    }

    fun setUnitSystem(unitSystem: UnitSystem) {
        prefs.edit { putString(KEY_UNIT_SYSTEM, unitSystem.name) }
        _settings.value = _settings.value.copy(unitSystem = unitSystem)
    }

    fun setWifiEndpoint(host: String, port: Int) {
        val cleanHost = host.trim().ifBlank { WifiObdTransport.DEFAULT_HOST }
        val cleanPort = port.takeIf { it in 1..65535 } ?: WifiObdTransport.DEFAULT_PORT
        prefs.edit {
            putString(KEY_WIFI_HOST, cleanHost)
            putInt(KEY_WIFI_PORT, cleanPort)
        }
        _settings.value = _settings.value.copy(wifiHost = cleanHost, wifiPort = cleanPort)
    }

    fun setUsbBaudRate(baudRate: Int) {
        val safe = if (baudRate <= 0) {
            com.example.openobd.domain.transport.UsbElmCatalog.BAUD_AUTO
        } else {
            baudRate
        }
        prefs.edit { putInt(KEY_USB_BAUD_RATE, safe) }
        _settings.value = _settings.value.copy(usbBaudRate = safe)
    }

    fun setCheckOfficialSourcesDefault(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_CHECK_OFFICIAL, enabled) }
        _settings.value = _settings.value.copy(checkOfficialSourcesDefault = enabled)
    }

    fun setSearchManualsDefault(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SEARCH_MANUALS, enabled) }
        _settings.value = _settings.value.copy(searchManualsDefault = enabled)
    }

    fun updateDashboardLayout(config: DashboardLayoutConfig) {
        val normalized = config.normalized()
        val encoded = DashboardLayoutCodec.encode(normalized)
        prefs.edit { putString(KEY_DASHBOARD_LAYOUT, encoded) }
        _settings.value = _settings.value.copy(dashboardLayout = normalized)
    }

    fun resetDashboardLayout() {
        prefs.edit { remove(KEY_DASHBOARD_LAYOUT) }
        _settings.value = _settings.value.copy(dashboardLayout = DashboardLayoutConfig.DEFAULT)
    }

    fun updateDynoConfig(config: DynoVehicleConfig) {
        val normalized = config.normalized()
        val encoded = DynoConfigCodec.encode(normalized)
        prefs.edit { putString(KEY_DYNO_CONFIG, encoded) }
        _settings.value = _settings.value.copy(dynoConfig = normalized)
    }

    fun setLanguageCode(code: String) {
        val clean = code.trim().lowercase(java.util.Locale.US).ifBlank { "en" }
        prefs.edit { putString(KEY_LANGUAGE_CODE, clean) }
        _settings.value = _settings.value.copy(selectedLanguageCode = clean)
    }

    fun saveCustomScreensJson(rawJson: String) {
        prefs.edit { putString(KEY_CUSTOM_SCREENS, rawJson) }
        _settings.value = _settings.value.copy(customScreensJson = rawJson)
    }

    fun updateAlertConfig(config: TelemetryAlertConfig) {
        prefs.edit { putString(KEY_ALERT_CONFIG, TelemetryAlertConfigCodec.encode(config)) }
        _settings.value = _settings.value.copy(alertConfig = config)
    }

    fun setImmersiveFullScreen(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_IMMERSIVE_FULLSCREEN, enabled) }
        _settings.value = _settings.value.copy(immersiveFullScreen = enabled)
    }

    fun setKeepScreenAwake(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_KEEP_SCREEN_AWAKE, enabled) }
        _settings.value = _settings.value.copy(keepScreenAwake = enabled)
    }

    fun setShowOverLockScreen(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SHOW_OVER_LOCKSCREEN, enabled) }
        _settings.value = _settings.value.copy(showOverLockScreen = enabled)
    }

    fun setTouchLockHoldMs(holdMs: Int) {
        val safe = holdMs.coerceIn(1000, 3000)
        prefs.edit { putInt(KEY_TOUCH_LOCK_HOLD_MS, safe) }
        _settings.value = _settings.value.copy(touchLockHoldMs = safe)
    }

    fun setSimpleModeEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SIMPLE_MODE, enabled) }
        _settings.value = _settings.value.copy(simpleModeEnabled = enabled)
    }

    fun setDtcClearLocked(locked: Boolean) {
        prefs.edit { putBoolean(KEY_DTC_CLEAR_LOCKED, locked) }
        _settings.value = _settings.value.copy(dtcClearLocked = locked)
    }

    fun updateSavedTpmsSensors(sensors: List<SavedTpmsSensor>) {
        prefs.edit { putString(KEY_SAVED_TPMS_SENSORS, SavedTpmsSensorsCodec.encode(sensors)) }
        _settings.value = _settings.value.copy(savedTpmsSensors = sensors)
    }

    fun updateTpmsMonitoringConfig(config: TpmsMonitoringConfig) {
        prefs.edit { putString(KEY_TPMS_MONITORING_CONFIG, SavedTpmsSensorsCodec.encodeMonitoringConfig(config)) }
        _settings.value = _settings.value.copy(tpmsMonitoringConfig = config)
    }

    fun updateTpmsLoadConfig(config: TireLoadConfig) {
        prefs.edit { putString(KEY_TPMS_LOAD_CONFIG, SavedTpmsSensorsCodec.encodeLoadConfig(config)) }
        _settings.value = _settings.value.copy(tpmsLoadConfig = config)
    }

    fun updateOilServiceProfile(profile: OilServiceProfile) {
        prefs.edit { putString(KEY_OIL_SERVICE_PROFILE, OilServiceProfileCodec.encode(profile)) }
        _settings.value = _settings.value.copy(oilServiceProfile = profile)
    }

    fun updateTollSessionState(session: TollSessionState) {
        prefs.edit { putString(KEY_TOLL_SESSION, TollStorageCodec.encodeSession(session)) }
        _settings.value = _settings.value.copy(tollSessionState = session)
    }

    fun updateCustomTollCorridors(corridors: List<TollCorridor>) {
        prefs.edit { putString(KEY_TOLL_CUSTOM_CORRIDORS, TollStorageCodec.encodeCorridors(corridors)) }
        _settings.value = _settings.value.copy(customTollCorridors = corridors)
    }

    fun updateFogVisionConfig(config: FogVisionConfig) {
        val norm = config.normalized()
        prefs.edit { putString(KEY_FOG_VISION_CONFIG, FogVisionConfigCodec.encode(norm)) }
        _settings.value = _settings.value.copy(fogVisionConfig = norm)
    }

    fun updateVitalSnapshotConfig(config: VitalLogRetentionConfig) {
        val norm = config.normalized()
        prefs.edit { putString(KEY_VITAL_SNAPSHOT_CONFIG, VitalLogRetentionConfigCodec.encode(norm)) }
        _settings.value = _settings.value.copy(vitalSnapshotConfig = norm)
    }

    fun updateAndroidAutoConfig(config: AndroidAutoConfig) {
        val norm = config.normalized()
        prefs.edit { putString(KEY_ANDROID_AUTO_CONFIG, AndroidAutoConfigCodec.encode(norm)) }
        _settings.value = _settings.value.copy(androidAutoConfig = norm)
    }

    fun updateRepairGuideConfig(apiKey: String, baseUrl: String) {
        val cleanKey = apiKey.trim()
        val cleanUrl = com.example.openobd.domain.vpic.RepairGuideParser.sanitizeBaseUrl(baseUrl)
        prefs.edit {
            putString(KEY_REPAIR_GUIDE_API_KEY, cleanKey)
            putString(KEY_REPAIR_GUIDE_BASE_URL, cleanUrl)
        }
        _settings.value = _settings.value.copy(repairGuideApiKey = cleanKey, repairGuideBaseUrl = cleanUrl)
    }

    fun updateElectronicsApiKeys(
        nexarToken: String,
        digikeyClientId: String,
        digikeyToken: String,
    ) {
        val cleanNexar = nexarToken.trim()
        val cleanDkId = digikeyClientId.trim()
        val cleanDkTok = digikeyToken.trim()
        prefs.edit {
            putString(KEY_NEXAR_ACCESS_TOKEN, cleanNexar)
            putString(KEY_DIGIKEY_CLIENT_ID, cleanDkId)
            putString(KEY_DIGIKEY_ACCESS_TOKEN, cleanDkTok)
        }
        _settings.value = _settings.value.copy(
            nexarAccessToken = cleanNexar,
            digikeyClientId = cleanDkId,
            digikeyAccessToken = cleanDkTok,
        )
    }

    fun updateObscuraConfig(config: com.example.openobd.domain.obscura.ObscuraConfig) {
        val norm = config.normalized()
        prefs.edit {
            putString(KEY_OBSCURA_CONFIG, com.example.openobd.domain.obscura.ObscuraConfigCodec.encode(norm))
        }
        _settings.value = _settings.value.copy(obscuraConfig = norm)
    }

    fun updateEmbeddedObscuraConfig(config: com.example.openobd.domain.obscura.EmbeddedObscuraConfig) {
        val norm = config.normalized()
        prefs.edit {
            putString(KEY_EMBEDDED_OBSCURA_CONFIG, com.example.openobd.domain.obscura.EmbeddedObscuraConfigCodec.encode(norm))
        }
        _settings.value = _settings.value.copy(embeddedObscuraConfig = norm)
    }

    companion object {
        private const val PREFS_NAME = "openobd_secure_prefs"
        private const val FALLBACK_PREFS_NAME = "openobd_prefs_fallback"
        private const val KEY_PROVIDER = "cloud_provider"
        private const val KEY_API_KEY = "cloud_api_key"
        private const val KEY_API_KEY_GEMINI = "cloud_api_key_gemini"
        private const val KEY_API_KEY_OPENAI = "cloud_api_key_openai"
        private const val KEY_BASE_URL = "cloud_base_url"
        private const val KEY_MODEL_NAME = "cloud_model_name"
        private const val KEY_FORCE_OFFLINE = "force_offline"
        private const val KEY_LOCAL_MODEL_PATH = "local_model_path"
        private const val KEY_LOCAL_MODEL_NAME = "local_model_name"
        private const val KEY_LOCAL_MODEL_SIZE = "local_model_size_bytes"
        private const val KEY_LOCAL_MODEL_BACKEND = "local_model_backend"
        private const val KEY_LOCAL_MODEL_MAX_TOKENS = "local_model_max_tokens"
        private const val KEY_UNIT_SYSTEM = "unit_system"
        private const val KEY_WIFI_HOST = "wifi_host"
        private const val KEY_WIFI_PORT = "wifi_port"
        private const val KEY_USB_BAUD_RATE = "usb_baud_rate"
        private const val KEY_CHECK_OFFICIAL = "check_official_sources"
        private const val KEY_SEARCH_MANUALS = "search_manuals"
        private const val KEY_DASHBOARD_LAYOUT = "dashboard_layout_json"
        private const val KEY_DYNO_CONFIG = "dyno_vehicle_config_json"
        private const val KEY_LANGUAGE_CODE = "selected_language_code"
        private const val KEY_CUSTOM_SCREENS = "custom_ecu_screens_json"
        private const val KEY_ALERT_CONFIG = "telemetry_alert_config_json"
        private const val KEY_IMMERSIVE_FULLSCREEN = "immersive_full_screen"
        private const val KEY_KEEP_SCREEN_AWAKE = "keep_screen_awake_always_on"
        private const val KEY_SHOW_OVER_LOCKSCREEN = "show_over_lock_screen"
        private const val KEY_TOUCH_LOCK_HOLD_MS = "touch_lock_hold_ms"
        private const val KEY_SIMPLE_MODE = "simple_mode_enabled"
        private const val KEY_DTC_CLEAR_LOCKED = "dtc_clear_safety_locked"
        private const val KEY_SAVED_TPMS_SENSORS = "saved_tpms_sensors_json"
        private const val KEY_TPMS_MONITORING_CONFIG = "tpms_monitoring_config_json"
        private const val KEY_TPMS_LOAD_CONFIG = "tpms_load_config_json"
        private const val KEY_OIL_SERVICE_PROFILE = "oil_service_profile_json"
        private const val KEY_TOLL_SESSION = "toll_time_check_session_json"
        private const val KEY_TOLL_CUSTOM_CORRIDORS = "toll_custom_corridors_json"
        private const val KEY_FOG_VISION_CONFIG = "fog_vision_config_json"
        private const val KEY_VITAL_SNAPSHOT_CONFIG = "vital_snapshot_config_json"
        private const val KEY_ANDROID_AUTO_CONFIG = "android_auto_config_json"
        private const val KEY_REPAIR_GUIDE_API_KEY = "repair_guide_api_key"
        private const val KEY_REPAIR_GUIDE_BASE_URL = "repair_guide_base_url"
        private const val KEY_NEXAR_ACCESS_TOKEN = "nexar_access_token"
        private const val KEY_DIGIKEY_CLIENT_ID = "digikey_client_id"
        private const val KEY_DIGIKEY_ACCESS_TOKEN = "digikey_access_token"
        private const val KEY_OBSCURA_CONFIG = "obscura_mcp_config_json"
        private const val KEY_EMBEDDED_OBSCURA_CONFIG = "embedded_obscura_mcp_config_json"
    }
}
