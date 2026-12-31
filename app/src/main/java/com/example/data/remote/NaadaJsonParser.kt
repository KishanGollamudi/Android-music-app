package com.example.data.remote

import com.example.data.local.SessionStore
import com.example.data.model.DetailCollection
import com.example.data.model.HomeShelf
import com.example.data.model.MediaCardItem
import com.example.data.model.MediaItemType
import com.example.data.model.SearchResults
import com.example.data.model.Track
import org.json.JSONArray
import org.json.JSONObject

object NaadaJsonParser {

    fun unescapeHtml(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()
    }

    fun normalizeImageUrl(raw: String?, baseUrl: String = SessionStore.DEFAULT_BASE_URL): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("https://") || trimmed.startsWith("http://") -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "${baseUrl.trimEnd('/')}$trimmed"
            else -> "${baseUrl.trimEnd('/')}/$trimmed"
        }
    }

    private fun extractImage(obj: JSONObject, baseUrl: String): String {
        val direct = listOf("image", "artwork", "artworkUrl", "cover", "coverUrl", "thumbnail", "picture", "img")
            .firstNotNullOfOrNull { key ->
                when (val v = obj.opt(key)) {
                    is String -> v.takeIf { it.isNotBlank() }
                    is JSONObject -> v.optString("url").ifBlank { v.optString("link") }.takeIf { it.isNotBlank() }
                    is JSONArray -> {
                        if (v.length() == 0) null
                        else {
                            val last = v.opt(v.length() - 1)
                            when (last) {
                                is JSONObject -> last.optString("url").ifBlank { last.optString("link") }.takeIf { it.isNotBlank() }
                                is String -> last.takeIf { it.isNotBlank() }
                                else -> null
                            }
                        }
                    }
                    else -> null
                }
            }
        return normalizeImageUrl(direct, baseUrl)
    }

    private fun extractArtists(obj: JSONObject): String {
        listOf("artist", "artists", "primaryArtists", "subtitle", "singers", "author", "more_info").forEach { key ->
            when (val v = obj.opt(key)) {
                is String -> if (v.isNotBlank()) return unescapeHtml(v)
                is JSONArray -> {
                    val names = (0 until v.length()).mapNotNull { i ->
                        when (val item = v.opt(i)) {
                            is String -> item.takeIf { it.isNotBlank() }
                            is JSONObject -> item.optString("name").ifBlank { item.optString("title") }.takeIf { it.isNotBlank() }
                            else -> null
                        }
                    }
                    if (names.isNotEmpty()) return unescapeHtml(names.joinToString(", "))
                }
                is JSONObject -> {
                    val primary = v.opt("primary")
                    if (primary is JSONArray && primary.length() > 0) {
                        val names = (0 until primary.length()).mapNotNull { i ->
                            primary.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }
                        }
                        if (names.isNotEmpty()) return unescapeHtml(names.joinToString(", "))
                    }
                    val nestedName = v.optString("name").ifBlank { v.optString("title") }
                    if (nestedName.isNotBlank()) return unescapeHtml(nestedName)
                }
                else -> Unit
            }
        }
        return "Unknown Artist"
    }

    private fun parseDurationMs(obj: JSONObject): Long {
        val raw = obj.optDouble("durationMs", -1.0)
        if (raw > 0) return raw.toLong()
        val dur = obj.optDouble("duration", -1.0)
        if (dur > 0) {
            return if (dur > 36000) dur.toLong() else (dur * 1000.0).toLong()
        }
        val durSec = obj.optString("duration").toDoubleOrNull()
        if (durSec != null && durSec > 0) {
            return if (durSec > 36000) durSec.toLong() else (durSec * 1000.0).toLong()
        }
        return 0L
    }

    fun parseTrack(obj: JSONObject, baseUrl: String = SessionStore.DEFAULT_BASE_URL): Track? {
        val id = obj.optString("id").ifBlank { obj.optString("songId") }.ifBlank { obj.optString("trackId") }
        if (id.isBlank()) return null
        val title = unescapeHtml(obj.optString("title").ifBlank { obj.optString("name") }.ifBlank { obj.optString("song") })
        if (title.isBlank()) return null
        val albumObj = obj.opt("album")
        val album = when (albumObj) {
            is String -> unescapeHtml(albumObj)
            is JSONObject -> unescapeHtml(albumObj.optString("name").ifBlank { albumObj.optString("title") })
            else -> unescapeHtml(obj.optString("albumName"))
        }
        val source = obj.optString("source").ifBlank {
            if (id.startsWith("deezer__")) "deezer" else "jiosaavn"
        }
        val lyrics = obj.optString("lyrics").takeIf { it.isNotBlank() }?.let { unescapeHtml(it) }
        return Track(
            id = id,
            title = title,
            artist = extractArtists(obj),
            album = album,
            artworkUrl = extractImage(obj, baseUrl),
            durationMs = parseDurationMs(obj),
            source = source,
            lyrics = lyrics
        )
    }

    private fun parseCardItem(obj: JSONObject, defaultType: MediaItemType?, baseUrl: String): MediaCardItem? {
        val id = obj.optString("id").ifBlank { obj.optString("listid") }
        if (id.isBlank()) return null
        val title = unescapeHtml(obj.optString("title").ifBlank { obj.optString("name") })
        if (title.isBlank()) return null
        val rawType = obj.optString("type").lowercase()
        val type = when {
            defaultType != null -> defaultType
            rawType.contains("album") -> MediaItemType.ALBUM
            rawType.contains("playlist") || rawType.contains("mix") -> MediaItemType.PLAYLIST
            rawType.contains("artist") -> MediaItemType.ARTIST
            else -> MediaItemType.TRACK
        }
        val subtitle = when (type) {
            MediaItemType.TRACK -> extractArtists(obj)
            MediaItemType.ALBUM -> unescapeHtml(obj.optString("subtitle")).ifBlank { extractArtists(obj) }
            MediaItemType.PLAYLIST -> unescapeHtml(obj.optString("subtitle").ifBlank { obj.optString("description") }).ifBlank { "Playlist" }
            MediaItemType.ARTIST -> "Artist"
        }
        val artwork = extractImage(obj, baseUrl)
        val track = if (type == MediaItemType.TRACK) parseTrack(obj, baseUrl) else null
        return MediaCardItem(
            id = id,
            title = title,
            subtitle = subtitle,
            artworkUrl = artwork,
            type = type,
            track = track
        )
    }

    fun parseHomeShelves(body: String, baseUrl: String = SessionStore.DEFAULT_BASE_URL): List<HomeShelf> {
        val root = JSONObject(body)
        val shelves = mutableListOf<HomeShelf>()

        val shelvesArray = root.optJSONArray("shelves")
            ?: root.optJSONArray("sections")
            ?: root.optJSONArray("data")
            ?: root.optJSONArray("home")

        if (shelvesArray != null) {
            for (i in 0 until shelvesArray.length()) {
                val shelfObj = shelvesArray.optJSONObject(i) ?: continue
                val title = unescapeHtml(
                    shelfObj.optString("title")
                        .ifBlank { shelfObj.optString("name") }
                        .ifBlank { shelfObj.optString("heading") }
                        .ifBlank { "Featured" }
                )
                val itemsArray = shelfObj.optJSONArray("items")
                    ?: shelfObj.optJSONArray("tracks")
                    ?: shelfObj.optJSONArray("songs")
                    ?: shelfObj.optJSONArray("albums")
                    ?: shelfObj.optJSONArray("playlists")
                    ?: continue
                val defaultType = when (shelfObj.optString("type").lowercase()) {
                    "albums", "album" -> MediaItemType.ALBUM
                    "playlists", "playlist" -> MediaItemType.PLAYLIST
                    "artists", "artist" -> MediaItemType.ARTIST
                    "tracks", "songs", "track", "song" -> MediaItemType.TRACK
                    else -> null
                }
                val items = (0 until itemsArray.length()).mapNotNull { j ->
                    itemsArray.optJSONObject(j)?.let { parseCardItem(it, defaultType, baseUrl) }
                }
                if (items.isNotEmpty()) {
                    shelves.add(
                        HomeShelf(
                            id = shelfObj.optString("id").ifBlank { "shelf_$i" },
                            title = title,
                            items = items
                        )
                    )
                }
            }
        }

        if (shelves.isEmpty()) {
            val mapping = listOf(
                Triple("trending", "Trending Now", MediaItemType.TRACK),
                Triple("tracks", "Top Tracks", MediaItemType.TRACK),
                Triple("songs", "Popular Songs", MediaItemType.TRACK),
                Triple("albums", "Featured Albums", MediaItemType.ALBUM),
                Triple("playlists", "Featured Playlists", MediaItemType.PLAYLIST),
                Triple("charts", "Top Charts", MediaItemType.PLAYLIST),
                Triple("artists", "Artists", MediaItemType.ARTIST)
            )
            mapping.forEach { (key, title, type) ->
                val arr = root.optJSONArray(key) ?: root.optJSONObject("data")?.optJSONArray(key) ?: return@forEach
                val items = (0 until arr.length()).mapNotNull { idx ->
                    arr.optJSONObject(idx)?.let { parseCardItem(it, type, baseUrl) }
                }
                if (items.isNotEmpty()) {
                    shelves.add(HomeShelf(id = key, title = title, items = items))
                }
            }
        }
        return shelves
    }

    fun parseSearchResults(body: String, baseUrl: String = SessionStore.DEFAULT_BASE_URL): SearchResults {
        val trimmed = body.trim()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            val tracks = (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { parseTrack(it, baseUrl) }
            }
            return SearchResults(tracks = tracks)
        }
        val root = JSONObject(trimmed)
        val container = root.optJSONObject("results") ?: root.optJSONObject("data") ?: root

        fun parseTracksArray(arr: JSONArray?): List<Track> =
            if (arr == null) emptyList()
            else (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { parseTrack(it, baseUrl) } }

        fun parseCardsArray(arr: JSONArray?, type: MediaItemType): List<MediaCardItem> =
            if (arr == null) emptyList()
            else (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { parseCardItem(it, type, baseUrl) } }

        val tracks = parseTracksArray(
            container.optJSONArray("tracks")
                ?: container.optJSONArray("songs")
                ?: container.optJSONArray("items")
                ?: container.optJSONObject("songs")?.optJSONArray("results")
        )
        val albums = parseCardsArray(
            container.optJSONArray("albums") ?: container.optJSONObject("albums")?.optJSONArray("results"),
            MediaItemType.ALBUM
        )
        val artists = parseCardsArray(
            container.optJSONArray("artists") ?: container.optJSONObject("artists")?.optJSONArray("results"),
            MediaItemType.ARTIST
        )
        val playlists = parseCardsArray(
            container.optJSONArray("playlists") ?: container.optJSONObject("playlists")?.optJSONArray("results"),
            MediaItemType.PLAYLIST
        )
        return SearchResults(tracks = tracks, albums = albums, artists = artists, playlists = playlists)
    }

    private fun String.takeIfValidDisplayName(): String? =
        trim().takeIf {
            it.isNotBlank() &&
                !it.equals("Unknown Artist", ignoreCase = true) &&
                !it.equals("Unknown", ignoreCase = true) &&
                !it.equals("Collection", ignoreCase = true)
        }

    fun parseDetailCollection(
        body: String,
        fallbackId: String,
        type: MediaItemType,
        baseUrl: String = SessionStore.DEFAULT_BASE_URL,
        fallbackTitle: String = "",
        fallbackArtworkUrl: String = ""
    ): DetailCollection {
        val root = JSONObject(body)
        val obj = root.optJSONObject("data") ?: root.optJSONObject("album")
            ?: root.optJSONObject("playlist") ?: root.optJSONObject("artist") ?: root

        val parsedArtistField = if (type == MediaItemType.ARTIST) {
            listOf(
                obj.optString("name"),
                obj.optString("title"),
                obj.optString("artist"),
                obj.optString("artistName"),
                root.optString("name"),
                root.optString("title"),
                root.optString("artist")
            ).map { unescapeHtml(it) }.firstOrNull { it.takeIfValidDisplayName() != null }
        } else {
            listOf(
                obj.optString("title"),
                obj.optString("name"),
                root.optString("title"),
                root.optString("name")
            ).map { unescapeHtml(it) }.firstOrNull { it.takeIfValidDisplayName() != null }
        }

        val title = parsedArtistField
            ?: fallbackTitle.takeIfValidDisplayName()
            ?: if (type == MediaItemType.ARTIST) "Artist" else "Collection"

        val subtitle = if (type == MediaItemType.ARTIST) {
            unescapeHtml(obj.optString("subtitle").ifBlank { obj.optString("description") })
                .takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
                ?: "Artist"
        } else {
            unescapeHtml(
                obj.optString("subtitle")
                    .ifBlank { obj.optString("description") }
                    .ifBlank { extractArtists(obj) }
            )
        }

        val artwork = extractImage(obj, baseUrl)
            .ifBlank { extractImage(root, baseUrl) }
            .ifBlank { normalizeImageUrl(fallbackArtworkUrl, baseUrl) }

        fun pickTracksArray(container: JSONObject?): JSONArray? {
            if (container == null) return null
            val keys = listOf("songs", "topSongs", "tracks", "topTracks", "items", "list")
            for (key in keys) {
                when (val raw = container.opt(key)) {
                    is JSONArray -> if (raw.length() > 0) return raw
                    is JSONObject -> {
                        val nested = raw.optJSONArray("results")
                            ?: raw.optJSONArray("items")
                            ?: raw.optJSONArray("songs")
                            ?: raw.optJSONArray("tracks")
                        if (nested != null && nested.length() > 0) return nested
                    }
                }
            }
            return null
        }

        val tracksArr = pickTracksArray(obj) ?: pickTracksArray(root) ?: JSONArray()
        val tracks = (0 until tracksArr.length()).mapNotNull { i ->
            tracksArr.optJSONObject(i)?.let { parseTrack(it, baseUrl) }
        }
        return DetailCollection(
            id = obj.optString("id").ifBlank { fallbackId },
            title = title,
            subtitle = subtitle,
            artworkUrl = artwork,
            type = type,
            tracks = tracks
        )
    }

    fun parseLyrics(body: String): String? {
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return body.trim().takeIf { it.isNotBlank() }
        val candidates = listOf("lyrics", "plainLyrics", "text", "syncedLyrics")
        candidates.forEach { key ->
            val v = obj.optString(key)
            if (v.isNotBlank()) return unescapeHtml(v)
        }
        val nested = obj.optJSONObject("data")
        if (nested != null) {
            candidates.forEach { key ->
                val v = nested.optString(key)
                if (v.isNotBlank()) return unescapeHtml(v)
            }
        }
        return null
    }
}
