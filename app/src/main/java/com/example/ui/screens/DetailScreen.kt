package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.AlbumSummary
import com.example.data.model.ArtistSummary
import com.example.data.model.DetailData
import com.example.data.model.DetailType
import com.example.data.model.Track
import com.example.ui.UiContentState
import com.example.ui.components.AlbumSquareCard
import com.example.ui.components.MehfilArtwork
import com.example.ui.components.SkeletonBox
import com.example.ui.components.TrackRow
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary

@Composable
fun DetailScreen(
    detailState: UiContentState<DetailData>,
    detailType: DetailType,
    isSaved: Boolean,
    currentTrackId: String?,
    likedSongIds: Set<String>,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleSave: (DetailData) -> Unit,
    onPlayQueue: (List<Track>, Int, Boolean) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit
) {
    BackHandler(onBack = onBack)
    val songPalette = LocalSongPalette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Top Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MehfilTextPrimary
                )
            }

            if (detailState is UiContentState.Success && detailType != DetailType.PLAYLIST) {
                val data = detailState.data
                IconButton(onClick = { onToggleSave(data) }) {
                    Icon(
                        imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (isSaved) "Remove from library" else "Save to library",
                        tint = if (isSaved) songPalette.accent else MehfilTextPrimary
                    )
                }
            }
        }

        when (detailState) {
            is UiContentState.Loading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SkeletonBox(modifier = Modifier.size(210.dp), shape = RoundedCornerShape(22.dp))
                    SkeletonBox(modifier = Modifier.size(200.dp, 24.dp))
                    repeat(5) {
                        SkeletonBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }
            }

            is UiContentState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = detailState.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MehfilTextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onRetry,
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
                val detail = detailState.data
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Artwork-tinted Hero Header
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            songPalette.surfaceTint.copy(alpha = 0.8f),
                                            Color(0x99141418)
                                        )
                                    )
                                )
                                .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(26.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            MehfilArtwork(
                                url = detail.artworkUrl,
                                contentDescription = detail.title,
                                modifier = Modifier.size(196.dp),
                                shape = if (detail.type == DetailType.ARTIST) CircleShape else RoundedCornerShape(20.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = detail.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MehfilTextPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (detail.subtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = detail.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MehfilTextSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (detail.tracks.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(18.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .clip(CircleShape)
                                            .background(songPalette.accent)
                                            .clickable { onPlayQueue(detail.tracks, 0, false) }
                                            .testTag("detail_play_all_button"),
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
                                            text = "Play All",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = songPalette.onAccent
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x991E1E26))
                                            .border(1.dp, MehfilHairlineBorder, CircleShape)
                                            .clickable { onPlayQueue(detail.tracks, 0, true) }
                                            .testTag("detail_shuffle_button"),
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
                        }
                    }

                    itemsIndexed(detail.tracks, key = { idx, t -> "dt_${idx}_${t.id}" }) { idx, track ->
                        TrackRow(
                            track = track,
                            trackNumber = idx + 1,
                            isPlayingTrack = track.id == currentTrackId,
                            isLiked = track.id in likedSongIds,
                            onPlayClick = { onPlayQueue(detail.tracks, idx, false) },
                            onToggleLike = { onToggleLike(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }

                    if (detail.albums.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Albums",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MehfilTextPrimary,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(detail.albums, key = { "dal_${it.id}" }) { album ->
                                    AlbumSquareCard(
                                        album = album,
                                        onClick = { onOpenAlbum(album) }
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
