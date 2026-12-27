package com.msls1441.agyclibox.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.msls1441.agyclibox.model.AppSettings
import com.msls1441.agyclibox.model.CrossContainerShareConfig
import com.msls1441.agyclibox.model.InstallProfile
import com.msls1441.agyclibox.model.MirrorSource
import com.msls1441.agyclibox.model.OfflinePackageSpec
import com.msls1441.agyclibox.model.ProxyConfig
import com.msls1441.agyclibox.model.StartupTab
import com.msls1441.agyclibox.model.TerminalAppearance
import com.msls1441.agyclibox.model.ThemeMode
import com.msls1441.agyclibox.model.UpdateChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "agyclibox_settings")

/**
 * DataStore-backed repository for application preferences, onboarding flags, mirror/proxy defaults,
 * offline package fallback config, keep-alive toggles, and terminal appearance.
 */
class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
    private val json: Json = ContainerRepository.DefaultJson,
) {
    constructor(context: Context) : this(context.applicationContext.settingsDataStore)

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        decodeSettings(prefs[KEY_APP_SETTINGS_JSON])
    }

    suspend fun getSnapshot(): AppSettings = settings.first()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val raw = prefs[KEY_APP_SETTINGS_JSON]
            val parsed = decodeSettingsOrNull(raw)
            if (parsed == null && !raw.isNullOrBlank()) {
                prefs[KEY_APP_SETTINGS_JSON_CORRUPT_BACKUP] = raw
                android.util.Log.e("SettingsRepository", "Corrupt app_settings_json backed up before edit")
            }
            val current = parsed ?: AppSettings()
            prefs[KEY_APP_SETTINGS_JSON] = json.encodeToString(transform(current))
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) = updateSettings {
        it.copy(onboardingCompleted = completed)
    }

    suspend fun setPhantomProcessGuideAcked(acked: Boolean) = updateSettings {
        it.copy(phantomProcessGuideAcked = acked)
    }

    suspend fun setDefaultInstallProfile(profile: InstallProfile) = updateSettings {
        it.copy(defaultInstallProfile = profile)
    }

    suspend fun setDefaultMirrorSource(mirror: MirrorSource, customUrl: String = "") = updateSettings {
        it.copy(defaultMirrorSource = mirror, customMirrorUrl = customUrl.trim())
    }

    suspend fun setProxyConfig(proxy: ProxyConfig) = updateSettings {
        it.copy(proxyConfig = proxy)
    }

    suspend fun setOfflineFallback(
        preferOffline: Boolean,
        spec: OfflinePackageSpec? = null,
    ) = updateSettings { current ->
        current.copy(
            preferOfflineFallback = preferOffline,
            lastOfflinePackage = spec ?: current.lastOfflinePackage,
        )
    }

    suspend fun setKeepAlive(
        enabled: Boolean? = null,
        wakeLock: Boolean? = null,
        wifiLock: Boolean? = null,
    ) = updateSettings { current ->
        current.copy(
            keepAliveEnabled = enabled ?: current.keepAliveEnabled,
            wakeLockEnabled = wakeLock ?: current.wakeLockEnabled,
            wifiLockEnabled = wifiLock ?: current.wifiLockEnabled,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = updateSettings {
        it.copy(themeMode = mode)
    }

    suspend fun setLiquidGlassEnabled(enabled: Boolean) = updateSettings {
        it.copy(liquidGlassEnabled = enabled)
    }

    suspend fun setTerminalAppearance(appearance: TerminalAppearance) = updateSettings {
        it.copy(terminalAppearance = appearance)
    }

    suspend fun setStartupTab(tab: StartupTab) = updateSettings {
        it.copy(startupTab = tab)
    }

    suspend fun setAutoLaunchAgyOnTerminalStart(enabled: Boolean) = updateSettings {
        it.copy(autoLaunchAgyOnTerminalStart = enabled)
    }

    suspend fun setAgyLaunchArgs(rawArgs: String) = updateSettings {
        it.copy(agyLaunchArgs = rawArgs.trim())
    }

    suspend fun setCrossContainerShare(config: CrossContainerShareConfig) = updateSettings {
        val cleanedGuest = config.guestPath.trim().ifEmpty { CrossContainerShareConfig.DEFAULT_GUEST_PATH }
        it.copy(crossContainerShare = config.copy(guestPath = cleanedGuest))
    }

    suspend fun setUpdateChannel(channel: UpdateChannel) = updateSettings {
        it.copy(updateChannel = channel, ignoredUpdateTag = "")
    }

    suspend fun setAutoCheckUpdateOnStart(enabled: Boolean) = updateSettings {
        it.copy(autoCheckUpdateOnStart = enabled)
    }

    suspend fun setIgnoredUpdateTag(tag: String) = updateSettings {
        it.copy(ignoredUpdateTag = tag.trim())
    }

    private fun decodeSettingsOrNull(raw: String?): AppSettings? {
        if (raw.isNullOrBlank()) return AppSettings()
        return runCatching { json.decodeFromString<AppSettings>(raw) }.getOrNull()
    }

    private fun decodeSettings(raw: String?): AppSettings =
        decodeSettingsOrNull(raw) ?: run {
            android.util.Log.e("SettingsRepository", "Failed to decode app_settings_json (length=${raw?.length ?: 0})")
            AppSettings()
        }

    companion object {
        private val KEY_APP_SETTINGS_JSON = stringPreferencesKey("app_settings_json")
        private val KEY_APP_SETTINGS_JSON_CORRUPT_BACKUP = stringPreferencesKey("app_settings_json_corrupt_backup")
    }
}
