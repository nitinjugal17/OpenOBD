package com.example.openobd.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.openobd.data.transport.WifiObdTransport
import com.example.openobd.domain.ai.CloudAiConfig
import com.example.openobd.domain.ai.CloudAiProvider
import com.example.openobd.domain.anomaly.UnitSystem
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
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val wifiHost: String = WifiObdTransport.DEFAULT_HOST,
    val wifiPort: Int = WifiObdTransport.DEFAULT_PORT,
    val checkOfficialSourcesDefault: Boolean = true,
    val searchManualsDefault: Boolean = true,
    val isKeyStorageEncrypted: Boolean = true,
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
 * (AES-256-GCM MasterKey). Falls back safely only if Android Keystore throws on a broken emulator.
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
        val unitName = prefs.getString(KEY_UNIT_SYSTEM, UnitSystem.METRIC.name)
        val unit = runCatching { UnitSystem.valueOf(unitName ?: "") }
            .getOrDefault(UnitSystem.METRIC)
        return UserSettings(
            cloudProvider = provider,
            cloudApiKey = prefs.getString(KEY_API_KEY, "").orEmpty(),
            cloudBaseUrl = prefs.getString(KEY_BASE_URL, provider.defaultBaseUrl).orEmpty()
                .ifBlank { provider.defaultBaseUrl },
            cloudModelName = prefs.getString(KEY_MODEL_NAME, provider.defaultModel).orEmpty()
                .ifBlank { provider.defaultModel },
            forceOfflineMode = prefs.getBoolean(KEY_FORCE_OFFLINE, false),
            localModelPath = prefs.getString(KEY_LOCAL_MODEL_PATH, "").orEmpty(),
            localModelDisplayName = prefs.getString(KEY_LOCAL_MODEL_NAME, "").orEmpty(),
            unitSystem = unit,
            wifiHost = prefs.getString(KEY_WIFI_HOST, WifiObdTransport.DEFAULT_HOST)
                .orEmpty().ifBlank { WifiObdTransport.DEFAULT_HOST },
            wifiPort = prefs.getInt(KEY_WIFI_PORT, WifiObdTransport.DEFAULT_PORT),
            checkOfficialSourcesDefault = prefs.getBoolean(KEY_CHECK_OFFICIAL, true),
            searchManualsDefault = prefs.getBoolean(KEY_SEARCH_MANUALS, true),
            isKeyStorageEncrypted = encryptedOk,
        )
    }

    fun updateProvider(provider: CloudAiProvider) {
        val current = _settings.value
        val newBase = provider.defaultBaseUrl
        val newModel = provider.defaultModel
        prefs.edit()
            .putString(KEY_PROVIDER, provider.name)
            .putString(KEY_BASE_URL, newBase)
            .putString(KEY_MODEL_NAME, newModel)
            .apply()
        _settings.value = current.copy(
            cloudProvider = provider,
            cloudBaseUrl = newBase,
            cloudModelName = newModel,
        )
    }

    fun updateCloudCredentials(apiKey: String, baseUrl: String, modelName: String) {
        val cleanBase = baseUrl.trim().ifBlank { _settings.value.cloudProvider.defaultBaseUrl }
        val cleanModel = modelName.trim().ifBlank { _settings.value.cloudProvider.defaultModel }
        val cleanKey = apiKey.trim()
        prefs.edit()
            .putString(KEY_API_KEY, cleanKey)
            .putString(KEY_BASE_URL, cleanBase)
            .putString(KEY_MODEL_NAME, cleanModel)
            .apply()
        _settings.value = _settings.value.copy(
            cloudApiKey = cleanKey,
            cloudBaseUrl = cleanBase,
            cloudModelName = cleanModel,
        )
    }

    fun clearApiKey() {
        prefs.edit().remove(KEY_API_KEY).apply()
        _settings.value = _settings.value.copy(cloudApiKey = "")
    }

    fun setForceOfflineMode(offline: Boolean) {
        prefs.edit().putBoolean(KEY_FORCE_OFFLINE, offline).apply()
        _settings.value = _settings.value.copy(forceOfflineMode = offline)
    }

    fun setLocalModel(path: String, displayName: String) {
        prefs.edit()
            .putString(KEY_LOCAL_MODEL_PATH, path)
            .putString(KEY_LOCAL_MODEL_NAME, displayName)
            .apply()
        _settings.value = _settings.value.copy(localModelPath = path, localModelDisplayName = displayName)
    }

    fun clearLocalModel() {
        prefs.edit()
            .remove(KEY_LOCAL_MODEL_PATH)
            .remove(KEY_LOCAL_MODEL_NAME)
            .apply()
        _settings.value = _settings.value.copy(localModelPath = "", localModelDisplayName = "")
    }

    fun setUnitSystem(unitSystem: UnitSystem) {
        prefs.edit().putString(KEY_UNIT_SYSTEM, unitSystem.name).apply()
        _settings.value = _settings.value.copy(unitSystem = unitSystem)
    }

    fun setWifiEndpoint(host: String, port: Int) {
        val cleanHost = host.trim().ifBlank { WifiObdTransport.DEFAULT_HOST }
        val cleanPort = port.takeIf { it in 1..65535 } ?: WifiObdTransport.DEFAULT_PORT
        prefs.edit()
            .putString(KEY_WIFI_HOST, cleanHost)
            .putInt(KEY_WIFI_PORT, cleanPort)
            .apply()
        _settings.value = _settings.value.copy(wifiHost = cleanHost, wifiPort = cleanPort)
    }

    fun setCheckOfficialSourcesDefault(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CHECK_OFFICIAL, enabled).apply()
        _settings.value = _settings.value.copy(checkOfficialSourcesDefault = enabled)
    }

    fun setSearchManualsDefault(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEARCH_MANUALS, enabled).apply()
        _settings.value = _settings.value.copy(searchManualsDefault = enabled)
    }

    companion object {
        private const val PREFS_NAME = "openobd_secure_prefs"
        private const val FALLBACK_PREFS_NAME = "openobd_prefs_fallback"
        private const val KEY_PROVIDER = "cloud_provider"
        private const val KEY_API_KEY = "cloud_api_key"
        private const val KEY_BASE_URL = "cloud_base_url"
        private const val KEY_MODEL_NAME = "cloud_model_name"
        private const val KEY_FORCE_OFFLINE = "force_offline"
        private const val KEY_LOCAL_MODEL_PATH = "local_model_path"
        private const val KEY_LOCAL_MODEL_NAME = "local_model_name"
        private const val KEY_UNIT_SYSTEM = "unit_system"
        private const val KEY_WIFI_HOST = "wifi_host"
        private const val KEY_WIFI_PORT = "wifi_port"
        private const val KEY_CHECK_OFFICIAL = "check_official_sources"
        private const val KEY_SEARCH_MANUALS = "search_manuals"
    }
}
