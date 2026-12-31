package com.example.data.local

import com.example.data.model.Track
import com.example.player.StreamMatchValidator

/**
 * Pure-Kotlin deduplication and capping helpers for Recent Searches and Recently Played.
 */
object HistorySanitizer {
    const val MAX_RECENT_SEARCHES = 3

    fun normalizeQueryKey(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase()

    fun sanitizeRecentSearchInput(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ")

    /**
     * Deduplicates [queries] case-insensitively (preserving order — most recent first),
     * drops blank entries, and caps at [maxItems].
     */
    fun dedupeRecentSearches(
        queries: List<String>,
        maxItems: Int = MAX_RECENT_SEARCHES
    ): List<String> {
        val seen = linkedSetOf<String>()
        val result = ArrayList<String>(minOf(queries.size, maxItems))
        for (raw in queries) {
            val cleaned = sanitizeRecentSearchInput(raw)
            if (cleaned.isEmpty()) continue
            val key = cleaned.lowercase()
            if (seen.add(key)) {
                result.add(cleaned)
                if (result.size >= maxItems) break
            }
        }
        return result
    }

    /**
     * Canonical key for deduplicating Recently Played tracks across different stream sources
     * (e.g., JioSaavn ID vs NewPipe YouTube videoId pointing to the same song).
     */
    fun recentTrackDedupeKey(title: String, artist: String, fallbackId: String): String {
        val normTitle = StreamMatchValidator.normalizeWithoutParens(title)
        val normArtist = StreamMatchValidator.normalize(
            StreamMatchValidator.extractPrimaryArtist(artist).ifBlank {
                StreamMatchValidator.extractArtistFromTitle(title)
            }
        )
        return if (normTitle.isNotBlank()) {
            "t:$normTitle|a:$normArtist"
        } else {
            "id:${fallbackId.trim().lowercase()}"
        }
    }

    /** Deduplicates [tracks] preserving order (most recent first). */
    fun dedupeRecentTracks(tracks: List<Track>): List<Track> {
        val seen = linkedSetOf<String>()
        val result = ArrayList<Track>(tracks.size)
        for (track in tracks) {
            val key = recentTrackDedupeKey(track.title, track.artist, track.id)
            if (seen.add(key)) {
                result.add(track)
            }
        }
        return result
    }
}
