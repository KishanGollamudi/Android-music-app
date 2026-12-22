package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActiveEngine
import com.example.data.model.NavTab
import com.example.data.model.PlaybackUiEvent
import com.example.ui.NaadaViewModel
import com.example.ui.components.FloatingBottomNavBar
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.DetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.NaadaSplashScreen
import com.example.ui.screens.NowPlayingSheet
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsSheet
import com.example.ui.theme.MehfilCanvasDark
import com.example.ui.theme.MehfilTheme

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
    val snackbarHostState = remember { SnackbarHostState() }

    val showSplash by viewModel.showSplash.collectAsStateWithLifecycle()
    val isWakingServer by viewModel.isWakingServer.collectAsStateWithLifecycle()
    val showLogin by viewModel.showLogin.collectAsStateWithLifecycle()
    val loginLoading by viewModel.loginLoading.collectAsStateWithLifecycle()
    val loginError by viewModel.loginError.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val activeTheme by viewModel.activeTheme.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val homeShelves by viewModel.homeShelves.collectAsStateWithLifecycle()
    val homeLoading by viewModel.homeLoading.collectAsStateWithLifecycle()
    val isSyncingHome by viewModel.isSyncingHome.collectAsStateWithLifecycle()
    val showStarterFallback by viewModel.showStarterFallback.collectAsStateWithLifecycle()
    val recentTracks by viewModel.recentTracks.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val likedTracks by viewModel.likedTracks.collectAsStateWithLifecycle()
    val likedIds by viewModel.likedIds.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val searchError by viewModel.searchError.collectAsStateWithLifecycle()
    val detailCollection by viewModel.detailCollection.collectAsStateWithLifecycle()
    val detailLoading by viewModel.detailLoading.collectAsStateWithLifecycle()
    val detailError by viewModel.detailError.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val showNowPlaying by viewModel.showNowPlaying.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettings.collectAsStateWithLifecycle()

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

    // Listen for hybrid playback UI events — especially YouTube error 101/150/152/153 embed restrictions!
    LaunchedEffect(Unit) {
        viewModel.playbackEvents.collect { event ->
            when (event) {
                is PlaybackUiEvent.EmbedBlocked -> {
                    val result = snackbarHostState.showSnackbar(
                        message = "\"${event.trackTitle}\" blocks embedded playback (Error ${event.errorCode}).",
                        actionLabel = "Open on YouTube",
                        withDismissAction = true,
                        duration = SnackbarDuration.Long
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        openYouTubeWatch(context, event.videoId)
                    }
                }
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

    val youTubeEngine = viewModel.playbackController.youTubeEngine
    val hasMiniPlayer = playbackState.currentTrack != null
    val hasDetailOverlay = detailCollection != null || detailLoading || !detailError.isNullOrBlank()
    var shouldMountYouTube by remember { mutableStateOf(false) }

    LaunchedEffect(playbackState.activeEngine, playbackState.activeYouTubeVideoId) {
        if (playbackState.activeEngine == ActiveEngine.YOUTUBE ||
            !playbackState.activeYouTubeVideoId.isNullOrBlank()
        ) {
            shouldMountYouTube = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MehfilCanvasDark)
    ) {
        // Lazily mounted off-screen audio-only YouTube player (1.dp / alpha 0.01f, never View.GONE).
        if (shouldMountYouTube) {
            AndroidView(
                modifier = Modifier
                    .size(1.dp)
                    .alpha(0.01f)
                    .align(Alignment.BottomEnd),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(1, 1)
                        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                        youTubeEngine.attachWebView(this)
                    }
                },
                onRelease = { view ->
                    youTubeEngine.detachWebView(view)
                }
            )
        }

        Scaffold(
            containerColor = MehfilCanvasDark,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (hasMiniPlayer && !showNowPlaying) 8.dp else 0.dp)
                )
            },
            bottomBar = {
                if (!showLogin && !showSplash) {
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
                            activeTab = activeTab,
                            isPlaying = playbackState.isPlaying,
                            onSelectTab = { tab ->
                                if (tab == NavTab.SETTINGS) {
                                    viewModel.setSettingsVisible(true)
                                } else {
                                    viewModel.selectTab(tab)
                                }
                            },
                            onCenterClick = {
                                if (hasMiniPlayer) {
                                    viewModel.setNowPlayingVisible(true)
                                } else {
                                    viewModel.searchByTag("Trending Hits")
                                }
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                if (hasDetailOverlay) {
                    DetailScreen(
                        collection = detailCollection,
                        isLoading = detailLoading,
                        errorMessage = detailError,
                        playbackState = playbackState,
                        likedIds = likedIds,
                        bottomPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding()),
                        onBack = { viewModel.closeDetail() },
                        onPlayTrack = { track, list -> viewModel.playTrack(track, list) },
                        onToggleLike = { viewModel.toggleLike(it) },
                        onAddToQueue = { viewModel.playbackController.addToQueue(it) }
                    )
                } else {
                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                        label = "tabTransition"
                    ) { tab ->
                        val bottomPad = PaddingValues(bottom = innerPadding.calculateBottomPadding())
                        when (tab) {
                            NavTab.HOME -> HomeScreen(
                                shelves = homeShelves,
                                recentTracks = recentTracks,
                                playbackState = playbackState,
                                isLoading = homeLoading,
                                isSyncing = isSyncingHome,
                                showStarterFallback = showStarterFallback,
                                displayName = session.displayName,
                                bottomPadding = bottomPad,
                                onRefresh = { viewModel.loadHome(forceRefresh = true) },
                                onOpenSearch = { viewModel.selectTab(NavTab.SEARCH) },
                                onOpenSettings = { viewModel.setSettingsVisible(true) },
                                onSearchTag = { tag -> viewModel.searchByTag(tag) },
                                onCardClick = { viewModel.openCard(it) },
                                onPlayTrack = { track, list -> viewModel.playTrack(track, list) },
                                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() }
                            )
                            NavTab.SEARCH -> SearchScreen(
                                query = searchQuery,
                                results = searchResults,
                                recentSearches = recentSearches,
                                isSearching = isSearching,
                                errorMessage = searchError,
                                playbackState = playbackState,
                                likedIds = likedIds,
                                bottomPadding = bottomPad,
                                onQueryChange = { viewModel.onSearchQueryChange(it) },
                                onSubmitSearch = { viewModel.submitSearch(it) },
                                onDeleteRecentSearch = { viewModel.deleteRecentSearch(it) },
                                onPlayTrack = { track, list -> viewModel.playTrack(track, list) },
                                onToggleLike = { viewModel.toggleLike(it) },
                                onAddToQueue = { viewModel.playbackController.addToQueue(it) },
                                onCardClick = { viewModel.openCard(it) }
                            )
                            NavTab.LIBRARY -> LibraryScreen(
                                likedTracks = likedTracks,
                                recentTracks = recentTracks,
                                playbackState = playbackState,
                                likedIds = likedIds,
                                bottomPadding = bottomPad,
                                onPlayTrack = { track, list -> viewModel.playTrack(track, list) },
                                onToggleLike = { viewModel.toggleLike(it) },
                                onAddToQueue = { viewModel.playbackController.addToQueue(it) },
                                onSearchTag = { tag -> viewModel.searchByTag(tag) }
                            )
                            NavTab.SETTINGS -> HomeScreen(
                                shelves = homeShelves,
                                recentTracks = recentTracks,
                                playbackState = playbackState,
                                isLoading = homeLoading,
                                isSyncing = isSyncingHome,
                                showStarterFallback = showStarterFallback,
                                displayName = session.displayName,
                                bottomPadding = bottomPad,
                                onRefresh = { viewModel.loadHome(forceRefresh = true) },
                                onOpenSearch = { viewModel.selectTab(NavTab.SEARCH) },
                                onOpenSettings = { viewModel.setSettingsVisible(true) },
                                onSearchTag = { tag -> viewModel.searchByTag(tag) },
                                onCardClick = { viewModel.openCard(it) },
                                onPlayTrack = { track, list -> viewModel.playTrack(track, list) },
                                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() }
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
                activeTheme = activeTheme,
                onSelectTheme = { viewModel.setTheme(it) },
                onClearCache = { viewModel.clearLocalCache() },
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
                onDismiss = { viewModel.setNowPlayingVisible(false) },
                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                onSkipNext = { viewModel.playbackController.skipNext() },
                onSkipPrevious = { viewModel.playbackController.skipPrevious() },
                onSeek = { viewModel.playbackController.seekTo(it) },
                onToggleShuffle = { viewModel.playbackController.toggleShuffle() },
                onCycleRepeat = { viewModel.playbackController.cycleRepeatMode() },
                onToggleLike = { viewModel.toggleLike(it) },
                onAddToQueue = { viewModel.playbackController.addToQueue(it) },
                onSelectQueueTrack = { viewModel.playTrack(it, playbackState.queue) },
                onRemoveFromQueue = { viewModel.playbackController.removeFromQueue(it) },
                onOpenOnYouTube = { videoId -> openYouTubeWatch(context, videoId) }
            )
        }

        // Login screen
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

private fun openYouTubeWatch(context: android.content.Context, videoId: String) {
    runCatching {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/watch?v=${Uri.encode(videoId)}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
