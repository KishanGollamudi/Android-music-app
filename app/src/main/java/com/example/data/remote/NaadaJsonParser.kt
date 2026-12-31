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
        val rawType = obj.optString("type").lowercase()
        val type = when {
            defaultType != null -> defaultType
            rawType.contains("album") -> MediaItemType.ALBUM
            rawType.contains("playlist") || rawType.contains("mix") -> MediaItemType.PLAYLIST
            rawType.contains("artist") || rawType.contains("channel") -> MediaItemType.ARTIST
            else -> MediaItemType.TRACK
        }
        val title = unescapeHtml(
            obj.optString("title")
                .ifBlank { obj.optString("name") }
                .ifBlank { if (type == MediaItemType.ALBUM) obj.optString("album") else "" }
                .ifBlank { if (type == MediaItemType.ARTIST) obj.optString("artist") else "" }
        )
        if (title.isBlank()) return null
        val id = obj.optString("id")
            .ifBlank { obj.optString("listid") }
            .ifBlank { obj.optString("albumId") }
            .ifBlank { obj.optString("artistId") }
            .ifBlank { obj.optString("playlistId") }
            .ifBlank { obj.optString("browseId") }
            .ifBlank {
                when (type) {
                    MediaItemType.ALBUM -> "$DERIVED_ALBUM_PREFIX${normalizeKey(title)}"
                    MediaItemType.ARTIST -> "$DERIVED_ARTIST_PREFIX${normalizeKey(title)}"
                    else -> ""
                }
            }
        if (id.isBlank()) return null
        val subtitle = when (type) {
            MediaItemType.TRACK -> extractArtists(obj)
            MediaItemType.ALBUM -> unescapeHtml(obj.optString("subtitle")).ifBlank {
                extractArtists(obj).takeUnless { it == "Unknown Artist" }.orEmpty().ifBlank { "Album" }
            }
            MediaItemType.PLAYLIST -> unescapeHtml(obj.optString("subtitle").ifBlank { obj.optString("description") }).ifBlank { "Playlist" }
            MediaItemType.ARTIST -> unescapeHtml(obj.optString("subtitle")).ifBlank { "Artist" }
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

    const val DERIVED_ALBUM_PREFIX = "derived_album:"
    const val DERIVED_ARTIST_PREFIX = "derived_artist:"
    const val YOUTUBE_PLAYLIST_PREFIX = "yt_pl:"
    const val YOUTUBE_CHANNEL_PREFIX = "yt_ch:"

    private val PLACEHOLDER_NAMES = setOf(
        "unknown",
        "unknown artist",
        "youtube",
        "various artists",
        "various",
        "single",
        "collection",
        "artist",
        "album"
    )

    private fun normalizeKey(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun isValidDerivedName(raw: String): Boolean {
        val cleaned = raw.trim()
        if (cleaned.length < 2) return false
        val lower = cleaned.lowercase()
        return lower !in PLACEHOLDER_NAMES && !lower.endsWith(" - topic")
    }

    /**
     * Extracts a probable movie/album name from a YouTube-style song title when `track.album`
     * is blank (e.g., `(From "They Call Him OG")` or `"They Call Him OG - Firestorm"`).
     */
    fun extractAlbumFromTitle(rawTitle: String): String {
        val trimmed = rawTitle.trim()
        if (trimmed.isBlank()) return ""

        // 1. Explicit `(From "Movie Name")` / `[From 'Movie Name']`
        FROM_QUOTED_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
            ?.trim()
            ?.takeIf { isValidDerivedAlbumCue(it) }
            ?.let { return it }

        // 2. Explicit `(From Movie Name)`
        FROM_UNQUOTED_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
            ?.trim()
            ?.takeIf { isValidDerivedAlbumCue(it) }
            ?.let { return it }

        // 3. Pipe segments (`Song | Movie | Artist`) — skip noise tags like Official Video
        val pipeParts = trimmed.split('|', '•')
            .map { stripBracketNoise(it) }
            .filter { it.isNotBlank() && !isNoiseSegment(it) }
        if (pipeParts.size >= 2) {
            // If the first part looks like a song title containing " - ", prefer its prefix below.
            val candidate = pipeParts.drop(1).firstOrNull { isValidDerivedAlbumCue(it) }
            if (candidate != null) return candidate
        }

        // 4. Dash-separated title (`They Call Him OG - Firestorm Lyric Video`)
        val dashParts = trimmed.split(Regex("\\s+[-–—]\\s+"))
            .map { stripBracketNoise(it) }
            .filter { it.isNotBlank() && !isNoiseSegment(it) }
        if (dashParts.size >= 2) {
            val lead = dashParts.first()
            if (isValidDerivedAlbumCue(lead)) return lead
        }

        return ""
    }

    private fun stripBracketNoise(raw: String): String =
        raw.replace(BRACKET_NOISE_REGEX, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('-', '–', '—', '|', '•', ':', ',')
            .trim()

    private fun isNoiseSegment(raw: String): Boolean {
        val lower = raw.trim().lowercase()
        if (lower.length < 2) return true
        return NOISE_SEGMENT_TERMS.any { term -> lower == term || lower.startsWith("$term ") || lower.endsWith(" $term") }
    }

    private fun isValidDerivedAlbumCue(raw: String): Boolean {
        val cleaned = raw.trim()
        if (cleaned.length < 2 || cleaned.length > 60) return false
        if (cleaned.lowercase() in PLACEHOLDER_NAMES) return false
        return !isNoiseSegment(cleaned)
    }

    /**
     * Derives fallback Album and Artist cards from track metadata when an endpoint omits
     * dedicated album/artist sections — including YouTube video results with blank `album`.
     * Preserves existing non-empty lists untouched.
     */
    fun deriveFallbackCollections(
        tracks: List<Track>,
        existingAlbums: List<MediaCardItem> = emptyList(),
        existingArtists: List<MediaCardItem> = emptyList(),
        query: String = "",
        limit: Int = 12
    ): Pair<List<MediaCardItem>, List<MediaCardItem>> {
        val resolvedAlbums = if (existingAlbums.isNotEmpty()) {
            existingAlbums
        } else {
            val seen = linkedMapOf<String, MediaCardItem>()
            for (track in tracks) {
                val rawAlbum = track.album.trim().takeIf { isValidDerivedName(it) }
                    ?: extractAlbumFromTitle(track.title)
                if (!isValidDerivedName(rawAlbum)) continue
                val key = normalizeKey(rawAlbum)
                val existing = seen[key]
                if (existing == null) {
                    val subtitle = track.artist.trim()
                        .takeIf { it.isNotBlank() && it.lowercase() !in PLACEHOLDER_NAMES }
                        ?: "Album"
                    seen[key] = MediaCardItem(
                        id = "$DERIVED_ALBUM_PREFIX$key",
                        title = rawAlbum,
                        subtitle = subtitle,
                        artworkUrl = track.artworkUrl,
                        type = MediaItemType.ALBUM
                    )
                    if (seen.size >= limit) break
                } else if (existing.artworkUrl.isBlank() && track.artworkUrl.isNotBlank()) {
                    seen[key] = existing.copy(artworkUrl = track.artworkUrl)
                }
            }
            // Final guarantee: if songs exist but no album cue could be extracted, surface a
            // synthetic query-based collection card so the Albums tab is never blank.
            if (seen.isEmpty() && tracks.isNotEmpty()) {
                val cleanQuery = query.trim().replace(Regex("\\s+"), " ")
                val collectionTitle = if (cleanQuery.isNotBlank()) {
                    val titled = cleanQuery.split(" ").joinToString(" ") { word ->
                        word.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
                    }
                    "$titled — Top Hits"
                } else {
                    "Top Hits"
                }
                val artwork = tracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty()
                val subtitle = "${tracks.size} song${if (tracks.size == 1) "" else "s"}"
                val key = normalizeKey(cleanQuery.ifBlank { "top hits" })
                seen[key] = MediaCardItem(
                    id = "$DERIVED_ALBUM_PREFIX$SYNTHETIC_COLLECTION_TAG$key",
                    title = collectionTitle,
                    subtitle = subtitle,
                    artworkUrl = artwork,
                    type = MediaItemType.ALBUM
                )
            }
            seen.values.toList()
        }

        val resolvedArtists = if (existingArtists.isNotEmpty()) {
            existingArtists
        } else {
            val seen = linkedMapOf<String, MediaCardItem>()
            for (track in tracks) {
                val candidates = track.artist
                    .split(",", "&", " feat. ", " ft. ", " featuring ", " x ")
                    .map { it.trim().replace(Regex("(?i)\\s*-\\s*topic$"), "").trim() }
                    .filter { isValidDerivedName(it) }
                for (name in candidates) {
                    val key = normalizeKey(name)
                    val existing = seen[key]
                    if (existing == null) {
                        seen[key] = MediaCardItem(
                            id = "$DERIVED_ARTIST_PREFIX$key",
                            title = name,
                            subtitle = "Artist",
                            artworkUrl = track.artworkUrl,
                            type = MediaItemType.ARTIST
                        )
                        if (seen.size >= limit) break
                    } else if (existing.artworkUrl.isBlank() && track.artworkUrl.isNotBlank()) {
                        seen[key] = existing.copy(artworkUrl = track.artworkUrl)
                    }
                }
                if (seen.size >= limit) break
            }
            // Fallback for YouTube uploads whose channel name was filtered as generic placeholder
            if (seen.isEmpty()) {
                for (track in tracks) {
                    val raw = track.artist.trim().replace(Regex("(?i)\\s*-\\s*topic$"), "").trim()
                    if (raw.isBlank() || raw.lowercase() in setOf("unknown", "unknown artist")) continue
                    val key = normalizeKey(raw)
                    if (!seen.containsKey(key)) {
                        seen[key] = MediaCardItem(
                            id = "$DERIVED_ARTIST_PREFIX$key",
                            title = raw,
                            subtitle = "Artist",
                            artworkUrl = track.artworkUrl,
                            type = MediaItemType.ARTIST
                        )
                        if (seen.size >= limit) break
                    }
                }
            }
            seen.values.toList()
        }

        return resolvedAlbums to resolvedArtists
    }

    /**
     * Resolves the tracks belonging to a derived Album or Artist card so DetailScreen opens
     * with playable songs immediately instead of showing an empty tracklist.
     */
    fun matchTracksForDerivedCollection(tracks: List<Track>, card: MediaCardItem): List<Track> {
        if (tracks.isEmpty()) return emptyList()
        if (card.id.contains(SYNTHETIC_COLLECTION_TAG)) {
            return tracks
        }
        val key = normalizeKey(card.title)
        val matched = when (card.type) {
            MediaItemType.ALBUM -> tracks.filter { track ->
                normalizeKey(track.album) == key ||
                    track.album.contains(card.title, ignoreCase = true) ||
                    normalizeKey(extractAlbumFromTitle(track.title)) == key ||
                    track.title.contains(card.title, ignoreCase = true)
            }
            MediaItemType.ARTIST -> tracks.filter { track ->
                track.artist.contains(card.title, ignoreCase = true) ||
                    track.title.contains(card.title, ignoreCase = true)
            }
            else -> tracks
        }
        return matched.ifEmpty { tracks }
    }

    private const val SYNTHETIC_COLLECTION_TAG = "top_hits:"
    private val FROM_QUOTED_REGEX = Regex("""(?i)\bfrom\s+["“‘']([^"”’']{2,60})["”’']""")
    private val FROM_UNQUOTED_REGEX = Regex("""(?i)[\(\[]\s*from\s+([^\)\]]{2,60})[\)\]]""")
    private val BRACKET_NOISE_REGEX = Regex("""(?i)[\(\[]\s*(?:official\s*(?:music\s*)?(?:video|audio)|lyric(?:al)?\s*video|full\s*(?:video\s*)?song|video\s*song|audio\s*song|hd|4k|8d|lyrics?)\s*[\)\]]""")
    private val NOISE_SEGMENT_TERMS = setOf(
        "official video",
        "official audio",
        "official music video",
        "official lyric video",
        "lyric video",
        "lyrical video",
        "full song",
        "full video",
        "video song",
        "audio song",
        "full audio",
        "hd",
        "4k",
        "lyrics",
        "teaser",
        "promo",
        "trailer",
        "jukebox",
        "theme",
        "bgm"
    )

    fun parseSearchResults(body: String, baseUrl: String = SessionStore.DEFAULT_BASE_URL): SearchResults {
        val trimmed = body.trim()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            val tracks = (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { parseTrack(it, baseUrl) }
            }
            val (albums, artists) = deriveFallbackCollections(tracks)
            return SearchResults(tracks = tracks, albums = albums, artists = artists)
        }
        val root = JSONObject(trimmed)
        val container = root.optJSONObject("results") ?: root.optJSONObject("data") ?: root

        fun parseTracksArray(arr: JSONArray?): List<Track> =
            if (arr == null) emptyList()
            else (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { parseTrack(it, baseUrl) } }

        fun parseCardsArray(arr: JSONArray?, type: MediaItemType): List<MediaCardItem> =
            if (arr == null) emptyList()
            else (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { parseCardItem(it, type, baseUrl) } }

        fun findSectionArray(vararg keys: String): JSONArray? {
            val scopes = listOfNotNull(container, root.takeIf { it !== container })
            for (scope in scopes) {
                for (key in keys) {
                    when (val raw = scope.opt(key)) {
                        is JSONArray -> if (raw.length() > 0) return raw
                        is JSONObject -> {
                            val nested = raw.optJSONArray("results")
                                ?: raw.optJSONArray("data")
                                ?: raw.optJSONArray("items")
                            if (nested != null && nested.length() > 0) return nested
                        }
                    }
                }
            }
            return null
        }

        val tracks = parseTracksArray(findSectionArray("tracks", "songs", "items"))
        val rawAlbums = parseCardsArray(findSectionArray("albums", "topAlbums", "album"), MediaItemType.ALBUM)
        val rawArtists = parseCardsArray(findSectionArray("artists", "topArtists", "artist", "channels"), MediaItemType.ARTIST)
        val playlists = parseCardsArray(findSectionArray("playlists", "topPlaylists", "playlist"), MediaItemType.PLAYLIST)
        val (albums, artists) = deriveFallbackCollections(tracks, rawAlbums, rawArtists)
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
