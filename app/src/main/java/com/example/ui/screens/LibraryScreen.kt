package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.example.data.model.PlaybackState
import com.example.data.model.Track
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilLikeActive
import com.example.ui.theme.MehfilSurfaceDark
import com.example.ui.theme.MehfilTextMuted
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary

private val libraryChips = listOf("Liked", "Playlists", "Artists", "Albums")

@Composable
fun LibraryScreen(
    likedTracks: List<Track>,
    recentTracks: List<Track>,
    playbackState: PlaybackState,
    likedIds: Set<String>,
    bottomPadding: PaddingValues,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onSearchTag: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSongPalette.current
    var selectedChip by remember { mutableStateOf("Liked") }

    val activeList = when (selectedChip) {
        "Liked" -> likedTracks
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
            if (activeList.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .clickable { onPlayTrack(activeList.first(), activeList) }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play all",
                        tint = palette.onAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Play All",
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
                    modifier = Modifier.height(44.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                bottom = bottomPadding.calculateBottomPadding() + 28.dp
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
                                subtitle = "${recentTracks.size} tracks",
                                icon = Icons.Rounded.History,
                                colors = listOf(Color(0xFF214641), Color(0xFF152028)),
                                iconTint = palette.accentSecondary,
                                onClick = { selectedChip = "Playlists" }
                            )
                        }
                        item {
                            LibraryShortcutCard(
                                title = "Telugu Favorites",
                                subtitle = "Explore hits",
                                icon = Icons.Rounded.QueueMusic,
                                colors = listOf(Color(0xFF2B2D5F), Color(0xFF161629)),
                                iconTint = palette.accent,
                                onClick = { onSearchTag("Telugu Hits") }
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (selectedChip == "Liked") "Saved & Liked" else "Recently Added",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MehfilTextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }

            if (activeList.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (selectedChip == "Liked") {
                                "Heart any track while listening to save it here."
                            } else {
                                "Your recently played songs will appear right here."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MehfilTextMuted
                        )
                    }
                }
            } else {
                items(activeList, key = { "${selectedChip}_${it.id}" }) { track ->
                    val isCurrent = playbackState.currentTrack?.id == track.id
                    EditorialTrackRow(
                        track = track,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && playbackState.isPlaying,
                        onRowClick = { onPlayTrack(track, activeList) },
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            }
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
