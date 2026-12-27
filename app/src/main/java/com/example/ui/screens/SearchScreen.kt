package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MediaCardItem
import com.example.data.model.PlaybackState
import com.example.data.model.SearchResults
import com.example.data.model.Track
import com.example.ui.components.NaadaShelfCard
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilSurfaceDark
import com.example.ui.theme.MehfilTextMuted
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary

private val searchFilterTabs = listOf("All", "Songs", "Albums", "Artists", "Moods")
private val discoverMoods = listOf(
    "Telugu Hits",
    "Hindi Classics",
    "Late Night",
    "Lo-Fi",
    "Devotional",
    "Global Pop",
    "Workout",
    "Acoustic"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    query: String,
    results: SearchResults,
    recentSearches: List<String>,
    isSearching: Boolean,
    errorMessage: String?,
    playbackState: PlaybackState,
    likedIds: Set<String>,
    bottomPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onDeleteRecentSearch: (String) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    pinnedTrackIds: Set<String> = emptySet(),
    onToggleOffline: (Track) -> Unit = {},
    onCardClick: (MediaCardItem) -> Unit,
    nativeOnly: Boolean = false,
    onToggleNativeOnly: () -> Unit = {},
    onSetNativeOnly: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalSongPalette.current
    var selectedFilter by remember { mutableStateOf("All") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("search_screen")
    ) {
        Text(
            text = "Discover",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = MehfilTextPrimary,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp)
        )

        // Pill-shaped search bar
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Songs, albums, artists, moods...") },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = MehfilTextSecondary)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = MehfilTextSecondary
                        )
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = MehfilHairlineBorder,
                focusedContainerColor = MehfilSurfaceDark,
                unfocusedContainerColor = MehfilSurfaceDark,
                focusedTextColor = MehfilTextPrimary,
                unfocusedTextColor = MehfilTextPrimary,
                cursorColor = palette.accent
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch(query) }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("search_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Horizontal filter chips (including Native ExoPlayer toggle)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "native_only_chip") {
                FilterChip(
                    selected = nativeOnly,
                    onClick = onToggleNativeOnly,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = if (nativeOnly) palette.onAccent else palette.accentSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "Native Only",
                            fontWeight = if (nativeOnly) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.accentSecondary,
                        selectedLabelColor = palette.onAccent,
                        containerColor = MehfilSurfaceDark,
                        labelColor = palette.accentSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = nativeOnly,
                        borderColor = palette.accentSecondary.copy(alpha = 0.4f),
                        selectedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("search_native_only_chip")
                )
            }
            items(searchFilterTabs) { label ->
                val selected = selectedFilter == label && !(label == "All" && nativeOnly)
                FilterChip(
                    selected = selected,
                    onClick = {
                        selectedFilter = label
                        if (label == "All") {
                            onSetNativeOnly(false)
                        }
                    },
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
                    modifier = Modifier.height(48.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (isSearching) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
            return@Column
        }

        if (query.isBlank() || selectedFilter == "Moods") {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 6.dp,
                    bottom = bottomPadding.calculateBottomPadding() + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Featured Mood Discovery Banner
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(132.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(22.dp))
                            .clickable {
                                selectedFilter = "All"
                                onSubmitSearch("Late Night Chill")
                            }
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.naada_hero_banner_1797932390741),
                            contentDescription = "Mood discovery banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xDD0B0C10), Color(0x660B0C10))
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = palette.accentSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "MOOD DISCOVERY",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.accentSecondary
                                )
                            }
                            Text(
                                text = "Late Night Resonance",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MehfilTextPrimary
                            )
                            Text(
                                text = "Tap to explore ambient & chill tracks",
                                style = MaterialTheme.typography.bodySmall,
                                color = MehfilTextSecondary
                            )
                        }
                    }
                }

                if (recentSearches.isNotEmpty() && selectedFilter != "Moods") {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Recent Searches",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MehfilTextPrimary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                recentSearches.forEach { term ->
                                    AssistChip(
                                        onClick = { onSubmitSearch(term) },
                                        label = { Text(term, color = MehfilTextPrimary) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.History,
                                                contentDescription = null,
                                                tint = palette.accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        trailingIcon = {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Remove $term",
                                                tint = MehfilTextMuted,
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clickable { onDeleteRecentSearch(term) }
                                            )
                                        },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = MehfilSurfaceDark
                                        ),
                                        border = null,
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Browse Moods & Genres",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MehfilTextPrimary
                        )
                        val colors = listOf(
                            Color(0xFF423175) to Color(0xFF211C3D),
                            Color(0xFF1F4C46) to Color(0xFF142429),
                            Color(0xFF243B64) to Color(0xFF151C2E),
                            Color(0xFF512D5D) to Color(0xFF21162C)
                        )
                        discoverMoods.chunked(2).forEachIndexed { rowIdx, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEachIndexed { colIdx, tag ->
                                    val (c1, c2) = colors[(rowIdx * 2 + colIdx) % colors.size]
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(74.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(Brush.linearGradient(listOf(c1, c2)))
                                            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(18.dp))
                                            .clickable {
                                                selectedFilter = "All"
                                                onSubmitSearch(tag)
                                            }
                                            .padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = tag,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MehfilTextPrimary
                                        )
                                    }
                                }
                            }
                            if (rowIdx < discoverMoods.chunked(2).lastIndex) {
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }
            return@Column
        }

        if (!errorMessage.isNullOrBlank() && results.isEmpty) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = errorMessage, color = MehfilTextSecondary)
            }
            return@Column
        }

        if (results.isEmpty) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No results found for \"$query\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MehfilTextSecondary
                )
            }
            return@Column
        }

        val rankedTracks = remember(results.tracks) {
            results.tracks.sortedByDescending { it.isNativeStream }
        }
        val visibleTracks = if (nativeOnly) {
            rankedTracks.filter { it.isNativeStream }
        } else {
            rankedTracks
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 4.dp,
                bottom = (bottomPadding.calculateBottomPadding() + 28.dp).coerceAtLeast(140.dp)
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if ((selectedFilter == "All" || selectedFilter == "Songs") && visibleTracks.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (nativeOnly) "Native Songs (ExoPlayer)" else "Songs",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MehfilTextPrimary
                        )
                        if (nativeOnly && visibleTracks.size < results.tracks.size) {
                            Text(
                                text = "${visibleTracks.size}/${results.tracks.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accentSecondary
                            )
                        }
                    }
                }
                items(visibleTracks, key = { "tr_${it.id}" }) { track ->
                    val isCurrent = playbackState.currentTrack?.id == track.id
                    EditorialTrackRow(
                        track = track,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && playbackState.isPlaying,
                        onRowClick = { onPlayTrack(track, visibleTracks) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        isPinnedOffline = track.id in pinnedTrackIds,
                        onToggleOffline = { onToggleOffline(track) },
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            } else if (nativeOnly && (selectedFilter == "All" || selectedFilter == "Songs") && results.tracks.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No native ExoPlayer tracks in this result set.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MehfilTextSecondary
                        )
                        TextButton(onClick = onToggleNativeOnly) {
                            Text("Show all results", color = palette.accent)
                        }
                    }
                }
            }

            if (results.albums.isNotEmpty() && (selectedFilter == "All" || selectedFilter == "Albums")) {
                item {
                    SectionCardRow(
                        title = "Albums",
                        items = results.albums,
                        onCardClick = onCardClick
                    )
                }
            }

            if (results.artists.isNotEmpty() && (selectedFilter == "All" || selectedFilter == "Artists")) {
                item {
                    SectionCardRow(
                        title = "Artists",
                        items = results.artists,
                        onCardClick = onCardClick
                    )
                }
            }

            if (results.playlists.isNotEmpty() && selectedFilter == "All") {
                item {
                    SectionCardRow(
                        title = "Playlists",
                        items = results.playlists,
                        onCardClick = onCardClick
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCardRow(
    title: String,
    items: List<MediaCardItem>,
    onCardClick: (MediaCardItem) -> Unit
) {
    Column(
        modifier = Modifier.padding(top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MehfilTextPrimary,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { "${title}_${it.id}" }) { item ->
                NaadaShelfCard(item = item, onClick = { onCardClick(item) })
            }
        }
    }
}
