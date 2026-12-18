package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.AlbumSummary
import com.example.data.model.ArtistSummary
import com.example.data.model.DetailType
import com.example.data.model.PlaylistSummary
import com.example.data.model.Track
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.MehfilArtwork
import com.example.ui.components.TrackRow
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary

@Composable
fun LibraryScreen(
    likedSongs: List<Track>,
    likedSongIds: Set<String>,
    playlists: List<PlaylistSummary>,
    savedAlbums: List<AlbumSummary>,
    savedArtists: List<ArtistSummary>,
    currentTrackId: String?,
    bottomContentPadding: Dp,
    onPlayQueue: (List<Track>, Int, Boolean) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onOpenDetail: (String, DetailType) -> Unit
) {
    val songPalette = LocalSongPalette.current
    val tabs = listOf("Liked Songs", "Playlists", "Albums", "Artists")
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var showCreatePlaylist by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Your Library",
                style = MaterialTheme.typography.displaySmall,
                color = MehfilTextPrimary
            )
            IconButton(
                onClick = { showCreatePlaylist = true },
                modifier = Modifier.testTag("library_create_playlist_btn")
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(songPalette.accent.copy(alpha = 0.18f))
                        .border(1.dp, songPalette.accent.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Create playlist",
                        tint = songPalette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Segmented Pill Tabs
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tabs.size) { index ->
                val active = index == selectedTabIndex
                val bg by animateColorAsState(
                    targetValue = if (active) songPalette.accent else Color(0x99191920),
                    label = "libTabBg"
                )
                val fg by animateColorAsState(
                    targetValue = if (active) songPalette.onAccent else MehfilTextPrimary,
                    label = "libTabFg"
                )
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(bg)
                        .border(
                            1.dp,
                            if (active) songPalette.accent else MehfilHairlineBorder,
                            CircleShape
                        )
                        .clickable { selectedTabIndex = index }
                        .padding(horizontal = 16.dp)
                        .testTag("library_tab_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tabs[index],
                        style = MaterialTheme.typography.labelLarge,
                        color = fg
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (selectedTabIndex) {
            0 -> {
                if (likedSongs.isEmpty()) {
                    EmptyLibraryState(
                        icon = Icons.Rounded.Favorite,
                        title = "No Liked Songs yet",
                        subtitle = "Tap the heart on any song to save it permanently across restarts & reboots."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomContentPadding),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(CircleShape)
                                        .background(songPalette.accent)
                                        .clickable { onPlayQueue(likedSongs, 0, false) },
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = songPalette.onAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Play All (${likedSongs.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = songPalette.onAccent
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x991A1A22))
                                        .border(1.dp, MehfilHairlineBorder, CircleShape)
                                        .clickable { onPlayQueue(likedSongs, 0, true) },
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = null,
                                        tint = MehfilTextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Shuffle",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MehfilTextPrimary
                                    )
                                }
                            }
                        }

                        items(likedSongs, key = { "liked_${it.id}" }) { track ->
                            TrackRow(
                                track = track,
                                isPlayingTrack = track.id == currentTrackId,
                                isLiked = track.id in likedSongIds,
                                onPlayClick = {
                                    val idx = likedSongs.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    onPlayQueue(likedSongs, idx, false)
                                },
                                onToggleLike = { onToggleLike(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                    }
                }
            }

            1 -> {
                if (playlists.isEmpty()) {
                    EmptyLibraryState(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        title = "No Playlists yet",
                        subtitle = "Create a custom playlist with + and add your favorite tracks."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            bottom = bottomContentPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(playlists, key = { "pl_${it.id}" }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0x9917171C))
                                    .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(18.dp))
                                    .clickable { onOpenDetail(playlist.id, DetailType.PLAYLIST) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MehfilArtwork(
                                    url = playlist.artworkUrl,
                                    contentDescription = playlist.name,
                                    modifier = Modifier.size(56.dp),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MehfilTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${playlist.songCount} songs",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MehfilTextSecondary
                                    )
                                }
                                IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete playlist",
                                        tint = MehfilTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                if (savedAlbums.isEmpty()) {
                    EmptyLibraryState(
                        icon = Icons.Rounded.Album,
                        title = "No Saved Albums",
                        subtitle = "Open any album and tap Save to keep it handy here."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            bottom = bottomContentPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(savedAlbums, key = { "sal_${it.id}" }) { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0x9917171C))
                                    .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(18.dp))
                                    .clickable { onOpenDetail(album.id, DetailType.ALBUM) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MehfilArtwork(
                                    url = album.artworkUrl,
                                    contentDescription = album.title,
                                    modifier = Modifier.size(56.dp),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = album.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MehfilTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = album.subtitle.ifBlank { album.year ?: "Album" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MehfilTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                if (savedArtists.isEmpty()) {
                    EmptyLibraryState(
                        icon = Icons.Rounded.Person,
                        title = "No Followed Artists",
                        subtitle = "Visit an artist page and tap Follow to pin them to your library."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            bottom = bottomContentPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(savedArtists, key = { "sart_${it.id}" }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0x9917171C))
                                    .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(18.dp))
                                    .clickable { onOpenDetail(artist.id, DetailType.ARTIST) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MehfilArtwork(
                                    url = artist.artworkUrl,
                                    contentDescription = artist.name,
                                    modifier = Modifier.size(54.dp),
                                    shape = CircleShape
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MehfilTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = artist.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MehfilTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylist) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylist = false },
            onConfirm = { name ->
                showCreatePlaylist = false
                onCreatePlaylist(name)
            }
        )
    }
}

@Composable
private fun EmptyLibraryState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    val songPalette = LocalSongPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(songPalette.accent.copy(alpha = 0.14f))
                    .border(1.dp, songPalette.accent.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = songPalette.accent,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MehfilTextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MehfilTextSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}
