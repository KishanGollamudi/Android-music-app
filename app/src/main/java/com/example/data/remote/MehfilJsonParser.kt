package com.example.data.remote

import android.util.Log
import com.example.data.model.AlbumSummary
import com.example.data.model.ArtistSummary
import com.example.data.model.DetailData
import com.example.data.model.DetailType
import com.example.data.model.HomeData
import com.example.data.model.LyricLine
import com.example.data.model.LyricsData
import com.example.data.model.PlaylistSummary
import com.example.data.model.SearchResults
import com.example.data.model.Track
import com.example.data.model.UserSession
import org.json.JSONArray
import org.json.JSONObject

object MehfilJsonParser {

    private const val TAG = "MehfilJsonParser"

    fun parseSession(raw: String, fallbackUsername: String = ""): UserSession? {
        val root = optRoot(raw) ?: return null
        val userObj = root.optJSONObject("user")
            ?: root.optJSONObject("data")?.optJSONObject("user")
            ?: root.optJSONObject("data")
            ?: root
        val token = root.optStringOrNull("token")
            ?: root.optStringOrNull("accessToken")
            ?: root.optJSONObject("data")?.optStringOrNull("token")
        val username = userObj.optStringOrNull("username")
            ?: userObj.optStringOrNull("email")
            ?: fallbackUsername
        if (username.isBlank() && token.isNullOrBlank()) return null

        val displayName = userObj.optStringOrNull("displayName")
            ?: userObj.optStringOrNull("name")
            ?: username.substringBefore("@").replaceFirstChar { it.uppercase() }

        return UserSession(
            username = username,
            displayName = displayName,
            email = userObj.optStringOrNull("email") ?: "",
            avatarUrl = normalizeImageUrl(extractImageUrl(userObj), ""),
            token = token,
            isAuthenticated = true
        )
    }

    fun parseSubsonicPingOk(raw: String): Boolean {
        val root = optRoot(raw) ?: return false
        val subsonic = root.optJSONObject("subsonic-response") ?: return false
        return subsonic.optString("status") == "ok"
    }

    fun parseHome(raw: String, baseUrl: String): HomeData {
        val rawRoot = optRoot(raw)
        val root = unwrapData(rawRoot) ?: return HomeData()
        Log.d("MehfilArt", "HOME keys=${root.keys().asSequence().toList()}")

        var newReleases = extractAlbums(
            root.optJSONArray("newReleases")
                ?: root.optJSONArray("new_releases")
                ?: root.optJSONArray("newAlbums")
                ?: root.optJSONArray("new_albums")
                ?: root.optJSONArray("albums")
                ?: root.optJSONArray("latestAlbums"),
            baseUrl
        )
        var trendingAlbums = extractAlbums(
            root.optJSONArray("trendingAlbums")
                ?: root.optJSONArray("trending_albums")
                ?: root.optJSONArray("new_trending")
                ?: root.optJSONArray("trending"),
            baseUrl
        )
        var topCharts = extractPlaylists(
            root.optJSONArray("topCharts")
                ?: root.optJSONArray("top_charts")
                ?: root.optJSONArray("charts"),
            baseUrl
        )
        var curatedPlaylists = extractPlaylists(
            root.optJSONArray("curatedPlaylists")
                ?: root.optJSONArray("curated_playlists")
                ?: root.optJSONArray("top_playlists")
                ?: root.optJSONArray("featured_playlists")
                ?: root.optJSONArray("playlists"),
            baseUrl
        )
        var popularSongs = extractTracks(
            root.optJSONArray("popularSongs")
                ?: root.optJSONArray("popular_songs")
                ?: root.optJSONArray("songs")
                ?: root.optJSONArray("trendingSongs")
                ?: root.optJSONArray("topSongs")
                ?: root.optJSONArray("tracks"),
            baseUrl
        )

        // Also support section-based home payloads: { sections: [ { title, items / albums / songs / playlists } ] }
        val sectionsArr = root.optJSONArray("sections") ?: root.optJSONArray("modules")
        if (sectionsArr != null) {
            for (i in 0 until sectionsArr.length()) {
                val sec = sectionsArr.optJSONObject(i) ?: continue
                val secTitle = (sec.optStringOrNull("title") ?: sec.optStringOrNull("name") ?: "").lowercase()
                val itemsArr = sec.optJSONArray("items")
                    ?: sec.optJSONArray("results")
                    ?: sec.optJSONArray("data")
                val secSongs = extractTracks(sec.optJSONArray("songs") ?: sec.optJSONArray("tracks"), baseUrl)
                val secAlbums = extractAlbums(sec.optJSONArray("albums"), baseUrl)
                val secPlaylists = extractPlaylists(sec.optJSONArray("playlists"), baseUrl)

                when {
                    secTitle.contains("new") || secTitle.contains("release") -> {
                        if (newReleases.isEmpty()) newReleases = secAlbums.ifEmpty { extractAlbums(itemsArr, baseUrl) }
                    }
                    secTitle.contains("trend") -> {
                        if (trendingAlbums.isEmpty()) trendingAlbums = secAlbums.ifEmpty { extractAlbums(itemsArr, baseUrl) }
                    }
                    secTitle.contains("chart") -> {
                        if (topCharts.isEmpty()) topCharts = secPlaylists.ifEmpty { extractPlaylists(itemsArr, baseUrl) }
                    }
                    secTitle.contains("playlist") || secTitle.contains("curat") -> {
                        if (curatedPlaylists.isEmpty()) curatedPlaylists = secPlaylists.ifEmpty { extractPlaylists(itemsArr, baseUrl) }
                    }
                    secTitle.contains("song") || secTitle.contains("popular") || secTitle.contains("top") -> {
                        if (popularSongs.isEmpty()) popularSongs = secSongs.ifEmpty { extractTracks(itemsArr, baseUrl) }
                    }
                }
            }
        }

        val featuredTrack = root.optJSONObject("featured")?.let { parseTrack(it, baseUrl) }
            ?: root.optJSONObject("hero")?.let { parseTrack(it, baseUrl) }
            ?: popularSongs.firstOrNull()
        val featuredAlbum = newReleases.firstOrNull() ?: trendingAlbums.firstOrNull()

        val rawHomeNewRel = root.optJSONArray("newReleases")
            ?: root.optJSONArray("new_releases")
            ?: root.optJSONArray("newAlbums")
            ?: root.optJSONArray("new_albums")
            ?: root.optJSONArray("albums")
            ?: root.optJSONArray("latestAlbums")
        logRawArtworkSample("HOME.newReleases", rawHomeNewRel, baseUrl)

        val rawHomeSongs = root.optJSONArray("popularSongs")
            ?: root.optJSONArray("popular_songs")
            ?: root.optJSONArray("songs")
            ?: root.optJSONArray("trendingSongs")
            ?: root.optJSONArray("topSongs")
            ?: root.optJSONArray("tracks")
        logRawArtworkSample("HOME.popularSongs", rawHomeSongs, baseUrl)

        newReleases.take(3).forEachIndexed { i, alb ->
            Log.d("MehfilArt", "HOME mapped newRelease[$i] title='${alb.title}' art='${alb.artworkUrl}'")
        }
        popularSongs.take(3).forEachIndexed { i, tr ->
            Log.d("MehfilArt", "HOME mapped song[$i] title='${tr.title}' art='${tr.artworkUrl}' stream='${tr.streamUrl}'")
        }

        return HomeData(
            featuredTrack = featuredTrack,
            featuredAlbum = featuredAlbum,
            newReleases = newReleases,
            trendingAlbums = trendingAlbums,
            topCharts = topCharts,
            curatedPlaylists = curatedPlaylists,
            popularSongs = popularSongs
        )
    }

    fun parseSearch(raw: String, baseUrl: String): SearchResults {
        val root = unwrapData(optRoot(raw)) ?: return SearchResults()
        Log.d("MehfilArt", "SEARCH keys=${root.keys().asSequence().toList()}")

        val songsArr = root.optJSONObject("songs")?.optJSONArray("results")
            ?: root.optJSONObject("songs")?.optJSONArray("items")
            ?: root.optJSONArray("songs")
            ?: root.optJSONArray("tracks")
            ?: root.optJSONArray("results")
        val albumsArr = root.optJSONObject("albums")?.optJSONArray("results")
            ?: root.optJSONObject("albums")?.optJSONArray("items")
            ?: root.optJSONArray("albums")
        val artistsArr = root.optJSONObject("artists")?.optJSONArray("results")
            ?: root.optJSONObject("artists")?.optJSONArray("items")
            ?: root.optJSONArray("artists")
        val playlistsArr = root.optJSONObject("playlists")?.optJSONArray("results")
            ?: root.optJSONObject("playlists")?.optJSONArray("items")
            ?: root.optJSONArray("playlists")

        val songs = extractTracks(songsArr, baseUrl)
        val albums = extractAlbums(albumsArr, baseUrl)
        val artists = extractArtists(artistsArr, baseUrl)
        val playlists = extractPlaylists(playlistsArr, baseUrl)

        val topObj = root.optJSONObject("topResult")
            ?: root.optJSONObject("top_result")
            ?: root.optJSONObject("topQuery")?.optJSONArray("results")?.optJSONObject(0)
        val topType = topObj?.optStringOrNull("type")?.lowercase()

        var topTrack: Track? = null
        var topAlbum: AlbumSummary? = null
        var topArtist: ArtistSummary? = null

        if (topObj != null) {
            when (topType) {
                "album" -> topAlbum = parseAlbum(topObj, baseUrl)
                "artist" -> topArtist = parseArtist(topObj, baseUrl)
                else -> topTrack = parseTrack(topObj, baseUrl)
            }
        }
        if (topTrack == null && topAlbum == null && topArtist == null) {
            topTrack = songs.firstOrNull()
        }

        logRawArtworkSample("SEARCH.songs", songsArr, baseUrl)
        songs.take(3).forEachIndexed { i, tr ->
            Log.d("MehfilArt", "SEARCH mapped song[$i] title='${tr.title}' art='${tr.artworkUrl}' stream='${tr.streamUrl}'")
        }

        return SearchResults(
            topResultTrack = topTrack,
            topResultAlbum = topAlbum,
            topResultArtist = topArtist,
            songs = songs,
            albums = albums,
            artists = artists,
            playlists = playlists
        )
    }

    fun parseLiveRadio(raw: String, baseUrl: String, tag: String?): List<Track> {
        val trimmed = raw.trim()
        val arr = if (trimmed.startsWith("[")) {
            runCatching { JSONArray(trimmed) }.getOrNull()
        } else {
            val root = unwrapData(optRoot(raw))
            root?.optJSONArray("stations")
                ?: root?.optJSONArray("results")
                ?: root?.optJSONArray("radios")
                ?: root?.optJSONArray("items")
        } ?: return emptyList()

        val result = ArrayList<Track>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optStringOrNull("stationuuid")
                ?: obj.optStringOrNull("id")
                ?: "radio_$i"
            val name = obj.optStringOrNull("name")
                ?: obj.optStringOrNull("title")
                ?: "Live Station"
            val stream = obj.optStringOrNull("url_resolved")
                ?: obj.optStringOrNull("url")
                ?: obj.optStringOrNull("streamUrl")
                ?: continue
            val country = obj.optStringOrNull("country")
                ?: obj.optStringOrNull("tags")
                ?: tag?.replaceFirstChar { it.uppercase() }
                ?: "Live FM"
            val favicon = obj.optStringOrNull("favicon")
                ?: extractImageUrl(obj)
            result.add(
                Track(
                    id = id,
                    title = name.trim(),
                    artist = country.ifBlank { "Live Radio" },
                    album = obj.optStringOrNull("tags")?.take(40) ?: "Live Broadcast",
                    artworkUrl = normalizeImageUrl(favicon, baseUrl),
                    streamUrl = normalizeStreamUrl(stream, baseUrl),
                    durationSec = 0,
                    isLiveRadio = true,
                    radioTag = tag
                )
            )
        }
        return result
    }

    fun parseTrackList(raw: String, baseUrl: String): List<Track> {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
            return extractTracks(arr, baseUrl)
        }
        val root = unwrapData(optRoot(raw)) ?: return emptyList()
        val arr = root.optJSONArray("songs")
            ?: root.optJSONArray("tracks")
            ?: root.optJSONArray("queue")
            ?: root.optJSONArray("results")
            ?: root.optJSONArray("favorites")
            ?: root.optJSONArray("items")
        return extractTracks(arr, baseUrl)
    }

    fun parsePlaylists(raw: String, baseUrl: String): List<PlaylistSummary> {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
            return extractPlaylists(arr, baseUrl)
        }
        val root = unwrapData(optRoot(raw)) ?: return emptyList()
        val arr = root.optJSONArray("playlists")
            ?: root.optJSONArray("items")
            ?: root.optJSONArray("results")
        return extractPlaylists(arr, baseUrl)
    }

    fun parsePlaylistObject(raw: String, baseUrl: String): PlaylistSummary? {
        val root = unwrapData(optRoot(raw)) ?: return null
        val obj = root.optJSONObject("playlist") ?: root
        return parsePlaylist(obj, baseUrl)
    }

    fun parseSingleTrackStream(raw: String, baseUrl: String): Track? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return null
            val first = arr.optJSONObject(0) ?: return null
            return parseTrack(first, baseUrl)
        }
        val root = optRoot(raw) ?: return null
        val dataObj = root.optJSONObject("data")
        val dataArr = root.optJSONArray("data") ?: root.optJSONArray("songs") ?: root.optJSONArray("results")
        val candidateObj = when {
            dataObj != null -> dataObj.optJSONObject("song")
                ?: dataObj.optJSONArray("songs")?.optJSONObject(0)
                ?: dataObj
            dataArr != null -> dataArr.optJSONObject(0)
            else -> root.optJSONObject("song") ?: root
        } ?: return null

        // Direct stream-only payload e.g. { "url": "...", "streamUrl": "..." } without an id
        val directStream = normalizeStreamUrl(extractStreamUrl(candidateObj), baseUrl)
        Log.d(
            "MehfilPlayer",
            "parseSingleTrackStream keys=${candidateObj.keys().asSequence().toList()} directStream=$directStream"
        )
        val parsed = parseTrack(candidateObj, baseUrl)
        if (parsed != null) {
            return if (parsed.streamUrl.isNullOrBlank() && !directStream.isNullOrBlank()) {
                parsed.copy(streamUrl = directStream)
            } else {
                parsed
            }
        }
        if (!directStream.isNullOrBlank()) {
            return Track(
                id = candidateObj.optStringOrNull("id") ?: "resolved",
                title = candidateObj.optStringOrNull("title") ?: "",
                artist = "",
                streamUrl = directStream
            )
        }
        return null
    }

    fun parseDetail(raw: String, id: String, type: DetailType, baseUrl: String): DetailData {
        val root = unwrapData(optRoot(raw)) ?: return DetailData(id, type, "", "")
        val container = when (type) {
            DetailType.ALBUM -> root.optJSONObject("album") ?: root
            DetailType.ARTIST -> root.optJSONObject("artist") ?: root
            DetailType.PLAYLIST -> root.optJSONObject("playlist") ?: root
        }
        val title = container.optStringOrNull("title")
            ?: container.optStringOrNull("name")
            ?: ""
        val subtitle = container.optStringOrNull("subtitle")
            ?: extractArtistsString(container).takeIf { it.isNotBlank() }
            ?: container.optStringOrNull("description")
            ?: when (type) {
                DetailType.ALBUM -> container.optStringOrNull("year") ?: "Album"
                DetailType.ARTIST -> "Artist"
                DetailType.PLAYLIST -> "Playlist"
            }
        val tracks = extractTracks(
            container.optJSONArray("songs")
                ?: container.optJSONArray("tracks")
                ?: container.optJSONArray("topSongs")
                ?: root.optJSONArray("songs")
                ?: root.optJSONArray("topSongs")
                ?: root.optJSONArray("tracks"),
            baseUrl
        )
        val albums = extractAlbums(
            container.optJSONArray("topAlbums")
                ?: container.optJSONArray("albums")
                ?: root.optJSONArray("topAlbums")
                ?: root.optJSONArray("albums"),
            baseUrl
        )
        val artwork = normalizeImageUrl(extractImageUrl(container), baseUrl)
            ?: tracks.firstOrNull()?.artworkUrl
        return DetailData(
            id = container.optStringOrNull("id") ?: id,
            type = type,
            title = title,
            subtitle = subtitle,
            description = container.optStringOrNull("description") ?: "",
            artworkUrl = artwork,
            tracks = tracks,
            albums = albums
        )
    }

    fun parseLyrics(raw: String): LyricsData {
        val root = unwrapData(optRoot(raw)) ?: return LyricsData()
        val syncedRaw = root.optStringOrNull("syncedLyrics")
            ?: root.optStringOrNull("synced_lyrics")
            ?: root.optStringOrNull("lrc")
            ?: ""
        val plainRaw = root.optStringOrNull("plainLyrics")
            ?: root.optStringOrNull("plain_lyrics")
            ?: root.optStringOrNull("lyrics")
            ?: ""

        val syncedLines = if (syncedRaw.isNotBlank()) parseLrc(syncedRaw) else emptyList()
        val cleanPlain = plainRaw.ifBlank {
            syncedLines.joinToString("\n") { it.text }
        }
        return LyricsData(
            syncedLines = syncedLines,
            plainLyrics = cleanPlain,
            source = root.optStringOrNull("source") ?: ""
        )
    }

    private fun parseLrc(lrc: String): List<LyricLine> {
        val regex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?\]\s*(.*)""")
        val lines = mutableListOf<LyricLine>()
        lrc.lineSequence().forEach { line ->
            val match = regex.find(line.trim()) ?: return@forEach
            val min = match.groupValues[1].toLongOrNull() ?: 0L
            val sec = match.groupValues[2].toLongOrNull() ?: 0L
            val fracStr = match.groupValues[3]
            val millis = when (fracStr.length) {
                0 -> 0L
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                else -> fracStr.take(3).toLongOrNull() ?: 0L
            }
            val text = match.groupValues[4].trim()
            if (text.isNotEmpty()) {
                lines.add(LyricLine(timeMs = min * 60_000L + sec * 1_000L + millis, text = text))
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    private fun extractTracks(arr: JSONArray?, baseUrl: String): List<Track> {
        if (arr == null) return emptyList()
        val list = ArrayList<Track>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseTrack(obj, baseUrl)?.let(list::add)
        }
        return list
    }

    private fun parseTrack(obj: JSONObject, baseUrl: String): Track? {
        val id = obj.optStringOrNull("id")
            ?: obj.optStringOrNull("songId")
            ?: obj.optStringOrNull("videoId")
            ?: return null
        val title = decodeEntities(
            obj.optStringOrNull("title")
                ?: obj.optStringOrNull("name")
                ?: obj.optStringOrNull("song")
                ?: "Unknown Track"
        )
        val artist = decodeEntities(
            extractArtistsString(obj).ifBlank {
                obj.optStringOrNull("subtitle") ?: "Unknown Artist"
            }
        )
        val albumObj = obj.optJSONObject("album")
        val albumName = decodeEntities(
            albumObj?.optStringOrNull("name")
                ?: albumObj?.optStringOrNull("title")
                ?: obj.optStringOrNull("album")
                ?: ""
        )
        val albumId = albumObj?.optStringOrNull("id") ?: obj.optStringOrNull("albumId")
        val artwork = normalizeImageUrl(extractImageUrl(obj), baseUrl)
        val stream = normalizeStreamUrl(extractStreamUrl(obj), baseUrl)
        val duration = parseDurationSec(obj)
        return Track(
            id = id,
            title = title,
            artist = artist,
            album = albumName,
            albumId = albumId,
            artistId = obj.optStringOrNull("artistId"),
            artworkUrl = artwork,
            streamUrl = stream,
            durationSec = duration,
            year = obj.optStringOrNull("year"),
            language = obj.optStringOrNull("language")
        )
    }

    private fun extractAlbums(arr: JSONArray?, baseUrl: String): List<AlbumSummary> {
        if (arr == null) return emptyList()
        val list = ArrayList<AlbumSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseAlbum(obj, baseUrl)?.let(list::add)
        }
        return list
    }

    private fun parseAlbum(obj: JSONObject, baseUrl: String): AlbumSummary? {
        val id = obj.optStringOrNull("id") ?: obj.optStringOrNull("browseId") ?: return null
        val title = decodeEntities(
            obj.optStringOrNull("title")
                ?: obj.optStringOrNull("name")
                ?: return null
        )
        val subtitle = decodeEntities(
            extractArtistsString(obj).ifBlank {
                obj.optStringOrNull("subtitle")
                    ?: obj.optStringOrNull("description")
                    ?: obj.optStringOrNull("year")
                    ?: ""
            }
        )
        val typeStr = obj.optStringOrNull("type")?.lowercase()
        val detailType = if (typeStr == "playlist") DetailType.PLAYLIST else DetailType.ALBUM
        return AlbumSummary(
            id = id,
            title = title,
            subtitle = subtitle,
            artworkUrl = normalizeImageUrl(extractImageUrl(obj), baseUrl),
            year = obj.optStringOrNull("year"),
            type = detailType
        )
    }

    private fun extractArtists(arr: JSONArray?, baseUrl: String): List<ArtistSummary> {
        if (arr == null) return emptyList()
        val list = ArrayList<ArtistSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseArtist(obj, baseUrl)?.let(list::add)
        }
        return list
    }

    private fun parseArtist(obj: JSONObject, baseUrl: String): ArtistSummary? {
        val id = obj.optStringOrNull("id") ?: obj.optStringOrNull("browseId") ?: return null
        val name = decodeEntities(
            obj.optStringOrNull("name")
                ?: obj.optStringOrNull("title")
                ?: return null
        )
        return ArtistSummary(
            id = id,
            name = name,
            subtitle = decodeEntities(
                obj.optStringOrNull("role")
                    ?: obj.optStringOrNull("description")
                    ?: "Artist"
            ),
            artworkUrl = normalizeImageUrl(extractImageUrl(obj), baseUrl)
        )
    }

    private fun extractPlaylists(arr: JSONArray?, baseUrl: String): List<PlaylistSummary> {
        if (arr == null) return emptyList()
        val list = ArrayList<PlaylistSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parsePlaylist(obj, baseUrl)?.let(list::add)
        }
        return list
    }

    private fun parsePlaylist(obj: JSONObject, baseUrl: String): PlaylistSummary? {
        val id = obj.optStringOrNull("id")
            ?: obj.optStringOrNull("_id")
            ?: obj.optStringOrNull("browseId")
            ?: return null
        val name = decodeEntities(
            obj.optStringOrNull("name")
                ?: obj.optStringOrNull("title")
                ?: "Untitled Playlist"
        )
        val tracks = extractTracks(obj.optJSONArray("songs") ?: obj.optJSONArray("tracks"), baseUrl)
        val count = obj.optInt("songCount", obj.optInt("count", tracks.size))
        return PlaylistSummary(
            id = id,
            name = name,
            description = decodeEntities(
                obj.optStringOrNull("description")
                    ?: obj.optStringOrNull("subtitle")
                    ?: ""
            ),
            artworkUrl = normalizeImageUrl(extractImageUrl(obj), baseUrl)
                ?: tracks.firstOrNull()?.artworkUrl,
            songCount = maxOf(count, tracks.size),
            isUserCreated = obj.optBoolean("isUserCreated", false),
            tracks = tracks
        )
    }

    private fun extractArtistsString(obj: JSONObject): String {
        obj.optStringOrNull("artist")?.let { if (it.isNotBlank()) return it }
        obj.optStringOrNull("primaryArtists")?.let { if (it.isNotBlank()) return it }
        obj.optStringOrNull("singers")?.let { if (it.isNotBlank()) return it }
        val artistsObj = obj.optJSONObject("artists")
        if (artistsObj != null) {
            val primary = artistsObj.optJSONArray("primary") ?: artistsObj.optJSONArray("all")
            if (primary != null && primary.length() > 0) {
                return (0 until primary.length())
                    .mapNotNull { primary.optJSONObject(it)?.optStringOrNull("name") }
                    .joinToString(", ")
            }
        }
        val artistsArr = obj.optJSONArray("artists")
        if (artistsArr != null && artistsArr.length() > 0) {
            return (0 until artistsArr.length()).mapNotNull { idx ->
                artistsArr.optJSONObject(idx)?.optStringOrNull("name")
                    ?: artistsArr.optString(idx).takeIf { it.isNotBlank() && it != "null" }
            }.joinToString(", ")
        }
        return ""
    }

    private val IMAGE_KEYS = listOf(
        "artworkUrl", "artwork_url", "highResArt",
        "thumbnail", "thumbnails", "thumbnailUrl", "thumbnail_url",
        "coverArt", "cover_art", "coverUrl", "cover_url", "cover",
        "albumArt", "album_art", "artwork",
        "image", "images", "imageUrl", "image_url",
        "img", "poster", "posterUrl", "pic", "photo", "avatar", "icon", "thumb", "art"
    )

    private fun logRawArtworkSample(label: String, arr: JSONArray?, baseUrl: String) {
        if (arr == null || arr.length() == 0) {
            Log.d("MehfilArt", "$label raw array empty/null")
            return
        }
        val count = minOf(3, arr.length())
        for (i in 0 until count) {
            val obj = arr.optJSONObject(i) ?: continue
            val rawExtracted = extractImageUrl(obj)
            val normalized = normalizeImageUrl(rawExtracted, baseUrl)
            Log.d(
                "MehfilArt",
                "$label[$i] keys=${obj.keys().asSequence().toList()} rawImage=${obj.opt("image")} rawThumb=${obj.opt("thumbnail")} extracted=$rawExtracted normalized=$normalized"
            )
        }
    }

    private fun extractImageUrl(obj: JSONObject): String? {
        for (key in IMAGE_KEYS) {
            val raw = obj.opt(key) ?: continue
            extractFromImageValue(raw)?.let { return it }
        }
        // Check common nested containers if top-level had no image
        for (nestedKey in listOf("album", "snippet", "more_info", "metadata", "song", "track", "playlist", "info")) {
            val nested = obj.optJSONObject(nestedKey) ?: continue
            for (key in IMAGE_KEYS) {
                val raw = nested.opt(key) ?: continue
                extractFromImageValue(raw)?.let { return it }
            }
        }
        return null
    }

    private fun extractFromImageValue(raw: Any?): String? {
        return when (raw) {
            is String -> raw.trim().takeIf { it.isNotBlank() && it != "null" && it != "undefined" }
            is JSONArray -> {
                var preferred: String? = null
                var fallback: String? = null
                for (i in raw.length() - 1 downTo 0) {
                    val item = raw.opt(i)
                    when (item) {
                        is String -> {
                            val s = item.trim()
                            if (s.isNotBlank() && s != "null") return s
                        }
                        is JSONObject -> {
                            val url = item.optStringOrNull("url")
                                ?: item.optStringOrNull("link")
                                ?: item.optStringOrNull("src")
                                ?: item.optStringOrNull("image")
                                ?: item.optStringOrNull("thumbnail")
                            if (!url.isNullOrBlank()) {
                                val quality = (item.optStringOrNull("quality") ?: "").lowercase()
                                if (quality.contains("500") || quality.contains("high") || quality.contains("large")) {
                                    preferred = url
                                    break
                                }
                                if (fallback == null) fallback = url
                            }
                        }
                    }
                }
                preferred ?: fallback
            }
            is JSONObject -> {
                for (subKey in listOf(
                    "maxres", "highRes", "high", "large", "standard", "medium",
                    "500x500", "350x350", "150x150", "original", "default", "small",
                    "url", "link", "src", "image"
                )) {
                    val nestedVal = raw.opt(subKey)
                    if (nestedVal is String && nestedVal.isNotBlank() && nestedVal != "null") {
                        return nestedVal.trim()
                    } else if (nestedVal is JSONObject) {
                        nestedVal.optStringOrNull("url")?.let { return it }
                    }
                }
                null
            }
            else -> null
        }
    }

    private val STREAM_KEYS = listOf(
        "streamUrl", "stream_url", "streamLink", "stream_link", "stream",
        "mediaUrl", "media_url", "audioUrl", "audio_url", "audio",
        "downloadUrl", "download_url", "downloadUrls",
        "playUrl", "play_url", "url_resolved", "previewUrl", "preview_url", "preview",
        "mp3", "file", "media", "src", "source", "url"
    )

    private fun extractStreamUrl(obj: JSONObject): String? {
        for (key in STREAM_KEYS) {
            val raw = obj.opt(key) ?: continue
            val candidate = extractFromStreamValue(raw)
            if (candidate != null && !isWebPageUrl(candidate)) {
                return candidate
            }
        }
        for (nestedKey in listOf("more_info", "metadata", "data")) {
            val nested = obj.optJSONObject(nestedKey) ?: continue
            for (key in STREAM_KEYS) {
                val raw = nested.opt(key) ?: continue
                val candidate = extractFromStreamValue(raw)
                if (candidate != null && !isWebPageUrl(candidate)) {
                    return candidate
                }
            }
        }
        return null
    }

    private fun isWebPageUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("jiosaavn.com/song/") ||
            lower.contains("jiosaavn.com/album/") ||
            lower.contains("youtube.com/watch") ||
            lower.contains("music.youtube.com/") ||
            lower.contains("open.spotify.com/")
    }

    private fun extractFromStreamValue(raw: Any?): String? {
        return when (raw) {
            is String -> raw.trim().takeIf {
                it.isNotBlank() && it != "null" && it != "undefined"
            }
            is JSONArray -> {
                var preferred: String? = null
                var fallback: String? = null
                for (i in raw.length() - 1 downTo 0) {
                    val item = raw.opt(i)
                    when (item) {
                        is String -> {
                            val s = item.trim()
                            if (s.isNotBlank() && s != "null") return s
                        }
                        is JSONObject -> {
                            val url = item.optStringOrNull("url")
                                ?: item.optStringOrNull("link")
                                ?: item.optStringOrNull("src")
                            if (!url.isNullOrBlank()) {
                                val quality = (item.optStringOrNull("quality") ?: "").lowercase()
                                if (quality.contains("320") || quality.contains("high") || quality.contains("flac")) {
                                    preferred = url
                                    break
                                }
                                if (fallback == null) fallback = url
                            }
                        }
                    }
                }
                preferred ?: fallback
            }
            is JSONObject -> {
                raw.optStringOrNull("320kbps")
                    ?: raw.optStringOrNull("160kbps")
                    ?: raw.optStringOrNull("high")
                    ?: raw.optStringOrNull("url")
                    ?: raw.optStringOrNull("link")
                    ?: raw.optStringOrNull("src")
            }
            else -> null
        }
    }

    private fun parseDurationSec(obj: JSONObject): Int {
        val raw = obj.opt("duration") ?: obj.opt("durationSec") ?: return 0
        return when (raw) {
            is Number -> {
                val v = raw.toInt()
                if (v > 10_000) v / 1000 else v
            }
            is String -> {
                if (raw.contains(":")) {
                    val parts = raw.split(":")
                    val m = parts.getOrNull(0)?.toIntOrNull() ?: 0
                    val s = parts.getOrNull(1)?.toIntOrNull() ?: 0
                    m * 60 + s
                } else {
                    val v = raw.toIntOrNull() ?: 0
                    if (v > 10_000) v / 1000 else v
                }
            }
            else -> 0
        }
    }

    fun normalizeImageUrl(raw: String?, baseUrl: String): String? {
        val trimmed = raw?.trim()?.replace("\\/", "/") ?: return null
        if (trimmed.isBlank() || trimmed.equals("null", ignoreCase = true) || trimmed.equals("undefined", ignoreCase = true)) {
            return null
        }
        val cleanBase = baseUrl.ifBlank { "https://mehfil-fm.onrender.com" }.trimEnd('/')
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("/") -> "$cleanBase$trimmed"
            trimmed.contains("://") -> trimmed
            else -> "$cleanBase/$trimmed"
        }
    }

    private fun normalizeStreamUrl(raw: String?, baseUrl: String): String? {
        val trimmed = raw?.trim() ?: return null
        if (trimmed.isBlank() || trimmed == "null") return null
        val cleanBase = baseUrl.ifBlank { "https://mehfil-fm.onrender.com" }.trimEnd('/')
        return when {
            trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "$cleanBase$trimmed"
            else -> "$cleanBase/$trimmed"
        }
    }

    private fun optRoot(raw: String): JSONObject? =
        runCatching { JSONObject(raw) }.getOrElse {
            Log.w(TAG, "Failed to parse JSON root", it)
            null
        }

    private fun unwrapData(root: JSONObject?): JSONObject? {
        if (root == null) return null
        val hasDirectContent = root.has("newReleases") ||
            root.has("new_releases") ||
            root.has("trendingAlbums") ||
            root.has("trending") ||
            root.has("charts") ||
            root.has("topCharts") ||
            root.has("songs") ||
            root.has("albums") ||
            root.has("artists") ||
            root.has("playlists") ||
            root.has("sections") ||
            root.has("modules") ||
            root.has("results") ||
            root.has("tracks") ||
            root.has("topResult")
        if (hasDirectContent) return root
        return root.optJSONObject("data") ?: root
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val v = optString(key)
        return if (v.isBlank() || v == "null") null else v
    }

    private fun decodeEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }
}
