package com.example

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.NavTab
import com.example.data.model.PlaybackUiEvent
import com.example.data.model.UpdateCheckState
import com.example.ui.NaadaViewModel
import com.example.ui.components.AddToPlaylistBottomSheet
import com.example.ui.components.FloatingBottomNavBar
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.UpdateReleaseDialog
import com.example.ui.screens.DetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.NaadaSplashScreen
import com.example.ui.screens.NowPlayingSheet
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.RecentlyPlayedScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsSheet
import com.example.ui.theme.MehfilTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val pagerTabs = listOf(NavTab.HOME, NavTab.SEARCH, NavTab.LIBRARY)

class MainActivity : ComponentActivity() {

    private val viewModel: NaadaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        setContent {
            val songPalette by viewModel.songPalette.collectAsStateWithLifecycle()

            MehfilTheme(songPalette = songPalette) {
                NaadaAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun NaadaAppRoot(viewModel: NaadaViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val showSplash by viewModel.showSplash.collectAsStateWithLifecycle()
    val showOnboarding by viewModel.showOnboarding.collectAsStateWithLifecycle()
    val isWakingServer by viewModel.isWakingServer.collectAsStateWithLifecycle()
    val showLogin by viewModel.showLogin.collectAsStateWithLifecycle()
    val loginLoading by viewModel.loginLoading.collectAsStateWithLifecycle()
    val loginError by viewModel.loginError.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val localProfile by viewModel.localProfile.collectAsStateWithLifecycle()
    val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
    val audioCacheCapMb by viewModel.audioCacheCapMb.collectAsStateWithLifecycle()
    val audioCacheSizeMb by viewModel.audioCacheSizeMb.collectAsStateWithLifecycle()
    val audioCacheSizeLabel by viewModel.audioCacheSizeLabel.collectAsStateWithLifecycle()
    val pinnedTrackIds by viewModel.pinnedTrackIds.collectAsStateWithLifecycle()
    val trendingLanguage by viewModel.trendingLanguage.collectAsStateWithLifecycle()
    val trendingTracks by viewModel.trendingTracks.collectAsStateWithLifecycle()
    val trendingLoading by viewModel.trendingLoading.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val updateBannerDismissed by viewModel.updateBannerDismissed.collectAsStateWithLifecycle()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val activeTheme by viewModel.activeTheme.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val homeShelves by viewModel.homeShelves.collectAsStateWithLifecycle()
    val homeLoading by viewModel.homeLoading.collectAsStateWithLifecycle()
    val isSyncingHome by viewModel.isSyncingHome.collectAsStateWithLifecycle()
    val showStarterFallback by viewModel.showStarterFallback.collectAsStateWithLifecycle()
    val recentTracks by viewModel.recentTracks.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val likedTracks by viewModel.likedTracks.collectAsStateWithLifecycle()
    val likedIds by viewModel.likedIds.collectAsStateWithLifecycle()
    val userPlaylists by viewModel.userPlaylists.collectAsStateWithLifecycle()
    val playlistTargetTrack by viewModel.playlistTargetTrack.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.searchSuggestions.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val searchError by viewModel.searchError.collectAsStateWithLifecycle()
    val nativeOnlyFilter by viewModel.nativeOnlyFilter.collectAsStateWithLifecycle()
    val discoverFocusSignal by viewModel.discoverFocusSignal.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenre.collectAsStateWithLifecycle()
    val detailCollection by viewModel.detailCollection.collectAsStateWithLifecycle()
    val detailLoading by viewModel.detailLoading.collectAsStateWithLifecycle()
    val detailError by viewModel.detailError.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val showNowPlaying by viewModel.showNowPlaying.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettings.collectAsStateWithLifecycle()
    val showRecentlyPlayed by viewModel.showRecentlyPlayed.collectAsStateWithLifecycle()

    val initialPage = pagerTabs.indexOf(activeTab).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pagerTabs.size })

    // Bidirectional sync: pager swipe -> activeTab (bottom nav highlights immediately).
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val targetTab = pagerTabs.getOrNull(page) ?: NavTab.HOME
                if (activeTab != targetTab && activeTab != NavTab.SETTINGS) {
                    viewModel.selectTab(targetTab)
                }
            }
    }

    // Bidirectional sync: programmatic tab selection (chips, hero banner, bottom bar) -> pager scroll.
    LaunchedEffect(activeTab) {
        val targetPage = pagerTabs.indexOf(activeTab)
        if (targetPage >= 0 && pagerState.currentPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = viewModel.exportBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: throw IllegalStateException("Unable to open output file")
                    }
                }.onSuccess {
                    viewModel.showToast("Backup exported")
                }.onFailure { err ->
                    viewModel.showToast(err.message ?: "Export failed")
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        } ?: throw IllegalStateException("Unable to read backup file")
                    }
                }.onSuccess { rawJson ->
                    viewModel.importBackupJson(rawJson)
                }.onFailure { err ->
                    viewModel.showToast(err.message ?: "Import failed")
                }
            }
        }
    }

    fun openUrlInBrowser(url: String) {
        if (!url.startsWith("https://")) {
            viewModel.showToast("Invalid update link")
            return
        }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri())
            context.startActivity(intent)
        }.onFailure {
            viewModel.showToast("Could not open browser")
        }
    }

    fun openSystemEqualizer() {
        viewModel.playbackController.requestAudioSessionId { sessionId ->
            val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            }
            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                viewModel.showToast("No system equalizer found on this device")
            } catch (_: Exception) {
                viewModel.showToast("Could not open equalizer")
            }
        }
    }

    // Request POST_NOTIFICATIONS gracefully on Android 13+ for MediaSession lock-screen controls.
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Listen for non-blocking playback status/skip messages (never launches external YouTube).
    LaunchedEffect(Unit) {
        viewModel.playbackEvents.collect { event ->
            when (event) {
                is PlaybackUiEvent.Message -> {
                    snackbarHostState.showSnackbar(
                        message = event.text,
                        duration = SnackbarDuration.Short
                    )
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    val hasMiniPlayer = playbackState.currentTrack != null
    val hasDetailOverlay = detailCollection != null || detailLoading || !detailError.isNullOrBlank()
    val availableUpdate = (updateState as? UpdateCheckState.Available)?.release
    val visibleBannerUpdate = availableUpdate?.takeIf { !updateBannerDismissed }
    val greetingName = localProfile.displayName.ifBlank { session.displayName }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true }
            .background(MaterialTheme.colorScheme.background)
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (hasMiniPlayer && !showNowPlaying) 8.dp else 0.dp)
                )
            },
            bottomBar = {
                if (!showLogin && !showOnboarding && !showSplash) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Transparent)
                            .navigationBarsPadding()
                    ) {
                        AnimatedVisibility(
                            visible = hasMiniPlayer,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut()
                        ) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                onExpand = { viewModel.setNowPlayingVisible(true) },
                                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                onSkipNext = { viewModel.playbackController.skipNext() },
                                onSkipPrevious = { viewModel.playbackController.skipPrevious() }
                            )
                        }

                        FloatingBottomNavBar(
                            activeTab = if (showSettings) NavTab.SETTINGS else (pagerTabs.getOrNull(pagerState.currentPage) ?: activeTab),
                            isPlaying = playbackState.isPlaying,
                            onSelectTab = { tab ->
                                if (tab == NavTab.SETTINGS) {
                                    viewModel.setSettingsVisible(true)
                                } else {
                                    viewModel.setRecentlyPlayedVisible(false)
                                    viewModel.selectTab(tab)
                                    val target = pagerTabs.indexOf(tab)
                                    if (target >= 0) {
                                        scope.launch { pagerState.animateScrollToPage(target) }
                                    }
                                }
                            },
                            onCenterClick = {
                                if (hasMiniPlayer) {
                                    viewModel.setNowPlayingVisible(true)
                                } else {
                                    viewModel.openDiscoverMoods()
                                }
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            val bottomPad = PaddingValues(bottom = innerPadding.calculateBottomPadding())
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                when {
                    hasDetailOverlay -> DetailScreen(
                        collection = detailCollection,
                        isLoading = detailLoading,
                        errorMessage = detailError,
                        playbackState = playbackState,
                        likedIds = likedIds,
                        bottomPadding = bottomPad,
                        onBack = { viewModel.closeDetail() },
                        onPlayTrack = { track, list -> viewModel.playTrack(track, list) },
                        onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                        onToggleLike = { viewModel.toggleLike(it) },
                        onAddToQueue = { viewModel.playbackController.addToQueue(it) },
                        onAddToPlaylist = { viewModel.openAddToPlaylist(it) },
                        onPlayNext = { viewModel.playbackController.playNext(it) },
                        pinnedTrackIds = pinnedTrackIds,
                        onToggleOffline = { viewModel.toggleOfflinePin(it) }
                    )
                    showRecentlyPlayed -> RecentlyPlayedScreen(
                        recentTracks = recentTracks,
                        playbackState = playbackState,
                        viewMode = viewMode,
                        bottomPadding = bottomPad,
                        onToggleViewMode = { viewModel.toggleViewMode() },
                        onBack = { viewModel.setRecentlyPlayedVisible(false) },
                        onPlayTrack = { track, list -> viewModel.playTrack(track, list) },
                        onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                        onPlayNext = { viewModel.playbackController.playNext(it) },
                        onAddToPlaylist = { viewModel.openAddToPlaylist(it) },
                        onAddToQueue = { viewModel.playbackController.addToQueue(it) },
                        pinnedTrackIds = pinnedTrackIds,
                        onToggleOffline = { viewModel.toggleOfflinePin(it) }
                    )
                    else -> HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (pagerTabs[page]) {
                            NavTab.HOME -> HomeScreen(
                                shelves = homeShelves,
                                recentTracks = recentTracks,
                                playbackState = playbackState,
                                viewMode = viewMode,
                                isLoading = homeLoading,
                                isSyncing = isSyncingHome,
                                showStarterFallback = showStarterFallback,
                                displayName = greetingName,
                                bottomPadding = bottomPad,
                                trendingLanguage = trendingLanguage,
                                trendingTracks = trendingTracks,
                                trendingLoading = trendingLoading,
                                onSelectTrendingLanguage = { viewModel.selectTrendingLanguage(it) },
                                onToggleViewMode = { viewModel.toggleViewMode() },
                                onRefresh = { viewModel.loadHome(forceRefresh = true) },
                                onOpenSearch = {
                                    viewModel.selectTab(NavTab.SEARCH)
                                    scope.launch { pagerState.animateScrollToPage(1) }
                                },
                                onOpenDiscoverMoods = { genre ->
                                    viewModel.openDiscoverMoods(genre)
                                    scope.launch { pagerState.animateScrollToPage(1) }
                                },
                                onOpenRecentlyPlayed = { viewModel.setRecentlyPlayedVisible(true) },
                                onOpenSettings = { viewModel.setSettingsVisible(true) },
                                onSearchTag = { tag ->
                                    viewModel.searchByTag(tag, asGenre = false)
                                    scope.launch { pagerState.animateScrollToPage(1) }
                                },
                                onOpenGenre = { genre ->
                                    viewModel.openDiscoverMoods(genre)
                                    scope.launch { pagerState.animateScrollToPage(1) }
                                },
                                onCardClick = { viewModel.openCard(it) },
                                onPlayTrack = { track, list -> viewModel.playTrack(track, list) },
                                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                onAddToPlaylist = { viewModel.openAddToPlaylist(it) },
                                onAddToQueue = { viewModel.playbackController.addToQueue(it) },
                                onPlayNext = { viewModel.playbackController.playNext(it) },
                                pinnedTrackIds = pinnedTrackIds,
                                onToggleOffline = { viewModel.toggleOfflinePin(it) },
                                availableUpdate = visibleBannerUpdate,
                                onOpenUpdateDetails = {
                                    visibleBannerUpdate?.let { viewModel.openUpdateDialog(it) }
                                },
                                onDismissUpdateBanner = { viewModel.dismissUpdateBanner() }
                            )
                            NavTab.SEARCH -> SearchScreen(
                                query = searchQuery,
                                results = searchResults,
                                recentSearches = recentSearches,
                                suggestions = searchSuggestions,
                                isSearching = isSearching,
                                errorMessage = searchError,
                                playbackState = playbackState,
                                likedIds = likedIds,
                                bottomPadding = bottomPad,
                                discoverFocusSignal = discoverFocusSignal,
                                selectedGenre = selectedGenre,
                                onSelectGenre = { viewModel.selectGenre(it) },
                                onSearchTabSelected = { viewModel.ensureSearchTabPopulated(it) },
                                onQueryChange = { viewModel.onSearchQueryChange(it) },
                                onSubmitSearch = { viewModel.submitSearch(it, saveToHistory = true) },
                                onDeleteRecentSearch = { viewModel.deleteRecentSearch(it) },
                                onPlayTrack = { track, list ->
                                    viewModel.recordActiveSearchIfNeeded()
                                    viewModel.playTrack(track, list)
                                },
                                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                onToggleLike = { viewModel.toggleLike(it) },
                                onAddToQueue = { viewModel.playbackController.addToQueue(it) },
                                onAddToPlaylist = { viewModel.openAddToPlaylist(it) },
                                onPlayNext = { viewModel.playbackController.playNext(it) },
                                pinnedTrackIds = pinnedTrackIds,
                                onToggleOffline = { viewModel.toggleOfflinePin(it) },
                                onCardClick = {
                                    viewModel.recordActiveSearchIfNeeded()
                                    viewModel.openCard(it)
                                },
                                nativeOnly = nativeOnlyFilter,
                                onToggleNativeOnly = { viewModel.toggleNativeOnlyFilter() },
                                onSetNativeOnly = { viewModel.setNativeOnlyFilter(it) }
                            )
                            NavTab.LIBRARY, NavTab.SETTINGS -> LibraryScreen(
                                likedTracks = likedTracks,
                                recentTracks = recentTracks,
                                playlists = userPlaylists,
                                playbackState = playbackState,
                                likedIds = likedIds,
                                viewMode = viewMode,
                                bottomPadding = bottomPad,
                                onToggleViewMode = { viewModel.toggleViewMode() },
                                onOpenRecentlyPlayed = { viewModel.setRecentlyPlayedVisible(true) },
                                onPlayTrack = { track, list -> viewModel.playTrack(track, list) },
                                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                onToggleLike = { viewModel.toggleLike(it) },
                                onAddToQueue = { viewModel.playbackController.addToQueue(it) },
                                onAddToPlaylist = { viewModel.openAddToPlaylist(it) },
                                onPlayNext = { viewModel.playbackController.playNext(it) },
                                pinnedTrackIds = pinnedTrackIds,
                                onToggleOffline = { viewModel.toggleOfflinePin(it) },
                                onCreatePlaylist = { name, desc -> viewModel.createPlaylist(name, desc) },
                                onRenamePlaylist = { id, name, desc -> viewModel.renamePlaylist(id, name, desc) },
                                onDeletePlaylist = { id -> viewModel.deletePlaylist(id) },
                                onRemoveFromPlaylist = { plId, trId -> viewModel.removeTrackFromPlaylist(plId, trId) },
                                onSearchTag = { tag ->
                                    viewModel.searchByTag(tag, asGenre = false)
                                    scope.launch { pagerState.animateScrollToPage(1) }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Full-screen Settings sheet
        AnimatedVisibility(
            visible = showSettings,
            enter = slideInVertically { it } + fadeIn(tween(240)),
            exit = slideOutVertically { it } + fadeOut(tween(200))
        ) {
            SettingsSheet(
                session = session,
                profile = localProfile,
                stats = listeningStats,
                activeTheme = activeTheme,
                audioCacheSizeMb = audioCacheSizeMb,
                audioCacheCapMb = audioCacheCapMb,
                audioCacheSizeLabel = audioCacheSizeLabel,
                updateState = updateState,
                onUpdateProfile = { name, genres -> viewModel.updateLocalProfile(name, genres) },
                onExportBackup = { exportBackupLauncher.launch("naada_backup.json") },
                onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "text/*")) },
                onSelectCacheCapMb = { viewModel.setAudioCacheCapMb(it) },
                onSelectTheme = { viewModel.setTheme(it) },
                onClearCache = { viewModel.clearLocalCache() },
                onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                onOpenUpdateRelease = { release -> viewModel.openUpdateDialog(release) },
                onSignOut = { viewModel.signOutOrOpenLogin() },
                onBack = { viewModel.setSettingsVisible(false) }
            )
        }

        // Full-screen Now Playing sheet with dynamic album-art tinting
        AnimatedVisibility(
            visible = showNowPlaying && hasMiniPlayer,
            enter = slideInVertically { it } + fadeIn(tween(260)),
            exit = slideOutVertically { it } + fadeOut(tween(220))
        ) {
            val currentTrack = playbackState.currentTrack
            NowPlayingSheet(
                playbackState = playbackState,
                isLiked = currentTrack != null && currentTrack.id in likedIds,
                isPinnedOffline = currentTrack != null && currentTrack.id in pinnedTrackIds,
                onDismiss = { viewModel.setNowPlayingVisible(false) },
                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                onSkipNext = { viewModel.playbackController.skipNext() },
                onSkipPrevious = { viewModel.playbackController.skipPrevious() },
                onSeek = { viewModel.playbackController.seekTo(it) },
                onToggleShuffle = { viewModel.playbackController.toggleShuffle() },
                onCycleRepeat = { viewModel.playbackController.cycleRepeatMode() },
                onToggleLike = { viewModel.toggleLike(it) },
                onAddToQueue = { viewModel.playbackController.addToQueue(it) },
                onAddToPlaylist = { viewModel.openAddToPlaylist(it) },
                onToggleOffline = { viewModel.toggleOfflinePin(it) },
                onSelectQueueTrack = { viewModel.playTrack(it, playbackState.queue) },
                onRemoveFromQueue = { viewModel.playbackController.removeFromQueue(it) },
                onMoveQueueItem = { from, to -> viewModel.playbackController.moveQueueItem(from, to) },
                onSetSleepTimer = { option -> viewModel.playbackController.setSleepTimer(option) },
                onOpenEqualizer = { openSystemEqualizer() },
                onTryAlternateSource = { viewModel.playbackController.tryAlternateAudioSource() },
                onRetryLyrics = { viewModel.playbackController.retryLyrics() },
                onManualSearchLyrics = { title, artist ->
                    viewModel.playbackController.searchLyricsManually(title, artist)
                }
            )
        }

        // Global Add-to-Playlist bottom sheet (works over Home, Search, Library, Detail, and Now Playing)
        playlistTargetTrack?.let { target ->
            AddToPlaylistBottomSheet(
                track = target,
                playlists = userPlaylists,
                onDismiss = { viewModel.dismissAddToPlaylist() },
                onSelectPlaylist = { playlist -> viewModel.addTrackToPlaylist(playlist, target) },
                onCreateNewPlaylist = { name, desc ->
                    viewModel.createPlaylist(name, desc, addTrackAfter = target)
                }
            )
        }

        // GitHub Releases Update Dialog
        showUpdateDialog?.let { release ->
            UpdateReleaseDialog(
                release = release,
                onDownload = {
                    viewModel.dismissUpdateDialog()
                    openUrlInBrowser(release.downloadUrl)
                },
                onDismiss = { viewModel.dismissUpdateDialog() }
            )
        }

        // First-launch local onboarding (no forced cloud login)
        AnimatedVisibility(
            visible = showOnboarding && !showSplash,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(220))
        ) {
            OnboardingScreen(
                onComplete = { name, genres -> viewModel.completeOnboarding(name, genres) },
                onSkip = { viewModel.skipOnboarding() }
            )
        }

        // Optional cloud login screen (opened from Settings)
        AnimatedVisibility(
            visible = showLogin && !showSplash,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(220))
        ) {
            LoginScreen(
                isLoading = loginLoading,
                errorMessage = loginError,
                onLogin = { user, pass -> viewModel.login(user, pass) },
                onContinueAsGuest = { viewModel.dismissLogin() }
            )
        }

        // Naada Splash screen with damru emblem & creator attribution
        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(420))
        ) {
            NaadaSplashScreen(isWakingServer = isWakingServer)
        }
    }
}
