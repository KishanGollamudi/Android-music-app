package com.example

import com.example.player.StreamMatchValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamMatchValidatorTest {

    @Test
    fun `accepts exact international match with parenthetical tag`() {
        val reason = StreamMatchValidator.isValidTrackMatch(
            requestedTitle = "Levitating",
            requestedArtist = "Dua Lipa",
            requestedDurationMs = 203_000L,
            candidateTitle = "Levitating (Official Audio)",
            candidateArtist = "Dua Lipa",
            candidateDurationMs = 205_000L
        )
        assertNull("Expected valid match, got: $reason", reason)
    }

    @Test
    fun `rejects wrong artist even when title matches`() {
        val reason = StreamMatchValidator.isValidTrackMatch(
            requestedTitle = "Levitating",
            requestedArtist = "Dua Lipa",
            requestedDurationMs = 203_000L,
            candidateTitle = "Levitating",
            candidateArtist = "Random Cover Singer",
            candidateDurationMs = 203_000L
        )
        assertNotNull(reason)
        assertTrue(reason!!.contains("artist mismatch"))
    }

    @Test
    fun `rejects cover karaoke remix mashup slowed 8d lofi ringtone instrumental`() {
        val junkTitles = listOf(
            "Levitating (Cover)",
            "Levitating Karaoke",
            "Levitating Remix",
            "Levitating Mashup",
            "Levitating Slowed + Reverb",
            "Levitating 8D Audio",
            "Levitating LoFi",
            "Levitating Ringtone",
            "Levitating Instrumental",
            "Levitating Tribute"
        )
        for (junk in junkTitles) {
            val reason = StreamMatchValidator.isValidTrackMatch(
                requestedTitle = "Levitating",
                requestedArtist = "Dua Lipa",
                requestedDurationMs = 203_000L,
                candidateTitle = junk,
                candidateArtist = "Dua Lipa",
                candidateDurationMs = 203_000L
            )
            assertNotNull("Expected rejection for '$junk'", reason)
        }
    }

    @Test
    fun `allows remix when requested title asks for remix`() {
        val reason = StreamMatchValidator.isValidTrackMatch(
            requestedTitle = "Levitating (Remix)",
            requestedArtist = "Dua Lipa, DaBaby",
            requestedDurationMs = 203_000L,
            candidateTitle = "Levitating (Remix)",
            candidateArtist = "Dua Lipa",
            candidateDurationMs = 203_000L
        )
        assertNull("Expected valid remix match, got: $reason", reason)
    }

    @Test
    fun `enforces 8 second duration tolerance strictly`() {
        val within = StreamMatchValidator.isValidTrackMatch(
            requestedTitle = "Levitating",
            requestedArtist = "Dua Lipa",
            requestedDurationMs = 203_000L,
            candidateTitle = "Levitating",
            candidateArtist = "Dua Lipa",
            candidateDurationMs = 211_000L
        )
        assertNull("Expected 8s diff to pass, got: $within", within)

        val outside = StreamMatchValidator.isValidTrackMatch(
            requestedTitle = "Levitating",
            requestedArtist = "Dua Lipa",
            requestedDurationMs = 203_000L,
            candidateTitle = "Levitating",
            candidateArtist = "Dua Lipa",
            candidateDurationMs = 212_000L
        )
        assertNotNull("Expected 9s diff to fail", outside)
        assertTrue(outside!!.contains("duration mismatch"))
    }

    @Test
    fun `rejects completely different title`() {
        assertFalse(StreamMatchValidator.titleMatches("Levitating", "Houdini"))
        val reason = StreamMatchValidator.isValidTrackMatch(
            requestedTitle = "Levitating",
            requestedArtist = "Dua Lipa",
            requestedDurationMs = 203_000L,
            candidateTitle = "Houdini",
            candidateArtist = "Dua Lipa",
            candidateDurationMs = 203_000L
        )
        assertNotNull(reason)
        assertTrue(reason!!.contains("title mismatch"))
    }

    @Test
    fun `strips youtube noise tags and pipe suffixes`() {
        assertEquals(
            "Jeeja",
            StreamMatchValidator.stripTitleNoise("Jeeja Official Video | Darshan Raval | Chandni B. | Lijo")
        )
        assertEquals(
            "Kesariya",
            StreamMatchValidator.stripTitleNoise("Kesariya Full Song (From \"Brahmastra\") [Lyrics] 4K HD")
        )
        assertEquals(
            "Butta Bomma",
            StreamMatchValidator.stripTitleNoise("Butta Bomma • Lyrical Video | Allu Arjun")
        )
    }

    @Test
    fun `extracts primary singer from youtube pipe delimited title`() {
        assertEquals(
            "Darshan Raval",
            StreamMatchValidator.extractArtistFromTitle("Jeeja Official Video | Darshan Raval | Chandni B. | Lijo")
        )
        assertEquals(
            "",
            StreamMatchValidator.extractArtistFromTitle("Jeeja Official Video | T-Series")
        )
    }

    @Test
    fun `treats generic record labels and channels as non blocking`() {
        val labels = listOf(
            "Indie Music Label",
            "T-Series",
            "Sony Music India",
            "Zee Music Company",
            "Saregama",
            "YRF",
            "Aditya Music",
            "Lahari Music",
            "Arijit Singh - Topic",
            "DuaLipaVEVO"
        )
        for (label in labels) {
            assertTrue("Expected generic label for '$label'", StreamMatchValidator.isGenericLabelOrChannel(label))
            assertTrue(
                "Expected non-blocking artist match for '$label'",
                StreamMatchValidator.artistMatches(label, "Darshan Raval")
            )
        }
        assertFalse(StreamMatchValidator.isGenericLabelOrChannel("Dua Lipa"))
    }

    @Test
    fun `validates youtube style title with generic label artist`() {
        val reason = StreamMatchValidator.isValidTrackMatch(
            requestedTitle = "Jeeja Official Video | Darshan Raval | Chandni B. | Lijo",
            requestedArtist = "Indie Music Label",
            requestedDurationMs = 215_000L,
            candidateTitle = "Jeeja",
            candidateArtist = "Darshan Raval",
            candidateDurationMs = 214_000L
        )
        assertNull("Expected valid match for YouTube-style title with generic label, got: $reason", reason)
    }

    @Test
    fun `identifies eleven character youtube video ids`() {
        assertTrue(StreamMatchValidator.isYouTubeVideoId("dQw4w9WgXcQ"))
        assertTrue(StreamMatchValidator.isYouTubeVideoId("abc_123-XYZ"))
        assertFalse(StreamMatchValidator.isYouTubeVideoId("saavn_12345"))
        assertFalse(StreamMatchValidator.isYouTubeVideoId("too_short"))
    }
}
