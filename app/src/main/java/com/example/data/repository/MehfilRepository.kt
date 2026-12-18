package com.example.data.repository

import com.example.data.local.LikedSongDao
import com.example.data.local.LikedSongEntity
import com.example.data.local.PlaylistDao
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistSongEntity
import com.example.data.local.SavedAlbumEntity
import com.example.data.local.SavedArtistEntity
import com.example.data.local.SavedLibraryDao
import com.example.data.local.SecureSessionStore
import com.example.data.model.AlbumSummary
import com.example.data.model.ArtistSummary
import com.example.data.model.DetailData
import com.example.data.model.DetailType
import com.example.data.model.HomeData
import com.example.data.model.LyricsData
import com.example.data.model.PlaylistSummary
import com.example.data.model.SearchResults
import com.example.data.model.Track
import com.example.data.model.UserSession
import com.example.data.remote.AuthInterceptor
import com.example.data.remote.MehfilApiService
import com.example.data.remote.MehfilJsonParser
import com.example.data.remote.SessionCookieJar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

class MehfilRepository(
    private val api: MehfilApiService,
    private val okHttpClient: OkHttpClient,
    private val sessionStore: SecureSessionStore,
    private val cookieJar: SessionCookieJar,
    private val authInterceptor: AuthInterceptor,
    private val likedSongDao: LikedSongDao,
    private val playlistDao: PlaylistDao,
    private val savedLibraryDao: SavedLibraryDao
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val trackCache = java.util.concurrent.ConcurrentHashMap<String, Track>()

    @Volatile
    private var cachedWorkingStreamPattern: String? = null

    fun cacheTracks(tracks: List<Track>) {
        tracks.forEach { track ->
            trackCache[track.id] = track
        }
    }

    fun getCachedTrack(id: String): Track? = trackCache[id]

    val sessionFlow: Flow<UserSession> = sessionStore.sessionFlow
    val settingsFlow = sessionStore.settingsFlow
    val sessionExpiredFlow = authInterceptor.sessionExpired

    val likedSongsFlow: Flow<List<Track>> = likedSongDao.observeLikedSongs().map { list ->
        list.map { it.toTrack() }
    }

    val likedSongIdsFlow: Flow<Set<String>> = likedSongDao.observeLikedSongIds().map { it.toSet() }

    val playlistsFlow: Flow<List<PlaylistSummary>> = combine(
        playlistDao.observePlaylists(),
        playlistDao.observeAllPlaylistSongs()
    ) { playlists, allSongs ->
        val grouped = allSongs.groupBy { it.playlistId }
        playlists.map { pl ->
            val tracks = grouped[pl.id].orEmpty().map { it.toTrack() }
            pl.toSummary(songCount = tracks.size, tracks = tracks)
        }
    }

    val savedAlbumsFlow: Flow<List<AlbumSummary>> = savedLibraryDao.observeSavedAlbums().map { list ->
        list.map {
            AlbumSummary(
                id = it.id,
                title = it.title,
                subtitle = it.subtitle,
                artworkUrl = it.artworkUrl,
                year = it.year
            )
        }
    }

    val savedArtistsFlow: Flow<List<ArtistSummary>> = savedLibraryDao.observeSavedArtists().map { list ->
        list.map {
            ArtistSummary(
                id = it.id,
                name = it.name,
                subtitle = it.subtitle,
                artworkUrl = it.artworkUrl
            )
        }
    }

    suspend fun login(
        username: String,
        password: String,
        isRegister: Boolean = false,
        customServerUrl: String? = null
    ): Result<UserSession> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = customServerUrl?.trim()?.takeIf { it.isNotBlank() }
                ?: sessionStore.getBaseUrl()
            authInterceptor.cachedBaseUrl = baseUrl
            sessionStore.updateSettings(
                highQuality = sessionStore.settingsFlow.first().highQualityAudio,
                cellular = sessionStore.settingsFlow.first().streamOnCellular,
                baseUrl = baseUrl
            )

            val payload = JSONObject().apply {
                put("username", username.trim())
                put("email", username.trim())
                put("password", password)
            }.toString().toRequestBody(jsonMediaType)

            var response = if (isRegister) {
                api.register(payload)
            } else {
                api.login(payload)
            }

            if (!response.isSuccessful && response.code() == 404 && !isRegister) {
                response = api.loginLegacy(payload)
            }

            // Fallback to Subsonic ping verification if server only exposes /rest/ping.view
            if (!response.isSuccessful && response.code() == 404 && !isRegister) {
                val pingResp = api.subsonicPing(username.trim(), password)
                val pingBody = pingResp.body()?.string().orEmpty()
                if (pingResp.isSuccessful && MehfilJsonParser.parseSubsonicPingOk(pingBody)) {
                    sessionStore.saveSubsonicCredentials(username.trim(), password)
                    val session = UserSession(
                        username = username.trim(),
                        displayName = username.trim().substringBefore("@").replaceFirstChar { it.uppercase() },
                        isAuthenticated = true
                    )
                    sessionStore.saveSession(session)
                    syncAllWithBackend()
                    return@runCatching session
                }
            }

            val bodyStr = response.body()?.string().orEmpty()
            if (!response.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(response.errorBody()?.string().orEmpty()).optString("message")
                        .ifBlank { JSONObject(response.errorBody()?.string().orEmpty()).optString("error") }
                }.getOrNull()?.takeIf { it.isNotBlank() }
                throw IllegalStateException(errMsg ?: "Authentication failed (${response.code()})")
            }

            val parsed = MehfilJsonParser.parseSession(bodyStr, username.trim())
                ?: UserSession(
                    username = username.trim(),
                    displayName = username.trim().substringBefore("@").replaceFirstChar { it.uppercase() },
                    isAuthenticated = true
                )

            val finalSession = parsed.copy(
                cookieHeader = cookieJar.getCookieHeader(),
                isAuthenticated = true
            )
            authInterceptor.cachedToken = finalSession.token
            sessionStore.saveSubsonicCredentials(username.trim(), password)
            sessionStore.saveSession(finalSession)
            syncAllWithBackend()
            finalSession
        }
    }

    suspend fun verifyActiveSession(): Boolean = withContext(Dispatchers.IO) {
        val current = sessionStore.getSession()
        if (!current.isAuthenticated) return@withContext false
        authInterceptor.cachedToken = current.token
        authInterceptor.cachedBaseUrl = sessionStore.getBaseUrl()
        val meResp = runCatching { api.getSessionMe() }.getOrNull()
        if (meResp != null && meResp.code() == 401) {
            return@withContext false
        }
        true
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        runCatching { api.logout() }
        authInterceptor.cachedToken = null
        cookieJar.clear()
        sessionStore.clearSession()
    }

    suspend fun fetchHome(): Result<HomeData> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = sessionStore.getBaseUrl()
            val resp = api.getHome()
            if (!resp.isSuccessful) throw IllegalStateException("Home load failed (${resp.code()})")
            val body = resp.body()?.string().orEmpty()
            MehfilJsonParser.parseHome(body, baseUrl)
        }
    }

    suspend fun search(query: String): Result<SearchResults> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = sessionStore.getBaseUrl()
            val resp = api.search(q = query.trim())
            if (!resp.isSuccessful) throw IllegalStateException("Search failed (${resp.code()})")
            val body = resp.body()?.string().orEmpty()
            MehfilJsonParser.parseSearch(body, baseUrl)
        }
    }

    suspend fun fetchLiveRadio(tag: String?): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = sessionStore.getBaseUrl()
            val resp = api.getLiveRadio(tag = tag?.takeIf { it.isNotBlank() && it.lowercase() != "all" })
            if (!resp.isSuccessful) throw IllegalStateException("Live radio failed (${resp.code()})")
            val body = resp.body()?.string().orEmpty()
            MehfilJsonParser.parseLiveRadio(body, baseUrl, tag)
        }
    }

    suspend fun fetchMoodRadio(moodTag: String): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = sessionStore.getBaseUrl()
            val resp = api.getMoodRadio(mood = moodTag)
            val body = resp.body()?.string().orEmpty()
            val parsed = if (resp.isSuccessful) MehfilJsonParser.parseTrackList(body, baseUrl) else emptyList()
            if (parsed.isNotEmpty()) return@runCatching parsed

            // Fallback: seed via search on backend if /api/radio?mood= returns empty
            val searchResp = api.search(q = moodTag)
            val searchBody = searchResp.body()?.string().orEmpty()
            val searchTracks = MehfilJsonParser.parseSearch(searchBody, baseUrl).songs
            if (searchTracks.isNotEmpty()) {
                val seedId = searchTracks.first().id
                val radioResp = runCatching { api.getRadioForSong(seedId) }.getOrNull()
                val radioTracks = radioResp?.body()?.string()?.let {
                    MehfilJsonParser.parseTrackList(it, baseUrl)
                }.orEmpty()
                return@runCatching (searchTracks.take(3) + radioTracks).distinctBy { it.id }
            }
            emptyList()
        }
    }

    suspend fun fetchRadioForSong(songId: String): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = sessionStore.getBaseUrl()
            val resp = api.getRadioForSong(songId)
            if (!resp.isSuccessful) throw IllegalStateException("Radio failed (${resp.code()})")
            MehfilJsonParser.parseTrackList(resp.body()?.string().orEmpty(), baseUrl)
        }
    }

    suspend fun fetchDetail(id: String, type: DetailType): Result<DetailData> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = sessionStore.getBaseUrl()
            if (type == DetailType.PLAYLIST) {
                val localPlaylist = playlistDao.getPlaylist(id)
                val localSongs = playlistDao.getPlaylistSongs(id)
                if (localPlaylist != null && localPlaylist.isUserCreated) {
                    return@runCatching DetailData(
                        id = localPlaylist.id,
                        type = DetailType.PLAYLIST,
                        title = localPlaylist.name,
                        subtitle = "${localSongs.size} songs",
                        description = localPlaylist.description,
                        artworkUrl = localPlaylist.artworkUrl ?: localSongs.firstOrNull()?.artworkUrl,
                        tracks = localSongs.map { it.toTrack() }
                    )
                }
            }
            val resp = when (type) {
                DetailType.ALBUM -> api.getAlbumDetail(id)
                DetailType.ARTIST -> api.getArtistDetail(id)
                DetailType.PLAYLIST -> api.getPlaylistDetail(id)
            }
            if (!resp.isSuccessful) throw IllegalStateException("Failed to load detail (${resp.code()})")
            MehfilJsonParser.parseDetail(resp.body()?.string().orEmpty(), id, type, baseUrl)
        }
    }

    suspend fun fetchLyrics(track: Track): Result<LyricsData> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = api.getLyrics(
                track = track.title,
                artist = track.artist,
                album = track.album,
                duration = track.durationSec
            )
            if (!resp.isSuccessful) throw IllegalStateException("Lyrics unavailable")
            MehfilJsonParser.parseLyrics(resp.body()?.string().orEmpty())
        }
    }

    suspend fun resolvePlayableTrack(
        track: Track,
        forceRefresh: Boolean = false,
        allowSearchFallback: Boolean = true
    ): Track =
        withContext(Dispatchers.IO) {
            trackCache[track.id] = track
            if (track.isLiveRadio) return@withContext track
            val baseUrl = sessionStore.getBaseUrl().trimEnd('/')
            val existing = track.streamUrl
            if (!forceRefresh && !existing.isNullOrBlank() && !existing.contains("/api/stream/")) {
                return@withContext track
            }

            val encodedId = URLEncoder.encode(track.id, "UTF-8")

            // 1. Try JSON song metadata endpoints
            val jsonCandidates = listOf<suspend () -> retrofit2.Response<okhttp3.ResponseBody>>(
                { api.getSongById(track.id) },
                { api.getSingleSong(track.id) },
                { api.getSongsByQueryId(track.id) },
                { api.getStreamInfo(track.id) }
            )

            for (call in jsonCandidates) {
                val parsed = runCatching {
                    val resp = call()
                    if (!resp.isSuccessful) return@runCatching null
                    val ctype = resp.headers()["Content-Type"].orEmpty().lowercase()
                    if (!ctype.contains("json") && (ctype.contains("audio") || ctype.contains("octet-stream"))) {
                        val finalUrl = resp.raw().request.url.toString()
                        resp.body()?.close()
                        return@runCatching Track(id = track.id, title = track.title, artist = track.artist, streamUrl = finalUrl)
                    }
                    val body = resp.body()?.string().orEmpty()
                    MehfilJsonParser.parseSingleTrackStream(body, baseUrl)
                }.getOrNull()

                val resolvedStream = parsed?.streamUrl
                if (!resolvedStream.isNullOrBlank()) {
                    val verifiedStream = if (resolvedStream.startsWith(baseUrl) || resolvedStream.contains("/api/stream")) {
                        probeStreamUrl(resolvedStream, baseUrl)
                    } else {
                        resolvedStream
                    }
                    if (!verifiedStream.isNullOrBlank()) {
                        val out = track.copy(
                            streamUrl = verifiedStream,
                            artworkUrl = track.artworkUrl ?: parsed.artworkUrl
                        )
                        trackCache[out.id] = out
                        return@withContext out
                    }
                }
            }

            // 2. Probe direct binary stream endpoints with Range: bytes=0-1 so ExoPlayer never gets a 404
            val subsonic = sessionStore.getSubsonicCredentials()
            val probePatterns = buildList {
                cachedWorkingStreamPattern?.let { add(it.replace("{id}", encodedId)) }
                add("$baseUrl/api/stream/$encodedId")
                add("$baseUrl/api/stream?id=$encodedId")
                add("$baseUrl/api/play/$encodedId")
                add("$baseUrl/api/audio/$encodedId")
                if (subsonic != null) {
                    val u = URLEncoder.encode(subsonic.first, "UTF-8")
                    val p = URLEncoder.encode(subsonic.second, "UTF-8")
                    add("$baseUrl/rest/stream.view?id=$encodedId&u=$u&p=$p&v=1.16.1&c=mehfil-android")
                }
            }.distinct()

            for (candidateUrl in probePatterns) {
                val playableUrl = probeStreamUrl(candidateUrl, baseUrl)
                if (playableUrl != null) {
                    cachedWorkingStreamPattern = candidateUrl.replace(encodedId, "{id}")
                    android.util.Log.d("MehfilPlayer", "Resolved stream for id=${track.id}: $playableUrl")
                    val out = track.copy(streamUrl = playableUrl)
                    trackCache[out.id] = out
                    return@withContext out
                }
            }

            // 3. Fallback for external catalog IDs (e.g. deezer__*) without direct /api/stream/{id}:
            // query /api/search by title + artist to find a playable stream on the server.
            if (allowSearchFallback && track.title.isNotBlank()) {
                val query = listOf(track.title, track.artist.substringBefore(",")).filter { it.isNotBlank() }.joinToString(" ")
                val searchCandidates = runCatching {
                    val resp = api.search(q = query)
                    if (!resp.isSuccessful) emptyList()
                    else MehfilJsonParser.parseSearch(resp.body()?.string().orEmpty(), baseUrl).songs
                }.getOrDefault(emptyList())

                val titleToken = track.title.lowercase().substringBefore("(").trim()
                val matched = searchCandidates.firstOrNull { cand ->
                    cand.id != track.id &&
                        !cand.id.startsWith("deezer__") &&
                        (cand.title.lowercase().contains(titleToken) || titleToken.contains(cand.title.lowercase().substringBefore("(").trim()))
                } ?: searchCandidates.firstOrNull { it.id != track.id && !it.id.startsWith("deezer__") }

                if (matched != null) {
                    val resolvedMatch = resolvePlayableTrack(matched, forceRefresh = false, allowSearchFallback = false)
                    if (!resolvedMatch.streamUrl.isNullOrBlank()) {
                        android.util.Log.d("MehfilPlayer", "Fallback matched id=${track.id} -> ${matched.id}: ${resolvedMatch.streamUrl}")
                        val out = track.copy(
                            streamUrl = resolvedMatch.streamUrl,
                            artworkUrl = track.artworkUrl ?: resolvedMatch.artworkUrl
                        )
                        trackCache[out.id] = out
                        return@withContext out
                    }
                }
            }

            android.util.Log.w("MehfilPlayer", "No playable stream URL found for id=${track.id} title=${track.title}")
            val unplayable = track.copy(streamUrl = null)
            trackCache[unplayable.id] = unplayable
            unplayable
        }

    private fun probeStreamUrl(url: String, baseUrl: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-1")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) return@use null
                val ctype = resp.header("Content-Type").orEmpty().lowercase()
                if (ctype.contains("text/html")) return@use null
                if (ctype.contains("json")) {
                    val body = resp.body?.string().orEmpty()
                    val parsed = MehfilJsonParser.parseSingleTrackStream(body, baseUrl)
                    return@use parsed?.streamUrl
                }
                resp.request.url.toString()
            }
        }.getOrNull()
    }

    /**
     * Optimistic Room write (survives kills & reboots immediately) + backend sync when online.
     */
    suspend fun toggleLike(track: Track): Boolean = withContext(Dispatchers.IO) {
        val existing = likedSongDao.getById(track.id)
        val nowLiked = existing == null || existing.isDeleted

        likedSongDao.upsert(
            LikedSongEntity.fromTrack(
                track = track,
                pendingSync = true,
                isDeleted = !nowLiked
            )
        )

        runCatching {
            val resp = if (nowLiked) {
                val body = JSONObject().apply {
                    put("songId", track.id)
                    put("title", track.title)
                    put("artist", track.artist)
                    put("album", track.album)
                    put("artworkUrl", track.artworkUrl ?: "")
                    put("duration", track.durationSec)
                }.toString().toRequestBody(jsonMediaType)
                api.addFavorite(track.id, body)
            } else {
                api.removeFavorite(track.id)
            }
            if (resp.isSuccessful) {
                if (nowLiked) {
                    likedSongDao.upsert(LikedSongEntity.fromTrack(track, pendingSync = false, isDeleted = false))
                } else {
                    likedSongDao.hardDelete(track.id)
                }
            }
        }
        nowLiked
    }

    suspend fun createPlaylist(name: String, description: String = ""): PlaylistSummary =
        withContext(Dispatchers.IO) {
            val tempId = "local_${UUID.randomUUID()}"
            val entity = PlaylistEntity(
                id = tempId,
                name = name.trim(),
                description = description.trim(),
                artworkUrl = null,
                isUserCreated = true,
                pendingSync = true
            )
            playlistDao.upsertPlaylist(entity)

            runCatching {
                val body = JSONObject().apply {
                    put("name", name.trim())
                    put("description", description.trim())
                }.toString().toRequestBody(jsonMediaType)
                val resp = api.createPlaylist(body)
                if (resp.isSuccessful) {
                    val baseUrl = sessionStore.getBaseUrl()
                    val remote = MehfilJsonParser.parsePlaylistObject(resp.body()?.string().orEmpty(), baseUrl)
                    if (remote != null && remote.id != tempId) {
                        playlistDao.hardDeletePlaylist(tempId)
                        val syncedEntity = entity.copy(id = remote.id, pendingSync = false)
                        playlistDao.upsertPlaylist(syncedEntity)
                        return@withContext syncedEntity.toSummary(0)
                    } else {
                        playlistDao.upsertPlaylist(entity.copy(pendingSync = false))
                    }
                }
            }
            entity.toSummary(0)
        }

    suspend fun addSongToPlaylist(playlistId: String, track: Track) = withContext(Dispatchers.IO) {
        val currentSongs = playlistDao.getPlaylistSongs(playlistId)
        val alreadyIn = currentSongs.any { it.songId == track.id }
        if (!alreadyIn) {
            playlistDao.upsertPlaylistSong(
                PlaylistSongEntity.fromTrack(
                    playlistId = playlistId,
                    track = track,
                    position = currentSongs.size,
                    pendingSync = true
                )
            )
            playlistDao.getPlaylist(playlistId)?.let { pl ->
                playlistDao.upsertPlaylist(
                    pl.copy(
                        artworkUrl = pl.artworkUrl ?: track.artworkUrl,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }

        if (!playlistId.startsWith("local_")) {
            runCatching {
                val body = JSONObject().apply {
                    put("songId", track.id)
                    put("title", track.title)
                    put("artist", track.artist)
                    put("album", track.album)
                    put("artworkUrl", track.artworkUrl ?: "")
                    put("duration", track.durationSec)
                }.toString().toRequestBody(jsonMediaType)
                val resp = api.addSongToPlaylist(playlistId, body)
                if (resp.isSuccessful) {
                    playlistDao.upsertPlaylistSong(
                        PlaylistSongEntity.fromTrack(
                            playlistId = playlistId,
                            track = track,
                            position = currentSongs.size,
                            pendingSync = false
                        )
                    )
                }
            }
        }
    }

    suspend fun removeSongFromPlaylist(playlistId: String, songId: String) =
        withContext(Dispatchers.IO) {
            playlistDao.markSongRemoved(playlistId, songId)
            if (!playlistId.startsWith("local_")) {
                runCatching {
                    val resp = api.removeSongFromPlaylist(playlistId, songId)
                    if (resp.isSuccessful) {
                        playlistDao.hardDeletePlaylistSong(playlistId, songId)
                    }
                }
            } else {
                playlistDao.hardDeletePlaylistSong(playlistId, songId)
            }
        }

    suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        playlistDao.markDeleted(playlistId)
        if (!playlistId.startsWith("local_")) {
            runCatching {
                val resp = api.deletePlaylist(playlistId)
                if (resp.isSuccessful) {
                    playlistDao.hardDeletePlaylist(playlistId)
                }
            }
        } else {
            playlistDao.hardDeletePlaylist(playlistId)
        }
    }

    suspend fun toggleSaveAlbum(album: AlbumSummary, currentlySaved: Boolean) =
        withContext(Dispatchers.IO) {
            if (currentlySaved) {
                savedLibraryDao.removeAlbum(album.id)
            } else {
                savedLibraryDao.upsertAlbum(
                    SavedAlbumEntity(
                        id = album.id,
                        title = album.title,
                        subtitle = album.subtitle,
                        artworkUrl = album.artworkUrl,
                        year = album.year
                    )
                )
            }
        }

    suspend fun toggleSaveArtist(artist: ArtistSummary, currentlySaved: Boolean) =
        withContext(Dispatchers.IO) {
            if (currentlySaved) {
                savedLibraryDao.removeArtist(artist.id)
            } else {
                savedLibraryDao.upsertArtist(
                    SavedArtistEntity(
                        id = artist.id,
                        name = artist.name,
                        subtitle = artist.subtitle,
                        artworkUrl = artist.artworkUrl
                    )
                )
            }
        }

    fun observeIsAlbumSaved(id: String): Flow<Boolean> = savedLibraryDao.observeIsAlbumSaved(id)
    fun observeIsArtistSaved(id: String): Flow<Boolean> = savedLibraryDao.observeIsArtistSaved(id)

    suspend fun syncAllWithBackend() = withContext(Dispatchers.IO) {
        val baseUrl = sessionStore.getBaseUrl()

        // 1. Push pending liked songs mutations
        val pendingLikes = likedSongDao.getPendingSync()
        for (item in pendingLikes) {
            runCatching {
                if (item.isDeleted) {
                    if (api.removeFavorite(item.id).isSuccessful) {
                        likedSongDao.hardDelete(item.id)
                    }
                } else {
                    val body = JSONObject().apply {
                        put("songId", item.id)
                        put("title", item.title)
                        put("artist", item.artist)
                        put("album", item.album)
                        put("artworkUrl", item.artworkUrl ?: "")
                        put("duration", item.durationSec)
                    }.toString().toRequestBody(jsonMediaType)
                    if (api.addFavorite(item.id, body).isSuccessful) {
                        likedSongDao.upsert(item.copy(pendingSync = false))
                    }
                }
            }
        }

        // 2. Pull remote liked songs without clobbering pending local edits
        runCatching {
            val favResp = api.getFavorites()
            if (favResp.isSuccessful) {
                val remoteTracks = MehfilJsonParser.parseTrackList(
                    favResp.body()?.string().orEmpty(),
                    baseUrl
                )
                val pendingIds = likedSongDao.getPendingSync().map { it.id }.toSet()
                val toInsert = remoteTracks
                    .filter { it.id !in pendingIds }
                    .map { LikedSongEntity.fromTrack(it, pendingSync = false, isDeleted = false) }
                if (toInsert.isNotEmpty()) {
                    likedSongDao.upsertAll(toInsert)
                }
            }
        }

        // 3. Push pending local playlists & pull remote playlists
        val pendingPlaylists = playlistDao.getPendingPlaylists()
        for (pl in pendingPlaylists) {
            if (pl.isDeleted) {
                if (!pl.id.startsWith("local_")) {
                    runCatching {
                        if (api.deletePlaylist(pl.id).isSuccessful) {
                            playlistDao.hardDeletePlaylist(pl.id)
                        }
                    }
                } else {
                    playlistDao.hardDeletePlaylist(pl.id)
                }
            } else if (pl.id.startsWith("local_")) {
                runCatching {
                    val body = JSONObject().apply {
                        put("name", pl.name)
                        put("description", pl.description)
                    }.toString().toRequestBody(jsonMediaType)
                    val resp = api.createPlaylist(body)
                    if (resp.isSuccessful) {
                        val remote = MehfilJsonParser.parsePlaylistObject(
                            resp.body()?.string().orEmpty(),
                            baseUrl
                        )
                        if (remote != null) {
                            val localSongs = playlistDao.getPlaylistSongs(pl.id)
                            playlistDao.hardDeletePlaylist(pl.id)
                            playlistDao.upsertPlaylist(pl.copy(id = remote.id, pendingSync = false))
                            localSongs.forEach { song ->
                                playlistDao.upsertPlaylistSong(song.copy(playlistId = remote.id, pendingSync = true))
                            }
                        }
                    }
                }
            }
        }

        val pendingSongs = playlistDao.getPendingPlaylistSongs()
        for (ps in pendingSongs) {
            if (ps.playlistId.startsWith("local_")) continue
            runCatching {
                if (ps.isDeleted) {
                    if (api.removeSongFromPlaylist(ps.playlistId, ps.songId).isSuccessful) {
                        playlistDao.hardDeletePlaylistSong(ps.playlistId, ps.songId)
                    }
                } else {
                    val body = JSONObject().apply {
                        put("songId", ps.songId)
                        put("title", ps.title)
                        put("artist", ps.artist)
                        put("album", ps.album)
                        put("artworkUrl", ps.artworkUrl ?: "")
                        put("duration", ps.durationSec)
                    }.toString().toRequestBody(jsonMediaType)
                    if (api.addSongToPlaylist(ps.playlistId, body).isSuccessful) {
                        playlistDao.upsertPlaylistSong(ps.copy(pendingSync = false))
                    }
                }
            }
        }

        runCatching {
            val plResp = api.getPlaylists()
            if (plResp.isSuccessful) {
                val remotePlaylists = MehfilJsonParser.parsePlaylists(
                    plResp.body()?.string().orEmpty(),
                    baseUrl
                )
                for (rp in remotePlaylists) {
                    val existing = playlistDao.getPlaylist(rp.id)
                    if (existing?.pendingSync != true) {
                        playlistDao.upsertPlaylist(
                            PlaylistEntity(
                                id = rp.id,
                                name = rp.name,
                                description = rp.description,
                                artworkUrl = rp.artworkUrl,
                                isUserCreated = true,
                                pendingSync = false
                            )
                        )
                        if (rp.tracks.isNotEmpty()) {
                            playlistDao.clearSyncedSongsForPlaylist(rp.id)
                            playlistDao.upsertPlaylistSongs(
                                rp.tracks.mapIndexed { index, track ->
                                    PlaylistSongEntity.fromTrack(
                                        playlistId = rp.id,
                                        track = track,
                                        position = index,
                                        pendingSync = false
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
