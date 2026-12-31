package com.example.data.repository

import android.util.LruCache
import com.example.data.backup.BackupPayload
import com.example.data.backup.NaadaBackupManager
import com.example.data.local.HistorySanitizer
import com.example.data.local.LikedTrackEntity
import com.example.data.local.NaadaDao
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackEntity
import com.example.data.local.RecentSearchEntity
import com.example.data.local.RecentTrackEntity
import com.example.data.local.SearchCacheEntity
import com.example.data.local.SessionStore
import com.example.data.model.AddToPlaylistResult
import com.example.data.model.DetailCollection
import com.example.data.model.DisplayViewMode
import com.example.data.model.HomeShelf
import com.example.data.model.ListeningStats
import com.example.data.model.LocalProfile
import com.example.data.model.MediaCardItem
import com.example.data.model.MediaItemType
import com.example.data.model.RepeatMode
import com.example.data.model.SearchResults
import com.example.data.model.StreamResolution
import com.example.data.model.Track
import com.example.data.model.UserPlaylist
import com.example.data.model.UserSession
import com.example.data.remote.LrcLibClient
import com.example.data.remote.LyricsPayload
import com.example.data.remote.NaadaApiClient
import com.example.data.remote.NaadaJsonParser
import com.example.player.OnDeviceStreamResolver
import com.example.player.StreamMatchValidator
import com.example.ui.theme.AccentPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class NaadaRepository(
    private val api: NaadaApiClient,
    private val sessionStore: SessionStore,
    private val dao: NaadaDao,
    private val lrcLibClient: LrcLibClient,
    private val streamResolver: OnDeviceStreamResolver? = null
) {
    private data class CachedSearchEntry(
        val results: SearchResults,
        val cachedAtMs: Long
    )

    private val searchMemoryCache = LruCache<String, CachedSearchEntry>(SEARCH_CACHE_MAX_ENTRIES)
    private val derivedCollectionTracks = ConcurrentHashMap<String, List<Track>>()

    val unauthorizedEvents = api.unauthorizedEvents
    val sessionFlow: Flow<UserSession> = sessionStore.sessionFlow
    val localProfileFlow: Flow<LocalProfile> = sessionStore.localProfileFlow
    val audioCacheCapMbFlow: Flow<Int> = sessionStore.audioCacheCapMbFlow
    val pinnedTrackIdsFlow: Flow<Set<String>> = sessionStore.pinnedTrackIdsFlow
    val themeFlow: Flow<AccentPreset> = sessionStore.themeFlow
    val viewModeFlow: Flow<DisplayViewMode> = sessionStore.viewModeFlow
    val volumeFlow: Flow<Float> = sessionStore.volumeFlow
    val shuffleFlow: Flow<Boolean> = sessionStore.shuffleFlow
    val repeatFlow: Flow<RepeatMode> = sessionStore.repeatFlow

    val recentSearchesFlow: Flow<List<String>> = dao.observeRecentSearches()
        .map { list -> HistorySanitizer.dedupeRecentSearches(list.map { it.query }) }

    val recentTracksFlow: Flow<List<Track>> = dao.observeRecentTracks()
        .map { list -> HistorySanitizer.dedupeRecentTracks(list.map { it.toTrack() }) }

    val likedTracksFlow: Flow<List<Track>> = dao.observeLikedTracks()
        .map { list -> list.map { it.toTrack() } }

    val userPlaylistsFlow: Flow<List<UserPlaylist>> = combine(
        dao.observePlaylists(),
        dao.observeAllPlaylistTracks()
    ) { playlists, tracks ->
        val grouped = tracks.groupBy { it.playlistId }
        playlists.map { entity ->
            val playlistTracks = grouped[entity.id]
                .orEmpty()
                .sortedWith(compareBy<PlaylistTrackEntity> { it.position }.thenBy { it.addedAt })
                .map { it.toTrack() }
            UserPlaylist(
                id = entity.id,
                name = entity.name,
                description = entity.description,
                createdAt = entity.createdAt,
                tracks = playlistTracks
            )
        }
    }

    val listeningStatsFlow: Flow<ListeningStats> = combine(
        sessionStore.rawStatsFlow,
        likedTracksFlow,
        userPlaylistsFlow
    ) { raw, liked, playlists ->
        raw.copy(
            likedCount = liked.size,
            playlistCount = playlists.size
        )
    }

    suspend fun login(username: String, password: String): Result<UserSession> =
        api.login(username, password)

    suspend fun checkSession(): Result<UserSession> = api.checkSession()

    suspend fun logout() = api.logout()

    suspend fun fetchHome(): Result<List<HomeShelf>> = api.fetchHome()

    suspend fun search(query: String, saveToHistory: Boolean = false): Result<SearchResults> {
        val trimmed = HistorySanitizer.sanitizeRecentSearchInput(query)
        if (saveToHistory && trimmed.isNotBlank()) {
            recordRecentSearch(trimmed)
        }
        return searchWithCache(trimmed)
    }

    suspend fun recordRecentSearch(query: String) {
        val cleaned = HistorySanitizer.sanitizeRecentSearchInput(query)
        if (cleaned.isBlank()) return
        // Case-insensitive dedupe: remove any prior matching entry before inserting fresh timestamp.
        dao.deleteRecentSearch(cleaned)
        dao.insertRecentSearch(
            RecentSearchEntity(query = cleaned, timestamp = System.currentTimeMillis())
        )
        pruneRecentSearches()
    }

    suspend fun pruneRecentHistoryOnLaunch() {
        runCatching { pruneRecentSearches() }
        runCatching { pruneRecentTracks() }
    }

    private suspend fun pruneRecentSearches() {
        val all = dao.getAllRecentSearches()
        val keep = linkedSetOf<String>()
        for (row in all) {
            val cleaned = HistorySanitizer.sanitizeRecentSearchInput(row.query)
            val key = cleaned.lowercase()
            val shouldDrop = cleaned.isEmpty() ||
                !keep.add(key) ||
                keep.size > HistorySanitizer.MAX_RECENT_SEARCHES
            if (shouldDrop) {
                dao.deleteRecentSearch(row.query)
            } else if (cleaned != row.query) {
                dao.deleteRecentSearch(row.query)
                dao.insertRecentSearch(row.copy(query = cleaned))
            }
        }
    }

    private suspend fun pruneRecentTracks() {
        val all = dao.getAllRecentTracks()
        val seen = hashSetOf<String>()
        for (row in all) {
            val key = HistorySanitizer.recentTrackDedupeKey(row.title, row.artist, row.id)
            if (!seen.add(key)) {
                dao.deleteRecentTrackById(row.id)
            }
        }
    }

    /** Silent search used by in-app playback fallback without polluting search history. */
    suspend fun searchSilent(query: String): Result<SearchResults> =
        searchWithCache(query.trim())

    suspend fun searchAlbums(query: String): List<MediaCardItem> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val fromNewPipe = streamResolver?.searchAlbums(trimmed, limit = 12)?.getOrNull().orEmpty()
        if (fromNewPipe.isNotEmpty()) return fromNewPipe

        val tracks = searchSilent(trimmed).getOrNull()?.tracks.orEmpty()
        val derived = NaadaJsonParser.deriveFallbackCollections(
            tracks = tracks,
            query = trimmed
        ).first
        recordDerivedTracks(tracks, derived)
        return derived
    }

    suspend fun searchArtists(query: String): List<MediaCardItem> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val fromNewPipe = streamResolver?.searchArtists(trimmed, limit = 12)?.getOrNull().orEmpty()
        if (fromNewPipe.isNotEmpty()) return fromNewPipe

        val tracks = searchSilent(trimmed).getOrNull()?.tracks.orEmpty()
        val derived = NaadaJsonParser.deriveFallbackCollections(
            tracks = tracks,
            query = trimmed
        ).second
        recordDerivedTracks(tracks, derived)
        return derived
    }

    private suspend fun searchWithCache(trimmed: String): Result<SearchResults> {
        if (trimmed.isBlank()) return Result.success(SearchResults())
        val key = "v2:${trimmed.lowercase()}"
        val now = System.currentTimeMillis()

        // 1. Fast in-memory LRU cache.
        searchMemoryCache.get(key)?.let { entry ->
            if (now - entry.cachedAtMs <= SEARCH_CACHE_TTL_MS) {
                val enriched = enrichSearchResults(entry.results, trimmed)
                return Result.success(enriched)
            } else {
                searchMemoryCache.remove(key)
            }
        }

        // 2. Disk-safe Room cache.
        runCatching { dao.getSearchCache(key) }.getOrNull()?.let { row ->
            if (now - row.cachedAtMs <= SEARCH_CACHE_TTL_MS) {
                deserializeSearchResults(row.payloadJson)?.let { cached ->
                    val enriched = enrichSearchResults(cached, trimmed)
                    searchMemoryCache.put(key, CachedSearchEntry(enriched, row.cachedAtMs))
                    return Result.success(enriched)
                }
            }
        }

        // 3. Network fetch (anonymous retry handled by NaadaApiClient) with on-device NewPipe fallback.
        val apiResult = api.search(trimmed)
        val fetchedRaw = apiResult.getOrNull()
        if (fetchedRaw != null) {
            var enriched = fetchedRaw
            if (enriched.isEmpty || enriched.albums.isEmpty() || enriched.artists.isEmpty()) {
                val fallback = streamResolver?.searchAll(trimmed)?.getOrNull()
                if (fallback != null) {
                    val mergedTracks = if (enriched.tracks.isNotEmpty()) enriched.tracks else fallback.tracks
                    val mergedAlbums = if (enriched.albums.isNotEmpty()) enriched.albums else fallback.albums
                    val mergedArtists = if (enriched.artists.isNotEmpty()) enriched.artists else fallback.artists
                    val mergedPlaylists = if (enriched.playlists.isNotEmpty()) enriched.playlists else fallback.playlists
                    enriched = SearchResults(
                        tracks = mergedTracks,
                        albums = mergedAlbums,
                        artists = mergedArtists,
                        playlists = mergedPlaylists
                    )
                }
            }
            enriched = enrichSearchResults(enriched, trimmed)
            if (!enriched.isEmpty) {
                cacheSearchResults(key, enriched, now)
            }
            return Result.success(enriched)
        }

        // Backend search failed (e.g., 401/offline/5xx) — fall back cleanly to on-device NewPipe search.
        val fallbackResults = streamResolver?.searchAll(trimmed)?.getOrNull()
        if (fallbackResults != null && !fallbackResults.isEmpty) {
            val enriched = enrichSearchResults(fallbackResults, trimmed)
            cacheSearchResults(key, enriched, now)
            return Result.success(enriched)
        }

        return apiResult
    }

    private fun enrichSearchResults(results: SearchResults, query: String): SearchResults {
        val (albums, artists) = NaadaJsonParser.deriveFallbackCollections(
            tracks = results.tracks,
            existingAlbums = results.albums,
            existingArtists = results.artists,
            query = query
        )
        recordDerivedTracks(results.tracks, albums)
        recordDerivedTracks(results.tracks, artists)
        return if (albums === results.albums && artists === results.artists) {
            results
        } else {
            results.copy(albums = albums, artists = artists)
        }
    }

    private fun recordDerivedTracks(tracks: List<Track>, cards: List<MediaCardItem>) {
        if (tracks.isEmpty()) return
        for (card in cards) {
            if (card.id.startsWith(NaadaJsonParser.DERIVED_ALBUM_PREFIX) ||
                card.id.startsWith(NaadaJsonParser.DERIVED_ARTIST_PREFIX)
            ) {
                derivedCollectionTracks[card.id] =
                    NaadaJsonParser.matchTracksForDerivedCollection(tracks, card)
            }
        }
    }

    private suspend fun cacheSearchResults(key: String, fetched: SearchResults, now: Long) {
        searchMemoryCache.put(key, CachedSearchEntry(fetched, now))
        runCatching {
            dao.upsertSearchCache(
                SearchCacheEntity(
                    queryKey = key,
                    payloadJson = serializeSearchResults(fetched),
                    cachedAtMs = now
                )
            )
        }
    }

    suspend fun fetchAlbum(
        id: String,
        fallbackTitle: String = "",
        fallbackArtworkUrl: String = ""
    ): Result<DetailCollection> = fetchCollectionWithFallback(
        id = id,
        type = MediaItemType.ALBUM,
        fallbackTitle = fallbackTitle,
        fallbackArtworkUrl = fallbackArtworkUrl,
        apiCall = { api.fetchAlbum(id) }
    )

    suspend fun fetchPlaylist(
        id: String,
        fallbackTitle: String = "",
        fallbackArtworkUrl: String = ""
    ): Result<DetailCollection> = fetchCollectionWithFallback(
        id = id,
        type = MediaItemType.PLAYLIST,
        fallbackTitle = fallbackTitle,
        fallbackArtworkUrl = fallbackArtworkUrl,
        apiCall = { api.fetchPlaylist(id) }
    )

    private suspend fun fetchCollectionWithFallback(
        id: String,
        type: MediaItemType,
        fallbackTitle: String,
        fallbackArtworkUrl: String,
        apiCall: suspend () -> Result<DetailCollection>
    ): Result<DetailCollection> {
        val defaultLabel = if (type == MediaItemType.ALBUM) "Album" else "Playlist"
        val cleanTitle = fallbackTitle.trim().takeUnless {
            it.isBlank() || it.equals("Collection", ignoreCase = true)
        }.orEmpty()

        // Fast path: return cached matched tracks for derived fallback albums immediately.
        derivedCollectionTracks[id]?.takeIf { it.isNotEmpty() }?.let { cachedTracks ->
            return Result.success(
                DetailCollection(
                    id = id,
                    title = cleanTitle.ifBlank { defaultLabel },
                    subtitle = "${cachedTracks.size} song${if (cachedTracks.size == 1) "" else "s"}",
                    artworkUrl = fallbackArtworkUrl.ifBlank {
                        cachedTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty()
                    },
                    type = type,
                    tracks = cachedTracks
                )
            )
        }

        // YouTube playlist/album card extracted via NewPipeExtractor.
        if (id.startsWith(NaadaJsonParser.YOUTUBE_PLAYLIST_PREFIX)) {
            val url = id.removePrefix(NaadaJsonParser.YOUTUBE_PLAYLIST_PREFIX)
            val ytTracks = streamResolver?.fetchPlaylistTracks(url)?.getOrNull().orEmpty()
            if (ytTracks.isNotEmpty()) {
                return Result.success(
                    DetailCollection(
                        id = id,
                        title = cleanTitle.ifBlank { defaultLabel },
                        subtitle = defaultLabel,
                        artworkUrl = fallbackArtworkUrl.ifBlank { ytTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty() },
                        type = type,
                        tracks = ytTracks
                    )
                )
            }
        }

        val isDerivedOrYt = id.startsWith(NaadaJsonParser.DERIVED_ALBUM_PREFIX) ||
            id.startsWith(NaadaJsonParser.YOUTUBE_PLAYLIST_PREFIX)

        val apiResult = if (!isDerivedOrYt) apiCall() else Result.failure(IllegalStateException("Derived collection"))
        val detail = apiResult.getOrNull()
        if (detail != null && detail.tracks.isNotEmpty()) {
            return Result.success(
                detail.copy(
                    title = detail.title.takeUnless { it.equals("Collection", ignoreCase = true) }
                        ?: cleanTitle.ifBlank { defaultLabel },
                    artworkUrl = detail.artworkUrl.ifBlank { fallbackArtworkUrl }
                )
            )
        }

        // Fall back to searching by album/playlist title so derived or offline collections still open cleanly.
        val searchTitle = detail?.title?.takeUnless { it.isBlank() || it.equals("Collection", ignoreCase = true) }
            ?: cleanTitle
        if (searchTitle.isNotBlank()) {
            val searchTracks = searchSilent(searchTitle).getOrNull()?.tracks.orEmpty()
            if (searchTracks.isNotEmpty()) {
                val matched = if (type == MediaItemType.ALBUM) {
                    searchTracks.filter { it.album.contains(searchTitle, ignoreCase = true) }
                } else {
                    emptyList()
                }
                val finalTracks = matched.ifEmpty { searchTracks }
                return Result.success(
                    DetailCollection(
                        id = detail?.id?.ifBlank { id } ?: id,
                        title = searchTitle,
                        subtitle = detail?.subtitle?.takeIf { it.isNotBlank() } ?: defaultLabel,
                        artworkUrl = detail?.artworkUrl?.takeIf { it.isNotBlank() }
                            ?: fallbackArtworkUrl.takeIf { it.isNotBlank() }
                            ?: finalTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty(),
                        type = type,
                        tracks = finalTracks
                    )
                )
            }
        }

        if (detail != null) {
            return Result.success(
                detail.copy(
                    title = searchTitle.ifBlank { defaultLabel },
                    artworkUrl = detail.artworkUrl.ifBlank { fallbackArtworkUrl }
                )
            )
        }
        return Result.failure(apiResult.exceptionOrNull() ?: IllegalStateException("Unable to load $defaultLabel"))
    }

    suspend fun fetchArtist(
        id: String,
        fallbackName: String = "",
        fallbackArtworkUrl: String = ""
    ): Result<DetailCollection> {
        val cleanFallbackName = fallbackName.trim().takeUnless {
            it.isBlank() || StreamMatchValidator.isPlaceholderArtist(it)
        }.orEmpty()

        // Fast path: return cached matched tracks for derived fallback artists immediately.
        derivedCollectionTracks[id]?.takeIf { it.isNotEmpty() }?.let { cachedTracks ->
            return Result.success(
                DetailCollection(
                    id = id,
                    title = cleanFallbackName.ifBlank { fallbackName.ifBlank { "Artist" } },
                    subtitle = "Artist",
                    artworkUrl = fallbackArtworkUrl.ifBlank {
                        cachedTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty()
                    },
                    type = MediaItemType.ARTIST,
                    tracks = cachedTracks
                )
            )
        }

        val isDerivedOrYt = id.startsWith(NaadaJsonParser.DERIVED_ARTIST_PREFIX) ||
            id.startsWith(NaadaJsonParser.YOUTUBE_CHANNEL_PREFIX)
        val apiResult = if (!isDerivedOrYt) {
            api.fetchArtist(id, cleanFallbackName, fallbackArtworkUrl)
        } else {
            Result.failure(IllegalStateException("Derived artist"))
        }
        val detail = apiResult.getOrNull()

        val safeTitle = when {
            detail != null &&
                detail.title.isNotBlank() &&
                !StreamMatchValidator.isPlaceholderArtist(detail.title) &&
                !detail.title.equals("Collection", ignoreCase = true) -> detail.title
            cleanFallbackName.isNotBlank() -> cleanFallbackName
            detail != null && detail.title.isNotBlank() -> detail.title
            else -> "Artist"
        }

        val safeSubtitle = when {
            detail != null &&
                detail.subtitle.isNotBlank() &&
                !detail.subtitle.equals("Unknown Artist", ignoreCase = true) -> detail.subtitle
            else -> "Artist"
        }

        if (detail != null && detail.tracks.isNotEmpty()) {
            return Result.success(
                detail.copy(
                    title = safeTitle,
                    subtitle = safeSubtitle,
                    artworkUrl = detail.artworkUrl.ifBlank { fallbackArtworkUrl }
                )
            )
        }

        // Backend returned 0 tracks (common for international artists like Dua Lipa) or failed:
        // fall back to searching by the artist name so top songs populate and Play All is enabled.
        if (safeTitle.isNotBlank() && !StreamMatchValidator.isPlaceholderArtist(safeTitle)) {
            val searchTracks = searchSilent(safeTitle).getOrNull()?.tracks.orEmpty()
            if (searchTracks.isNotEmpty()) {
                val matched = searchTracks.filter {
                    StreamMatchValidator.artistMatches(safeTitle, it.artist)
                }
                val finalTracks = if (matched.isNotEmpty()) matched else searchTracks
                val resolvedArt = detail?.artworkUrl?.takeIf { it.isNotBlank() }
                    ?: fallbackArtworkUrl.takeIf { it.isNotBlank() }
                    ?: finalTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty()
                return Result.success(
                    DetailCollection(
                        id = detail?.id?.ifBlank { id } ?: id,
                        title = safeTitle,
                        subtitle = safeSubtitle,
                        artworkUrl = resolvedArt,
                        type = MediaItemType.ARTIST,
                        tracks = finalTracks
                    )
                )
            }
        }

        if (detail != null) {
            return Result.success(
                detail.copy(
                    title = safeTitle,
                    subtitle = safeSubtitle,
                    artworkUrl = detail.artworkUrl.ifBlank { fallbackArtworkUrl }
                )
            )
        }
        return apiResult
    }

    suspend fun fetchLyrics(trackId: String): String? = api.fetchLyrics(trackId)

    /**
     * Fetches synced LRC lyrics directly from LRCLib, falling back to backend plain lyrics
     * when LRCLib has no match.
     */
    suspend fun fetchLyricsBundle(
        track: Track,
        overrideTitle: String? = null,
        overrideArtist: String? = null,
        forceRefresh: Boolean = false
    ): LyricsPayload {
        val queryTitle = overrideTitle?.takeIf { it.isNotBlank() } ?: track.title
        val queryArtist = overrideArtist ?: track.artist
        val cacheKey = if (overrideTitle.isNullOrBlank()) track.id else "${track.id}::manual"

        val lrcPayload = runCatching {
            lrcLibClient.fetchLyrics(
                trackId = cacheKey,
                title = queryTitle,
                artist = queryArtist,
                durationMs = track.durationMs,
                forceRefresh = forceRefresh
            )
        }.getOrDefault(LyricsPayload())

        if (!lrcPayload.isEmpty || lrcPayload.errorMessage != null) return lrcPayload

        if (overrideTitle.isNullOrBlank()) {
            val backendPlain = runCatching { api.fetchLyrics(track.id) }.getOrNull()
            if (!backendPlain.isNullOrBlank()) {
                return LyricsPayload(plainLyrics = backendPlain)
            }
        }
        return lrcPayload
    }

    suspend fun resolveStream(trackId: String): Result<StreamResolution> = api.resolveStream(trackId)

    suspend fun recordRecentTrack(track: Track) {
        val key = HistorySanitizer.recentTrackDedupeKey(track.title, track.artist, track.id)
        val existing = dao.getAllRecentTracks()
        for (row in existing) {
            if (row.id == track.id ||
                HistorySanitizer.recentTrackDedupeKey(row.title, row.artist, row.id) == key
            ) {
                dao.deleteRecentTrackById(row.id)
            }
        }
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

    // ---- User Playlist Management ----

    suspend fun createPlaylist(name: String, description: String = ""): Result<UserPlaylist> {
        val cleanName = name.trim()
        val cleanDesc = description.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Playlist name cannot be empty"))
        }
        val entity = PlaylistEntity(
            id = "pl_${UUID.randomUUID()}",
            name = cleanName,
            description = cleanDesc,
            createdAt = System.currentTimeMillis()
        )
        dao.insertPlaylist(entity)
        return Result.success(
            UserPlaylist(
                id = entity.id,
                name = entity.name,
                description = entity.description,
                createdAt = entity.createdAt,
                tracks = emptyList()
            )
        )
    }

    suspend fun renamePlaylist(playlistId: String, name: String, description: String = ""): Result<Unit> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Playlist name cannot be empty"))
        }
        dao.updatePlaylist(playlistId, cleanName, description.trim())
        return Result.success(Unit)
    }

    suspend fun deletePlaylist(playlistId: String) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: String, track: Track): AddToPlaylistResult {
        if (dao.playlistHasTrack(playlistId, track.id)) {
            return AddToPlaylistResult.ALREADY_EXISTS
        }
        val nextPos = dao.getNextTrackPosition(playlistId)
        return runCatching {
            dao.insertPlaylistTrack(PlaylistTrackEntity.fromTrack(playlistId, nextPos, track))
            AddToPlaylistResult.ADDED
        }.getOrElse {
            AddToPlaylistResult.ALREADY_EXISTS
        }
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        dao.removeTrackFromPlaylist(playlistId, trackId)
    }

    suspend fun deleteRecentSearch(query: String) = dao.deleteRecentSearch(query)

    suspend fun clearLocalCache() {
        searchMemoryCache.evictAll()
        dao.clearSearchCache()
        dao.clearRecentSearches()
        dao.clearRecentTracks()
    }

    suspend fun setTheme(preset: AccentPreset) = sessionStore.saveTheme(preset)
    suspend fun setViewMode(mode: DisplayViewMode) = sessionStore.saveViewMode(mode)
    suspend fun setVolume(volume: Float) = sessionStore.saveVolume(volume)
    suspend fun setShuffle(enabled: Boolean) = sessionStore.saveShuffle(enabled)
    suspend fun setRepeat(mode: RepeatMode) = sessionStore.saveRepeat(mode)

    suspend fun getLocalProfile(): LocalProfile = sessionStore.getLocalProfile()
    suspend fun saveLocalProfile(displayName: String, favoriteGenres: List<String>, onboarded: Boolean = true) =
        sessionStore.saveLocalProfile(displayName, favoriteGenres, onboarded)

    suspend fun recordTrackPlayed() = sessionStore.incrementTrackPlayed()
    suspend fun addListeningDuration(deltaMs: Long) = sessionStore.addListeningDuration(deltaMs)

    suspend fun getAudioCacheCapMb(): Int = sessionStore.getAudioCacheCapMb()
    suspend fun setAudioCacheCapMb(capMb: Int) = sessionStore.saveAudioCacheCapMb(capMb)
    suspend fun setTrackPinned(trackId: String, pinned: Boolean) = sessionStore.setTrackPinned(trackId, pinned)
    suspend fun clearPinnedTracks() = sessionStore.clearPinnedTracks()

    val trendingLanguageFlow: Flow<String> = sessionStore.trendingLanguageFlow
    suspend fun setTrendingLanguage(language: String) = sessionStore.saveTrendingLanguage(language)

    suspend fun exportBackupJson(): String {
        val profile = sessionStore.getLocalProfile()
        val theme = themeFlow.first()
        val stats = sessionStore.rawStatsFlow.first()
        val liked = likedTracksFlow.first()
        val playlists = userPlaylistsFlow.first()
        return NaadaBackupManager.exportToJson(
            profile = profile,
            theme = theme,
            tracksPlayed = stats.tracksPlayed,
            totalListeningMs = stats.totalListeningMs,
            likedTracks = liked,
            playlists = playlists
        )
    }

    suspend fun importBackupJson(rawJson: String): Result<BackupPayload> {
        val parsed = NaadaBackupManager.parseFromJson(rawJson)
        val payload = parsed.getOrElse { return Result.failure(it) }

        if (payload.profile.displayName.isNotBlank() || payload.profile.favoriteGenres.isNotEmpty()) {
            sessionStore.saveLocalProfile(
                displayName = payload.profile.displayName,
                favoriteGenres = payload.profile.favoriteGenres,
                onboarded = true
            )
        }
        payload.theme?.let { sessionStore.saveTheme(it) }
        sessionStore.restoreStats(
            tracksPlayed = payload.tracksPlayed,
            totalListeningMs = payload.totalListeningMs
        )

        payload.likedTracks.forEach { track ->
            dao.insertLikedTrack(LikedTrackEntity.fromTrack(track))
        }

        val existingPlaylists = dao.observePlaylists().first()
        val existingByName = existingPlaylists.associateBy { it.name.lowercase() }
        payload.playlists.forEach { pl ->
            val targetId = existingByName[pl.name.lowercase()]?.id ?: pl.id.ifBlank { "pl_${UUID.randomUUID()}" }
            if (existingByName[pl.name.lowercase()] == null) {
                dao.insertPlaylist(
                    PlaylistEntity(
                        id = targetId,
                        name = pl.name,
                        description = pl.description,
                        createdAt = if (pl.createdAt > 0L) pl.createdAt else System.currentTimeMillis()
                    )
                )
            }
            pl.tracks.forEach { track ->
                addTrackToPlaylist(targetId, track)
            }
        }
        return Result.success(payload)
    }

    suspend fun getCachedHomeShelves(): List<HomeShelf> {
        val raw = sessionStore.getCachedHomeJson()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val itemsArr = obj.optJSONArray("items") ?: return@mapNotNull null
                val items = (0 until itemsArr.length()).mapNotNull { j ->
                    val itObj = itemsArr.optJSONObject(j) ?: return@mapNotNull null
                    deserializeMediaCardItem(itObj)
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
            val arr = JSONArray()
            shelves.take(8).forEach { shelf ->
                val itemsArr = JSONArray()
                shelf.items.take(16).forEach { item ->
                    itemsArr.put(serializeMediaCardItem(item))
                }
                arr.put(
                    JSONObject()
                        .put("id", shelf.id)
                        .put("title", shelf.title)
                        .put("items", itemsArr)
                )
            }
            sessionStore.saveCachedHomeJson(arr.toString())
        }
    }

    private fun serializeTrack(t: Track): JSONObject = JSONObject()
        .put("id", t.id)
        .put("title", t.title)
        .put("artist", t.artist)
        .put("album", t.album)
        .put("artworkUrl", t.artworkUrl)
        .put("durationMs", t.durationMs)
        .put("source", t.source)

    private fun deserializeTrack(obj: JSONObject): Track? = Track(
        id = obj.optString("id"),
        title = obj.optString("title"),
        artist = obj.optString("artist"),
        album = obj.optString("album"),
        artworkUrl = obj.optString("artworkUrl"),
        durationMs = obj.optLong("durationMs"),
        source = obj.optString("source", "jiosaavn")
    ).takeIf { it.id.isNotBlank() && it.title.isNotBlank() }

    private fun serializeMediaCardItem(item: MediaCardItem): JSONObject = JSONObject()
        .put("id", item.id)
        .put("title", item.title)
        .put("subtitle", item.subtitle)
        .put("artworkUrl", item.artworkUrl)
        .put("type", item.type.name)
        .apply {
            item.track?.let { put("track", serializeTrack(it)) }
        }

    private fun deserializeMediaCardItem(obj: JSONObject): MediaCardItem? {
        val type = runCatching {
            MediaItemType.valueOf(obj.optString("type"))
        }.getOrDefault(MediaItemType.TRACK)
        val track = obj.optJSONObject("track")?.let(::deserializeTrack)
        return MediaCardItem(
            id = obj.optString("id"),
            title = obj.optString("title"),
            subtitle = obj.optString("subtitle"),
            artworkUrl = obj.optString("artworkUrl"),
            type = type,
            track = track
        ).takeIf { it.id.isNotBlank() && it.title.isNotBlank() }
    }

    private fun serializeSearchResults(results: SearchResults): String {
        val root = JSONObject()
        root.put("tracks", JSONArray().apply { results.tracks.forEach { put(serializeTrack(it)) } })
        root.put("albums", JSONArray().apply { results.albums.forEach { put(serializeMediaCardItem(it)) } })
        root.put("artists", JSONArray().apply { results.artists.forEach { put(serializeMediaCardItem(it)) } })
        root.put("playlists", JSONArray().apply { results.playlists.forEach { put(serializeMediaCardItem(it)) } })
        return root.toString()
    }

    private fun deserializeSearchResults(raw: String): SearchResults? = runCatching {
        val root = JSONObject(raw)
        fun readTracks(key: String): List<Track> {
            val arr = root.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let(::deserializeTrack)
            }
        }
        fun readCards(key: String): List<MediaCardItem> {
            val arr = root.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let(::deserializeMediaCardItem)
            }
        }
        SearchResults(
            tracks = readTracks("tracks"),
            albums = readCards("albums"),
            artists = readCards("artists"),
            playlists = readCards("playlists")
        )
    }.getOrNull()

    companion object {
        private const val SEARCH_CACHE_MAX_ENTRIES = 40
        private const val SEARCH_CACHE_TTL_MS = 20L * 60L * 1_000L
    }
}
