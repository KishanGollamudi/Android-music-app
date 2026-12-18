package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AlbumSummary
import com.example.data.model.ArtistSummary
import com.example.data.model.PlaylistSummary
import com.example.data.model.Track
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilLikeActive
import com.example.ui.theme.MehfilSurfaceDark
import com.example.ui.theme.MehfilSurfaceElevated
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary
import com.example.ui.theme.TabularNumeralStyle

@Composable
fun TrackRow(
    track: Track,
    isPlayingTrack: Boolean,
    isLiked: Boolean,
    onPlayClick: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToPlaylist: () -> Unit,
    modifier: Modifier = Modifier,
    trackNumber: Int? = null
) {
    val songPalette = LocalSongPalette.current
    val heartTint by animateColorAsState(
        targetValue = if (isLiked) MehfilLikeActive else MehfilTextSecondary,
        label = "rowHeartTint"
    )
    val rowBg = if (isPlayingTrack) {
        songPalette.accent.copy(alpha = 0.14f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .then(
                if (isPlayingTrack) Modifier.border(
                    1.dp,
                    songPalette.accent.copy(alpha = 0.35f),
                    RoundedCornerShape(14.dp)
                ) else Modifier
            )
            .clickable(onClick = onPlayClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (trackNumber != null) {
            Box(
                modifier = Modifier.width(28.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isPlayingTrack) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Currently playing",
                        tint = songPalette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = trackNumber.toString(),
                        style = TabularNumeralStyle,
                        color = MehfilTextSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
        }

        Box(contentAlignment = Alignment.Center) {
            MehfilArtwork(
                url = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier.size(50.dp),
                shape = RoundedCornerShape(12.dp)
            )
            if (isPlayingTrack && trackNumber == null) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Playing",
                        tint = songPalette.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isPlayingTrack) songPalette.accent else MehfilTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = buildString {
                    append(track.artist)
                    if (track.durationSec > 0) {
                        append("  •  ")
                        append(formatDurationSec(track.durationSec))
                    }
                },
                style = TabularNumeralStyle.copy(color = MehfilTextSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onToggleLike,
            modifier = Modifier.testTag("like_track_${track.id}")
        ) {
            Icon(
                imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (isLiked) "Remove from Liked Songs" else "Add to Liked Songs",
                tint = heartTint,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = onAddToPlaylist,
            modifier = Modifier.testTag("playlist_add_${track.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add to playlist",
                tint = MehfilTextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun AlbumSquareCard(
    album: AlbumSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(148.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x8017171C))
            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        MehfilArtwork(
            url = album.artworkUrl,
            contentDescription = album.title,
            modifier = Modifier.size(128.dp),
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = album.title,
            style = MaterialTheme.typography.titleSmall,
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

@Composable
fun PlaylistSquareCard(
    playlist: PlaylistSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(148.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x8017171C))
            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        MehfilArtwork(
            url = playlist.artworkUrl,
            contentDescription = playlist.name,
            modifier = Modifier.size(128.dp),
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = playlist.name,
            style = MaterialTheme.typography.titleSmall,
            color = MehfilTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = playlist.description.ifBlank {
                if (playlist.songCount > 0) "${playlist.songCount} songs" else "Curated"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MehfilTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ArtistCircleCard(
    artist: ArtistSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(116.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MehfilArtwork(
            url = artist.artworkUrl,
            contentDescription = artist.name,
            modifier = Modifier.size(96.dp),
            shape = CircleShape
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.titleSmall,
            color = MehfilTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "Artist",
            style = MaterialTheme.typography.labelSmall,
            color = MehfilTextSecondary,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    track: Track,
    playlists: List<PlaylistSummary>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (String) -> Unit,
    onCreatePlaylist: (String) -> Unit
) {
    val songPalette = LocalSongPalette.current
    var showCreateDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MehfilSurfaceDark,
        contentColor = MehfilTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Add to Playlist",
                style = MaterialTheme.typography.headlineSmall,
                color = MehfilTextPrimary
            )
            Text(
                text = "${track.title} • ${track.artist}",
                style = MaterialTheme.typography.bodySmall,
                color = MehfilTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp, bottom = 14.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(songPalette.accent.copy(alpha = 0.14f))
                    .border(1.dp, songPalette.accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .clickable { showCreateDialog = true }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = "New Playlist",
                    tint = songPalette.accent
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Create New Playlist",
                    style = MaterialTheme.typography.titleMedium,
                    color = songPalette.accent
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (playlists.isEmpty()) {
                Text(
                    text = "No playlists yet. Create one above to save songs offline and online.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MehfilTextSecondary,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(playlists, key = { it.id }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MehfilSurfaceElevated)
                                .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(14.dp))
                                .clickable { onSelectPlaylist(pl.id) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MehfilArtwork(
                                url = pl.artworkUrl,
                                contentDescription = pl.name,
                                modifier = Modifier.size(46.dp),
                                shape = RoundedCornerShape(10.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MehfilTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${pl.songCount} songs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MehfilTextSecondary
                                )
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                showCreateDialog = false
                onCreatePlaylist(name)
            }
        )
    }
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val songPalette = LocalSongPalette.current
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MehfilSurfaceDark,
        title = {
            Text(
                text = "New Playlist",
                style = MaterialTheme.typography.titleLarge,
                color = MehfilTextPrimary
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text("Late Night Mehfil") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = songPalette.accent,
                    unfocusedBorderColor = MehfilHairlineBorder,
                    focusedTextColor = MehfilTextPrimary,
                    unfocusedTextColor = MehfilTextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_playlist_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim()) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = songPalette.accent,
                    contentColor = songPalette.onAccent
                ),
                modifier = Modifier.testTag("create_playlist_confirm")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MehfilTextSecondary)
            }
        }
    )
}
