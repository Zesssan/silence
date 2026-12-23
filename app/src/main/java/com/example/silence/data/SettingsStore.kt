package com.example.silence.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "silence_settings")

data class AppSettings(
    val initialized: Boolean = false,
    val activeTimetableId: Long = 0,
    val defaultTimetableId: Long = 0,
    val silenceEnabled: Boolean = false,
    val autoStartEnabled: Boolean = true,
    val advanceMinutes: Int = 5,
    val silenceMode: String = "vibrate",
    val restoreDelayMinutes: Int = 0,
    val silenceActive: Boolean = false,
    val silenceKey: String = "",
    val silenceEndMillis: Long = 0,
    val previousRingerMode: Int? = null,
    val previousInterruptionFilter: Int? = null,
    val manualRestoreKey: String = "",
    val skippedKeys: Set<String> = emptySet()
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val initialized = booleanPreferencesKey("initialized")
        val activeId = longPreferencesKey("active_timetable")
        val defaultId = longPreferencesKey("default_timetable")
        val silenceEnabled = booleanPreferencesKey("silence_enabled")
        val autoStartEnabled = booleanPreferencesKey("auto_start_enabled")
        val advance = intPreferencesKey("advance_minutes")
        val mode = stringPreferencesKey("silence_mode")
        val restoreDelay = intPreferencesKey("restore_delay")
        val silenceActive = booleanPreferencesKey("silence_active")
        val silenceKey = stringPreferencesKey("silence_key")
        val silenceEnd = longPreferencesKey("silence_end")
        val previousRinger = intPreferencesKey("previous_ringer")
        val previousFilter = intPreferencesKey("previous_filter")
        val manualRestoreKey = stringPreferencesKey("manual_restore_key")
        val skipped = stringSetPreferencesKey("skipped_keys")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { p -> p.toSettings() }

    suspend fun current(): AppSettings = context.settingsDataStore.data.first().toSettings()

    suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.settingsDataStore.edit(block)
    }

    suspend fun setActive(id: Long) = edit { it[Keys.activeId] = id }

    suspend fun setDefault(id: Long) = edit { it[Keys.defaultId] = id }

    suspend fun setSilenceEnabled(enabled: Boolean) = edit { it[Keys.silenceEnabled] = enabled }

    suspend fun setAutoStartEnabled(enabled: Boolean) = edit { it[Keys.autoStartEnabled] = enabled }

    suspend fun updateSilenceConfiguration(
        enabled: Boolean? = null,
        advanceMinutes: Int? = null,
        silenceMode: String? = null,
        restoreDelayMinutes: Int? = null
    ) = edit {
        enabled?.let { value -> it[Keys.silenceEnabled] = value }
        advanceMinutes?.let { value -> it[Keys.advance] = value.coerceIn(0, 30) }
        silenceMode?.let { value -> it[Keys.mode] = value }
        restoreDelayMinutes?.let { value -> it[Keys.restoreDelay] = value.coerceIn(0, 120) }
    }

    suspend fun markInitialized(activeId: Long, defaultId: Long = activeId) = edit {
        it[Keys.initialized] = true
        it[Keys.activeId] = activeId
        it[Keys.defaultId] = defaultId
    }

    suspend fun restoreConfiguration(settings: AppSettings) = edit {
        it[Keys.initialized] = true
        it[Keys.activeId] = settings.activeTimetableId
        it[Keys.defaultId] = settings.defaultTimetableId
        it[Keys.silenceEnabled] = settings.silenceEnabled
        it[Keys.autoStartEnabled] = settings.autoStartEnabled
        it[Keys.advance] = settings.advanceMinutes
        it[Keys.mode] = settings.silenceMode
        it[Keys.restoreDelay] = settings.restoreDelayMinutes
        it[Keys.silenceActive] = false
        it.remove(Keys.silenceKey)
        it.remove(Keys.silenceEnd)
        it.remove(Keys.previousRinger)
        it.remove(Keys.previousFilter)
        it.remove(Keys.manualRestoreKey)
        it.remove(Keys.skipped)
    }

    suspend fun savePreviousState(ringer: Int, filter: Int?, key: String, endMillis: Long) = edit {
        it[Keys.previousRinger] = ringer
        if (filter == null) it.remove(Keys.previousFilter) else it[Keys.previousFilter] = filter
        it[Keys.silenceActive] = true
        it[Keys.silenceKey] = key
        it[Keys.silenceEnd] = endMillis
        it[Keys.manualRestoreKey] = ""
    }

    suspend fun markRestored(manual: Boolean) = edit {
        val key = it[Keys.silenceKey].orEmpty()
        it[Keys.silenceActive] = false
        if (manual && key.isNotEmpty()) it[Keys.manualRestoreKey] = key
    }

    suspend fun skip(key: String) = edit {
        it[Keys.skipped] = (it[Keys.skipped] ?: emptySet()) + key
        if (it[Keys.silenceKey] == key) it[Keys.silenceActive] = false
    }

    companion object {
        fun MutablePreferences.markInitialized(activeId: Long, defaultId: Long) {
            this[Keys.initialized] = true
            this[Keys.activeId] = activeId
            this[Keys.defaultId] = activeId
        }

        fun androidx.datastore.preferences.core.Preferences.toSettings() = AppSettings(
            initialized = this[Keys.initialized] ?: false,
            activeTimetableId = this[Keys.activeId] ?: 0,
            defaultTimetableId = this[Keys.defaultId] ?: 0,
            silenceEnabled = this[Keys.silenceEnabled] ?: false,
            autoStartEnabled = this[Keys.autoStartEnabled] ?: true,
            advanceMinutes = this[Keys.advance] ?: 5,
            silenceMode = this[Keys.mode] ?: "vibrate",
            restoreDelayMinutes = this[Keys.restoreDelay] ?: 0,
            silenceActive = this[Keys.silenceActive] ?: false,
            silenceKey = this[Keys.silenceKey] ?: "",
            silenceEndMillis = this[Keys.silenceEnd] ?: 0,
            previousRingerMode = this[Keys.previousRinger],
            previousInterruptionFilter = this[Keys.previousFilter],
            manualRestoreKey = this[Keys.manualRestoreKey] ?: "",
            skippedKeys = this[Keys.skipped] ?: emptySet()
        )
    }
}
