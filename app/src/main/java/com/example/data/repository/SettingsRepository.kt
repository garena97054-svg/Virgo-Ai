package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.VirgoPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.virgoDataStore: DataStore<Preferences> by preferencesDataStore(name = "virgo_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val PERSONALITY_TONE = stringPreferencesKey("personality_tone")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val SELECTED_VOICE = stringPreferencesKey("selected_voice_name")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val BACKGROUND_LISTENING = booleanPreferencesKey("background_listening_enabled")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val THEME_ACCENT = stringPreferencesKey("theme_accent")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
    }

    val preferencesFlow: Flow<VirgoPreferences> = context.applicationContext.virgoDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            VirgoPreferences(
                preferredLanguage = prefs[Keys.PREFERRED_LANGUAGE] ?: "auto",
                personalityTone = prefs[Keys.PERSONALITY_TONE] ?: "warm",
                speechRate = prefs[Keys.SPEECH_RATE] ?: 0.98f,
                speechPitch = prefs[Keys.SPEECH_PITCH] ?: 1.12f,
                selectedVoiceName = prefs[Keys.SELECTED_VOICE] ?: "",
                wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
                backgroundListeningEnabled = prefs[Keys.BACKGROUND_LISTENING] ?: false,
                memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true,
                themeAccent = prefs[Keys.THEME_ACCENT] ?: "cyan_violet",
                weatherCity = prefs[Keys.WEATHER_CITY] ?: "Kathmandu"
            )
        }

    suspend fun updateLanguage(code: String) {
        context.applicationContext.virgoDataStore.edit { it[Keys.PREFERRED_LANGUAGE] = code }
    }

    suspend fun updatePersonalityTone(tone: String) {
        context.applicationContext.virgoDataStore.edit { it[Keys.PERSONALITY_TONE] = tone }
    }

    suspend fun updateSpeechRate(rate: Float) {
        context.applicationContext.virgoDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.8f) }
    }

    suspend fun updateSpeechPitch(pitch: Float) {
        context.applicationContext.virgoDataStore.edit { it[Keys.SPEECH_PITCH] = pitch.coerceIn(0.7f, 1.6f) }
    }

    suspend fun updateSelectedVoice(voiceName: String) {
        context.applicationContext.virgoDataStore.edit { it[Keys.SELECTED_VOICE] = voiceName }
    }

    suspend fun updateWakeWordEnabled(enabled: Boolean) {
        context.applicationContext.virgoDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun updateBackgroundListening(enabled: Boolean) {
        context.applicationContext.virgoDataStore.edit { it[Keys.BACKGROUND_LISTENING] = enabled }
    }

    suspend fun updateMemoryEnabled(enabled: Boolean) {
        context.applicationContext.virgoDataStore.edit { it[Keys.MEMORY_ENABLED] = enabled }
    }

    suspend fun updateThemeAccent(accent: String) {
        context.applicationContext.virgoDataStore.edit { it[Keys.THEME_ACCENT] = accent }
    }

    suspend fun updateWeatherCity(city: String) {
        context.applicationContext.virgoDataStore.edit {
            it[Keys.WEATHER_CITY] = city.trim().ifBlank { "Kathmandu" }
        }
    }
}
