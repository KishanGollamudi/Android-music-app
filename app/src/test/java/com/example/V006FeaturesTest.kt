package com.example

import com.example.player.AudioCacheManager
import com.example.player.StreamMatchValidator
import com.example.player.StreamMatchValidator.InlineTrackAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V006FeaturesTest {

    @Test
    fun inlinePlayPause_togglesActiveTrackAndStartsOtherTrack() {
        var currentTrackId: String? = "track_1"
        var isPlaying = true

        // Tapping active track pauses it
        when (StreamMatchValidator.resolveInlineTrackAction(currentTrackId, "track_1")) {
            InlineTrackAction.TOGGLE_PLAY_PAUSE -> isPlaying = !isPlaying
            InlineTrackAction.PLAY_NEW_TRACK -> {
                currentTrackId = "track_1"
                isPlaying = true
            }
        }
        assertEquals("track_1", currentTrackId)
        assertFalse(isPlaying)

        // Tapping active track again resumes it
        when (StreamMatchValidator.resolveInlineTrackAction(currentTrackId, "track_1")) {
            InlineTrackAction.TOGGLE_PLAY_PAUSE -> isPlaying = !isPlaying
            InlineTrackAction.PLAY_NEW_TRACK -> {
                currentTrackId = "track_1"
                isPlaying = true
            }
        }
        assertEquals("track_1", currentTrackId)
        assertTrue(isPlaying)

        // Tapping a different track starts it immediately
        isPlaying = false
        when (StreamMatchValidator.resolveInlineTrackAction(currentTrackId, "track_2")) {
            InlineTrackAction.TOGGLE_PLAY_PAUSE -> isPlaying = !isPlaying
            InlineTrackAction.PLAY_NEW_TRACK -> {
                currentTrackId = "track_2"
                isPlaying = true
            }
        }
        assertEquals("track_2", currentTrackId)
        assertTrue(isPlaying)
    }

    @Test
    fun nonMusicFilter_rejectsNewsDebatesMoviesAndLongVideos() {
        assertTrue(StreamMatchValidator.isNonMusicUpload("Breaking News Live", "TV9 Telugu", 180_000L))
        assertTrue(StreamMatchValidator.isNonMusicUpload("Morning Bulletin", "ABN Andhra Jyothi", 240_000L))
        assertTrue(StreamMatchValidator.isNonMusicUpload("CBI Raid Exposed", "NTV News", 300_000L))
        assertTrue(StreamMatchValidator.isNonMusicUpload("Prime Time Debate", "NDTV", 600_000L))
        assertTrue(StreamMatchValidator.isNonMusicUpload("OG Movie Review & Public Talk", "Cinema Desk", 210_000L))
        assertTrue(StreamMatchValidator.isNonMusicUpload("Latest Blockbuster Full Movie", "Movie Hub", 400_000L))
        assertTrue(StreamMatchValidator.isNonMusicUpload("Non-Stop Jukebox Mix", "Sony Music", 15L * 60_000L))

        assertFalse(StreamMatchValidator.isNonMusicUpload("Firestorm Lyric Video", "Sony Music South", 230_000L))
        assertFalse(StreamMatchValidator.isNonMusicUpload("Jeeja Official Video", "Indie Music Label", 215_000L))
    }

    @Test
    fun officialChannelBoost_ranksTopicAndLabelsHigherThanGenericUploads() {
        val topicScore = StreamMatchValidator.musicQualityScore("Karuppa Kooda Va", "Anirudh - Topic", 220_000L)
        val labelScore = StreamMatchValidator.musicQualityScore("Karuppa Kooda Va Official Audio", "Think Music India", 220_000L)
        val randomScore = StreamMatchValidator.musicQualityScore("Karuppa Kooda Va", "Random Fan Channel", 220_000L)
        val vevoScore = StreamMatchValidator.musicQualityScore("Starboy", "TheWeekndVEVO", 230_000L)

        assertTrue(StreamMatchValidator.isOfficialMusicChannel("Anirudh - Topic"))
        assertTrue(StreamMatchValidator.isOfficialMusicChannel("Sony Music South"))
        assertTrue(StreamMatchValidator.isOfficialMusicChannel("T-Series"))
        assertTrue(StreamMatchValidator.isOfficialMusicChannel("Lahari Music"))
        assertTrue(StreamMatchValidator.isOfficialMusicChannel("TheWeekndVEVO"))
        assertFalse(StreamMatchValidator.isOfficialMusicChannel("Random Fan Channel"))

        assertTrue(topicScore > labelScore)
        assertTrue(labelScore > randomScore)
        assertTrue(vevoScore > randomScore)
    }

    @Test
    fun formatChipQuery_expandsShortGenreAndLanguageLabels() {
        assertEquals("Telugu hit songs", StreamMatchValidator.formatChipQuery("Telugu"))
        assertEquals("Hindi hit songs", StreamMatchValidator.formatChipQuery("Hindi"))
        assertEquals("Tamil hit songs", StreamMatchValidator.formatChipQuery("Tamil"))
        assertEquals("English hit songs", StreamMatchValidator.formatChipQuery("English"))
        assertEquals("Lo-Fi songs", StreamMatchValidator.formatChipQuery("Lo-Fi"))
        assertEquals("Late Night songs", StreamMatchValidator.formatChipQuery("Late Night"))
        assertEquals("Telugu Hits", StreamMatchValidator.formatChipQuery("Telugu Hits"))
    }

    @Test
    fun formatCacheSizeLabel_formatsBytesKilobytesMegabytesAndGigabytes() {
        assertEquals("0 B", AudioCacheManager.formatCacheSizeLabel(0L))
        assertEquals("0 B", AudioCacheManager.formatCacheSizeLabel(-50L))
        assertEquals("512 KB", AudioCacheManager.formatCacheSizeLabel(512L * 1024L))
        assertEquals("142 MB", AudioCacheManager.formatCacheSizeLabel(142L * 1024L * 1024L))
        assertEquals("1.2 GB", AudioCacheManager.formatCacheSizeLabel((1.2 * 1024 * 1024 * 1024).toLong()))
    }
}
