package com.example.player

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.data.model.ActiveEngine
import com.example.data.model.PlaybackState
import com.example.data.model.PlaybackUiEvent
import com.example.data.model.RepeatMode
import com.example.data.model.SleepTimerOption
import com.example.data.model.StreamResolution
import com.example.data.model.Track
import com.example.data.repository.NaadaRepository
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Single source of truth for playback inside Media3 ExoPlayer.
 *
 * Priority 1 (Native / JioSaavn): Plays direct HTTP 302 audio URLs immediately.
 * Priority 2 (International / non-native fallback): Resolves an audio-only stream URL on-device
 * via [OnDeviceStreamResolver] (NewPipeExtractor) and hands it straight to ExoPlayer — no
 * YouTube WebView embed path is triggered during playback.
 */
class NaadaPlaybackController(
    private val context: Context,
    private val repository: NaadaRepository,
    private val streamResolver: OnDeviceStreamResolver,
    private val audioCacheManager: AudioCacheManager
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<PlaybackUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<PlaybackUiEvent> = _events.asSharedFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var resolveJob: Job? = null
    private var lyricsJob: Job? = null
    private var progressJob: Job? = null
    private var prefetchJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var pendingStatsMs: Long = 0L

    private data class CachedDirectUrl(val url: String, val cachedAtMs: Long)

    private val prefetchedNativeStreams = ConcurrentHashMap<String, CachedDirectUrl>()
    private var activeStreamSource: String = SOURCE_NONE
    private var activeVideoId: String? = null
    private var lastKnownPositionMs: Long = 0L
    private val refreshedOnErrorIds = mutableSetOf<String>()

    @Volatile
    private var youtubeBotBlockedUntilMs: Long = 0L

    private fun isYoutubeBotBlockCooldownActive(): Boolean =
        System.currentTimeMillis() < youtubeBotBlockedUntilMs

    private fun markYoutubeBotBlocked() {
        youtubeBotBlockedUntilMs = System.currentTimeMillis() + BOT_BLOCK_COOLDOWN_MS
    }

    private val exoListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    isBuffering = if (isPlaying) false else it.isBuffering,
                    isReconnecting = if (isPlaying) false else it.isReconnecting
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.update { it.copy(isBuffering = true) }
                Player.STATE_READY -> {
                    val dur = mediaController?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
                    Log.d(
                        TAG,
                        "ExoPlayer STATE_READY source=$activeStreamSource track='${_state.value.currentTrack?.title}' durationMs=$dur"
                    )
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            isReconnecting = false,
                            durationMs = dur,
                            isPlaying = mediaController?.isPlaying == true,
                            errorMessage = null
                        )
                    }
                    scheduleNextTrackPrefetch()
                }
                Player.STATE_ENDED -> {
                    if (_state.value.sleepTimerOption == SleepTimerOption.END_OF_TRACK) {
                        Log.d(TAG, "Sleep timer END_OF_TRACK reached — pausing playback")
                        clearSleepTimer()
                        mediaController?.pause()
                        _state.update { it.copy(isPlaying = false, isBuffering = false, isReconnecting = false) }
                        _events.tryEmit(PlaybackUiEvent.Message("Sleep timer paused playback"))
                    } else {
                        Log.d(TAG, "ExoPlayer STATE_ENDED track='${_state.value.currentTrack?.title}' — advancing queue")
                        skipNext(autoAdvanced = true)
                    }
                }
                Player.STATE_IDLE -> {
                    _state.update { it.copy(isBuffering = false) }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val currentTrack = _state.value.currentTrack
            val resumePosMs = (mediaController?.currentPosition ?: 0L)
                .takeIf { it > 0L }
                ?: lastKnownPositionMs.coerceAtLeast(_state.value.positionMs)
            Log.e(
                TAG,
                "ExoPlayer error source=$activeStreamSource track='${currentTrack?.title}' posMs=$resumePosMs code=${error.errorCodeName} msg=${error.message}",
                error
            )

            val isRecoverableStreamError = currentTrack != null &&
                refreshedOnErrorIds.add(currentTrack.id) &&
                (
                    isHttpExpiredOrStreamError(error) ||
                        activeStreamSource == SOURCE_ON_DEVICE_NEWPIPE ||
                        activeStreamSource == SOURCE_NATIVE_SAAVN
                    )

            if (isRecoverableStreamError && currentTrack != null) {
                val previousSource = activeStreamSource
                val retryVideoId = activeVideoId ?: knownYouTubeVideoId(currentTrack)
                Log.d(
                    TAG,
                    "Mid-playback recovery: source=$previousSource track='${currentTrack.title}' resuming at ${resumePosMs}ms"
                )
                prefetchedNativeStreams.remove(currentTrack.id)
                streamResolver.invalidate(currentTrack.title, currentTrack.artist, retryVideoId)
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = true,
                        isReconnecting = true,
                        errorMessage = null
                    )
                }
                _events.tryEmit(PlaybackUiEvent.Message("Reconnecting stream…"))
                resolveJob?.cancel()
                resolveJob = scope.launch {
                    val startedAtMs = System.currentTimeMillis()
                    if (previousSource == SOURCE_NATIVE_SAAVN && retryVideoId == null) {
                        val freshBackend = repository.resolveStream(currentTrack.id).getOrNull()
                        if (_state.value.currentTrack?.id != currentTrack.id) return@launch
                        if (freshBackend is StreamResolution.DirectAudio) {
                            prefetchedNativeStreams[currentTrack.id] =
                                CachedDirectUrl(freshBackend.url, System.currentTimeMillis())
                            playViaExoPlayer(
                                track = currentTrack,
                                audioUrl = freshBackend.url,
                                sourceTag = SOURCE_NATIVE_SAAVN,
                                videoId = null,
                                startPositionMs = resumePosMs
                            )
                            return@launch
                        }
                    }

                    val refreshed = streamResolver.resolve(
                        title = currentTrack.title,
                        artist = currentTrack.artist,
                        videoId = retryVideoId,
                        targetDurationMs = currentTrack.durationMs,
                        forceRefresh = true
                    )
                    if (_state.value.currentTrack?.id != currentTrack.id) return@launch
                    refreshed.onSuccess { stream ->
                        youtubeBotBlockedUntilMs = 0L
                        Log.d(
                            TAG,
                            "RECOVERED source=$SOURCE_ON_DEVICE_NEWPIPE track='${currentTrack.title}' resumeMs=$resumePosMs elapsedMs=${System.currentTimeMillis() - startedAtMs}"
                        )
                        playViaExoPlayer(
                            track = currentTrack,
                            audioUrl = stream.url,
                            sourceTag = SOURCE_ON_DEVICE_NEWPIPE,
                            videoId = retryVideoId,
                            startPositionMs = resumePosMs
                        )
                    }.onFailure { err ->
                        if (OnDeviceStreamResolver.isBotBlockedError(err)) {
                            markYoutubeBotBlocked()
                        }
                        showPlaybackFailure("Could not resolve audio stream for this track", err)
                    }
                }
                return
            }

            showPlaybackFailure("Could not resolve audio stream for this track", error)
        }
    }

    private fun knownYouTubeVideoId(track: Track): String? {
        val id = track.id.trim()
        if (id.isBlank()) return null
        if (track.source.equals("youtube", ignoreCase = true) && !id.startsWith("deezer__")) {
            return id
        }
        return if (StreamMatchValidator.isYouTubeVideoId(id)) id else null
    }

    private fun isHttpExpiredOrStreamError(error: PlaybackException): Boolean {
        val msg = buildString {
            append(error.message.orEmpty())
            append(' ')
            append(error.cause?.message.orEmpty())
            append(' ')
            append(error.errorCodeName)
        }.lowercase()
        return msg.contains("403") ||
            msg.contains("410") ||
            msg.contains("bad_http_status") ||
            msg.contains("response code") ||
            msg.contains("io_") ||
            msg.contains("source")
    }

    init {
        connectMediaController()
        startProgressLoop()
        restorePlayerPreferences()
    }

    private fun restorePlayerPreferences() {
        scope.launch {
            val vol = repository.volumeFlow.first()
            val shuffle = repository.shuffleFlow.first()
            val repeat = repository.repeatFlow.first()
            _state.update { it.copy(volume = vol, shuffleEnabled = shuffle, repeatMode = repeat) }
            mediaController?.volume = vol
        }
    }

    private fun connectMediaController() {
        val token = SessionToken(context, ComponentName(context, NaadaPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { controller ->
                        mediaController = controller
                        controller.volume = _state.value.volume
                        controller.addListener(exoListener)
                        Log.d(TAG, "MediaController connected to NaadaPlaybackService")
                    }
                    .onFailure { err ->
                        Log.e(TAG, "Failed to connect MediaController: ${err.message}", err)
                    }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private suspend fun awaitMediaController(): MediaController? {
        mediaController?.let { return it }
        connectMediaController()
        repeat(20) {
            delay(100L)
            mediaController?.let { return it }
        }
        return mediaController
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val isPlaying = _state.value.isPlaying
                val interval = if (isPlaying) 200L else 500L
                delay(interval)
                val current = _state.value
                val controller = mediaController
                if (controller != null && current.activeEngine == ActiveEngine.EXOPLAYER) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    if (pos > 0L) lastKnownPositionMs = pos
                    val dur = controller.duration.takeIf { it > 0L } ?: current.durationMs
                    if (pos != current.positionMs || dur != current.durationMs) {
                        _state.update { it.copy(positionMs = pos, durationMs = dur) }
                    }
                    if (isPlaying) {
                        pendingStatsMs += interval
                        if (pendingStatsMs >= 10_000L) {
                            val toFlush = pendingStatsMs
                            pendingStatsMs = 0L
                            runCatching { repository.addListeningDuration(toFlush) }
                        }
                    }
                }
            }
        }
    }

    /**
     * Plays [track] directly inside ExoPlayer with clean cancellation of any in-flight resolution.
     */
    fun playTrack(track: Track, newQueue: List<Track>? = null) {
        // 1. Cancel any in-flight stream resolution or lyrics job.
        resolveJob?.cancel()
        resolveJob = null
        lyricsJob?.cancel()
        lyricsJob = null
        prefetchJob?.cancel()
        prefetchJob = null
        refreshedOnErrorIds.remove(track.id)

        // 2. Stop previous playback cleanly.
        stopExoPlayerInternal()
        activeStreamSource = SOURCE_NONE
        activeVideoId = null
        lastKnownPositionMs = 0L

        val updatedQueue = if (!newQueue.isNullOrEmpty()) newQueue else {
            val existing = _state.value.queue
            if (existing.any { it.id == track.id }) existing else existing + track
        }
        val idx = updatedQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        _state.update {
            it.copy(
                currentTrack = track,
                queue = updatedQueue,
                currentIndex = idx,
                isPlaying = false,
                isBuffering = true,
                isReconnecting = false,
                positionMs = 0L,
                durationMs = track.durationMs,
                activeEngine = ActiveEngine.NONE,
                activeStreamSource = SOURCE_NONE,
                activeYouTubeVideoId = null,
                lyrics = track.lyrics,
                syncedLyrics = emptyList(),
                isInstrumentalLyrics = false,
                isLoadingLyrics = true,
                lyricsError = null,
                errorMessage = null
            )
        }

        Log.d(
            TAG,
            "REQUESTED title='${track.title}' artist='${track.artist}' durationSec=${track.durationMs / 1000L} id='${track.id}' native=${track.isNativeStream}"
        )

        // Record play history and listening stats locally.
        scope.launch {
            runCatching { repository.recordRecentTrack(track) }
            runCatching { repository.recordTrackPlayed() }
        }

        // Fetch time-synced LRCLib lyrics (with backend plain fallback) in parallel without blocking audio.
        loadLyricsForTrack(track, forceRefresh = false)

        // 3. Resolve stream: Offline cache -> Known YouTube videoId -> Prefetched JioSaavn 302 -> /stream -> NewPipeExtractor.
        resolveJob = scope.launch {
            val startedAtMs = System.currentTimeMillis()
            try {
                // If already cached offline in SimpleCache, play immediately with a stable dummy/cached URI.
                if (audioCacheManager.isTrackCached(track.id)) {
                    val cachedRef = prefetchedNativeStreams[track.id]?.url ?: "https://offline.naada.local/${track.id}"
                    Log.d(TAG, "source=OFFLINE_CACHE track='${track.title}' resolveMs=0")
                    playViaExoPlayer(track, cachedRef, SOURCE_OFFLINE_CACHE, null)
                    return@launch
                }

                // If the track already carries a known YouTube videoId, resolve it directly via NewPipeExtractor
                // without running strict NATIVE_SAAVN rejection or requiring a label/channel match.
                val directVideoId = knownYouTubeVideoId(track)
                if (directVideoId != null) {
                    Log.d(TAG, "Direct videoId=$directVideoId detected for '${track.title}' — resolving via NewPipeExtractor")
                    resolveOnDeviceAndPlay(track, videoId = directVideoId, startedAtMs = startedAtMs)
                    return@launch
                }

                // Use prefetched native stream URL immediately if still fresh.
                val cachedNative = prefetchedNativeStreams[track.id]?.takeIf {
                    System.currentTimeMillis() - it.cachedAtMs <= NATIVE_PREFETCH_TTL_MS
                }
                if (cachedNative != null) {
                    Log.d(TAG, "source=$SOURCE_NATIVE_SAAVN (prefetch hit) track='${track.title}' resolveMs=0")
                    playViaExoPlayer(track, cachedNative.url, SOURCE_NATIVE_SAAVN, null)
                    return@launch
                }

                val backendResult = repository.resolveStream(track.id)
                if (_state.value.currentTrack?.id != track.id) return@launch

                val resolution = backendResult.getOrNull()
                when (resolution) {
                    is StreamResolution.DirectAudio -> {
                        val hasMetadata = !resolution.matchedTitle.isNullOrBlank() ||
                            !resolution.matchedArtist.isNullOrBlank() ||
                            (resolution.matchedDurationMs != null && resolution.matchedDurationMs > 0L)

                        val rejectionReason = if (!track.isNativeStream && !hasMetadata) {
                            "international track returned unverified native redirect"
                        } else {
                            StreamMatchValidator.isValidTrackMatch(
                                requestedTitle = track.title,
                                requestedArtist = track.artist,
                                requestedDurationMs = track.durationMs,
                                candidateTitle = resolution.matchedTitle,
                                candidateArtist = resolution.matchedArtist,
                                candidateDurationMs = resolution.matchedDurationMs
                            )
                        }

                        if (rejectionReason != null) {
                            Log.d(
                                TAG,
                                "REJECTED source=$SOURCE_NATIVE_SAAVN title='${track.title}' artist='${track.artist}' durationSec=${track.durationMs / 1000L} reason='$rejectionReason'"
                            )
                            resolveOnDeviceAndPlay(track, videoId = null, startedAtMs = startedAtMs)
                        } else {
                            val elapsed = System.currentTimeMillis() - startedAtMs
                            prefetchedNativeStreams[track.id] = CachedDirectUrl(resolution.url, System.currentTimeMillis())
                            Log.d(
                                TAG,
                                "CHOSEN source=$SOURCE_NATIVE_SAAVN matchedTitle='${resolution.matchedTitle ?: track.title}' matchedArtistOrChannel='${resolution.matchedArtist ?: track.artist}' matchedDurationSec=${(resolution.matchedDurationMs ?: track.durationMs) / 1000L} resolveMs=$elapsed"
                            )
                            playViaExoPlayer(track, resolution.url, SOURCE_NATIVE_SAAVN, null)
                        }
                    }
                    is StreamResolution.YouTube -> {
                        Log.d(
                            TAG,
                            "Backend returned fallback videoId=${resolution.videoId} for '${track.title}' — resolving on-device via NewPipeExtractor"
                        )
                        resolveOnDeviceAndPlay(track, resolution.videoId, startedAtMs)
                    }
                    null -> {
                        Log.w(
                            TAG,
                            "Backend /stream failed for '${track.title}' (${backendResult.exceptionOrNull()?.message}) — trying on-device NewPipeExtractor"
                        )
                        resolveOnDeviceAndPlay(track, videoId = null, startedAtMs = startedAtMs)
                    }
                }
            } catch (ce: CancellationException) {
                Log.d(TAG, "Resolution cancelled for '${track.title}'")
                throw ce
            }
        }
    }

    /**
     * One-tap escape hatch: bypasses NATIVE_SAAVN and the 2-hour cache, forces a fresh
     * OnDeviceStreamResolver search for exact title + artist, and replaces the active ExoPlayer
     * media item at 0:00.
     */
    fun tryAlternateAudioSource() {
        val current = _state.value
        val track = current.currentTrack ?: return

        resolveJob?.cancel()
        prefetchJob?.cancel()
        prefetchedNativeStreams.remove(track.id)
        streamResolver.invalidate(track.title, track.artist, activeVideoId)

        _state.update { it.copy(positionMs = 0L, isBuffering = true, errorMessage = null) }
        _events.tryEmit(PlaybackUiEvent.Message("Finding alternate audio source…"))

        Log.d(
            TAG,
            "ALTERNATE_REQUESTED title='${track.title}' artist='${track.artist}' durationSec=${track.durationMs / 1000L} (bypassing NATIVE_SAAVN + cache, reset to 0:00)"
        )

        resolveJob = scope.launch {
            val startedAtMs = System.currentTimeMillis()
            val result = streamResolver.resolve(
                title = track.title,
                artist = track.artist,
                videoId = null,
                targetDurationMs = track.durationMs,
                forceRefresh = true
            )
            if (_state.value.currentTrack?.id != track.id) return@launch
            val elapsed = System.currentTimeMillis() - startedAtMs
            result.onSuccess { stream ->
                youtubeBotBlockedUntilMs = 0L
                Log.d(
                    TAG,
                    "CHOSEN source=$SOURCE_ON_DEVICE_NEWPIPE mode=ALTERNATE matchedTitle='${stream.videoTitle}' matchedArtistOrChannel='${stream.matchedChannel}' matchedDurationSec=${stream.matchedDurationSec} resolveMs=$elapsed"
                )
                playViaExoPlayer(
                    track = track,
                    audioUrl = stream.url,
                    sourceTag = SOURCE_ON_DEVICE_NEWPIPE,
                    videoId = null,
                    startPositionMs = 0L
                )
                _events.tryEmit(PlaybackUiEvent.Message("Switched to alternate audio"))
            }.onFailure { err ->
                if (OnDeviceStreamResolver.isBotBlockedError(err)) {
                    markYoutubeBotBlocked()
                }
                _state.update { it.copy(isBuffering = false) }
                _events.tryEmit(
                    PlaybackUiEvent.Message(
                        if (OnDeviceStreamResolver.isBotBlockedError(err)) {
                            "YouTube requires sign-in on this network"
                        } else {
                            "No matching official audio found"
                        }
                    )
                )
                Log.w(TAG, "Alternate audio lookup failed for '${track.title}': ${err.message}")
            }
        }
    }

    /**
     * Searches JioSaavn for a strictly validated native match (title, primary artist, cleanliness,
     * and ±10s duration) when YouTube blocks anonymous watch access on the current IP.
     */
    private suspend fun resolveValidatedSaavnFallback(track: Track): String? {
        val primaryArtist = StreamMatchValidator.extractPrimaryArtist(track.artist)
        val query = listOf(track.title.trim(), primaryArtist)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (query.isBlank()) return null

        val searchTracks = runCatching {
            repository.searchSilent(query).getOrNull()?.tracks.orEmpty()
        }.getOrDefault(emptyList())

        val candidates = searchTracks.filter { cand ->
            cand.isNativeStream &&
                cand.id != track.id &&
                StreamMatchValidator.titleMatches(track.title, cand.title) &&
                StreamMatchValidator.validateNativeSaavnMatch(
                    requestedTitle = track.title,
                    requestedArtist = track.artist,
                    requestedDurationMs = track.durationMs,
                    matchedTitle = cand.title,
                    matchedArtist = cand.artist,
                    matchedDurationMs = cand.durationMs
                ) == null
        }.take(3)

        for (candidate in candidates) {
            val res = repository.resolveStream(candidate.id).getOrNull()
            if (res is StreamResolution.DirectAudio) {
                val rejection = StreamMatchValidator.validateNativeSaavnMatch(
                    requestedTitle = track.title,
                    requestedArtist = track.artist,
                    requestedDurationMs = track.durationMs,
                    matchedTitle = res.matchedTitle ?: candidate.title,
                    matchedArtist = res.matchedArtist ?: candidate.artist,
                    matchedDurationMs = res.matchedDurationMs ?: candidate.durationMs
                )
                if (rejection == null) {
                    prefetchedNativeStreams[track.id] = CachedDirectUrl(res.url, System.currentTimeMillis())
                    Log.d(
                        TAG,
                        "CHOSEN source=$SOURCE_NATIVE_SAAVN fallback=VALIDATED_SEARCH matchedTitle='${res.matchedTitle ?: candidate.title}' matchedArtistOrChannel='${res.matchedArtist ?: candidate.artist}' matchedDurationSec=${(res.matchedDurationMs ?: candidate.durationMs) / 1000L}"
                    )
                    return res.url
                }
            }
        }
        return null
    }

    private suspend fun resolveOnDeviceAndPlay(
        track: Track,
        videoId: String?,
        startedAtMs: Long,
        startPositionMs: Long = 0L
    ) {
        // If YouTube recently flagged this IP with a bot check, try a strictly validated
        // JioSaavn native match first for instant playback without hammering YouTube.
        if (isYoutubeBotBlockCooldownActive()) {
            val saavnUrl = resolveValidatedSaavnFallback(track)
            if (_state.value.currentTrack?.id != track.id) return
            if (saavnUrl != null) {
                playViaExoPlayer(track, saavnUrl, SOURCE_NATIVE_SAAVN, null, startPositionMs)
                return
            }
        }

        // Attempt 1 (uses 2h TTL cache when available).
        var result = streamResolver.resolve(
            title = track.title,
            artist = track.artist,
            videoId = videoId,
            targetDurationMs = track.durationMs,
            forceRefresh = false
        )
        if (_state.value.currentTrack?.id != track.id) return

        val firstError = result.exceptionOrNull()
        val botBlocked = OnDeviceStreamResolver.isBotBlockedError(firstError)

        // One retry on transient failure ONLY — never retry when YouTube returned a bot check.
        if (result.isFailure && !botBlocked) {
            Log.w(
                TAG,
                "source=$SOURCE_ON_DEVICE_NEWPIPE attempt=1 failed for '${track.title}' (${firstError?.message}) — retrying once"
            )
            result = streamResolver.resolve(
                title = track.title,
                artist = track.artist,
                videoId = videoId,
                targetDurationMs = track.durationMs,
                forceRefresh = true
            )
            if (_state.value.currentTrack?.id != track.id) return
        }

        val elapsed = System.currentTimeMillis() - startedAtMs
        result.onSuccess { stream ->
            youtubeBotBlockedUntilMs = 0L
            Log.d(
                TAG,
                "CHOSEN source=$SOURCE_ON_DEVICE_NEWPIPE matchedTitle='${stream.videoTitle}' matchedArtistOrChannel='${stream.matchedChannel}' matchedDurationSec=${stream.matchedDurationSec} format=${stream.formatName} bitrate=${stream.bitrateKbps}kbps resolveMs=$elapsed"
            )
            playViaExoPlayer(track, stream.url, SOURCE_ON_DEVICE_NEWPIPE, videoId, startPositionMs)
        }.onFailure { err ->
            val isBlocked = OnDeviceStreamResolver.isBotBlockedError(err)
            if (isBlocked) {
                markYoutubeBotBlocked()
                Log.w(
                    TAG,
                    "source=$SOURCE_ON_DEVICE_NEWPIPE BOT_BLOCKED track='${track.title}' resolveMs=$elapsed — trying validated JioSaavn fallback"
                )
            } else {
                Log.w(
                    TAG,
                    "source=$SOURCE_ON_DEVICE_NEWPIPE failed track='${track.title}' resolveMs=$elapsed err=${err.message} — trying validated JioSaavn fallback"
                )
            }

            val fallbackSaavnUrl = resolveValidatedSaavnFallback(track)
            if (_state.value.currentTrack?.id != track.id) return
            if (fallbackSaavnUrl != null) {
                playViaExoPlayer(track, fallbackSaavnUrl, SOURCE_NATIVE_SAAVN, null, startPositionMs)
                return
            }

            val message = if (isBlocked) {
                "YouTube requires sign-in on this network — no alternate direct stream found"
            } else {
                "Could not resolve audio stream for this track"
            }
            showPlaybackFailure(message, if (isBlocked) null else err)
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun playViaExoPlayer(
        track: Track,
        audioUrl: String,
        sourceTag: String,
        videoId: String?,
        startPositionMs: Long = 0L
    ) {
        val controller = awaitMediaController()
        if (_state.value.currentTrack?.id != track.id) return

        if (controller == null) {
            showPlaybackFailure("Audio service is still connecting. Tap play to retry.", null)
            return
        }

        activeStreamSource = sourceTag
        activeVideoId = videoId

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .apply {
                if (track.artworkUrl.isNotBlank()) {
                    setArtworkUri(track.artworkUrl.toUri())
                }
            }
            .build()

        val item = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(audioUrl)
            .setCustomCacheKey(track.id)
            .setMediaMetadata(metadata)
            .build()

        _state.update {
            it.copy(
                activeEngine = ActiveEngine.EXOPLAYER,
                activeStreamSource = sourceTag,
                activeYouTubeVideoId = null,
                isBuffering = true,
                isReconnecting = false,
                errorMessage = null
            )
        }
        controller.volume = _state.value.volume
        if (startPositionMs > 0L) {
            controller.setMediaItem(item, startPositionMs)
        } else {
            controller.setMediaItem(item)
        }
        controller.prepare()
        controller.playWhenReady = true
        controller.play()
        Log.d(TAG, "ExoPlayer started source=$sourceTag track='${track.title}' startPositionMs=$startPositionMs")
        scheduleNextTrackPrefetch()
    }

    private var searchPrefetchJob: Job? = null

    /**
     * Lightweight background prefetch for the top [limit] search results on Dispatchers.IO so
     * tapping a song starts faster. Respects the 2-hour resolver cache and native prefetch TTL.
     */
    fun prefetchTopSearchResults(tracks: List<Track>, limit: Int = 3) {
        val candidates = tracks.take(limit)
        if (candidates.isEmpty()) return
        searchPrefetchJob?.cancel()
        searchPrefetchJob = scope.launch(Dispatchers.IO) {
            for (track in candidates) {
                if (!isActive) return@launch
                if (track.isNativeStream) {
                    val existing = prefetchedNativeStreams[track.id]
                    if (existing != null && System.currentTimeMillis() - existing.cachedAtMs <= NATIVE_PREFETCH_TTL_MS) {
                        continue
                    }
                    runCatching {
                        val res = repository.resolveStream(track.id).getOrNull()
                        if (res is StreamResolution.DirectAudio && res.url.isNotBlank()) {
                            prefetchedNativeStreams[track.id] = CachedDirectUrl(res.url, System.currentTimeMillis())
                        }
                    }
                    continue
                }
                if (isYoutubeBotBlockCooldownActive()) return@launch
                val ytId = track.id.takeIf { StreamMatchValidator.isYouTubeVideoId(it) }
                if (streamResolver.isCached(track.title, track.artist, ytId)) continue
                runCatching {
                    val res = streamResolver.resolve(
                        title = track.title,
                        artist = track.artist,
                        videoId = ytId,
                        targetDurationMs = track.durationMs,
                        forceRefresh = false
                    )
                    if (OnDeviceStreamResolver.isBotBlockedError(res.exceptionOrNull())) {
                        markYoutubeBotBlocked()
                        return@launch
                    }
                }
            }
        }
    }

    /**
     * Warms the next queued track's stream URL in the background on Dispatchers.IO so skipping
     * or auto-advancing feels instantaneous.
     */
    private fun scheduleNextTrackPrefetch() {
        val current = _state.value
        val queue = current.queue
        if (current.shuffleEnabled || queue.size <= 1) return

        val nextIdx = when {
            current.currentIndex + 1 < queue.size -> current.currentIndex + 1
            current.repeatMode == RepeatMode.ALL -> 0
            else -> return
        }
        val nextTrack = queue.getOrNull(nextIdx) ?: return
        if (nextTrack.id == current.currentTrack?.id) return

        val existingNative = prefetchedNativeStreams[nextTrack.id]
        if (existingNative != null && System.currentTimeMillis() - existingNative.cachedAtMs <= NATIVE_PREFETCH_TTL_MS) {
            return
        }

        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            try {
                val res = repository.resolveStream(nextTrack.id).getOrNull()
                when (res) {
                    is StreamResolution.DirectAudio -> {
                        val hasMeta = !res.matchedTitle.isNullOrBlank() ||
                            !res.matchedArtist.isNullOrBlank() ||
                            (res.matchedDurationMs != null && res.matchedDurationMs > 0L)
                        val rejected = (!nextTrack.isNativeStream && !hasMeta) ||
                            StreamMatchValidator.validateNativeSaavnMatch(
                                requestedTitle = nextTrack.title,
                                requestedArtist = nextTrack.artist,
                                requestedDurationMs = nextTrack.durationMs,
                                matchedTitle = res.matchedTitle,
                                matchedArtist = res.matchedArtist,
                                matchedDurationMs = res.matchedDurationMs
                            ) != null
                        if (rejected) {
                            if (!isYoutubeBotBlockCooldownActive()) {
                                val resNp = streamResolver.resolve(
                                    nextTrack.title,
                                    nextTrack.artist,
                                    videoId = null,
                                    targetDurationMs = nextTrack.durationMs,
                                    forceRefresh = false
                                )
                                if (OnDeviceStreamResolver.isBotBlockedError(resNp.exceptionOrNull())) {
                                    markYoutubeBotBlocked()
                                }
                                Log.d(TAG, "Prefetch routed to ON_DEVICE_NEWPIPE for '${nextTrack.title}'")
                            }
                        } else {
                            prefetchedNativeStreams[nextTrack.id] = CachedDirectUrl(res.url, System.currentTimeMillis())
                            Log.d(TAG, "Prefetch cached NATIVE_SAAVN for '${nextTrack.title}'")
                        }
                    }
                    is StreamResolution.YouTube -> {
                        if (!isYoutubeBotBlockCooldownActive()) {
                            val resNp = streamResolver.resolve(
                                nextTrack.title,
                                nextTrack.artist,
                                res.videoId,
                                targetDurationMs = nextTrack.durationMs,
                                forceRefresh = false
                            )
                            if (OnDeviceStreamResolver.isBotBlockedError(resNp.exceptionOrNull())) {
                                markYoutubeBotBlocked()
                            }
                            Log.d(TAG, "Prefetch warmed ON_DEVICE_NEWPIPE for '${nextTrack.title}'")
                        }
                    }
                    null -> {
                        if (!isYoutubeBotBlockCooldownActive()) {
                            val resNp = streamResolver.resolve(
                                nextTrack.title,
                                nextTrack.artist,
                                null,
                                targetDurationMs = nextTrack.durationMs,
                                forceRefresh = false
                            )
                            if (OnDeviceStreamResolver.isBotBlockedError(resNp.exceptionOrNull())) {
                                markYoutubeBotBlocked()
                            }
                            Log.d(TAG, "Prefetch attempted ON_DEVICE_NEWPIPE for '${nextTrack.title}'")
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                Log.d(TAG, "Prefetch skipped for '${nextTrack.title}': ${err.message}")
            }
        }
    }

    private fun loadLyricsForTrack(
        track: Track,
        overrideTitle: String? = null,
        overrideArtist: String? = null,
        forceRefresh: Boolean = false
    ) {
        lyricsJob?.cancel()
        _state.update {
            it.copy(
                isLoadingLyrics = true,
                lyricsError = null,
                isInstrumentalLyrics = false
            )
        }
        lyricsJob = scope.launch {
            val payload = repository.fetchLyricsBundle(
                track = track,
                overrideTitle = overrideTitle,
                overrideArtist = overrideArtist,
                forceRefresh = forceRefresh
            )
            if (_state.value.currentTrack?.id == track.id) {
                _state.update {
                    it.copy(
                        lyrics = payload.plainLyrics ?: if (overrideTitle == null) it.lyrics else null,
                        syncedLyrics = payload.syncedLines,
                        isInstrumentalLyrics = payload.isInstrumental,
                        lyricsError = payload.errorMessage,
                        isLoadingLyrics = false
                    )
                }
            }
        }
    }

    fun retryLyrics() {
        val track = _state.value.currentTrack ?: return
        loadLyricsForTrack(track, forceRefresh = true)
    }

    fun searchLyricsManually(customTitle: String, customArtist: String) {
        val track = _state.value.currentTrack ?: return
        val cleanTitle = customTitle.trim()
        if (cleanTitle.isBlank()) return
        loadLyricsForTrack(
            track = track,
            overrideTitle = cleanTitle,
            overrideArtist = customArtist.trim(),
            forceRefresh = true
        )
    }

    private fun showPlaybackFailure(userMessage: String, error: Throwable?) {
        if (error != null) {
            Log.e(TAG, "$userMessage (${error.message})")
        }
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                isReconnecting = false,
                activeEngine = ActiveEngine.NONE,
                activeStreamSource = SOURCE_NONE,
                activeYouTubeVideoId = null,
                errorMessage = userMessage
            )
        }
        _events.tryEmit(PlaybackUiEvent.Message(userMessage))
    }

    private fun stopExoPlayerInternal() {
        mediaController?.run {
            playWhenReady = false
            stop()
            clearMediaItems()
        }
    }

    fun togglePlayPause() {
        val current = _state.value
        val track = current.currentTrack ?: return
        if (current.activeEngine == ActiveEngine.NONE) {
            playTrack(track, current.queue)
            return
        }
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        lastKnownPositionMs = clamped
        _state.update { it.copy(positionMs = clamped) }
        mediaController?.seekTo(clamped)
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped) }
        mediaController?.volume = clamped
        scope.launch { repository.setVolume(clamped) }
    }

    fun toggleShuffle() {
        val next = !_state.value.shuffleEnabled
        _state.update { it.copy(shuffleEnabled = next) }
        scope.launch { repository.setShuffle(next) }
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _state.update { it.copy(repeatMode = next) }
        scope.launch { repository.setRepeat(next) }
    }

    fun skipNext(autoAdvanced: Boolean = false) {
        val current = _state.value
        val queue = current.queue
        if (queue.isEmpty()) return

        if (autoAdvanced && current.repeatMode == RepeatMode.ONE && current.currentTrack != null) {
            seekTo(0L)
            mediaController?.play()
            return
        }

        val nextIdx = when {
            current.shuffleEnabled && queue.size > 1 -> {
                val candidates = queue.indices.filter { it != current.currentIndex }
                candidates.random()
            }
            current.currentIndex + 1 < queue.size -> current.currentIndex + 1
            current.repeatMode == RepeatMode.ALL || !autoAdvanced -> 0
            else -> {
                _state.update { it.copy(isPlaying = false, isBuffering = false) }
                return
            }
        }
        playTrack(queue[nextIdx], queue)
    }

    fun skipPrevious() {
        val current = _state.value
        if (current.positionMs > 4000L) {
            seekTo(0L)
            return
        }
        val queue = current.queue
        if (queue.isEmpty()) return
        val prevIdx = if (current.currentIndex - 1 >= 0) current.currentIndex - 1 else queue.lastIndex
        playTrack(queue[prevIdx], queue)
    }

    fun playNext(track: Track) {
        _state.update { current ->
            if (current.currentTrack == null) {
                return@update current
            }
            val cleaned = current.queue.filterNot { it.id == track.id }.toMutableList()
            val currentIdx = cleaned.indexOfFirst { it.id == current.currentTrack.id }.coerceAtLeast(0)
            if (track.id == current.currentTrack.id) {
                return@update current
            }
            val insertAt = (currentIdx + 1).coerceAtMost(cleaned.size)
            cleaned.add(insertAt, track)
            current.copy(queue = cleaned, currentIndex = currentIdx)
        }
        if (_state.value.currentTrack == null) {
            playTrack(track, listOf(track))
            return
        }
        _events.tryEmit(PlaybackUiEvent.Message("Playing \"${track.title}\" next"))
        scheduleNextTrackPrefetch()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        _state.update { current ->
            val list = current.queue.toMutableList()
            if (fromIndex !in list.indices || toIndex !in list.indices) return@update current
            val moved = list.removeAt(fromIndex)
            list.add(toIndex, moved)
            val newIdx = list.indexOfFirst { it.id == current.currentTrack?.id }
            mediaController?.let { controller ->
                if (controller.mediaItemCount == list.size && fromIndex < controller.mediaItemCount && toIndex < controller.mediaItemCount) {
                    runCatching { controller.moveMediaItem(fromIndex, toIndex) }
                }
            }
            current.copy(queue = list, currentIndex = newIdx)
        }
        scheduleNextTrackPrefetch()
    }

    fun addToQueue(track: Track) {
        _state.update { current ->
            if (current.queue.any { it.id == track.id }) current
            else current.copy(queue = current.queue + track)
        }
        _events.tryEmit(PlaybackUiEvent.Message("Added \"${track.title}\" to queue"))
        scheduleNextTrackPrefetch()
    }

    fun removeFromQueue(trackId: String) {
        _state.update { current ->
            val removeIdx = current.queue.indexOfFirst { it.id == trackId }
            val updated = current.queue.filterNot { it.id == trackId }
            val newIdx = updated.indexOfFirst { it.id == current.currentTrack?.id }
            mediaController?.let { controller ->
                if (removeIdx >= 0 && controller.mediaItemCount == current.queue.size) {
                    runCatching { controller.removeMediaItem(removeIdx) }
                }
            }
            current.copy(queue = updated, currentIndex = newIdx)
        }
        scheduleNextTrackPrefetch()
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null

        if (option == SleepTimerOption.OFF) {
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingMs = 0L) }
            _events.tryEmit(PlaybackUiEvent.Message("Sleep timer turned off"))
            return
        }

        if (option == SleepTimerOption.END_OF_TRACK) {
            _state.update { it.copy(sleepTimerOption = option, sleepTimerRemainingMs = -1L) }
            _events.tryEmit(PlaybackUiEvent.Message("Playback will pause after this track"))
            return
        }

        val totalMs = option.durationMs
        _state.update { it.copy(sleepTimerOption = option, sleepTimerRemainingMs = totalMs) }
        _events.tryEmit(PlaybackUiEvent.Message("Sleep timer set for ${option.label}"))

        sleepTimerJob = scope.launch {
            var remaining = totalMs
            while (remaining > 0L && isActive) {
                delay(1_000L)
                remaining = (remaining - 1_000L).coerceAtLeast(0L)
                _state.update { it.copy(sleepTimerRemainingMs = remaining) }
            }
            if (!isActive) return@launch

            // Smooth 2-second fade-out before pausing and restoring user volume.
            val controller = mediaController
            val originalVolume = _state.value.volume
            if (controller != null && controller.isPlaying) {
                val steps = 10
                for (step in steps downTo 1) {
                    controller.volume = originalVolume * (step / steps.toFloat())
                    delay(180L)
                }
                controller.pause()
                controller.volume = originalVolume
            }
            clearSleepTimer()
            _events.tryEmit(PlaybackUiEvent.Message("Sleep timer paused playback"))
        }
    }

    private fun clearSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingMs = 0L) }
    }

    fun requestAudioSessionId(onResult: (Int) -> Unit) {
        val controller = mediaController
        if (controller == null) {
            onResult(AudioManager.AUDIO_SESSION_ID_GENERATE)
            return
        }
        val future = controller.sendCustomCommand(
            SessionCommand(NaadaPlaybackService.CMD_GET_AUDIO_SESSION_ID, Bundle.EMPTY),
            Bundle.EMPTY
        )
        future.addListener(
            {
                val sessionId = runCatching {
                    future.get().extras.getInt(
                        NaadaPlaybackService.EXTRA_AUDIO_SESSION_ID,
                        AudioManager.AUDIO_SESSION_ID_GENERATE
                    )
                }.getOrDefault(AudioManager.AUDIO_SESSION_ID_GENERATE)
                onResult(sessionId)
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    suspend fun pinTrackForOffline(track: Track): Result<Unit> {
        if (audioCacheManager.isTrackCached(track.id)) {
            repository.setTrackPinned(track.id, true)
            return Result.success(Unit)
        }
        val cachedUrl = prefetchedNativeStreams[track.id]?.url
        val resolvedUrl = if (!cachedUrl.isNullOrBlank()) {
            cachedUrl
        } else if (knownYouTubeVideoId(track) != null) {
            streamResolver.resolve(
                track.title,
                track.artist,
                videoId = knownYouTubeVideoId(track),
                targetDurationMs = track.durationMs
            ).getOrNull()?.url
        } else {
            val res = repository.resolveStream(track.id).getOrNull()
            when (res) {
                is StreamResolution.DirectAudio -> {
                    val hasMeta = !res.matchedTitle.isNullOrBlank() ||
                        !res.matchedArtist.isNullOrBlank() ||
                        (res.matchedDurationMs != null && res.matchedDurationMs > 0L)
                    val rejected = (!track.isNativeStream && !hasMeta) ||
                        StreamMatchValidator.validateNativeSaavnMatch(
                            requestedTitle = track.title,
                            requestedArtist = track.artist,
                            requestedDurationMs = track.durationMs,
                            matchedTitle = res.matchedTitle,
                            matchedArtist = res.matchedArtist,
                            matchedDurationMs = res.matchedDurationMs
                        ) != null
                    if (rejected) {
                        streamResolver.resolve(
                            track.title,
                            track.artist,
                            videoId = null,
                            targetDurationMs = track.durationMs
                        ).getOrNull()?.url
                    } else {
                        res.url
                    }
                }
                is StreamResolution.YouTube -> streamResolver.resolve(
                    track.title,
                    track.artist,
                    res.videoId,
                    targetDurationMs = track.durationMs
                ).getOrNull()?.url
                null -> streamResolver.resolve(
                    track.title,
                    track.artist,
                    null,
                    targetDurationMs = track.durationMs
                ).getOrNull()?.url
            }
        }
        if (resolvedUrl.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Could not resolve audio stream for offline save"))
        }
        val pinResult = audioCacheManager.pinTrack(track.id, resolvedUrl)
        if (pinResult.isSuccess) {
            repository.setTrackPinned(track.id, true)
        }
        return pinResult
    }

    suspend fun removeOfflineTrack(trackId: String) {
        audioCacheManager.removeTrack(trackId)
        repository.setTrackPinned(trackId, false)
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun release() {
        resolveJob?.cancel()
        lyricsJob?.cancel()
        progressJob?.cancel()
        prefetchJob?.cancel()
        sleepTimerJob?.cancel()
        if (pendingStatsMs > 0L) {
            val flush = pendingStatsMs
            pendingStatsMs = 0L
            scope.launch { runCatching { repository.addListeningDuration(flush) } }
        }
        mediaController?.removeListener(exoListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    companion object {
        private const val TAG = "NaadaPlayback"
        const val SOURCE_NONE = "NONE"
        const val SOURCE_NATIVE_SAAVN = "NATIVE_SAAVN"
        const val SOURCE_ON_DEVICE_NEWPIPE = "ON_DEVICE_NEWPIPE"
        const val SOURCE_OFFLINE_CACHE = "OFFLINE_CACHE"
        private const val NATIVE_PREFETCH_TTL_MS = 30L * 60L * 1_000L
        private const val BOT_BLOCK_COOLDOWN_MS = 2L * 60L * 1_000L
    }
}
