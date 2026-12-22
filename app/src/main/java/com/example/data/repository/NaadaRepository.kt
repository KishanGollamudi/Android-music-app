package com.example.data.repository

import com.example.data.local.LikedTrackEntity
import com.example.data.local.NaadaDao
import com.example.data.local.RecentSearchEntity
import com.example.data.local.RecentTrackEntity
import com.example.data.local.SessionStore
import com.example.data.model.DetailCollection
import com.example.data.model.HomeShelf
import com.example.data.model.RepeatMode
import com.example.data.model.SearchResults
import com.example.data.model.StreamResolution
import com.example.data.model.Track
import com.example.data.model.UserSession
import com.example.data.remote.NaadaApiClient
import com.example.ui.theme.AccentPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class NaadaRepository(
    private val api: NaadaApiClient,
    private val sessionStore: SessionStore,
    private val dao: NaadaDao
) {
    val unauthorizedEvents = api.unauthorizedEvents
    val sessionFlow: Flow<UserSession> = sessionStore.sessionFlow
    val themeFlow: Flow<AccentPreset> = sessionStore.themeFlow
    val volumeFlow: Flow<Float> = sessionStore.volumeFlow
    val shuffleFlow: Flow<Boolean> = sessionStore.shuffleFlow
    val repeatFlow: Flow<RepeatMode> = sessionStore.repeatFlow

    val recentSearchesFlow: Flow<List<String>> = dao.observeRecentSearches()
        .map { list -> list.map { it.query } }

    val recentTracksFlow: Flow<List<Track>> = dao.observeRecentTracks()
        .map { list -> list.map { it.toTrack() } }

    val likedTracksFlow: Flow<List<Track>> = dao.observeLikedTracks()
        .map { list -> list.map { it.toTrack() } }

    suspend fun login(username: String, password: String): Result<UserSession> =
        api.login(username, password)

    suspend fun checkSession(): Result<UserSession> = api.checkSession()

    suspend fun logout() = api.logout()

    suspend fun fetchHome(): Result<List<HomeShelf>> = api.fetchHome()

    suspend fun search(query: String): Result<SearchResults> {
        val trimmed = query.trim()
        if (trimmed.isNotBlank()) {
            dao.insertRecentSearch(RecentSearchEntity(query = trimmed))
        }
        return api.search(trimmed)
    }

    /** Silent search used by in-app playback fallback without polluting search history. */
    suspend fun searchSilent(query: String): Result<SearchResults> = api.search(query.trim())

    suspend fun fetchAlbum(id: String): Result<DetailCollection> = api.fetchAlbum(id)
    suspend fun fetchPlaylist(id: String): Result<DetailCollection> = api.fetchPlaylist(id)
    suspend fun fetchArtist(id: String): Result<DetailCollection> = api.fetchArtist(id)
    suspend fun fetchLyrics(trackId: String): String? = api.fetchLyrics(trackId)
    suspend fun resolveStream(trackId: String): Result<StreamResolution> = api.resolveStream(trackId)

    suspend fun recordRecentTrack(track: Track) {
        dao.insertRecentTrack(RecentTrackEntity.fromTrack(track))
    }

    suspend fun toggleLike(track: Track): Boolean {
        val alreadyLiked = dao.isTrackLiked(track.id)
        if (alreadyLiked) {
            dao.deleteLikedTrack(track.id)
            return false
        } else {
            dao.insertLikedTrack(LikedTrackEntity.fromTrack(track))
            return true
        }
    }

    suspend fun deleteRecentSearch(query: String) = dao.deleteRecentSearch(query)

    suspend fun clearLocalCache() {
        dao.clearRecentSearches()
        dao.clearRecentTracks()
    }

    suspend fun setTheme(preset: AccentPreset) = sessionStore.saveTheme(preset)
    suspend fun setVolume(volume: Float) = sessionStore.saveVolume(volume)
    suspend fun setShuffle(enabled: Boolean) = sessionStore.saveShuffle(enabled)
    suspend fun setRepeat(mode: RepeatMode) = sessionStore.saveRepeat(mode)

    suspend fun getCachedHomeShelves(): List<HomeShelf> {
        val raw = sessionStore.getCachedHomeJson()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val itemsArr = obj.optJSONArray("items") ?: return@mapNotNull null
                val items = (0 until itemsArr.length()).mapNotNull { j ->
                    val itObj = itemsArr.optJSONObject(j) ?: return@mapNotNull null
                    val type = runCatching {
                        com.example.data.model.MediaItemType.valueOf(itObj.optString("type"))
                    }.getOrDefault(com.example.data.model.MediaItemType.TRACK)
                    val trackObj = itObj.optJSONObject("track")
                    val track = trackObj?.let { t ->
                        Track(
                            id = t.optString("id"),
                            title = t.optString("title"),
                            artist = t.optString("artist"),
                            album = t.optString("album"),
                            artworkUrl = t.optString("artworkUrl"),
                            durationMs = t.optLong("durationMs"),
                            source = t.optString("source", "jiosaavn")
                        ).takeIf { it.id.isNotBlank() && it.title.isNotBlank() }
                    }
                    com.example.data.model.MediaCardItem(
                        id = itObj.optString("id"),
                        title = itObj.optString("title"),
                        subtitle = itObj.optString("subtitle"),
                        artworkUrl = itObj.optString("artworkUrl"),
                        type = type,
                        track = track
                    ).takeIf { it.id.isNotBlank() && it.title.isNotBlank() }
                }
                if (items.isEmpty()) null
                else HomeShelf(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    items = items
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun cacheHomeShelves(shelves: List<HomeShelf>) {
        if (shelves.isEmpty()) return
        runCatching {
            val arr = org.json.JSONArray()
            shelves.take(8).forEach { shelf ->
                val itemsArr = org.json.JSONArray()
                shelf.items.take(16).forEach { item ->
                    val itObj = org.json.JSONObject()
                        .put("id", item.id)
                        .put("title", item.title)
                        .put("subtitle", item.subtitle)
                        .put("artworkUrl", item.artworkUrl)
                        .put("type", item.type.name)
                    item.track?.let { t ->
                        itObj.put(
                            "track",
                            org.json.JSONObject()
                                .put("id", t.id)
                                .put("title", t.title)
                                .put("artist", t.artist)
                                .put("album", t.album)
                                .put("artworkUrl", t.artworkUrl)
                                .put("durationMs", t.durationMs)
                                .put("source", t.source)
                        )
                    }
                    itemsArr.put(itObj)
                }
                arr.put(
                    org.json.JSONObject()
                        .put("id", shelf.id)
                        .put("title", shelf.title)
                        .put("items", itemsArr)
                )
            }
            sessionStore.saveCachedHomeJson(arr.toString())
        }
    }
}
