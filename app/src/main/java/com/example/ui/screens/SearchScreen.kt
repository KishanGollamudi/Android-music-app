package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.DetailType
import com.example.data.model.SearchResults
import com.example.data.model.Track
import com.example.ui.UiContentState
import com.example.ui.components.AlbumSquareCard
import com.example.ui.components.ArtistCircleCard
import com.example.ui.components.MehfilArtwork
import com.example.ui.components.PlaylistSquareCard
import com.example.ui.components.SkeletonBox
import com.example.ui.components.TrackRow
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilTextMuted
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    query: String,
    searchState: UiContentState<SearchResults>?,
    currentTrackId: String?,
    likedSongIds: Set<String>,
    bottomContentPadding: Dp,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenDetail: (String, DetailType) -> Unit
) {
    val songPalette = LocalSongPalette.current
    val quickTags = listOf("Arijit Singh", "Kishore Kumar", "Pritam", "Lata Mangeshkar", "AR Rahman", "Sufi")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.displaySmall,
            color = MehfilTextPrimary,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp)
        )

        // Rounded Glass Pill Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .height(52.dp)
                .clip(CircleShape)
                .background(Color(0xCC1B1B22))
                .border(1.dp, MehfilHairlineBorder, CircleShape)
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search",
                tint = songPalette.accent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "What do you want to listen to?",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MehfilTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MehfilTextPrimary),
                    cursorBrush = SolidColor(songPalette.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input")
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = MehfilTextSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (searchState) {
            null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "Trending Searches",
                        style = MaterialTheme.typography.titleMedium,
                        color = MehfilTextPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        quickTags.forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x99191920))
                                    .border(1.dp, MehfilHairlineBorder, CircleShape)
                                    .clickable { onQueryChange(tag) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MehfilTextPrimary
                                )
                            }
                        }
                    }
                }
            }

            is UiContentState.Loading -> {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        shape = RoundedCornerShape(20.dp)
                    )
                    repeat(5) {
                        SkeletonBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }
            }

            is UiContentState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = searchState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MehfilTextSecondary
                    )
                }
            }

            is UiContentState.Success -> {
                val results = searchState.data
                val hasAny = results.topResultTrack != null ||
                    results.topResultAlbum != null ||
                    results.topResultArtist != null ||
                    results.songs.isNotEmpty() ||
                    results.albums.isNotEmpty() ||
                    results.artists.isNotEmpty() ||
                    results.playlists.isNotEmpty()

                if (!hasAny) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No results found for \"$query\"",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MehfilTextSecondary
                        )
                    }
                } else {
                    // Render backend's already-ranked results strictly in order
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomContentPadding),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        val topTrack = results.topResultTrack
                        val topAlbum = results.topResultAlbum
                        val topArtist = results.topResultArtist

                        if (topTrack != null || topAlbum != null || topArtist != null) {
                            item {
                                Text(
                                    text = "Top Result",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MehfilTextPrimary,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                TopResultCard(
                                    track = topTrack,
                                    albumTitle = topAlbum?.title,
                                    albumSubtitle = topAlbum?.subtitle,
                                    albumArtwork = topAlbum?.artworkUrl,
                                    artistName = topArtist?.name,
                                    artistArtwork = topArtist?.artworkUrl,
                                    onClick = {
                                        when {
                                            topTrack != null -> onPlayTrack(topTrack, results.songs)
                                            topAlbum != null -> onOpenDetail(topAlbum.id, topAlbum.type)
                                            topArtist != null -> onOpenDetail(topArtist.id, DetailType.ARTIST)
                                        }
                                    },
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                            }
                        }

                        if (results.songs.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Songs",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MehfilTextPrimary,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                            }
                            itemsIndexed(results.songs, key = { _, it -> "sr_${it.id}" }) { index, track ->
                                TrackRow(
                                    track = track,
                                    isPlayingTrack = track.id == currentTrackId,
                                    isLiked = track.id in likedSongIds,
                                    onPlayClick = { onPlayTrack(track, results.songs) },
                                    onToggleLike = { onToggleLike(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    modifier = Modifier
                                        .padding(horizontal = 12.dp)
                                        .testTag("search_song_$index")
                                )
                            }
                        }

                        if (results.albums.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Albums",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MehfilTextPrimary,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(results.albums, key = { "sa_${it.id}" }) { album ->
                                        AlbumSquareCard(
                                            album = album,
                                            onClick = { onOpenDetail(album.id, album.type) }
                                        )
                                    }
                                }
                            }
                        }

                        if (results.artists.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Artists",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MehfilTextPrimary,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(results.artists, key = { "sar_${it.id}" }) { artist ->
                                        ArtistCircleCard(
                                            artist = artist,
                                            onClick = { onOpenDetail(artist.id, DetailType.ARTIST) }
                                        )
                                    }
                                }
                            }
                        }

                        if (results.playlists.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Playlists",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MehfilTextPrimary,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(results.playlists, key = { "spl_${it.id}" }) { pl ->
                                        PlaylistSquareCard(
                                            playlist = pl,
                                            onClick = { onOpenDetail(pl.id, DetailType.PLAYLIST) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopResultCard(
    track: Track?,
    albumTitle: String?,
    albumSubtitle: String?,
    albumArtwork: String?,
    artistName: String?,
    artistArtwork: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val songPalette = LocalSongPalette.current
    val title = track?.title ?: albumTitle ?: artistName ?: ""
    val subtitle = when {
        track != null -> "Song  •  ${track.artist}"
        albumTitle != null -> "Album  •  ${albumSubtitle.orEmpty()}"
        else -> "Artist"
    }
    val art = track?.artworkUrl ?: albumArtwork ?: artistArtwork

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xB8181820))
            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MehfilArtwork(
            url = art,
            contentDescription = title,
            modifier = Modifier.size(76.dp),
            shape = if (artistName != null && track == null && albumTitle == null) CircleShape else RoundedCornerShape(16.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MehfilTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MehfilTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(songPalette.accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Play top result",
                tint = songPalette.onAccent
            )
        }
    }
}
