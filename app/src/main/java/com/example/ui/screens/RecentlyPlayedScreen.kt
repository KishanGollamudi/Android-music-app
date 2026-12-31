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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DisplayViewMode
import com.example.data.model.PlaybackState
import com.example.data.model.Track
import com.example.ui.components.NaadaArtwork
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilTextMuted
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary

@Composable
fun RecentlyPlayedScreen(
    recentTracks: List<Track>,
    playbackState: PlaybackState,
    viewMode: DisplayViewMode,
    bottomPadding: PaddingValues,
    onToggleViewMode: () -> Unit,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    pinnedTrackIds: Set<String> = emptySet(),
    onToggleOffline: (Track) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val palette = LocalSongPalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        palette.ambientMid.copy(alpha = 0.72f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .testTag("recently_played_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("recently_played_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MehfilTextPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Recently Played",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = MehfilTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (recentTracks.size == 1) "1 unique track" else "${recentTracks.size} unique tracks",
                    style = MaterialTheme.typography.bodySmall,
                    color = MehfilTextSecondary
                )
            }
            ViewModeToggleButton(
                viewMode = viewMode,
                onToggle = onToggleViewMode,
                testTag = "recently_played_view_toggle"
            )
        }

        if (recentTracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(palette.surfaceTint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = "No listening history yet",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MehfilTextPrimary
                    )
                    Text(
                        text = "Songs you play will appear here in order, without duplicates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MehfilTextMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 4.dp,
                    bottom = (bottomPadding.calculateBottomPadding() + 28.dp).coerceAtLeast(120.dp)
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "rp_actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { onPlayTrack(recentTracks.first(), recentTracks) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("recently_played_play_all")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play All", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val shuffled = recentTracks.shuffled()
                                onPlayTrack(shuffled.first(), shuffled)
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MehfilHairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("recently_played_shuffle")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = null,
                                tint = MehfilTextPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Shuffle", color = MehfilTextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                if (viewMode == DisplayViewMode.GRID) {
                    val rows = recentTracks.chunked(2)
                    items(rows.size, key = { "rp_grid_row_$it" }) { rowIdx ->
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
                                        if (isCurrent) onTogglePlayPause() else onPlayTrack(track, recentTracks)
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
                    items(recentTracks, key = { "rp_${it.id}" }) { track ->
                        val isCurrent = playbackState.currentTrack?.id == track.id
                        EditorialTrackRow(
                            track = track,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && playbackState.isPlaying,
                            isBuffering = isCurrent && playbackState.isBuffering,
                            onRowClick = {
                                if (isCurrent) onTogglePlayPause() else onPlayTrack(track, recentTracks)
                            },
                            onPlayPauseClick = {
                                if (isCurrent) onTogglePlayPause() else onPlayTrack(track, recentTracks)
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

@Composable
fun ViewModeToggleButton(
    viewMode: DisplayViewMode,
    onToggle: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalSongPalette.current
    IconButton(
        onClick = onToggle,
        modifier = modifier.testTag(testTag)
    ) {
        Icon(
            imageVector = if (viewMode == DisplayViewMode.LIST) {
                Icons.Rounded.GridView
            } else {
                Icons.Rounded.ViewAgenda
            },
            contentDescription = if (viewMode == DisplayViewMode.LIST) {
                "Switch to grid view"
            } else {
                "Switch to list view"
            },
            tint = palette.accent,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun TrackGridCard(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSongPalette.current
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (isCurrent) palette.surfaceTint.copy(alpha = 0.85f)
                else MaterialTheme.colorScheme.surface
            )
            .border(
                width = if (isCurrent) 1.2.dp else 1.dp,
                color = if (isCurrent) palette.accent.copy(alpha = 0.6f) else MehfilHairlineBorder,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(10.dp)
            .testTag("grid_track_${track.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
        ) {
            NaadaArtwork(
                url = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(12.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.94f)),
                contentAlignment = Alignment.Center
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = palette.onAccent,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause ${track.title}" else "Play ${track.title}",
                        tint = palette.onAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (isCurrent) palette.accent else MehfilTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MehfilTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
