package com.example

import com.example.data.local.HistorySanitizer
import com.example.data.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class HistorySanitizerTest {

    @Test
    fun `deduplicates recent searches case insensitively trims whitespace and caps at three`() {
        val raw = listOf(
            "  Telugu Hits  ",
            "telugu hits",
            "   ",
            "Lo-Fi",
            "KESARIYA",
            "lo-fi",
            "Global Pop",
            "Hindi"
        )
        val result = HistorySanitizer.dedupeRecentSearches(raw)
        assertEquals(listOf("Telugu Hits", "Lo-Fi", "KESARIYA"), result)
    }

    @Test
    fun `deduplicates recently played tracks across different source ids`() {
        val tracks = listOf(
            Track(id = "yt_abc12345", title = "Jeeja Official Video | Darshan Raval", artist = "Indie Music Label", source = "youtube"),
            Track(id = "saavn_1", title = "Levitating", artist = "Dua Lipa", source = "jiosaavn"),
            Track(id = "saavn_jeeja", title = "Jeeja", artist = "Darshan Raval", source = "jiosaavn"),
            Track(id = "yt_lev", title = "Levitating (Official Audio)", artist = "Dua Lipa", source = "youtube")
        )
        val deduped = HistorySanitizer.dedupeRecentTracks(tracks)
        assertEquals(2, deduped.size)
        assertEquals("yt_abc12345", deduped[0].id)
        assertEquals("saavn_1", deduped[1].id)
    }

    @Test
    fun `normalizes internal whitespace in search inputs`() {
        assertEquals("telugu hits", HistorySanitizer.sanitizeRecentSearchInput("  telugu   hits  "))
    }
}
