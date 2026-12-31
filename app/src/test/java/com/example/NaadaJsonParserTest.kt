package com.example

import com.example.data.model.MediaCardItem
import com.example.data.model.MediaItemType
import com.example.data.model.Track
import com.example.data.remote.NaadaJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NaadaJsonParserTest {

    @Test
    fun derivesAlbumsAndArtistsWhenSearchResponseContainsOnlyTracks() {
        val json = """
            {
              "songs": [
                {
                  "id": "t1",
                  "title": "Kesariya",
                  "artist": "Arijit Singh, Pritam",
                  "album": "Brahmastra",
                  "artworkUrl": "https://example.com/brahmastra.jpg"
                },
                {
                  "id": "t2",
                  "title": "Deva Deva",
                  "artist": "Arijit Singh",
                  "album": "brahmastra",
                  "artworkUrl": ""
                },
                {
                  "id": "t3",
                  "title": "Channel Upload",
                  "artist": "YouTube",
                  "album": "",
                  "artworkUrl": "https://example.com/yt.jpg"
                }
              ]
            }
        """.trimIndent()

        val results = NaadaJsonParser.parseSearchResults(json)

        assertEquals(3, results.tracks.size)
        assertEquals(1, results.albums.size)
        assertEquals("Brahmastra", results.albums.first().title)
        assertEquals(MediaItemType.ALBUM, results.albums.first().type)
        assertTrue(results.albums.first().id.startsWith(NaadaJsonParser.DERIVED_ALBUM_PREFIX))
        assertEquals("https://example.com/brahmastra.jpg", results.albums.first().artworkUrl)

        assertEquals(listOf("Arijit Singh", "Pritam"), results.artists.map { it.title })
        assertTrue(results.artists.all { it.type == MediaItemType.ARTIST })
        assertTrue(results.artists.all { it.id.startsWith(NaadaJsonParser.DERIVED_ARTIST_PREFIX) })
    }

    @Test
    fun parsesExplicitAlbumsAndArtistsFromAlternateKeysWithoutOverwriting() {
        val json = """
            {
              "data": {
                "songs": [
                  {
                    "id": "t1",
                    "title": "Song One",
                    "artist": "Fallback Artist",
                    "album": "Fallback Album"
                  }
                ],
                "topAlbums": {
                  "data": [
                    {
                      "albumId": "alb_42",
                      "title": "Explicit Album",
                      "subtitle": "2025 Album"
                    }
                  ]
                },
                "artists": {
                  "items": [
                    {
                      "artistId": "art_9",
                      "name": "Explicit Artist"
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val results = NaadaJsonParser.parseSearchResults(json)

        assertEquals(1, results.albums.size)
        assertEquals("alb_42", results.albums.first().id)
        assertEquals("Explicit Album", results.albums.first().title)

        assertEquals(1, results.artists.size)
        assertEquals("art_9", results.artists.first().id)
        assertEquals("Explicit Artist", results.artists.first().title)
    }

    @Test
    fun deriveFallbackCollectionsBackfillsMissingArtworkAndPreservesExistingLists() {
        val tracks = listOf(
            Track(id = "1", title = "A", artist = "Shreya Ghoshal", album = "Rockstar", artworkUrl = ""),
            Track(id = "2", title = "B", artist = "Shreya Ghoshal", album = "Rockstar", artworkUrl = "https://img/r.jpg")
        )
        val existingArtists = listOf(
            MediaCardItem(
                id = "art_1",
                title = "Existing",
                subtitle = "Artist",
                artworkUrl = "",
                type = MediaItemType.ARTIST
            )
        )

        val (albums, artists) = NaadaJsonParser.deriveFallbackCollections(
            tracks = tracks,
            existingAlbums = emptyList(),
            existingArtists = existingArtists
        )

        assertEquals(1, albums.size)
        assertEquals("https://img/r.jpg", albums.first().artworkUrl)
        assertEquals(existingArtists, artists)
    }

    @Test
    fun derivesAlbumsAndArtistsFromYouTubeVideoSongsWithEmptyAlbumFields() {
        val ytSongs = listOf(
            Track(
                id = "yt1",
                title = "Karuppa Kooda Va - Video Song",
                artist = "Think Music India",
                album = "",
                artworkUrl = "https://img/karuppa.jpg",
                source = "youtube"
            ),
            Track(
                id = "yt2",
                title = "They Call Him OG - Firestorm (From \"They Call Him OG\")",
                artist = "Sony Music South",
                album = "",
                artworkUrl = "https://img/og.jpg",
                source = "youtube"
            )
        )

        val (albums, artists) = NaadaJsonParser.deriveFallbackCollections(
            tracks = ytSongs,
            query = "they call him OG"
        )

        assertTrue("Albums must not be empty for YouTube video songs", albums.isNotEmpty())
        assertTrue("Artists must not be empty for YouTube video songs", artists.isNotEmpty())
        assertTrue(albums.any { it.title.equals("They Call Him OG", ignoreCase = true) })
        assertTrue(artists.any { it.title == "Think Music India" })
        assertTrue(artists.any { it.title == "Sony Music South" })

        albums.forEach { album ->
            val matched = NaadaJsonParser.matchTracksForDerivedCollection(ytSongs, album)
            assertTrue("Album '${album.title}' must resolve to playable tracks", matched.isNotEmpty())
        }
        artists.forEach { artist ->
            val matched = NaadaJsonParser.matchTracksForDerivedCollection(ytSongs, artist)
            assertTrue("Artist '${artist.title}' must resolve to playable tracks", matched.isNotEmpty())
        }
    }

    @Test
    fun fallsBackToSyntheticQueryCollectionWhenSongsHaveNoAlbumCues() {
        val songs = listOf(
            Track(id = "y1", title = "Karuppa", artist = "Think Music India", album = "", artworkUrl = "https://img/k.jpg"),
            Track(id = "y2", title = "Kooda Va", artist = "Think Music India", album = "", artworkUrl = "")
        )

        val (albums, artists) = NaadaJsonParser.deriveFallbackCollections(
            tracks = songs,
            query = "karuppa"
        )

        assertEquals(1, albums.size)
        assertEquals("Karuppa — Top Hits", albums.first().title)
        assertEquals("https://img/k.jpg", albums.first().artworkUrl)
        assertEquals(2, NaadaJsonParser.matchTracksForDerivedCollection(songs, albums.first()).size)
        assertEquals(1, artists.size)
        assertEquals("Think Music India", artists.first().title)
    }
}
