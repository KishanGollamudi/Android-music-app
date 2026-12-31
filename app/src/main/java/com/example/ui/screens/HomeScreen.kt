package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.DisplayViewMode
import com.example.data.model.HomeShelf
import com.example.data.model.MediaCardItem
import com.example.data.model.MediaItemType
import com.example.data.model.PlaybackState
import com.example.data.model.ReleaseInfo
import com.example.data.model.Track
import com.example.data.remote.NaadaJsonParser
import com.example.ui.components.HomeShimmerPlaceholder
import com.example.ui.components.NaadaArtwork
import com.example.ui.components.NaadaWordmark
import com.example.ui.components.UpdateAvailableBanner
import com.example.ui.components.formatDuration
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilSurfaceDark
import com.example.ui.theme.MehfilTextMuted
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary

private data class QuickCategory(
    val label: String,
    val query: String?,
    val icon: ImageVector,
    val tint: Color,
    val isGenreBrowser: Boolean = false
)

private data class StarterMoodCard(
    val title: String,
    val subtitle: String,
    val query: String,
    val startColor: Color,
    val endColor: Color,
    val icon: ImageVector
)

private val starterMoods = listOf(
    StarterMoodCard("Telugu Hits", "Trending Tollywood", "Telugu", Color(0xFF5B3899), Color(0xFF1D244A), Icons.Rounded.Whatshot),
    StarterMoodCard("Hindi Classics", "Timeless Bollywood", "Hindi", Color(0xFF1F665B), Color(0xFF142536), Icons.Rounded.MusicNote),
    StarterMoodCard("Tamil Beats", "Kollywood favorites", "Tamil", Color(0xFF6B2D5C), Color(0xFF1F1633), Icons.Rounded.GraphicEq),
    StarterMoodCard("Late Night", "Soft ambient vibes", "Late Night", Color(0xFF28306E), Color(0xFF14132C), Icons.Rounded.NightlightRound),
    StarterMoodCard("Lo-Fi", "Calm focus beats", "Lo-Fi", Color(0xFF185666), Color(0xFF10202B), Icons.Rounded.Mood),
    StarterMoodCard("Devotional", "Peaceful bhajans", "Devotional", Color(0xFF5E3452), Color(0xFF21162C), Icons.Rounded.SelfImprovement),
    StarterMoodCard("Global Pop", "World chart favorites", "Global Pop", Color(0xFF1F4E78), Color(0xFF131A30), Icons.Rounded.Public)
)

private val trendingLanguages = listOf("All", "Telugu", "Hindi", "Tamil", "English", "Kannada", "Bengali")

@Composable
fun HomeScreen(
    shelves: List<HomeShelf>,
    recentTracks: List<Track>,
    playbackState: PlaybackState,
    viewMode: DisplayViewMode,
    isLoading: Boolean,
    isSyncing: Boolean,
    showStarterFallback: Boolean,
    displayName: String,
    bottomPadding: PaddingValues,
    trendingLanguage: String = "All",
    trendingTracks: List<Track> = emptyList(),
    trendingLoading: Boolean = false,
    onSelectTrendingLanguage: (String) -> Unit = {},
    onToggleViewMode: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenDiscoverMoods: (String?) -> Unit = { onOpenSearch() },
    onOpenRecentlyPlayed: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onSearchTag: (String) -> Unit,
    onOpenGenre: (String?) -> Unit = { onOpenDiscoverMoods(it) },
    onCardClick: (MediaCardItem) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTogglePlayPause: () -> Unit,
    onAddToPlaylist: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    pinnedTrackIds: Set<String> = emptySet(),
    onToggleOffline: (Track) -> Unit = {},
    availableUpdate: ReleaseInfo? = null,
    onOpenUpdateDetails: () -> Unit = {},
    onDismissUpdateBanner: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalSongPalette.current
    val featuredItem = shelves.firstOrNull()?.items?.firstOrNull()
    val featuredTrack = featuredItem?.track ?: recentTracks.firstOrNull()

    val quickCategories = listOf(
        QuickCategory("Top Charts", "Top Charts", Icons.Rounded.LocalFireDepartment, palette.accent),
        QuickCategory("Moods", null, Icons.Rounded.Mood, palette.accentSecondary, isGenreBrowser = true),
        QuickCategory("Genres", null, Icons.Rounded.GraphicEq, Color(0xFF7DD3FC), isGenreBrowser = true),
        QuickCategory("New Releases", "New Releases", Icons.Rounded.NewReleases, Color(0xFFE879F9))
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen")
    ) {
        // Editorial top header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NaadaWordmark(showMark = true, markSize = 28.dp, fontSize = 24.sp)
                AnimatedVisibility(
                    visible = isSyncing,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MehfilSurfaceDark)
                            .border(1.dp, MehfilHairlineBorder, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(10.dp),
                            color = palette.accentSecondary,
                            strokeWidth = 1.6.dp
                        )
                        Text(
                            text = "Syncing...",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MehfilTextSecondary
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HeaderCircleButton(
                    icon = Icons.Rounded.Search,
                    contentDescription = "Search",
                    onClick = onOpenSearch,
                    testTag = "home_search_button"
                )
                HeaderCircleButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Refresh feed",
                    onClick = onRefresh,
                    testTag = "home_refresh_button"
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenSettings)
                        .testTag("home_settings_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(palette.accent, palette.accentSecondary))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString()
                        if (!initial.isNullOrBlank()) {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = palette.onAccent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "Profile and settings",
                                tint = palette.onAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        val hasAlbumShelf = remember(shelves) {
            shelves.any { shelf ->
                shelf.title.contains("album", ignoreCase = true) ||
                    shelf.items.count { it.type == MediaItemType.ALBUM } >= 2
            }
        }
        val featuredAlbums = remember(shelves, recentTracks) {
            val explicitAlbums = shelves
                .flatMap { it.items }
                .filter { it.type == MediaItemType.ALBUM }
                .distinctBy { it.id }
            if (explicitAlbums.isNotEmpty()) {
                explicitAlbums.take(12)
            } else {
                val candidateTracks = (shelves.flatMap { s -> s.items.mapNotNull { it.track } } + recentTracks)
                    .distinctBy { it.id }
                NaadaJsonParser.deriveFallbackCollections(candidateTracks).first
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 6.dp,
                bottom = bottomPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // 0. Optional non-intrusive GitHub Release update banner
            if (availableUpdate != null) {
                item(key = "update_banner") {
                    UpdateAvailableBanner(
                        release = availableUpdate,
                        onOpenDetails = onOpenUpdateDetails,
                        onDismiss = onDismissUpdateBanner,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            }

            // 1. Editorial Hero Card
            item(key = "hero_banner") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(188.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(24.dp))
                        .clickable { onOpenDiscoverMoods(null) }
                        .testTag("home_hero_card")
                ) {
                    if (featuredItem != null && featuredItem.artworkUrl.isNotBlank()) {
                        NaadaArtwork(
                            url = featuredItem.artworkUrl,
                            contentDescription = featuredItem.title,
                            modifier = Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(24.dp)
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.naada_hero_banner_1797932390741),
                            contentDescription = "Naada editorial banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Rich obsidian directional scrim for crisp display legibility
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xE80B0C10),
                                        Color(0xA60B0C10),
                                        Color(0x260B0C10)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.fillMaxWidth(0.78f)) {
                            Text(
                                text = "DISCOVER YOUR SOUND",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    letterSpacing = 1.4.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = palette.accentSecondary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = featuredItem?.title ?: "Find Your\nNext Favorite",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    lineHeight = 29.sp
                                ),
                                color = MehfilTextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = featuredItem?.subtitle ?: "Telugu, Hindi, Tamil, Lo-Fi & Global picks for you",
                                style = MaterialTheme.typography.bodySmall,
                                color = MehfilTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(palette.accent, palette.accentSecondary)
                                        )
                                    )
                                    .clickable {
                                        when {
                                            featuredTrack != null -> onPlayTrack(
                                                featuredTrack,
                                                shelves.firstOrNull()?.items?.mapNotNull { it.track }?.ifEmpty { recentTracks } ?: recentTracks
                                            )
                                            else -> onOpenDiscoverMoods(null)
                                        }
                                    }
                                    .padding(horizontal = 18.dp)
                                    .testTag("home_hero_cta"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (featuredTrack != null) Icons.Rounded.PlayArrow else Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = palette.onAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (featuredTrack != null) "Play Now" else "Explore Moods",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = palette.onAccent
                                )
                            }
                            if (featuredTrack != null) {
                                Text(
                                    text = "Browse",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MehfilTextPrimary,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0x660B0C10))
                                        .border(1.dp, MehfilHairlineBorder, CircleShape)
                                        .clickable { onOpenDiscoverMoods(null) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                        .testTag("home_hero_discover_button")
                                )
                            }
                        }
                    }
                }
            }

            // 2. Quick Category / Mood Strip
            item(key = "quick_categories") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    quickCategories.forEach { cat ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    if (cat.isGenreBrowser || cat.query == null) {
                                        onOpenGenre(null)
                                    } else {
                                        onSearchTag(cat.query)
                                    }
                                }
                                .padding(vertical = 6.dp)
                                .testTag("quick_cat_${cat.label.lowercase().replace(" ", "_")}"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(cat.tint.copy(alpha = 0.14f))
                                    .border(1.dp, cat.tint.copy(alpha = 0.30f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = cat.icon,
                                    contentDescription = cat.label,
                                    tint = cat.tint,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MehfilTextSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 3. Loading Shimmer (ONLY when no cache & no fallback yet)
            if (isLoading && shelves.isEmpty() && !showStarterFallback) {
                item(key = "home_shimmer") {
                    HomeShimmerPlaceholder()
                }
            }

            // 4. Compact Recently Played Entry Card (navigates to dedicated RecentlyPlayedScreen)
            if (recentTracks.isNotEmpty()) {
                item(key = "recently_played_entry_card") {
                    RecentlyPlayedEntryCard(
                        recentTracks = recentTracks,
                        onOpenAll = onOpenRecentlyPlayed,
                        onQuickPlay = { onPlayTrack(recentTracks.first(), recentTracks) },
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            }

            // 5. Live/Cached Shelves from /api/home
            if (shelves.isNotEmpty()) {
                items(shelves, key = { it.id }) { shelf ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeaderRow(title = humanizeShelfTitle(shelf.title))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(shelf.items, key = { "${shelf.id}_${it.id}" }) { item ->
                                EditorialShelfCard(
                                    item = item,
                                    onClick = {
                                        if (item.type == MediaItemType.TRACK && item.track != null) {
                                            val shelfTracks = shelf.items.mapNotNull { it.track }
                                            onPlayTrack(item.track, shelfTracks)
                                        } else {
                                            onCardClick(item)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 6. Featured Albums (derived from shelves or recent tracks when /api/home omits an album shelf)
            if (!hasAlbumShelf && featuredAlbums.isNotEmpty()) {
                item(key = "home_featured_albums") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeaderRow(title = "Featured Albums")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(featuredAlbums, key = { "feat_album_${it.id}" }) { album ->
                                EditorialShelfCard(
                                    item = album,
                                    onClick = { onCardClick(album) }
                                )
                            }
                        }
                    }
                }
            }

            // 7. Trending Categories / Mood Picks (upgraded gradient cards)
            if (showStarterFallback || shelves.isEmpty()) {
                item(key = "starter_mood_shelf") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeaderRow(
                            title = "Trending Categories",
                            trailingBadge = "Picked for You"
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(starterMoods, key = { it.query }) { mood ->
                                StarterMoodCardItem(
                                    mood = mood,
                                    onClick = { onOpenGenre(mood.query) }
                                )
                            }
                        }
                    }
                }
            }

            // 6.5 Multi-Language Trending Songs Shelf
            item(key = "trending_language_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeaderRow(
                        title = "Trending Songs",
                        trailingBadge = trendingLanguage.takeUnless { it == "All" } ?: "Global"
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("home_trending_language_row")
                    ) {
                        items(trendingLanguages, key = { "tr_lang_$it" }) { lang ->
                            val selected = trendingLanguage.equals(lang, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectTrendingLanguage(lang) },
                                label = {
                                    Text(
                                        text = lang,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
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
                                    .testTag("trending_lang_chip_${lang.lowercase()}")
                            )
                        }
                    }
                    when {
                        trendingLoading && trendingTracks.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = palette.accent,
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                        trendingTracks.isNotEmpty() -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 20.dp)
                            ) {
                                trendingTracks.take(5).forEach { track ->
                                    val isCurrent = playbackState.currentTrack?.id == track.id
                                    EditorialTrackRow(
                                        track = track,
                                        isCurrent = isCurrent,
                                        isPlaying = isCurrent && playbackState.isPlaying,
                                        isBuffering = isCurrent && playbackState.isBuffering,
                                        onRowClick = {
                                            if (isCurrent) onTogglePlayPause() else onPlayTrack(track, trendingTracks)
                                        },
                                        onPlayPauseClick = {
                                            if (isCurrent) onTogglePlayPause() else onPlayTrack(track, trendingTracks)
                                        },
                                        onPlayNext = { onPlayNext(track) },
                                        onAddToPlaylist = { onAddToPlaylist(track) },
                                        onAddToQueue = { onAddToQueue(track) },
                                        isPinnedOffline = track.id in pinnedTrackIds,
                                        onToggleOffline = { onToggleOffline(track) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 7. Quick Picks (uses freed space from moving full Recently Played off Home)
            val quickPicks = shelves.flatMap { shelf -> shelf.items.mapNotNull { it.track } }
                .distinctBy { it.id }
                .ifEmpty { recentTracks }
                .take(8)
            if (quickPicks.isNotEmpty()) {
                item(key = "quick_picks_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (shelves.isNotEmpty()) "Quick Picks" else "Jump Back In",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MehfilTextPrimary
                        )
                        ViewModeToggleButton(
                            viewMode = viewMode,
                            onToggle = onToggleViewMode,
                            testTag = "home_view_toggle"
                        )
                    }
                }
                if (viewMode == DisplayViewMode.GRID) {
                    val rows = quickPicks.chunked(2)
                    items(rows.size, key = { "hp_grid_row_$it" }) { rowIdx ->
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
                                        if (isCurrent) onTogglePlayPause() else onPlayTrack(track, quickPicks)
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
                    items(quickPicks, key = { "qp_${it.id}" }) { track ->
                        val isCurrent = playbackState.currentTrack?.id == track.id
                        EditorialTrackRow(
                            track = track,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && playbackState.isPlaying,
                            isBuffering = isCurrent && playbackState.isBuffering,
                            onRowClick = {
                                if (isCurrent) onTogglePlayPause() else onPlayTrack(track, quickPicks)
                            },
                            onPlayPauseClick = {
                                if (isCurrent) onTogglePlayPause() else onPlayTrack(track, quickPicks)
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
private fun HeaderCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MehfilSurfaceDark)
                .border(1.dp, MehfilHairlineBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MehfilTextPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    trailingBadge: String? = null
) {
    val palette = LocalSongPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MehfilTextPrimary
        )
        if (!trailingBadge.isNullOrBlank()) {
            Text(
                text = trailingBadge,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.accent,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun EditorialShelfCard(
    item: MediaCardItem,
    onClick: () -> Unit
) {
    val palette = LocalSongPalette.current
    Column(
        modifier = Modifier
            .width(154.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("shelf_card_${item.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(18.dp))
        ) {
            NaadaArtwork(
                url = item.artworkUrl,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(18.dp)
            )
            // Floating circular play button pinned to bottom-right
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.94f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = palette.onAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MehfilTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = item.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MehfilTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RecentlyPlayedEntryCard(
    recentTracks: List<Track>,
    onOpenAll: () -> Unit,
    onQuickPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSongPalette.current
    val latest = recentTracks.first()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        palette.surfaceTint.copy(alpha = 0.85f),
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenAll)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("home_recently_played_card"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onQuickPlay)
        ) {
            NaadaArtwork(
                url = latest.artworkUrl,
                contentDescription = latest.title,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(12.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Recently Played",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MehfilTextPrimary,
                maxLines = 1
            )
            Text(
                text = "${recentTracks.size} tracks • Last: ${latest.title}",
                style = MaterialTheme.typography.bodySmall,
                color = MehfilTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(palette.accent.copy(alpha = 0.14f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "See All",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = palette.accent
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open Recently Played",
                tint = palette.accent,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

private fun humanizeShelfTitle(raw: String): String = when {
    raw.equals("Curated Playlists", ignoreCase = true) -> "Featured Playlists"
    raw.equals("Curated Mixes", ignoreCase = true) -> "Picked for You"
    raw.equals("Curated", ignoreCase = true) -> "Popular Right Now"
    raw.contains("curated", ignoreCase = true) -> raw.replace(Regex("(?i)curated"), "Featured")
    else -> raw
}

@Composable
private fun StarterMoodCardItem(
    mood: StarterMoodCard,
    onClick: () -> Unit
) {
    val palette = LocalSongPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "moodCardScale"
    )
    val blendedStart = lerp(mood.startColor, palette.accent, 0.22f)
    val blendedEnd = lerp(mood.endColor, palette.ambientMid, 0.35f)

    Box(
        modifier = Modifier
            .width(164.dp)
            .height(152.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(blendedStart, blendedEnd)
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .padding(14.dp)
            .testTag("starter_mood_${mood.query.lowercase().replace(" ", "_")}")
    ) {
        Icon(
            imageVector = mood.icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.14f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(62.dp)
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
                .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = mood.icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(
            modifier = Modifier.align(Alignment.BottomStart),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = mood.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.2).sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = mood.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun EditorialTrackRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    onRowClick: () -> Unit,
    onPlayPauseClick: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    isPinnedOffline: Boolean = false,
    onToggleOffline: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalSongPalette.current
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }
    val hasMenu = onPlayNext != null || onAddToPlaylist != null || onAddToQueue != null ||
        onToggleOffline != null || onRemoveFromPlaylist != null

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isCurrent) palette.surfaceTint.copy(alpha = 0.78f)
                else MaterialTheme.colorScheme.surface
            )
            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onRowClick)
            .padding(start = 10.dp, end = if (hasMenu) 2.dp else 10.dp, top = 8.dp, bottom = 8.dp)
            .testTag("editorial_track_${track.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NaadaArtwork(
            url = track.artworkUrl,
            contentDescription = track.title,
            modifier = Modifier.size(52.dp),
            shape = RoundedCornerShape(12.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (isCurrent) palette.accent else MehfilTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val meta = if (track.durationMs > 0L) {
                "${track.artist} • ${formatDuration(track.durationMs)}"
            } else {
                track.artist
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MehfilTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isPinnedOffline) {
                    Icon(
                        imageVector = Icons.Rounded.OfflinePin,
                        contentDescription = "Saved offline",
                        tint = palette.accentSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                if (track.isNativeStream) {
                    Text(
                        text = "Native",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp
                        ),
                        color = palette.accentSecondary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.accentSecondary.copy(alpha = 0.14f))
                            .border(
                                width = 0.5.dp,
                                color = palette.accentSecondary.copy(alpha = 0.35f),
                                shape = CircleShape
                            )
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(4.dp))
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                (onPlayPauseClick ?: onRowClick)()
            },
            modifier = Modifier.testTag("track_play_pause_${track.id}")
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (isCurrent) palette.accent else Color(0xFF232635)),
                contentAlignment = Alignment.Center
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = if (isCurrent) palette.onAccent else palette.accent,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause ${track.title}" else "Play ${track.title}",
                        tint = if (isCurrent) palette.onAccent else MehfilTextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        if (hasMenu) {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("track_more_${track.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options for ${track.title}",
                        tint = MehfilTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(MehfilSurfaceDark)
                ) {
                    if (onPlayNext != null) {
                        DropdownMenuItem(
                            text = { Text("Play next", color = MehfilTextPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.PlaylistPlay,
                                    contentDescription = null,
                                    tint = palette.accentSecondary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onPlayNext()
                            }
                        )
                    }
                    if (onAddToQueue != null) {
                        DropdownMenuItem(
                            text = { Text("Add to queue", color = MehfilTextPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AddToQueue,
                                    contentDescription = null,
                                    tint = MehfilTextSecondary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onAddToQueue()
                            }
                        )
                    }
                    if (onAddToPlaylist != null) {
                        DropdownMenuItem(
                            text = { Text("Add to playlist", color = MehfilTextPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = null,
                                    tint = palette.accent
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onAddToPlaylist()
                            }
                        )
                    }
                    if (onToggleOffline != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isPinnedOffline) "Remove offline copy" else "Save for offline",
                                    color = MehfilTextPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.OfflinePin,
                                    contentDescription = null,
                                    tint = if (isPinnedOffline) palette.accentSecondary else MehfilTextSecondary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleOffline()
                            }
                        )
                    }
                    if (onRemoveFromPlaylist != null) {
                        DropdownMenuItem(
                            text = { Text("Remove from playlist", color = MehfilTextPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = MehfilTextSecondary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRemoveFromPlaylist()
                            }
                        )
                    }
                }
            }
        }
    }
}
