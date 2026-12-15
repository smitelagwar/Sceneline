package com.example.core.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.design.ThemePreference
import com.example.core.model.SubtitleMode
import com.example.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.scenePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sceneline_preferences",
)

class UserPreferencesRepository(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.scenePreferencesDataStore)

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val DEFAULT_SUBTITLE_MODE = stringPreferencesKey("default_subtitle_mode")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val STORAGE_QUOTA_MB = intPreferencesKey("storage_quota_mb")
    }

    val preferences: Flow<UserPreferences> = dataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]
            ?.let { raw -> runCatching { ThemePreference.valueOf(raw) }.getOrNull() }
            ?: ThemePreference.SYSTEM
        val speed = (prefs[Keys.DEFAULT_SPEED] ?: 1.0f).coerceIn(0.75f, 1.25f)
        val reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false
        val subMode = prefs[Keys.DEFAULT_SUBTITLE_MODE]
            ?.let { raw -> runCatching { SubtitleMode.valueOf(raw) }.getOrNull() }
            ?: SubtitleMode.EN_TR
        val wifiOnly = prefs[Keys.WIFI_ONLY_DOWNLOADS] ?: true
        val quotaMb = (prefs[Keys.STORAGE_QUOTA_MB] ?: 250).coerceIn(100, 1024)

        UserPreferences(
            themePreference = theme,
            defaultSpeed = speed,
            reducedMotion = reducedMotion,
            defaultSubtitleMode = subMode,
            wifiOnlyDownloads = wifiOnly,
            storageQuotaMb = quotaMb,
        )
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        dataStore.edit { it[Keys.THEME_MODE] = theme.name }
    }

    suspend fun setDefaultSpeed(speed: Float) {
        dataStore.edit { it[Keys.DEFAULT_SPEED] = speed.coerceIn(0.75f, 1.25f) }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        dataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setDefaultSubtitleMode(mode: SubtitleMode) {
        dataStore.edit { it[Keys.DEFAULT_SUBTITLE_MODE] = mode.name }
    }

    suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        dataStore.edit { it[Keys.WIFI_ONLY_DOWNLOADS] = enabled }
    }

    suspend fun setStorageQuotaMb(quotaMb: Int) {
        dataStore.edit { it[Keys.STORAGE_QUOTA_MB] = quotaMb.coerceIn(100, 1024) }
    }
}
