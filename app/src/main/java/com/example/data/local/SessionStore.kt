package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.RepeatMode
import com.example.data.model.UserSession
import com.example.ui.theme.AccentPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.naadaDataStore: DataStore<Preferences> by preferencesDataStore(name = "naada_prefs")

class SessionStore(private val context: Context) {

    companion object {
        const val DEFAULT_BASE_URL = "https://mehfil-fm.onrender.com"

        private val KEY_COOKIE = stringPreferencesKey("auth_cookie")
        private val KEY_USERNAME = stringPreferencesKey("auth_username")
        private val KEY_DISPLAY_NAME = stringPreferencesKey("auth_display_name")
        private val KEY_IS_AUTH = booleanPreferencesKey("auth_is_authenticated")
        private val KEY_THEME_ID = stringPreferencesKey("ui_theme_id")
        private val KEY_VOLUME = floatPreferencesKey("player_volume")
        private val KEY_SHUFFLE = booleanPreferencesKey("player_shuffle")
        private val KEY_REPEAT = stringPreferencesKey("player_repeat")
        private val KEY_HOME_CACHE_JSON = stringPreferencesKey("cached_home_shelves_json")
    }

    val sessionFlow: Flow<UserSession> = context.naadaDataStore.data.map { prefs ->
        UserSession(
            isAuthenticated = prefs[KEY_IS_AUTH] ?: false,
            username = prefs[KEY_USERNAME].orEmpty(),
            displayName = prefs[KEY_DISPLAY_NAME].orEmpty(),
            cookieHeader = prefs[KEY_COOKIE].orEmpty()
        )
    }

    val themeFlow: Flow<AccentPreset> = context.naadaDataStore.data.map { prefs ->
        AccentPreset.fromIdOrName(prefs[KEY_THEME_ID]) ?: AccentPreset.IRIS
    }

    val volumeFlow: Flow<Float> = context.naadaDataStore.data.map { prefs ->
        (prefs[KEY_VOLUME] ?: 1f).coerceIn(0f, 1f)
    }

    val shuffleFlow: Flow<Boolean> = context.naadaDataStore.data.map { prefs ->
        prefs[KEY_SHUFFLE] ?: false
    }

    val repeatFlow: Flow<RepeatMode> = context.naadaDataStore.data.map { prefs ->
        runCatching { RepeatMode.valueOf(prefs[KEY_REPEAT] ?: RepeatMode.OFF.name) }
            .getOrDefault(RepeatMode.OFF)
    }

    suspend fun getCookieHeader(): String = context.naadaDataStore.data.first()[KEY_COOKIE].orEmpty()

    suspend fun saveCookieHeader(cookieHeader: String) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_COOKIE] = cookieHeader
        }
    }

    suspend fun saveSession(username: String, displayName: String, cookieHeader: String? = null) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_IS_AUTH] = true
            prefs[KEY_USERNAME] = username
            prefs[KEY_DISPLAY_NAME] = displayName.ifBlank { username }
            if (cookieHeader != null) {
                prefs[KEY_COOKIE] = cookieHeader
            }
        }
    }

    suspend fun clearSession() {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_IS_AUTH] = false
            prefs[KEY_USERNAME] = ""
            prefs[KEY_DISPLAY_NAME] = ""
            prefs[KEY_COOKIE] = ""
        }
    }

    suspend fun saveTheme(preset: AccentPreset) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_THEME_ID] = preset.apiId
        }
    }

    suspend fun saveVolume(volume: Float) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_VOLUME] = volume.coerceIn(0f, 1f)
        }
    }

    suspend fun saveShuffle(enabled: Boolean) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_SHUFFLE] = enabled
        }
    }

    suspend fun saveRepeat(mode: RepeatMode) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_REPEAT] = mode.name
        }
    }

    suspend fun getCachedHomeJson(): String =
        context.naadaDataStore.data.first()[KEY_HOME_CACHE_JSON].orEmpty()

    suspend fun saveCachedHomeJson(json: String) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_HOME_CACHE_JSON] = json
        }
    }
}
