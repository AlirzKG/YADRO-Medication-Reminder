package com.yadro.app.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yadro.app.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>
        by preferencesDataStore(name = "yadro_prefs")

/** All user preferences, stored locally with DataStore. */
data class AppPrefs(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val onboardingDone: Boolean = false,
    val remindersEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    /** Minutes before the scheduled time to show the reminder (0 = on time). */
    val leadMinutes: Int = 0,
    /** Repeat unconfirmed reminders a few times. */
    val repeatEnabled: Boolean = false,
    val repeatIntervalMinutes: Int = 10,
    /** Show the Gregorian date next to the Persian one. */
    val showGregorian: Boolean = false,
    /** v1.1.0: full-screen alarm-style screen at medication time. */
    val alarmScreenEnabled: Boolean = true
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val LEAD_MINUTES = intPreferencesKey("lead_minutes")
        val REPEAT_ENABLED = booleanPreferencesKey("repeat_enabled")
        val REPEAT_INTERVAL = intPreferencesKey("repeat_interval_minutes")
        val SHOW_GREGORIAN = booleanPreferencesKey("show_gregorian")
        val ALARM_SCREEN_ENABLED = booleanPreferencesKey("alarm_screen_enabled")
    }

    val prefs: Flow<AppPrefs> = context.dataStore.data.map { p ->
        AppPrefs(
            themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME] ?: "SYSTEM") }
                .getOrDefault(ThemeMode.SYSTEM),
            onboardingDone = p[Keys.ONBOARDING_DONE] ?: false,
            remindersEnabled = p[Keys.REMINDERS_ENABLED] ?: true,
            soundEnabled = p[Keys.SOUND_ENABLED] ?: true,
            vibrationEnabled = p[Keys.VIBRATION_ENABLED] ?: true,
            leadMinutes = p[Keys.LEAD_MINUTES] ?: 0,
            repeatEnabled = p[Keys.REPEAT_ENABLED] ?: false,
            repeatIntervalMinutes = p[Keys.REPEAT_INTERVAL] ?: 10,
            showGregorian = p[Keys.SHOW_GREGORIAN] ?: false,
            alarmScreenEnabled = p[Keys.ALARM_SCREEN_ENABLED] ?: true
        )
    }

    suspend fun first(): AppPrefs = prefs.first()

    suspend fun setThemeMode(mode: ThemeMode) =
        context.dataStore.edit { it[Keys.THEME] = mode.name }

    suspend fun setOnboardingDone(done: Boolean) =
        context.dataStore.edit { it[Keys.ONBOARDING_DONE] = done }

    suspend fun setRemindersEnabled(enabled: Boolean) =
        context.dataStore.edit { it[Keys.REMINDERS_ENABLED] = enabled }

    suspend fun setSoundEnabled(enabled: Boolean) =
        context.dataStore.edit { it[Keys.SOUND_ENABLED] = enabled }

    suspend fun setVibrationEnabled(enabled: Boolean) =
        context.dataStore.edit { it[Keys.VIBRATION_ENABLED] = enabled }

    suspend fun setLeadMinutes(minutes: Int) =
        context.dataStore.edit { it[Keys.LEAD_MINUTES] = minutes }

    suspend fun setRepeatEnabled(enabled: Boolean) =
        context.dataStore.edit { it[Keys.REPEAT_ENABLED] = enabled }

    suspend fun setRepeatIntervalMinutes(minutes: Int) =
        context.dataStore.edit { it[Keys.REPEAT_INTERVAL] = minutes }

    suspend fun setShowGregorian(enabled: Boolean) =
        context.dataStore.edit { it[Keys.SHOW_GREGORIAN] = enabled }

    suspend fun setAlarmScreenEnabled(enabled: Boolean) =
        context.dataStore.edit { it[Keys.ALARM_SCREEN_ENABLED] = enabled }
}
