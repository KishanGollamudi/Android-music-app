package com.example

import com.example.player.StreamMatchValidator
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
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
}
