package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.model.ActiveEngine
import com.example.data.model.PlaybackState
import com.example.data.model.RepeatMode
import com.example.data.model.SleepTimerOption
import com.example.data.model.Track
import com.example.player.NaadaPlaybackController
import com.example.ui.components.NaadaArtwork
import com.example.ui.components.SleepTimerDialog
import com.example.ui.components.WaveformScrubber
import com.example.ui.components.formatDuration
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilCanvasDark
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilLikeActive
import com.example.ui.theme.MehfilSurfaceDark
import com.example.ui.theme.MehfilTextMuted
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NowPlayingSheet(
    playbackState: PlaybackState,
    isLiked: Boolean,
    isPinnedOffline: Boolean = false,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit = {},
    onToggleOffline: (Track) -> Unit = {},
    onSelectQueueTrack: (Track) -> Unit,
    onRemoveFromQueue: (String) -> Unit,
    onMoveQueueItem: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
    onSetSleepTimer: (SleepTimerOption) -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    onTryAlternateSource: () -> Unit = {},
    onRetryLyrics: () -> Unit = {},
    onManualSearchLyrics: (title: String, artist: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    BackHandler { onDismiss() }
    val context = LocalContext.current
    val track = playbackState.currentTrack ?: return
    val palette = LocalSongPalette.current
    val haptic = LocalHapticFeedback.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    var menuExpanded by remember { mutableStateOf(false) }
    var queueExpanded by remember { mutableStateOf(false) }
    var lyricsExpanded by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }

    fun shareCurrentTrack() {
        val shareLink = if (com.example.player.StreamMatchValidator.isYouTubeVideoId(track.id)) {
            "https://youtu.be/${track.id}"
        } else {
            "https://mehfil-fm.onrender.com/?track=${track.id}"
        }
        val shareText = "Listening to \"${track.title}\" by ${track.artist} on Naada\n$shareLink"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${track.title} — ${track.artist}")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "Share Track")) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MehfilCanvasDark)
            .testTag("now_playing_sheet")
    ) {
        // Dynamic ambient blurred album-art backdrop + palette gradient
        if (track.artworkUrl.isNotBlank()) {
            NaadaArtwork(
                url = track.artworkUrl,
                contentDescription = "",
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.32f)
                    .blur(56.dp),
                shape = RoundedCornerShape(0.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.ambientTop.copy(alpha = 0.72f),
                            palette.ambientMid.copy(alpha = 0.88f),
                            MehfilCanvasDark
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: Collapse, "Now Playing", ••• menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("now_playing_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse now playing",
                        tint = MehfilTextPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Now Playing",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MehfilTextPrimary
                    )
                    val sourceBadgeText = when {
                        playbackState.isReconnecting -> "Reconnecting stream…"
                        playbackState.activeEngine != ActiveEngine.EXOPLAYER -> "Naada Audio"
                        playbackState.activeStreamSource == NaadaPlaybackController.SOURCE_NATIVE_SAAVN ->
                            "Native Audio • ExoPlayer"
                        playbackState.activeStreamSource == NaadaPlaybackController.SOURCE_ON_DEVICE_NEWPIPE ->
                            "Direct Audio • ExoPlayer"
                        playbackState.activeStreamSource == NaadaPlaybackController.SOURCE_OFFLINE_CACHE ->
                            "Offline Audio • ExoPlayer"
                        else -> "Direct Audio • ExoPlayer"
                    }
                    Text(
                        text = sourceBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            playbackState.isReconnecting -> palette.accent
                            playbackState.activeEngine == ActiveEngine.EXOPLAYER -> palette.accentSecondary
                            else -> MehfilTextSecondary
                        },
                        modifier = Modifier.testTag("now_playing_source_badge")
                    )
                    if (playbackState.sleepTimerOption != SleepTimerOption.OFF) {
                        val timerLabel = if (playbackState.sleepTimerOption == SleepTimerOption.END_OF_TRACK) {
                            "Sleep • End of track"
                        } else {
                            "Sleep • ${formatDuration(playbackState.sleepTimerRemainingMs)}"
                        }
                        Row(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = 0.16f))
                                .border(0.5.dp, palette.accent.copy(alpha = 0.45f), CircleShape)
                                .clickable { showSleepTimerDialog = true }
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                                .testTag("now_playing_sleep_badge"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = timerLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = palette.accent
                            )
                        }
                    }
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("now_playing_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = "More options",
                            tint = MehfilTextPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(MehfilSurfaceDark)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Add to playlist", color = MehfilTextPrimary) },
                            leadingIcon = {
                                Icon(
                                    Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = null,
                                    tint = palette.accent
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onAddToPlaylist(track)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Add to Queue", color = MehfilTextPrimary) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = MehfilTextPrimary)
                            },
                            onClick = {
                                menuExpanded = false
                                onAddToQueue(track)
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isPinnedOffline) "Remove offline copy" else "Save for offline",
                                    color = MehfilTextPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.OfflinePin,
                                    contentDescription = null,
                                    tint = if (isPinnedOffline) palette.accentSecondary else MehfilTextPrimary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleOffline(track)
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                val suffix = if (playbackState.sleepTimerOption != SleepTimerOption.OFF) " (On)" else ""
                                Text("Sleep Timer$suffix", color = MehfilTextPrimary)
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Bedtime,
                                    contentDescription = null,
                                    tint = if (playbackState.sleepTimerOption != SleepTimerOption.OFF) {
                                        palette.accent
                                    } else MehfilTextPrimary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                showSleepTimerDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Wrong song? Try Alternate Source", color = MehfilTextPrimary) },
                            leadingIcon = {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = palette.accentSecondary)
                            },
                            onClick = {
                                menuExpanded = false
                                onTryAlternateSource()
                            },
                            modifier = Modifier.testTag("now_playing_alternate_source_item")
                        )
                        DropdownMenuItem(
                            text = { Text("Equalizer", color = MehfilTextPrimary) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Equalizer, contentDescription = null, tint = MehfilTextPrimary)
                            },
                            onClick = {
                                menuExpanded = false
                                onOpenEqualizer()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Share Track", color = MehfilTextPrimary) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = MehfilTextPrimary)
                            },
                            onClick = {
                                menuExpanded = false
                                shareCurrentTrack()
                            }
                        )
                    }
                }
            }

            // Large centered square album art with soft elevation shadow
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 340.dp)
                    .aspectRatio(1f)
                    .shadow(24.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(24.dp))
            ) {
                NaadaArtwork(
                    url = track.artworkUrl,
                    contentDescription = "${track.title} artwork",
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(24.dp)
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Bold track title + artist row with Like, Add to Queue (+), and Share icons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MehfilTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MehfilTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleLike(track)
                    },
                    modifier = Modifier.testTag("now_playing_like_button")
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike track" else "Like track",
                        tint = if (isLiked) MehfilLikeActive else MehfilTextPrimary
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAddToQueue(track)
                    },
                    modifier = Modifier.testTag("now_playing_add_queue_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add to queue",
                        tint = MehfilTextPrimary
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAddToPlaylist(track)
                    },
                    modifier = Modifier.testTag("now_playing_add_playlist_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = MehfilTextPrimary
                    )
                }

                IconButton(
                    onClick = { shareCurrentTrack() },
                    modifier = Modifier.testTag("now_playing_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share track",
                        tint = MehfilTextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Smooth full-width interactive seek scrubber
            WaveformScrubber(
                positionMs = playbackState.positionMs,
                durationMs = playbackState.durationMs,
                onSeek = onSeek
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Transport row: Shuffle, Previous, Gradient Play/Pause, Next, Repeat
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleShuffle()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Toggle shuffle",
                        tint = if (playbackState.shuffleEnabled) palette.accent else MehfilTextSecondary
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipPrevious()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous track",
                        tint = MehfilTextPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .shadow(16.dp, CircleShape, ambientColor = palette.accent, spotColor = palette.accent)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(palette.accent, palette.accentSecondary)))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePlayPause()
                        }
                        .testTag("now_playing_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    if (playbackState.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = palette.onAccent,
                            strokeWidth = 2.8.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                            tint = palette.onAccent,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipNext()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        tint = MehfilTextPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCycleRepeat()
                    }
                ) {
                    Icon(
                        imageVector = if (playbackState.repeatMode == RepeatMode.ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = "Cycle repeat mode",
                        tint = if (playbackState.repeatMode != RepeatMode.OFF) palette.accent else MehfilTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Collapsible "Up Next" Queue Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MehfilSurfaceDark.copy(alpha = 0.85f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(20.dp))
                    .testTag("now_playing_queue_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clickable { queueExpanded = !queueExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Up Next (${playbackState.queue.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MehfilTextPrimary
                            )
                        }
                        Icon(
                            imageVector = if (queueExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (queueExpanded) "Collapse queue" else "Expand queue",
                            tint = MehfilTextSecondary
                        )
                    }

                    AnimatedVisibility(visible = queueExpanded) {
                        val density = LocalDensity.current
                        val rowStepPx = remember(density) { with(density) { 62.dp.toPx() } }
                        var draggingTrackId by remember { mutableStateOf<String?>(null) }
                        var dragDeltaY by remember { mutableFloatStateOf(0f) }

                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (playbackState.queue.size > 1) {
                                Text(
                                    text = "Drag handle to reorder • Swipe to remove",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MehfilTextMuted,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            playbackState.queue.forEachIndexed { idx, qTrack ->
                                key(qTrack.id) {
                                    val isCurrent = qTrack.id == track.id
                                    val isDragging = draggingTrackId == qTrack.id

                                    val rowContent: @Composable () -> Unit = {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .zIndex(if (isDragging) 1f else 0f)
                                                .graphicsLayer {
                                                    translationY = if (isDragging) dragDeltaY else 0f
                                                    scaleX = if (isDragging) 1.02f else 1f
                                                    scaleY = if (isDragging) 1.02f else 1f
                                                    shadowElevation = if (isDragging) 10f else 0f
                                                }
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    when {
                                                        isDragging -> palette.surfaceTint
                                                        isCurrent -> palette.surfaceTint.copy(alpha = 0.7f)
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .clickable { onSelectQueueTrack(qTrack) }
                                                .padding(start = 4.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                                                .testTag("queue_item_${qTrack.id}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .pointerInput(qTrack.id, playbackState.queue.size) {
                                                        detectDragGestures(
                                                            onDragStart = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                draggingTrackId = qTrack.id
                                                                dragDeltaY = 0f
                                                            },
                                                            onDragEnd = {
                                                                draggingTrackId = null
                                                                dragDeltaY = 0f
                                                            },
                                                            onDragCancel = {
                                                                draggingTrackId = null
                                                                dragDeltaY = 0f
                                                            },
                                                            onDrag = { change, dragAmount ->
                                                                change.consume()
                                                                dragDeltaY += dragAmount.y
                                                                val curIdx = playbackState.queue.indexOfFirst { it.id == qTrack.id }
                                                                if (curIdx >= 0) {
                                                                    if (dragDeltaY > rowStepPx && curIdx < playbackState.queue.lastIndex) {
                                                                        onMoveQueueItem(curIdx, curIdx + 1)
                                                                        dragDeltaY -= rowStepPx
                                                                    } else if (dragDeltaY < -rowStepPx && curIdx > 0) {
                                                                        onMoveQueueItem(curIdx, curIdx - 1)
                                                                        dragDeltaY += rowStepPx
                                                                    }
                                                                }
                                                            }
                                                        )
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DragHandle,
                                                    contentDescription = "Reorder ${qTrack.title}",
                                                    tint = if (isDragging) palette.accent else MehfilTextMuted,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            NaadaArtwork(
                                                url = qTrack.artworkUrl,
                                                contentDescription = qTrack.title,
                                                modifier = Modifier.size(42.dp),
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = qTrack.title,
                                                    color = if (isCurrent) palette.accent else MehfilTextPrimary,
                                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = qTrack.artist,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MehfilTextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (!isCurrent) {
                                                IconButton(
                                                    onClick = { onRemoveFromQueue(qTrack.id) },
                                                    modifier = Modifier.testTag("queue_remove_${qTrack.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = "Remove from queue",
                                                        tint = MehfilTextMuted,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (isCurrent) {
                                        rowContent()
                                    } else {
                                        val dismissState = rememberSwipeToDismissBoxState(
                                            confirmValueChange = { value ->
                                                if (value == SwipeToDismissBoxValue.EndToStart || value == SwipeToDismissBoxValue.StartToEnd) {
                                                    onRemoveFromQueue(qTrack.id)
                                                    true
                                                } else false
                                            }
                                        )
                                        SwipeToDismissBox(
                                            state = dismissState,
                                            backgroundContent = {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(MehfilLikeActive.copy(alpha = 0.28f))
                                                        .padding(horizontal = 16.dp),
                                                    contentAlignment = Alignment.CenterEnd
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = null,
                                                        tint = MehfilLikeActive
                                                    )
                                                }
                                            },
                                            content = { rowContent() }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Collapsible Lyrics Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(20.dp))
                    .testTag("now_playing_lyrics_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clickable { lyricsExpanded = !lyricsExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = null,
                                tint = palette.accentSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Lyrics",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MehfilTextPrimary
                            )
                            val lyricsBadge = when {
                                playbackState.syncedLyrics.isNotEmpty() -> "Synced"
                                playbackState.isInstrumentalLyrics -> "Instrumental"
                                !playbackState.lyrics.isNullOrBlank() -> "Plain"
                                else -> null
                            }
                            if (lyricsBadge != null) {
                                Text(
                                    text = lyricsBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = palette.accentSecondary,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(palette.accentSecondary.copy(alpha = 0.14f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Icon(
                            imageVector = if (lyricsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (lyricsExpanded) "Collapse lyrics" else "Expand lyrics",
                            tint = MehfilTextSecondary
                        )
                    }

                    AnimatedVisibility(visible = lyricsExpanded) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                playbackState.isLoadingLyrics -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        color = palette.accent
                                    )
                                }
                                playbackState.syncedLyrics.isNotEmpty() -> {
                                    val syncedLines = playbackState.syncedLyrics
                                    val lyricsListState = rememberLazyListState()
                                    val isUserDragging by lyricsListState.interactionSource.collectIsDraggedAsState()
                                    var autoFollowPaused by remember(track.id) { mutableStateOf(false) }

                                    val activeIndex by remember(playbackState.positionMs, syncedLines) {
                                        derivedStateOf {
                                            syncedLines.indexOfLast { it.timeMs <= playbackState.positionMs }
                                        }
                                    }

                                    // Pause auto-scroll while user drags, then automatically resume after 3.5s.
                                    LaunchedEffect(isUserDragging) {
                                        if (isUserDragging) {
                                            autoFollowPaused = true
                                        } else if (autoFollowPaused) {
                                            delay(3500L)
                                            autoFollowPaused = false
                                        }
                                    }

                                    // Smoothly center the active lyric whenever playback advances, expands, or resumes.
                                    LaunchedEffect(activeIndex, track.id, lyricsExpanded, autoFollowPaused) {
                                        if (!lyricsExpanded || activeIndex < 0 || autoFollowPaused || isUserDragging) {
                                            return@LaunchedEffect
                                        }
                                        val viewportHeight = lyricsListState.layoutInfo.viewportSize.height
                                        val centerOffset = if (viewportHeight > 0) {
                                            -(viewportHeight * 0.36f).toInt()
                                        } else {
                                            0
                                        }
                                        runCatching {
                                            lyricsListState.animateScrollToItem(
                                                index = activeIndex,
                                                scrollOffset = centerOffset
                                            )
                                        }
                                    }

                                    LazyColumn(
                                        state = lyricsListState,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(320.dp)
                                            .testTag("synced_lyrics_list"),
                                        contentPadding = PaddingValues(vertical = 48.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        itemsIndexed(
                                            items = syncedLines,
                                            key = { idx, line -> "${track.id}_${idx}_${line.timeMs}" }
                                        ) { idx, line ->
                                            val isActive = idx == activeIndex
                                            val isPast = activeIndex >= 0 && idx < activeIndex
                                            Text(
                                                text = line.text,
                                                style = if (isActive) {
                                                    MaterialTheme.typography.titleMedium.copy(
                                                        fontSize = 18.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        lineHeight = 25.sp
                                                    )
                                                } else {
                                                    MaterialTheme.typography.bodyLarge.copy(
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        lineHeight = 22.sp
                                                    )
                                                },
                                                color = when {
                                                    isActive -> palette.accent
                                                    isPast -> MehfilTextSecondary.copy(alpha = 0.52f)
                                                    else -> MehfilTextPrimary.copy(alpha = 0.42f)
                                                },
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(
                                                        if (isActive) palette.accent.copy(alpha = 0.12f)
                                                        else Color.Transparent
                                                    )
                                                    .combinedClickable(
                                                        onClick = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            autoFollowPaused = false
                                                            onSeek(line.timeMs)
                                                        },
                                                        onLongClick = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            clipboardManager.setText(AnnotatedString(line.text))
                                                            Toast.makeText(
                                                                context,
                                                                "Copied lyric line",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    )
                                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                }
                                playbackState.isInstrumentalLyrics -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 18.dp)
                                            .testTag("lyrics_instrumental_state"),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = palette.accentSecondary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Text(
                                            text = "Instrumental track",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MehfilTextPrimary,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = "No vocals listed on LRCLib",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MehfilTextMuted,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                                !playbackState.lyrics.isNullOrBlank() -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 320.dp)
                                            .verticalScroll(rememberScrollState())
                                            .padding(vertical = 8.dp, horizontal = 4.dp)
                                            .testTag("plain_lyrics_view"),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = playbackState.lyrics,
                                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 28.sp),
                                            color = MehfilTextPrimary,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                                else -> {
                                    var showManualSearch by remember(track.id) { mutableStateOf(false) }
                                    var manualTitle by remember(track.id) { mutableStateOf(track.title) }
                                    var manualArtist by remember(track.id) { mutableStateOf(track.artist) }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp)
                                            .testTag("lyrics_not_found_state"),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = playbackState.lyricsError ?: "No lyrics found for this track",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MehfilTextSecondary,
                                            textAlign = TextAlign.Center
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = onRetryLyrics,
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("lyrics_retry_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Refresh,
                                                    contentDescription = null,
                                                    tint = palette.accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Retry", color = palette.accent)
                                            }
                                            OutlinedButton(
                                                onClick = { showManualSearch = !showManualSearch },
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("lyrics_manual_search_toggle")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Search,
                                                    contentDescription = null,
                                                    tint = MehfilTextPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Search manually", color = MehfilTextPrimary)
                                            }
                                        }
                                        AnimatedVisibility(visible = showManualSearch) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 6.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedTextField(
                                                    value = manualTitle,
                                                    onValueChange = { manualTitle = it },
                                                    label = { Text("Song title") },
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedBorderColor = palette.accent,
                                                        unfocusedBorderColor = MehfilHairlineBorder,
                                                        focusedTextColor = MehfilTextPrimary,
                                                        unfocusedTextColor = MehfilTextPrimary
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("lyrics_manual_title_input")
                                                )
                                                OutlinedTextField(
                                                    value = manualArtist,
                                                    onValueChange = { manualArtist = it },
                                                    label = { Text("Artist (optional)") },
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedBorderColor = palette.accent,
                                                        unfocusedBorderColor = MehfilHairlineBorder,
                                                        focusedTextColor = MehfilTextPrimary,
                                                        unfocusedTextColor = MehfilTextPrimary
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("lyrics_manual_artist_input")
                                                )
                                                Button(
                                                    onClick = { onManualSearchLyrics(manualTitle, manualArtist) },
                                                    enabled = manualTitle.isNotBlank(),
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = palette.accent,
                                                        contentColor = palette.onAccent
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .testTag("lyrics_manual_search_submit")
                                                ) {
                                                    Text("Search LRCLib", fontWeight = FontWeight.SemiBold)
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

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showSleepTimerDialog) {
        SleepTimerDialog(
            selectedOption = playbackState.sleepTimerOption,
            onSelect = onSetSleepTimer,
            onDismiss = { showSleepTimerDialog = false }
        )
    }
}
