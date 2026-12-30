package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cocoSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "coco_ai_preferences"
)

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val language: String = "English",
    val responseStyle: ResponseStyle = ResponseStyle.BALANCED,
    val autoSpeakVoice: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val RESPONSE_STYLE = stringPreferencesKey("response_style")
        val AUTO_SPEAK_VOICE = booleanPreferencesKey("auto_speak_voice")
    }

    val preferencesFlow: Flow<AppPreferences> = context.cocoSettingsDataStore.data.map { prefs ->
        val theme = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] }
            ?: ThemeMode.LIGHT
        val language = prefs[Keys.LANGUAGE] ?: "English"
        val style = ResponseStyle.entries.firstOrNull { it.name == prefs[Keys.RESPONSE_STYLE] }
            ?: ResponseStyle.BALANCED
        val autoSpeak = prefs[Keys.AUTO_SPEAK_VOICE] ?: true
        AppPreferences(
            themeMode = theme,
            language = language,
            responseStyle = style,
            autoSpeakVoice = autoSpeak
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.cocoSettingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguage(language: String) {
        context.cocoSettingsDataStore.edit { it[Keys.LANGUAGE] = language }
    }

    suspend fun setResponseStyle(style: ResponseStyle) {
        context.cocoSettingsDataStore.edit { it[Keys.RESPONSE_STYLE] = style.name }
    }

    suspend fun setAutoSpeakVoice(enabled: Boolean) {
        context.cocoSettingsDataStore.edit { it[Keys.AUTO_SPEAK_VOICE] = enabled }
    }

    companion object {
        val SUPPORTED_LANGUAGES = listOf(
            "English",
            "Tamil",
            "Hindi",
            "Spanish",
            "French",
            "German",
            "Japanese",
            "Arabic"
        )
    }
}
