package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RepeatMode
import com.example.data.model.Track
import com.example.player.PlaybackUiState
import com.example.ui.LyricsUiState
import com.example.ui.components.MehfilArtwork
import com.example.ui.components.WaveformScrubber
import com.example.ui.components.formatDurationSec
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilLikeActive
import com.example.ui.theme.MehfilTextMuted
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary
import com.example.ui.theme.TabularNumeralStyle

private enum class NowPlayingTab(val label: String) {
    PLAYER("Player"),
    QUEUE("Queue"),
    LYRICS("Lyrics")
}

@Composable
fun NowPlayingSheet(
    playbackState: PlaybackUiState,
    lyricsState: LyricsUiState,
    likedSongIds: Set<String>,
    onCollapse: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onStartSongRadio: (Track) -> Unit,
    onRetryLyrics: (Track) -> Unit
) {
    BackHandler(onBack = onCollapse)

    val songPalette = LocalSongPalette.current
    val track = playbackState.currentTrack ?: return
    val isLiked = track.id in likedSongIds
    var activeTab by remember { mutableStateOf(NowPlayingTab.PLAYER) }

    val heartTint by animateColorAsState(
        targetValue = if (isLiked) MehfilLikeActive else MehfilTextSecondary,
        label = "npHeartTint"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        songPalette.ambientTop,
                        songPalette.ambientMid,
                        songPalette.ambientBottom
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
            // Top Bar: Collapse + Header + Player/Queue/Lyrics Pill Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.testTag("now_playing_collapse")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse Now Playing",
                        tint = MehfilTextPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (track.isLiveRadio) "LIVE RADIO" else "NOW PLAYING",
                        style = MaterialTheme.typography.labelSmall,
                        color = songPalette.accent
                    )
                    if (!playbackState.radioSourceTitle.isNullOrBlank()) {
                        Text(
                            text = playbackState.radioSourceTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MehfilTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(48.dp))
            }

            // Segmented Toggle Pills (Player | Queue | Lyrics)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, MehfilHairlineBorder, CircleShape)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                NowPlayingTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val bg by animateColorAsState(
                        targetValue = if (selected) songPalette.accent else Color.Transparent,
                        label = "npTabBg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (selected) songPalette.onAccent else MehfilTextSecondary,
                        label = "npTabFg"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(bg)
                            .clickable { activeTab = tab }
                            .testTag("now_playing_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = fg
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (activeTab) {
                NowPlayingTab.PLAYER -> {
                    PlayerMainContent(
                        track = track,
                        playbackState = playbackState,
                        lyricsState = lyricsState,
                        isLiked = isLiked,
                        heartTint = heartTint,
                        onToggleLike = { onToggleLike(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onOpenLyrics = { activeTab = NowPlayingTab.LYRICS },
                        onSeek = onSeek,
                        onToggleShuffle = onToggleShuffle,
                        onSkipPrev = onSkipPrev,
                        onTogglePlay = onTogglePlay,
                        onSkipNext = onSkipNext,
                        onCycleRepeat = onCycleRepeat,
                        onStartSongRadio = { onStartSongRadio(track) }
                    )
                }

                NowPlayingTab.QUEUE -> {
                    QueueTabContent(
                        queue = playbackState.queue,
                        currentIndex = playbackState.currentIndex,
                        onPlayQueueIndex = onPlayQueueIndex
                    )
                }

                NowPlayingTab.LYRICS -> {
                    LyricsTabContent(
                        track = track,
                        positionMs = playbackState.positionMs,
                        lyricsState = lyricsState,
                        onSeek = onSeek,
                        onRetry = { onRetryLyrics(track) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerMainContent(
    track: Track,
    playbackState: PlaybackUiState,
    lyricsState: LyricsUiState,
    isLiked: Boolean,
    heartTint: Color,
    onToggleLike: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenLyrics: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onSkipPrev: () -> Unit,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit,
    onCycleRepeat: () -> Unit,
    onStartSongRadio: () -> Unit
) {
    val songPalette = LocalSongPalette.current

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Album Art with ambient radial glow
        Box(
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                songPalette.accent.copy(alpha = 0.34f),
                                Color.Transparent
                            )
                        )
                    )
            )
            MehfilArtwork(
                url = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier
                    .size(268.dp)
                    .shadow(
                        elevation = 28.dp,
                        shape = RoundedCornerShape(24.dp),
                        ambientColor = songPalette.accent.copy(alpha = 0.35f),
                        spotColor = Color.Black.copy(alpha = 0.7f)
                    ),
                shape = RoundedCornerShape(24.dp)
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            // Title, Artist + Working Heart & Add to Playlist buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MehfilTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (track.album.isNotBlank()) "${track.artist}  •  ${track.album}" else track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MehfilTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!track.isLiveRadio) {
                    IconButton(
                        onClick = onToggleLike,
                        modifier = Modifier.testTag("now_playing_like_button")
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isLiked) "Unlike song" else "Like song",
                            tint = heartTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(
                        onClick = onAddToPlaylist,
                        modifier = Modifier.testTag("now_playing_add_playlist_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add to playlist",
                            tint = MehfilTextPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Inline subtle lyrics snippet expanding to Lyrics tab
            if (!track.isLiveRadio) {
                val snippetText = remember(lyricsState, playbackState.positionMs) {
                    val synced = lyricsState.data.syncedLines
                    when {
                        lyricsState.isLoading -> "Fetching synced lyrics…"
                        synced.isNotEmpty() -> {
                            val idx = synced.indexOfLast { it.timeMs <= playbackState.positionMs }
                                .coerceAtLeast(0)
                            synced[idx].text
                        }
                        lyricsState.data.plainLyrics.isNotBlank() -> {
                            lyricsState.data.plainLyrics.lineSequence()
                                .firstOrNull { it.isNotBlank() } ?: "Tap to view lyrics"
                        }
                        else -> "Tap to view lyrics"
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenLyrics)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("now_playing_lyrics_snippet"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = songPalette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = snippetText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MehfilTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Waveform Scrubber
            WaveformScrubber(
                trackId = track.id,
                positionMs = playbackState.positionMs,
                durationMs = playbackState.durationMs,
                isLiveRadio = track.isLiveRadio,
                onSeek = onSeek
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleShuffle,
                    enabled = !track.isLiveRadio
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (playbackState.shuffleEnabled) songPalette.accent else MehfilTextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(onClick = onSkipPrev) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = MehfilTextPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                }

                // Large Play/Pause with ambient halo
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    songPalette.accent.copy(alpha = 0.42f),
                                    Color.Transparent
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(songPalette.accent)
                            .clickable(onClick = onTogglePlay)
                            .testTag("now_playing_play_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (playbackState.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                color = songPalette.onAccent,
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                tint = songPalette.onAccent,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                IconButton(onClick = onSkipNext) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = MehfilTextPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(
                    onClick = onCycleRepeat,
                    enabled = !track.isLiveRadio
                ) {
                    val repeatIcon = if (playbackState.repeatMode == RepeatMode.ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    }
                    val repeatTint = if (playbackState.repeatMode != RepeatMode.OFF) {
                        songPalette.accent
                    } else {
                        MehfilTextSecondary
                    }
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = "Repeat",
                        tint = repeatTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (!track.isLiveRadio) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, MehfilHairlineBorder, CircleShape)
                            .clickable(onClick = onStartSongRadio)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radio,
                            contentDescription = null,
                            tint = songPalette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Start Song Radio",
                            style = MaterialTheme.typography.labelMedium,
                            color = MehfilTextPrimary
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun QueueTabContent(
    queue: List<Track>,
    currentIndex: Int,
    onPlayQueueIndex: (Int) -> Unit
) {
    val songPalette = LocalSongPalette.current
    if (queue.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Queue is empty",
                style = MaterialTheme.typography.bodyLarge,
                color = MehfilTextSecondary
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(queue, key = { idx, t -> "q_${idx}_${t.id}" }) { idx, item ->
            val isActive = idx == currentIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isActive) songPalette.accent.copy(alpha = 0.16f)
                        else Color.White.copy(alpha = 0.04f)
                    )
                    .border(
                        1.dp,
                        if (isActive) songPalette.accent.copy(alpha = 0.4f) else MehfilHairlineBorder,
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { onPlayQueueIndex(idx) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MehfilArtwork(
                    url = item.artworkUrl,
                    contentDescription = item.title,
                    modifier = Modifier.size(46.dp),
                    shape = RoundedCornerShape(10.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isActive) songPalette.accent else MehfilTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MehfilTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isActive) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Active track",
                        tint = songPalette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                } else if (item.durationSec > 0) {
                    Text(
                        text = formatDurationSec(item.durationSec),
                        style = TabularNumeralStyle,
                        color = MehfilTextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsTabContent(
    track: Track,
    positionMs: Long,
    lyricsState: LyricsUiState,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit
) {
    val songPalette = LocalSongPalette.current

    when {
        track.isLiveRadio -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Lyrics are not available for live radio broadcasts.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MehfilTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        lyricsState.isLoading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = songPalette.accent)
            }
        }

        lyricsState.data.syncedLines.isNotEmpty() -> {
            val lines = lyricsState.data.syncedLines
            val activeIndex = lines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
            val listState = rememberLazyListState()

            LaunchedEffect(activeIndex) {
                if (activeIndex >= 0 && activeIndex < lines.size) {
                    listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                itemsIndexed(lines, key = { idx, line -> "lyr_${idx}_${line.timeMs}" }) { idx, line ->
                    val isCurrent = idx == activeIndex
                    val textColor by animateColorAsState(
                        targetValue = when {
                            isCurrent -> MehfilTextPrimary
                            idx < activeIndex -> MehfilTextSecondary.copy(alpha = 0.55f)
                            else -> MehfilTextSecondary.copy(alpha = 0.75f)
                        },
                        label = "lyricLineColor"
                    )
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = if (isCurrent) 22.sp else 18.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            lineHeight = 30.sp
                        ),
                        color = textColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSeek(line.timeMs) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        lyricsState.data.plainLyrics.isNotBlank() -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 20.dp)
            ) {
                item {
                    Text(
                        text = lyricsState.data.plainLyrics,
                        style = MaterialTheme.typography.titleMedium.copy(
                            lineHeight = 28.sp
                        ),
                        color = MehfilTextPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
        }

        else -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = lyricsState.error ?: "Lyrics not available for this track.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MehfilTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(onClick = onRetry) {
                        Text("Retry", color = songPalette.accent)
                    }
                }
            }
        }
    }
}
