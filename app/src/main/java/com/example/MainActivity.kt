package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.model.DetailType
import com.example.data.model.Track
import com.example.data.model.UserSession
import com.example.ui.AuthUiState
import com.example.ui.MainViewModel
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.FloatingPillBottomNav
import com.example.ui.components.MehfilTab
import com.example.ui.components.MiniPlayerDock
import com.example.ui.screens.DetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MoodsRadioScreen
import com.example.ui.screens.NowPlayingSheet
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsSheet
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilCanvasDark
import com.example.ui.theme.MehfilTheme

private const val ROUTE_DETAIL = "detail/{type}/{id}"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            MehfilRootApp()
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MehfilRootApp(viewModel: MainViewModel = viewModel()) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val songPalette by viewModel.songPalette.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    MehfilTheme(songPalette = songPalette) {
        Box(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        when (val state = authState) {
            is AuthUiState.Checking -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MehfilCanvasDark),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = LocalSongPalette.current.accent,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            is AuthUiState.Unauthenticated -> {
                LoginScreen(
                    authState = state,
                    defaultServerUrl = settings.serverBaseUrl,
                    onLogin = viewModel::login
                )
            }

            is AuthUiState.Authenticated -> {
                RequestMediaNotificationPermissionOnce()
                MehfilAuthenticatedShell(
                    session = state.session,
                    viewModel = viewModel
                )
            }
        }
        }
    }
}

@Composable
private fun RequestMediaNotificationPermissionOnce() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun MehfilAuthenticatedShell(
    session: UserSession,
    viewModel: MainViewModel
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val selectedHomeMood by viewModel.selectedHomeMood.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val selectedRadioTag by viewModel.selectedRadioTag.collectAsStateWithLifecycle()
    val liveRadioState by viewModel.liveRadioState.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()

    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val likedSongIds by viewModel.likedSongIds.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val savedAlbums by viewModel.savedAlbums.collectAsStateWithLifecycle()
    val savedArtists by viewModel.savedArtists.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var showNowPlaying by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var trackForPlaylistSheet by remember { mutableStateOf<Track?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackMessage.collect { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val songPalette = LocalSongPalette.current
    val hasMiniPlayer = playbackState.currentTrack != null
    val bottomContentPadding = if (hasMiniPlayer) 186.dp else 110.dp

    val selectedTab = when (currentRoute) {
        MehfilTab.SEARCH.route -> MehfilTab.SEARCH
        MehfilTab.MOODS.route -> MehfilTab.MOODS
        MehfilTab.LIBRARY.route -> MehfilTab.LIBRARY
        else -> MehfilTab.HOME
    }

    val openDetail: (String, DetailType) -> Unit = { id, type ->
        val encodedId = Uri.encode(id)
        navController.navigate("detail/${type.name}/$encodedId")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MehfilCanvasDark)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        songPalette.ambientTop.copy(alpha = 0.85f),
                        songPalette.ambientMid.copy(alpha = 0.90f),
                        songPalette.ambientBottom
                    )
                )
            )
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        songPalette.accent.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(180f, 140f),
                    radius = 950f
                )
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (hasMiniPlayer) 168.dp else 94.dp)
                )
            }
        ) { _ ->
            NavHost(
                navController = navController,
                startDestination = MehfilTab.HOME.route,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(MehfilTab.HOME.route) {
                    HomeScreen(
                        session = session,
                        homeState = homeState,
                        selectedMood = selectedHomeMood,
                        currentTrackId = playbackState.currentTrack?.id,
                        likedSongIds = likedSongIds,
                        bottomContentPadding = bottomContentPadding,
                        onSelectMood = viewModel::selectHomeMood,
                        onRefresh = viewModel::loadHome,
                        onPlayTrack = { track, queue ->
                            val idx = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                            viewModel.playerController.playQueue(queue, idx)
                        },
                        onToggleLike = viewModel::toggleLike,
                        onAddToPlaylist = { trackForPlaylistSheet = it },
                        onOpenDetail = openDetail,
                        onOpenSettings = { showSettings = true },
                        onLogout = viewModel::logout
                    )
                }

                composable(MehfilTab.SEARCH.route) {
                    SearchScreen(
                        query = searchQuery,
                        searchState = searchState,
                        currentTrackId = playbackState.currentTrack?.id,
                        likedSongIds = likedSongIds,
                        bottomContentPadding = bottomContentPadding,
                        onQueryChange = viewModel::updateSearchQuery,
                        onSubmitSearch = viewModel::submitSearchNow,
                        onPlayTrack = { track, queue ->
                            val idx = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                            viewModel.playerController.playQueue(queue, idx)
                        },
                        onToggleLike = viewModel::toggleLike,
                        onAddToPlaylist = { trackForPlaylistSheet = it },
                        onOpenDetail = openDetail
                    )
                }

                composable(MehfilTab.MOODS.route) {
                    MoodsRadioScreen(
                        selectedTag = selectedRadioTag,
                        liveRadioState = liveRadioState,
                        currentTrackId = playbackState.currentTrack?.id,
                        bottomContentPadding = bottomContentPadding,
                        onLaunchMoodRadio = viewModel::launchMoodRadio,
                        onSelectRadioTag = viewModel::loadLiveRadio,
                        onPlayStation = { station, stations ->
                            val idx = stations.indexOfFirst { it.id == station.id }.coerceAtLeast(0)
                            viewModel.playerController.playQueue(
                                tracks = stations,
                                startIndex = idx,
                                radioSourceTitle = "Live Radio"
                            )
                        }
                    )
                }

                composable(MehfilTab.LIBRARY.route) {
                    LibraryScreen(
                        likedSongs = likedSongs,
                        likedSongIds = likedSongIds,
                        playlists = playlists,
                        savedAlbums = savedAlbums,
                        savedArtists = savedArtists,
                        currentTrackId = playbackState.currentTrack?.id,
                        bottomContentPadding = bottomContentPadding,
                        onPlayQueue = { tracks, idx, shuffle ->
                            viewModel.playerController.playQueue(tracks, idx, shuffle)
                        },
                        onToggleLike = viewModel::toggleLike,
                        onAddToPlaylist = { trackForPlaylistSheet = it },
                        onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                        onDeletePlaylist = viewModel::deletePlaylist,
                        onOpenDetail = openDetail
                    )
                }

                composable(
                    route = ROUTE_DETAIL,
                    arguments = listOf(
                        navArgument("type") { type = NavType.StringType },
                        navArgument("id") { type = NavType.StringType }
                    )
                ) { backStack ->
                    val typeName = backStack.arguments?.getString("type") ?: DetailType.ALBUM.name
                    val rawId = backStack.arguments?.getString("id") ?: ""
                    val id = Uri.decode(rawId)
                    val detailType = runCatching { DetailType.valueOf(typeName) }
                        .getOrDefault(DetailType.ALBUM)

                    LaunchedEffect(id, detailType) {
                        viewModel.loadDetail(id, detailType)
                    }

                    val isAlbumSaved by viewModel.observeIsAlbumSaved(id)
                        .collectAsStateWithLifecycle(initialValue = false)
                    val isArtistSaved by viewModel.observeIsArtistSaved(id)
                        .collectAsStateWithLifecycle(initialValue = false)
                    val isSaved = when (detailType) {
                        DetailType.ALBUM -> isAlbumSaved
                        DetailType.ARTIST -> isArtistSaved
                        DetailType.PLAYLIST -> false
                    }

                    DetailScreen(
                        detailState = detailState,
                        detailType = detailType,
                        isSaved = isSaved,
                        currentTrackId = playbackState.currentTrack?.id,
                        likedSongIds = likedSongIds,
                        bottomContentPadding = bottomContentPadding,
                        onBack = { navController.popBackStack() },
                        onRetry = { viewModel.loadDetail(id, detailType) },
                        onToggleSave = { detail ->
                            when (detail.type) {
                                DetailType.ALBUM -> viewModel.toggleSaveAlbum(
                                    com.example.data.model.AlbumSummary(
                                        id = detail.id,
                                        title = detail.title,
                                        subtitle = detail.subtitle,
                                        artworkUrl = detail.artworkUrl
                                    ),
                                    isAlbumSaved
                                )
                                DetailType.ARTIST -> viewModel.toggleSaveArtist(
                                    com.example.data.model.ArtistSummary(
                                        id = detail.id,
                                        name = detail.title,
                                        subtitle = detail.subtitle,
                                        artworkUrl = detail.artworkUrl
                                    ),
                                    isArtistSaved
                                )
                                DetailType.PLAYLIST -> Unit
                            }
                        },
                        onPlayQueue = { tracks, idx, shuffle ->
                            viewModel.playerController.playQueue(tracks, idx, shuffle)
                        },
                        onToggleLike = viewModel::toggleLike,
                        onAddToPlaylist = { trackForPlaylistSheet = it },
                        onOpenAlbum = { album -> openDetail(album.id, album.type) }
                    )
                }
            }
        }

        // Persistent Mini-Player Dock + Floating Pill Bottom Nav
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            val activeTrack = playbackState.currentTrack
            AnimatedVisibility(
                visible = activeTrack != null && !showNowPlaying,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                if (activeTrack != null) {
                    val progress = if (playbackState.durationMs > 0L) {
                        playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()
                    } else 0f
                    MiniPlayerDock(
                        track = activeTrack,
                        isPlaying = playbackState.isPlaying,
                        isBuffering = playbackState.isBuffering,
                        isLiked = activeTrack.id in likedSongIds,
                        progressFraction = progress,
                        onTogglePlay = viewModel.playerController::togglePlayPause,
                        onToggleLike = { viewModel.toggleLike(activeTrack) },
                        onExpand = { showNowPlaying = true },
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }

            FloatingPillBottomNav(
                selectedTab = selectedTab,
                onTabSelected = { tab ->
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }

        // Full-Screen Now Playing Sheet
        AnimatedVisibility(
            visible = showNowPlaying && playbackState.currentTrack != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            NowPlayingSheet(
                playbackState = playbackState,
                lyricsState = lyricsState,
                likedSongIds = likedSongIds,
                onCollapse = { showNowPlaying = false },
                onTogglePlay = viewModel.playerController::togglePlayPause,
                onSeek = viewModel.playerController::seekTo,
                onSkipNext = viewModel.playerController::skipNext,
                onSkipPrev = viewModel.playerController::skipPrevious,
                onToggleShuffle = viewModel.playerController::toggleShuffle,
                onCycleRepeat = viewModel.playerController::cycleRepeat,
                onToggleLike = viewModel::toggleLike,
                onAddToPlaylist = { trackForPlaylistSheet = it },
                onPlayQueueIndex = viewModel.playerController::playQueueIndex,
                onStartSongRadio = viewModel::startSongRadio,
                onRetryLyrics = viewModel::loadLyricsForTrack
            )
        }

        // Playlist Picker Modal
        trackForPlaylistSheet?.let { track ->
            AddToPlaylistSheet(
                track = track,
                playlists = playlists,
                onDismiss = { trackForPlaylistSheet = null },
                onSelectPlaylist = { playlistId ->
                    viewModel.addTrackToPlaylist(playlistId, track)
                    trackForPlaylistSheet = null
                },
                onCreatePlaylist = { name ->
                    viewModel.createPlaylist(name, trackToAdd = track)
                    trackForPlaylistSheet = null
                }
            )
        }

        // Settings Modal
        if (showSettings) {
            SettingsSheet(
                session = session,
                settings = settings,
                onDismiss = { showSettings = false },
                onSelectAccentPreset = viewModel::updateAccentPreset,
                onSaveSettings = viewModel::updateSettings,
                onLogout = viewModel::logout
            )
        }
    }
}
