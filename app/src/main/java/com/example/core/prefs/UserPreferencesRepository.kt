package com.example.core.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.design.ThemePreference
import com.example.core.model.SubtitleMode
import com.example.core.model.UserPreferences
import com.example.feature.comprehension.ComprehensionProgress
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
        val COMPREHENSION_SOLVED_IDS = stringSetPreferencesKey("comprehension_solved_ids")
        val COMPREHENSION_CORRECT_COUNT = intPreferencesKey("comprehension_correct_count")
        val COMPREHENSION_ATTEMPT_COUNT = intPreferencesKey("comprehension_attempt_count")
        val COMPREHENSION_CURRENT_STREAK = intPreferencesKey("comprehension_current_streak")
        val COMPREHENSION_BEST_STREAK = intPreferencesKey("comprehension_best_streak")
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

    val comprehensionProgress: Flow<ComprehensionProgress> = dataStore.data.map { prefs ->
        ComprehensionProgress(
            solvedIds = prefs[Keys.COMPREHENSION_SOLVED_IDS] ?: emptySet(),
            correctCount = (prefs[Keys.COMPREHENSION_CORRECT_COUNT] ?: 0).coerceAtLeast(0),
            attemptCount = (prefs[Keys.COMPREHENSION_ATTEMPT_COUNT] ?: 0).coerceAtLeast(0),
            currentStreak = (prefs[Keys.COMPREHENSION_CURRENT_STREAK] ?: 0).coerceAtLeast(0),
            bestStreak = (prefs[Keys.COMPREHENSION_BEST_STREAK] ?: 0).coerceAtLeast(0),
        )
    }

    suspend fun recordComprehensionAttempt(challengeId: String, isCorrect: Boolean) {
        dataStore.edit { prefs ->
            val attempts = (prefs[Keys.COMPREHENSION_ATTEMPT_COUNT] ?: 0) + 1
            val corrects = (prefs[Keys.COMPREHENSION_CORRECT_COUNT] ?: 0) + if (isCorrect) 1 else 0
            val nextStreak = if (isCorrect) {
                (prefs[Keys.COMPREHENSION_CURRENT_STREAK] ?: 0) + 1
            } else {
                0
            }
            val bestStreak = maxOf(prefs[Keys.COMPREHENSION_BEST_STREAK] ?: 0, nextStreak)
            prefs[Keys.COMPREHENSION_ATTEMPT_COUNT] = attempts
            prefs[Keys.COMPREHENSION_CORRECT_COUNT] = corrects
            prefs[Keys.COMPREHENSION_CURRENT_STREAK] = nextStreak
            prefs[Keys.COMPREHENSION_BEST_STREAK] = bestStreak
            if (isCorrect && challengeId.isNotBlank()) {
                val solved = (prefs[Keys.COMPREHENSION_SOLVED_IDS] ?: emptySet()) + challengeId
                prefs[Keys.COMPREHENSION_SOLVED_IDS] = solved
            }
        }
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
