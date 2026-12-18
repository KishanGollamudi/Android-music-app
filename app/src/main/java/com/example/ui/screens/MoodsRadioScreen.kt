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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.MehfilMoods
import com.example.data.model.MoodCategory
import com.example.data.model.Track
import com.example.ui.UiContentState
import com.example.ui.components.MehfilArtwork
import com.example.ui.components.SkeletonBox
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary

@Composable
fun MoodsRadioScreen(
    selectedTag: String,
    liveRadioState: UiContentState<List<Track>>,
    currentTrackId: String?,
    bottomContentPadding: Dp,
    onLaunchMoodRadio: (String) -> Unit,
    onSelectRadioTag: (String) -> Unit,
    onPlayStation: (Track, List<Track>) -> Unit
) {
    val songPalette = LocalSongPalette.current
    val radioTags = listOf("All", "Hindi", "Bollywood", "Sufi", "Lo-fi", "Classical", "Punjabi")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(top = 12.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "Moods & Radio",
                    style = MaterialTheme.typography.displaySmall,
                    color = MehfilTextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Continuous mood mixes & live global FM stations",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MehfilTextSecondary
                )
            }
        }

        // 2-column Mood Radio Grid (rendered cleanly inside LazyColumn rows)
        item {
            Text(
                text = "Mehfil Moods",
                style = MaterialTheme.typography.headlineSmall,
                color = MehfilTextPrimary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MehfilMoods.allMoods.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { mood ->
                            MoodCard(
                                mood = mood,
                                onClick = { onLaunchMoodRadio(mood.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Live Radio Section
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Live Radio Stations",
                style = MaterialTheme.typography.headlineSmall,
                color = MehfilTextPrimary,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(radioTags, key = { it }) { tag ->
                    val active = tag == selectedTag
                    val bg by animateColorAsState(
                        targetValue = if (active) songPalette.accent else Color(0x99191920),
                        label = "radioTagBg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (active) songPalette.onAccent else MehfilTextPrimary,
                        label = "radioTagFg"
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
                            .clickable { onSelectRadioTag(tag) }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelLarge,
                            color = fg
                        )
                    }
                }
            }
        }

        when (liveRadioState) {
            is UiContentState.Loading -> {
                items(4) {
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(68.dp),
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            }

            is UiContentState.Error -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0x9917171C))
                            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(18.dp))
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = liveRadioState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MehfilTextSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { onSelectRadioTag(selectedTag) },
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
                val stations = liveRadioState.data
                if (stations.isEmpty()) {
                    item {
                        Text(
                            text = "No live stations available for \"$selectedTag\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MehfilTextSecondary,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }
                } else {
                    items(stations, key = { "station_${it.id}" }) { station ->
                        val isPlaying = station.id == currentTrackId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (isPlaying) songPalette.accent.copy(alpha = 0.14f)
                                    else Color(0x9917171C)
                                )
                                .border(
                                    1.dp,
                                    if (isPlaying) songPalette.accent.copy(alpha = 0.4f) else MehfilHairlineBorder,
                                    RoundedCornerShape(18.dp)
                                )
                                .clickable { onPlayStation(station, stations) }
                                .padding(12.dp)
                                .testTag("live_station_${station.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MehfilArtwork(
                                url = station.artworkUrl,
                                contentDescription = station.title,
                                modifier = Modifier.size(50.dp),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = station.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isPlaying) songPalette.accent else MehfilTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${station.artist} • ${station.album}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MehfilTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(songPalette.accent.copy(alpha = 0.18f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                                        contentDescription = "Tune in",
                                        tint = songPalette.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isPlaying) "LIVE" else "TUNE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = songPalette.accent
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

@Composable
private fun MoodCard(
    mood: MoodCategory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val songPalette = LocalSongPalette.current
    val icon: ImageVector = when (mood.id) {
        "shaadi" -> Icons.Rounded.Celebration
        "devotional" -> Icons.Rounded.SelfImprovement
        "dandia" -> Icons.Rounded.AutoAwesome
        "bhojpuri" -> Icons.Rounded.MusicNote
        "corporate_majdoor" -> Icons.Rounded.Coffee
        "anime_kitchen" -> Icons.Rounded.Radio
        "highway_night" -> Icons.Rounded.DirectionsCar
        "monsoon" -> Icons.Rounded.WaterDrop
        else -> Icons.Rounded.Radio
    }

    Column(
        modifier = modifier
            .height(114.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        songPalette.surfaceTint.copy(alpha = 0.85f),
                        Color(0xCC16161B)
                    )
                )
            )
            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("mood_card_${mood.id}"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(songPalette.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = mood.label,
                    tint = songPalette.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = MehfilTextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

        Column {
            Text(
                text = mood.label,
                style = MaterialTheme.typography.titleMedium,
                color = MehfilTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = mood.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MehfilTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
