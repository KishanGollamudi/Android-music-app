package com.example

import com.example.data.remote.LrcLibClient
import com.example.data.remote.LrcLibMatcher
import com.example.data.remote.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcLibClientTest {

    @Test
    fun `parses centisecond millisecond multi-timestamp lines and sorts ascending`() {
        val raw = """
            [01:45.678]Later verse
            [00:12.34][01:05.50]Repeated chorus
            [00:05.2]Intro line
            [ar:Test Artist]
            [00:30.00]
        """.trimIndent()

        val lines = LrcParser.parse(raw)
        assertEquals(4, lines.size)
        assertEquals(5_200L, lines[0].timeMs)
        assertEquals("Intro line", lines[0].text)
        assertEquals(12_340L, lines[1].timeMs)
        assertEquals("Repeated chorus", lines[1].text)
        assertEquals(65_500L, lines[2].timeMs)
        assertEquals("Repeated chorus", lines[2].text)
        assertEquals(105_678L, lines[3].timeMs)
        assertEquals("Later verse", lines[3].text)
    }

    @Test
    fun `sanitizes youtube style titles and extracts artist from generic label`() {
        val jeeja = LrcLibMatcher.sanitize(
            rawTitle = "Jeeja Official Video | Darshan Raval | Chandni B. | Lijo",
            rawArtist = "Indie Music Label"
        )
        assertEquals("Jeeja", jeeja.title)
        assertEquals("Darshan Raval", jeeja.artist)

        val movieTrack = LrcLibMatcher.sanitize(
            rawTitle = "Kesariya Full Song (From \"Brahmastra\") [Lyrics] 4K HD",
            rawArtist = "Sony Music India"
        )
        assertEquals("Kesariya", movieTrack.title)
        assertEquals("", movieTrack.artist)

        val normal = LrcLibMatcher.sanitize(
            rawTitle = "Levitating (Official Audio)",
            rawArtist = "Dua Lipa, DaBaby"
        )
        assertEquals("Levitating", normal.title)
        assertEquals("Dua Lipa", normal.artist)
    }

    @Test
    fun `scores synced over plain and closer duration higher`() {
        val syncedClose = LrcLibMatcher.scoreCandidate(
            requestedTitle = "Jeeja",
            candidateTitle = "Jeeja",
            requestedDurationSec = 215.0,
            candidateDurationSec = 217.0,
            hasSynced = true,
            hasPlain = true,
            isInstrumental = false
        )
        val plainClose = LrcLibMatcher.scoreCandidate(
            requestedTitle = "Jeeja",
            candidateTitle = "Jeeja",
            requestedDurationSec = 215.0,
            candidateDurationSec = 217.0,
            hasSynced = false,
            hasPlain = true,
            isInstrumental = false
        )
        val syncedMediumDiff = LrcLibMatcher.scoreCandidate(
            requestedTitle = "Jeeja",
            candidateTitle = "Jeeja",
            requestedDurationSec = 215.0,
            candidateDurationSec = 223.0,
            hasSynced = true,
            hasPlain = false,
            isInstrumental = false
        )
        val syncedFarDiff = LrcLibMatcher.scoreCandidate(
            requestedTitle = "Jeeja",
            candidateTitle = "Jeeja",
            requestedDurationSec = 215.0,
            candidateDurationSec = 260.0,
            hasSynced = true,
            hasPlain = false,
            isInstrumental = false
        )

        assertTrue("Expected synced > plain", syncedClose > plainClose)
        assertTrue("Expected ±3s > ±10s", syncedClose > syncedMediumDiff)
        assertTrue("Expected ±10s > far duration", syncedMediumDiff > syncedFarDiff)
    }

    @Test
    fun `uses versioned github user agent header`() {
        assertEquals(
            "Naada/0.0.4 (https://github.com/KishanGollamudi/Android-music-app)",
            LrcLibClient.USER_AGENT
        )
    }
}
