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
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DetailType
import com.example.data.model.HomeData
import com.example.data.model.MehfilMoods
import com.example.data.model.Track
import com.example.data.model.UserSession
import com.example.ui.UiContentState
import com.example.ui.components.AlbumSquareCard
import com.example.ui.components.MehfilArtwork
import com.example.ui.components.PlaylistSquareCard
import com.example.ui.components.SkeletonBox
import com.example.ui.components.TrackRow
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilSurfaceDark
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary
import java.util.Calendar

@Composable
fun HomeScreen(
    session: UserSession,
    homeState: UiContentState<HomeData>,
    selectedMood: String,
    currentTrackId: String?,
    likedSongIds: Set<String>,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onSelectMood: (String) -> Unit,
    onRefresh: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenDetail: (String, DetailType) -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit
) {
    val songPalette = LocalSongPalette.current
    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Late night Mehfil"
        }
    }
    var avatarMenuExpanded by remember { mutableStateOf(false) }

    val moodChips = remember {
        listOf("All") + MehfilMoods.allMoods.map { it.label }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomContentPadding
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Greeting Header + Avatar Menu
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.displaySmall,
                        color = MehfilTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = session.displayName.ifBlank { session.username },
                        style = MaterialTheme.typography.bodyMedium,
                        color = songPalette.accent
                    )
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(songPalette.accent.copy(alpha = 0.2f))
                            .border(1.dp, songPalette.accent.copy(alpha = 0.45f), CircleShape)
                            .clickable { avatarMenuExpanded = true }
                            .testTag("home_avatar_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        val initial = (session.displayName.ifBlank { session.username })
                            .firstOrNull()?.uppercase() ?: "M"
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleMedium,
                            color = MehfilTextPrimary
                        )
                    }

                    DropdownMenu(
                        expanded = avatarMenuExpanded,
                        onDismissRequest = { avatarMenuExpanded = false },
                        containerColor = MehfilSurfaceDark
                    ) {
                        DropdownMenuItem(
                            text = { Text("Refresh Home", color = MehfilTextPrimary) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, tint = MehfilTextSecondary)
                            },
                            onClick = {
                                avatarMenuExpanded = false
                                onRefresh()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Settings", color = MehfilTextPrimary) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Settings, contentDescription = null, tint = MehfilTextSecondary)
                            },
                            onClick = {
                                avatarMenuExpanded = false
                                onOpenSettings()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Sign Out", color = Color(0xFFFF6B6B)) },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = Color(0xFFFF6B6B))
                            },
                            onClick = {
                                avatarMenuExpanded = false
                                onLogout()
                            }
                        )
                    }
                }
            }
        }

        // Quick-access Mood Chips
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(moodChips, key = { it }) { mood ->
                    val isSelected = mood == selectedMood
                    val chipBg by animateColorAsState(
                        targetValue = if (isSelected) songPalette.accent else Color(0x99191920),
                        label = "moodChipBg"
                    )
                    val chipText by animateColorAsState(
                        targetValue = if (isSelected) songPalette.onAccent else MehfilTextPrimary,
                        label = "moodChipText"
                    )
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(chipBg)
                            .border(
                                1.dp,
                                if (isSelected) songPalette.accent else MehfilHairlineBorder,
                                CircleShape
                            )
                            .clickable { onSelectMood(mood) }
                            .padding(horizontal = 16.dp)
                            .testTag("home_mood_chip_$mood"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mood,
                            style = MaterialTheme.typography.labelLarge,
                            color = chipText
                        )
                    }
                }
            }
        }

        when (homeState) {
            is UiContentState.Loading -> {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        SkeletonBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(186.dp),
                            shape = RoundedCornerShape(24.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            repeat(3) {
                                SkeletonBox(
                                    modifier = Modifier.size(148.dp, 188.dp),
                                    shape = RoundedCornerShape(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            is UiContentState.Error -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0x9917171C))
                            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(20.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Unable to reach Mehfil FM",
                            style = MaterialTheme.typography.titleMedium,
                            color = MehfilTextPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = homeState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MehfilTextSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onRefresh,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = songPalette.accent,
                                contentColor = songPalette.onAccent
                            )
                        ) {
                            Text("Retry")
                        }
                    }
                }
            }

            is UiContentState.Success -> {
                val data = homeState.data

                // Featured Hero Card
                val heroTrack = data.featuredTrack
                if (heroTrack != null) {
                    item {
                        FeaturedHeroCard(
                            track = heroTrack,
                            onStartListening = {
                                val queue = data.popularSongs.ifEmpty { listOf(heroTrack) }
                                onPlayTrack(heroTrack, queue)
                            },
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }
                }

                if (data.newReleases.isNotEmpty()) {
                    item {
                        SectionHeader(title = "New Releases")
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(data.newReleases, key = { "nr_${it.id}" }) { album ->
                                AlbumSquareCard(
                                    album = album,
                                    onClick = { onOpenDetail(album.id, album.type) }
                                )
                            }
                        }
                    }
                }

                if (data.trendingAlbums.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Trending Albums")
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(data.trendingAlbums, key = { "tr_${it.id}" }) { album ->
                                AlbumSquareCard(
                                    album = album,
                                    onClick = { onOpenDetail(album.id, album.type) }
                                )
                            }
                        }
                    }
                }

                if (data.topCharts.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Top Charts")
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(data.topCharts, key = { "ch_${it.id}" }) { chart ->
                                PlaylistSquareCard(
                                    playlist = chart,
                                    onClick = { onOpenDetail(chart.id, DetailType.PLAYLIST) }
                                )
                            }
                        }
                    }
                }

                if (data.curatedPlaylists.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Curated Playlists")
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(data.curatedPlaylists, key = { "cp_${it.id}" }) { pl ->
                                PlaylistSquareCard(
                                    playlist = pl,
                                    onClick = { onOpenDetail(pl.id, DetailType.PLAYLIST) }
                                )
                            }
                        }
                    }
                }

                if (data.popularSongs.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Popular Songs")
                    }
                    items(data.popularSongs, key = { "pop_${it.id}" }) { track ->
                        TrackRow(
                            track = track,
                            isPlayingTrack = track.id == currentTrackId,
                            isLiked = track.id in likedSongIds,
                            onPlayClick = { onPlayTrack(track, data.popularSongs) },
                            onToggleLike = { onToggleLike(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedHeroCard(
    track: Track,
    onStartListening: () -> Unit,
    modifier: Modifier = Modifier
) {
    val songPalette = LocalSongPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        songPalette.surfaceTint,
                        songPalette.ambientMid,
                        Color(0xE615151A)
                    )
                )
            )
            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(24.dp))
            .clickable(onClick = onStartListening)
            .padding(18.dp)
            .testTag("home_featured_hero")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radio,
                        contentDescription = null,
                        tint = songPalette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "FEATURED PICK",
                        style = MaterialTheme.typography.labelMedium,
                        color = songPalette.accent
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MehfilTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MehfilTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(songPalette.accent)
                        .clickable(onClick = onStartListening)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = songPalette.onAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Start Listening",
                        style = MaterialTheme.typography.labelLarge,
                        color = songPalette.onAccent
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            MehfilArtwork(
                url = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier.size(116.dp),
                shape = RoundedCornerShape(18.dp)
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        color = MehfilTextPrimary,
        modifier = Modifier.padding(horizontal = 20.dp)
    )
}
