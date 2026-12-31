package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.DisplayViewMode
import com.example.data.model.ListeningStats
import com.example.data.model.LocalProfile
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
        const val DEFAULT_AUDIO_CACHE_CAP_MB = 512

        private val KEY_COOKIE = stringPreferencesKey("auth_cookie")
        private val KEY_USERNAME = stringPreferencesKey("auth_username")
        private val KEY_DISPLAY_NAME = stringPreferencesKey("auth_display_name")
        private val KEY_IS_AUTH = booleanPreferencesKey("auth_is_authenticated")
        private val KEY_THEME_ID = stringPreferencesKey("ui_theme_id")
        private val KEY_VIEW_MODE = stringPreferencesKey("ui_view_mode")
        private val KEY_VOLUME = floatPreferencesKey("player_volume")
        private val KEY_SHUFFLE = booleanPreferencesKey("player_shuffle")
        private val KEY_REPEAT = stringPreferencesKey("player_repeat")
        private val KEY_HOME_CACHE_JSON = stringPreferencesKey("cached_home_shelves_json")

        // Local profile & onboarding (no forced cloud login)
        private val KEY_PROFILE_NAME = stringPreferencesKey("local_profile_name")
        private val KEY_PROFILE_GENRES = stringPreferencesKey("local_profile_genres")
        private val KEY_PROFILE_ONBOARDED = booleanPreferencesKey("local_profile_onboarded")

        // Listening stats
        private val KEY_STATS_TRACKS_PLAYED = intPreferencesKey("stats_tracks_played")
        private val KEY_STATS_LISTENING_MS = longPreferencesKey("stats_listening_ms")

        // Offline audio cache preferences & pinned track IDs
        private val KEY_AUDIO_CACHE_CAP_MB = intPreferencesKey("audio_cache_cap_mb")
        private val KEY_PINNED_TRACK_IDS = stringSetPreferencesKey("pinned_offline_track_ids")
        private val KEY_TRENDING_LANGUAGE = stringPreferencesKey("trending_language")
    }

    val sessionFlow: Flow<UserSession> = context.naadaDataStore.data.map { prefs ->
        UserSession(
            isAuthenticated = prefs[KEY_IS_AUTH] ?: false,
            username = prefs[KEY_USERNAME].orEmpty(),
            displayName = prefs[KEY_DISPLAY_NAME].orEmpty(),
            cookieHeader = prefs[KEY_COOKIE].orEmpty()
        )
    }

    val localProfileFlow: Flow<LocalProfile> = context.naadaDataStore.data.map { prefs ->
        val rawGenres = prefs[KEY_PROFILE_GENRES].orEmpty()
        LocalProfile(
            displayName = prefs[KEY_PROFILE_NAME].orEmpty(),
            favoriteGenres = rawGenres.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            onboarded = prefs[KEY_PROFILE_ONBOARDED] ?: false
        )
    }

    val rawStatsFlow: Flow<ListeningStats> = context.naadaDataStore.data.map { prefs ->
        ListeningStats(
            tracksPlayed = prefs[KEY_STATS_TRACKS_PLAYED] ?: 0,
            totalListeningMs = prefs[KEY_STATS_LISTENING_MS] ?: 0L
        )
    }

    val audioCacheCapMbFlow: Flow<Int> = context.naadaDataStore.data.map { prefs ->
        (prefs[KEY_AUDIO_CACHE_CAP_MB] ?: DEFAULT_AUDIO_CACHE_CAP_MB).coerceIn(128, 2048)
    }

    val pinnedTrackIdsFlow: Flow<Set<String>> = context.naadaDataStore.data.map { prefs ->
        prefs[KEY_PINNED_TRACK_IDS] ?: emptySet()
    }

    val trendingLanguageFlow: Flow<String> = context.naadaDataStore.data.map { prefs ->
        prefs[KEY_TRENDING_LANGUAGE]?.takeIf { it.isNotBlank() } ?: "All"
    }

    val themeFlow: Flow<AccentPreset> = context.naadaDataStore.data.map { prefs ->
        AccentPreset.fromIdOrName(prefs[KEY_THEME_ID]) ?: AccentPreset.DYNAMIC
    }

    val viewModeFlow: Flow<DisplayViewMode> = context.naadaDataStore.data.map { prefs ->
        runCatching {
            DisplayViewMode.valueOf(prefs[KEY_VIEW_MODE] ?: DisplayViewMode.LIST.name)
        }.getOrDefault(DisplayViewMode.LIST)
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

    suspend fun saveLocalProfile(displayName: String, favoriteGenres: List<String>, onboarded: Boolean = true) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_PROFILE_NAME] = displayName.trim()
            prefs[KEY_PROFILE_GENRES] = favoriteGenres.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(",")
            prefs[KEY_PROFILE_ONBOARDED] = onboarded
        }
    }

    suspend fun getLocalProfile(): LocalProfile = localProfileFlow.first()

    suspend fun incrementTrackPlayed(durationMs: Long = 0L) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_STATS_TRACKS_PLAYED] = (prefs[KEY_STATS_TRACKS_PLAYED] ?: 0) + 1
            if (durationMs > 0L) {
                prefs[KEY_STATS_LISTENING_MS] = (prefs[KEY_STATS_LISTENING_MS] ?: 0L) + durationMs
            }
        }
    }

    suspend fun addListeningDuration(deltaMs: Long) {
        if (deltaMs <= 0L) return
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_STATS_LISTENING_MS] = (prefs[KEY_STATS_LISTENING_MS] ?: 0L) + deltaMs
        }
    }

    suspend fun restoreStats(tracksPlayed: Int, totalListeningMs: Long) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_STATS_TRACKS_PLAYED] = tracksPlayed.coerceAtLeast(0)
            prefs[KEY_STATS_LISTENING_MS] = totalListeningMs.coerceAtLeast(0L)
        }
    }

    suspend fun getAudioCacheCapMb(): Int = audioCacheCapMbFlow.first()

    suspend fun saveAudioCacheCapMb(capMb: Int) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_AUDIO_CACHE_CAP_MB] = capMb.coerceIn(128, 2048)
        }
    }

    suspend fun setTrackPinned(trackId: String, pinned: Boolean) {
        context.naadaDataStore.edit { prefs ->
            val current = prefs[KEY_PINNED_TRACK_IDS]?.toMutableSet() ?: mutableSetOf()
            if (pinned) current.add(trackId) else current.remove(trackId)
            prefs[KEY_PINNED_TRACK_IDS] = current
        }
    }

    suspend fun clearPinnedTracks() {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_PINNED_TRACK_IDS] = emptySet()
        }
    }

    suspend fun saveTrendingLanguage(language: String) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_TRENDING_LANGUAGE] = language.trim().ifBlank { "All" }
        }
    }

    suspend fun saveTheme(preset: AccentPreset) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_THEME_ID] = preset.apiId
        }
    }

    suspend fun saveViewMode(mode: DisplayViewMode) {
        context.naadaDataStore.edit { prefs ->
            prefs[KEY_VIEW_MODE] = mode.name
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
