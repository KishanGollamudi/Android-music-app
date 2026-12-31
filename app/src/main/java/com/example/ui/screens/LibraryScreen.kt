package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DisplayViewMode
import com.example.data.model.PlaybackState
import com.example.data.model.Track
import com.example.data.model.UserPlaylist
import com.example.ui.components.ConfirmDeletePlaylistDialog
import com.example.ui.components.CreateOrRenamePlaylistDialog
import com.example.ui.components.NaadaArtwork
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilLikeActive
import com.example.ui.theme.MehfilSurfaceDark
import com.example.ui.theme.MehfilSurfaceElevated
import com.example.ui.theme.MehfilTextMuted
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary

private val libraryChips = listOf("Liked", "Playlists", "Offline", "Recent")

@Composable
fun LibraryScreen(
    likedTracks: List<Track>,
    recentTracks: List<Track>,
    playlists: List<UserPlaylist>,
    playbackState: PlaybackState,
    likedIds: Set<String>,
    viewMode: DisplayViewMode = DisplayViewMode.LIST,
    bottomPadding: PaddingValues,
    onToggleViewMode: () -> Unit = {},
    onOpenRecentlyPlayed: () -> Unit = {},
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onToggleLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onPlayNext: (Track) -> Unit = {},
    pinnedTrackIds: Set<String> = emptySet(),
    onToggleOffline: (Track) -> Unit = {},
    onCreatePlaylist: (name: String, description: String) -> Unit,
    onRenamePlaylist: (playlistId: String, name: String, description: String) -> Unit,
    onDeletePlaylist: (playlistId: String) -> Unit,
    onRemoveFromPlaylist: (playlistId: String, trackId: String) -> Unit,
    onSearchTag: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSongPalette.current
    var selectedChip by remember { mutableStateOf("Liked") }
    var openPlaylistId by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renamingPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var deletingPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }

    val offlineTracks = remember(likedTracks, recentTracks, playlists, pinnedTrackIds) {
        if (pinnedTrackIds.isEmpty()) emptyList()
        else (likedTracks + recentTracks + playlists.flatMap { it.tracks })
            .distinctBy { it.id }
            .filter { it.id in pinnedTrackIds }
    }

    val openPlaylist = remember(playlists, openPlaylistId) {
        openPlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }
    }

    LaunchedEffect(openPlaylistId, playlists) {
        if (openPlaylistId != null && playlists.none { it.id == openPlaylistId }) {
            openPlaylistId = null
        }
    }

    if (openPlaylist != null) {
        UserPlaylistDetailView(
            playlist = openPlaylist,
            playbackState = playbackState,
            bottomPadding = bottomPadding,
            onBack = { openPlaylistId = null },
            onPlayTrack = onPlayTrack,
            onTogglePlayPause = onTogglePlayPause,
            onAddToQueue = onAddToQueue,
            onAddToPlaylist = onAddToPlaylist,
            onPlayNext = onPlayNext,
            pinnedTrackIds = pinnedTrackIds,
            onToggleOffline = onToggleOffline,
            onRename = { renamingPlaylist = openPlaylist },
            onDelete = { deletingPlaylist = openPlaylist },
            onRemoveTrack = { track -> onRemoveFromPlaylist(openPlaylist.id, track.id) },
            modifier = modifier
        )
    } else {
        val activeList = when (selectedChip) {
            "Liked" -> likedTracks
            "Offline" -> offlineTracks
            else -> recentTracks
        }

        Column(
            modifier = modifier
                .fillMaxSize()
                .testTag("library_screen")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Your Library",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = MehfilTextPrimary
                )
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable { showCreateDialog = true }
                        .testTag("library_new_playlist_button"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New Playlist",
                            tint = palette.onAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "New Playlist",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = palette.onAccent
                        )
                    }
                }
            }

            // Filter chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(libraryChips) { label ->
                    val selected = selectedChip == label
                    FilterChip(
                        selected = selected,
                        onClick = { selectedChip = label },
                        label = {
                            Text(
                                text = label,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accent,
                            selectedLabelColor = palette.onAccent,
                            containerColor = MehfilSurfaceDark,
                            labelColor = MehfilTextSecondary
                        ),
                        border = null,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("library_chip_${label.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    bottom = (bottomPadding.calculateBottomPadding() + 28.dp).coerceAtLeast(120.dp)
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Horizontal My Playlists / Quick Collections cards
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "My Playlists",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MehfilTextPrimary,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                LibraryShortcutCard(
                                    title = "Liked Songs",
                                    subtitle = "${likedTracks.size} tracks",
                                    icon = Icons.Rounded.Favorite,
                                    colors = listOf(Color(0xFF4A254B), Color(0xFF1F1630)),
                                    iconTint = MehfilLikeActive,
                                    onClick = { selectedChip = "Liked" }
                                )
                            }
                            item {
                                LibraryShortcutCard(
                                    title = "Recently Played",
                                    subtitle = "${recentTracks.size} tracks • See All",
                                    icon = Icons.Rounded.History,
                                    colors = listOf(palette.surfaceTint, MaterialTheme.colorScheme.surface),
                                    iconTint = palette.accentSecondary,
                                    onClick = onOpenRecentlyPlayed
                                )
                            }
                            items(playlists, key = { "card_${it.id}" }) { playlist ->
                                UserPlaylistShortcutCard(
                                    playlist = playlist,
                                    onClick = { openPlaylistId = playlist.id }
                                )
                            }
                            item {
                                LibraryShortcutCard(
                                    title = "Telugu Favorites",
                                    subtitle = "Explore hits",
                                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                    colors = listOf(Color(0xFF2B2D5F), Color(0xFF161629)),
                                    iconTint = palette.accent,
                                    onClick = { onSearchTag("Telugu Hits") }
                                )
                            }
                        }
                    }
                }

                if (selectedChip == "Playlists") {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Custom Playlists (${playlists.size})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MehfilTextPrimary
                            )
                        }
                    }
                    if (playlists.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp, vertical = 36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = palette.accent.copy(alpha = 0.7f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "Create your first playlist to organize favorite tracks.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MehfilTextMuted,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = { showCreateDialog = true },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accent,
                                        contentColor = palette.onAccent
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Create Playlist", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    } else {
                        items(playlists, key = { "row_${it.id}" }) { playlist ->
                            UserPlaylistListRow(
                                playlist = playlist,
                                onOpen = { openPlaylistId = playlist.id },
                                onRename = { renamingPlaylist = playlist },
                                onDelete = { deletingPlaylist = playlist },
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                    }
                } else {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when (selectedChip) {
                                    "Liked" -> "Saved & Liked"
                                    "Offline" -> "Offline Songs"
                                    else -> "Recently Played"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MehfilTextPrimary
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (activeList.isNotEmpty()) {
                                    Text(
                                        text = if (selectedChip == "Recent") "See All" else "Play All",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.accent,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                if (selectedChip == "Recent") {
                                                    onOpenRecentlyPlayed()
                                                } else {
                                                    onPlayTrack(activeList.first(), activeList)
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                ViewModeToggleButton(
                                    viewMode = viewMode,
                                    onToggle = onToggleViewMode,
                                    testTag = "library_view_toggle"
                                )
                            }
                        }
                    }

                    if (activeList.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp, vertical = 48.dp)
                                    .testTag("library_empty_state_${selectedChip.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when (selectedChip) {
                                        "Liked" -> "Heart any track while listening to save it here."
                                        "Offline" -> "No offline songs yet. Pin any song from its menu to listen offline."
                                        else -> "Your recently played songs will appear right here."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MehfilTextMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else if (viewMode == DisplayViewMode.GRID) {
                        val rows = activeList.chunked(2)
                        items(rows.size, key = { "${selectedChip}_grid_row_$it" }) { rowIdx ->
                            val pair = rows[rowIdx]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { track ->
                                    val isCurrent = playbackState.currentTrack?.id == track.id
                                    TrackGridCard(
                                        track = track,
                                        isCurrent = isCurrent,
                                        isPlaying = isCurrent && playbackState.isPlaying,
                                        isBuffering = isCurrent && playbackState.isBuffering,
                                        onClick = {
                                            if (isCurrent) onTogglePlayPause() else onPlayTrack(track, activeList)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        items(activeList, key = { "${selectedChip}_${it.id}" }) { track ->
                            val isCurrent = playbackState.currentTrack?.id == track.id
                            EditorialTrackRow(
                                track = track,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && playbackState.isPlaying,
                                isBuffering = isCurrent && playbackState.isBuffering,
                                onRowClick = {
                                    if (isCurrent) onTogglePlayPause() else onPlayTrack(track, activeList)
                                },
                                onPlayPauseClick = {
                                    if (isCurrent) onTogglePlayPause() else onPlayTrack(track, activeList)
                                },
                                onPlayNext = { onPlayNext(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                isPinnedOffline = track.id in pinnedTrackIds,
                                onToggleOffline = { onToggleOffline(track) },
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateOrRenamePlaylistDialog(
            title = "New Playlist",
            confirmLabel = "Create",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, desc ->
                showCreateDialog = false
                onCreatePlaylist(name, desc)
                selectedChip = "Playlists"
            }
        )
    }

    renamingPlaylist?.let { target ->
        CreateOrRenamePlaylistDialog(
            title = "Rename Playlist",
            confirmLabel = "Save",
            initialName = target.name,
            initialDescription = target.description,
            onDismiss = { renamingPlaylist = null },
            onConfirm = { name, desc ->
                renamingPlaylist = null
                onRenamePlaylist(target.id, name, desc)
            }
        )
    }

    deletingPlaylist?.let { target ->
        ConfirmDeletePlaylistDialog(
            playlistName = target.name,
            onDismiss = { deletingPlaylist = null },
            onConfirm = {
                deletingPlaylist = null
                onDeletePlaylist(target.id)
                if (openPlaylistId == target.id) openPlaylistId = null
            }
        )
    }
}

@Composable
private fun UserPlaylistDetailView(
    playlist: UserPlaylist,
    playbackState: PlaybackState,
    bottomPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    pinnedTrackIds: Set<String>,
    onToggleOffline: (Track) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onRemoveTrack: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val palette = LocalSongPalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("user_playlist_detail_${playlist.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("playlist_detail_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to library",
                    tint = MehfilTextPrimary
                )
            }
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MehfilTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onRename,
                modifier = Modifier.testTag("playlist_detail_rename")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Rename playlist",
                    tint = MehfilTextSecondary
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("playlist_detail_delete")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete playlist",
                    tint = MehfilLikeActive
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                bottom = (bottomPadding.calculateBottomPadding() + 28.dp).coerceAtLeast(120.dp)
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (playlist.coverUrl.isNotBlank()) {
                        NaadaArtwork(
                            url = playlist.coverUrl,
                            contentDescription = "${playlist.name} artwork",
                            modifier = Modifier.size(168.dp),
                            shape = RoundedCornerShape(22.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(168.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(palette.surfaceTint, MehfilSurfaceElevated)
                                    )
                                )
                                .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(22.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(56.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MehfilTextPrimary,
                        textAlign = TextAlign.Center
                    )
                    if (playlist.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = playlist.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MehfilTextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (playlist.tracks.size == 1) "1 track" else "${playlist.tracks.size} tracks",
                        style = MaterialTheme.typography.bodySmall,
                        color = MehfilTextMuted
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = {
                                playlist.tracks.firstOrNull()?.let { onPlayTrack(it, playlist.tracks) }
                            },
                            enabled = playlist.tracks.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("playlist_play_all")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play All", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = {
                                if (playlist.tracks.isNotEmpty()) {
                                    val shuffled = playlist.tracks.shuffled()
                                    onPlayTrack(shuffled.first(), shuffled)
                                }
                            },
                            enabled = playlist.tracks.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MehfilHairlineBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("playlist_shuffle")
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = MehfilTextPrimary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Shuffle", color = MehfilTextPrimary)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            if (playlist.tracks.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "This playlist is empty. Tap the menu on any song to add it here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MehfilTextMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(playlist.tracks, key = { "pl_${playlist.id}_${it.id}" }) { track ->
                    val isCurrent = playbackState.currentTrack?.id == track.id
                    EditorialTrackRow(
                        track = track,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && playbackState.isPlaying,
                        isBuffering = isCurrent && playbackState.isBuffering,
                        onRowClick = {
                            if (isCurrent) onTogglePlayPause() else onPlayTrack(track, playlist.tracks)
                        },
                        onPlayPauseClick = {
                            if (isCurrent) onTogglePlayPause() else onPlayTrack(track, playlist.tracks)
                        },
                        onPlayNext = { onPlayNext(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        isPinnedOffline = track.id in pinnedTrackIds,
                        onToggleOffline = { onToggleOffline(track) },
                        onRemoveFromPlaylist = { onRemoveTrack(track) },
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun UserPlaylistShortcutCard(
    playlist: UserPlaylist,
    onClick: () -> Unit
) {
    val palette = LocalSongPalette.current
    Column(
        modifier = Modifier
            .width(138.dp)
            .height(132.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MehfilSurfaceDark)
            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("playlist_card_${playlist.id}"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (playlist.coverUrl.isNotBlank()) {
            NaadaArtwork(
                url = playlist.coverUrl,
                contentDescription = playlist.name,
                modifier = Modifier.size(46.dp),
                shape = RoundedCornerShape(10.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surfaceTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Column {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = MehfilTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (playlist.tracks.size == 1) "1 track" else "${playlist.tracks.size} tracks",
                style = MaterialTheme.typography.bodySmall,
                color = MehfilTextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun UserPlaylistListRow(
    playlist: UserPlaylist,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSongPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MehfilSurfaceDark)
            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("playlist_row_${playlist.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (playlist.coverUrl.isNotBlank()) {
            NaadaArtwork(
                url = playlist.coverUrl,
                contentDescription = playlist.name,
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(12.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surfaceTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MehfilTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                append(if (playlist.tracks.size == 1) "1 track" else "${playlist.tracks.size} tracks")
                if (playlist.description.isNotBlank()) {
                    append(" • ")
                    append(playlist.description)
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MehfilTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onRename) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Rename ${playlist.name}",
                tint = MehfilTextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete ${playlist.name}",
                tint = MehfilTextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun LibraryShortcutCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    colors: List<Color>,
    iconTint: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(138.dp)
            .height(132.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(colors))
            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = MehfilTextPrimary,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MehfilTextSecondary,
                maxLines = 1
            )
        }
    }
}
