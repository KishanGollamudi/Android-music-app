package com.example.data.backup

import com.example.data.model.LocalProfile
import com.example.data.model.Track
import com.example.data.model.UserPlaylist
import com.example.ui.theme.AccentPreset
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
    val profile: LocalProfile,
    val theme: AccentPreset?,
    val tracksPlayed: Int,
    val totalListeningMs: Long,
    val likedTracks: List<Track>,
    val playlists: List<UserPlaylist>
)

/**
 * Serializes and parses user-portable JSON backups containing profile, listening stats,
 * theme preference, liked tracks, and custom playlists.
 */
object NaadaBackupManager {

    private const val BACKUP_VERSION = 1

    fun exportToJson(
        profile: LocalProfile,
        theme: AccentPreset,
        tracksPlayed: Int,
        totalListeningMs: Long,
        likedTracks: List<Track>,
        playlists: List<UserPlaylist>
    ): String {
        val root = JSONObject()
        root.put("app", "Naada")
        root.put("version", BACKUP_VERSION)
        root.put("exportedAtMs", System.currentTimeMillis())

        root.put(
            "profile",
            JSONObject()
                .put("displayName", profile.displayName)
                .put("favoriteGenres", JSONArray(profile.favoriteGenres))
                .put("onboarded", profile.onboarded)
        )
        root.put("theme", theme.apiId)
        root.put(
            "stats",
            JSONObject()
                .put("tracksPlayed", tracksPlayed)
                .put("totalListeningMs", totalListeningMs)
        )
        root.put("likedTracks", JSONArray().apply { likedTracks.forEach { put(serializeTrack(it)) } })
        root.put(
            "playlists",
            JSONArray().apply {
                playlists.forEach { pl ->
                    put(
                        JSONObject()
                            .put("id", pl.id)
                            .put("name", pl.name)
                            .put("description", pl.description)
                            .put("createdAt", pl.createdAt)
                            .put("tracks", JSONArray().apply { pl.tracks.forEach { put(serializeTrack(it)) } })
                    )
                }
            }
        )
        return root.toString(2)
    }

    fun parseFromJson(rawJson: String): Result<BackupPayload> = runCatching {
        val root = JSONObject(rawJson)
        val profileObj = root.optJSONObject("profile")
        val genresArr = profileObj?.optJSONArray("favoriteGenres")
        val genres = if (genresArr != null) {
            (0 until genresArr.length()).mapNotNull { i ->
                genresArr.optString(i).trim().takeIf { it.isNotEmpty() }
            }
        } else emptyList()

        val profile = LocalProfile(
            displayName = profileObj?.optString("displayName").orEmpty(),
            favoriteGenres = genres,
            onboarded = profileObj?.optBoolean("onboarded", true) ?: true
        )

        val theme = AccentPreset.fromIdOrName(root.optString("theme"))
        val statsObj = root.optJSONObject("stats")
        val tracksPlayed = statsObj?.optInt("tracksPlayed", 0) ?: 0
        val totalListeningMs = statsObj?.optLong("totalListeningMs", 0L) ?: 0L

        val likedTracks = readTrackArray(root.optJSONArray("likedTracks"))

        val playlistsArr = root.optJSONArray("playlists")
        val playlists = if (playlistsArr != null) {
            (0 until playlistsArr.length()).mapNotNull { i ->
                val obj = playlistsArr.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("name").trim()
                if (name.isEmpty()) return@mapNotNull null
                UserPlaylist(
                    id = obj.optString("id").ifBlank { "pl_import_$i" },
                    name = name,
                    description = obj.optString("description"),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    tracks = readTrackArray(obj.optJSONArray("tracks"))
                )
            }
        } else emptyList()

        BackupPayload(
            profile = profile,
            theme = theme,
            tracksPlayed = tracksPlayed.coerceAtLeast(0),
            totalListeningMs = totalListeningMs.coerceAtLeast(0L),
            likedTracks = likedTracks,
            playlists = playlists
        )
    }

    private fun serializeTrack(track: Track): JSONObject = JSONObject()
        .put("id", track.id)
        .put("title", track.title)
        .put("artist", track.artist)
        .put("album", track.album)
        .put("artworkUrl", track.artworkUrl)
        .put("durationMs", track.durationMs)
        .put("source", track.source)

    private fun readTrackArray(arr: JSONArray?): List<Track> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = obj.optString("id").trim()
            val title = obj.optString("title").trim()
            if (id.isEmpty() || title.isEmpty()) return@mapNotNull null
            Track(
                id = id,
                title = title,
                artist = obj.optString("artist"),
                album = obj.optString("album"),
                artworkUrl = obj.optString("artworkUrl"),
                durationMs = obj.optLong("durationMs", 0L),
                source = obj.optString("source", "jiosaavn")
            )
        }
    }
}
