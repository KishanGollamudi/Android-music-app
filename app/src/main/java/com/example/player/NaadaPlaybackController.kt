package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.model.ActiveEngine
import com.example.data.model.PlaybackState
import com.example.data.model.PlaybackUiEvent
import com.example.data.model.RepeatMode
import com.example.data.model.StreamResolution
import com.example.data.model.Track
import com.example.data.repository.NaadaRepository
import com.google.common.util.concurrent.ListenableFuture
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

/**
 * Single source of truth for hybrid playback (Media3 ExoPlayer + off-screen YouTube IFrame).
 * Strictly guarantees mutual exclusion so both engines can never emit audio simultaneously.
 */
class NaadaPlaybackController(
    private val context: Context,
    private val repository: NaadaRepository,
    val youTubeEngine: YouTubeAudioEngine
) : YouTubeEngineListener {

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

    @Volatile
    private var usingYouTube: Boolean = false

    // Guards against repeating silent fallback lookups or infinitely looping unavailable queues.
    private val fallbackAttemptedIds = mutableSetOf<String>()
    private var consecutiveUnavailableSkips: Int = 0

    private val exoListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!usingYouTube) {
                _state.update { it.copy(isPlaying = isPlaying, isBuffering = false) }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (usingYouTube) return
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.update { it.copy(isBuffering = true) }
                Player.STATE_READY -> {
                    consecutiveUnavailableSkips = 0
                    val dur = mediaController?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            durationMs = dur,
                            isPlaying = mediaController?.isPlaying == true
                        )
                    }
                }
                Player.STATE_ENDED -> {
                    skipNext(autoAdvanced = true)
                }
                Player.STATE_IDLE -> {
                    _state.update { it.copy(isBuffering = false) }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (usingYouTube) return
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Audio playback failed. Please try another track."
                )
            }
            _events.tryEmit(PlaybackUiEvent.Message("Could not play this track right now."))
        }
    }

    init {
        youTubeEngine.setListener(this)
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
            youTubeEngine.setVolume(vol)
            mediaController?.volume = vol
        }
    }

    private fun connectMediaController() {
        val token = SessionToken(context, ComponentName(context, NaadaPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { controller ->
                    mediaController = controller
                    controller.volume = _state.value.volume
                    controller.addListener(exoListener)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                delay(500L)
                val current = _state.value
                if (usingYouTube) {
                    // Keep the polling loop alive while usingYouTube == true; skip ticks until ready.
                    if (youTubeEngine.isReady && (current.isPlaying || current.isBuffering)) {
                        youTubeEngine.pollProgress()
                    }
                } else {
                    val controller = mediaController
                    if (controller != null && current.activeEngine == ActiveEngine.EXOPLAYER) {
                        val pos = controller.currentPosition.coerceAtLeast(0L)
                        val dur = controller.duration.takeIf { it > 0L } ?: current.durationMs
                        if (pos != current.positionMs || dur != current.durationMs) {
                            _state.update { it.copy(positionMs = pos, durationMs = dur) }
                        }
                    }
                }
            }
        }
    }

    /**
     * Plays [track] with strict mutual exclusion across ExoPlayer, YouTube, and in-flight /stream jobs.
     */
    fun playTrack(track: Track, newQueue: List<Track>? = null, isUnavailableSkip: Boolean = false) {
        if (!isUnavailableSkip) {
            fallbackAttemptedIds.clear()
            consecutiveUnavailableSkips = 0
        }
        // 1. Cancel any in-flight stream resolution or lyrics job.
        resolveJob?.cancel()
        resolveJob = null
        lyricsJob?.cancel()
        lyricsJob = null

        // 2. Immediately stop BOTH playback engines so dual audio can never happen.
        stopExoPlayerInternal()
        youTubeEngine.stop()
        usingYouTube = false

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
                positionMs = 0L,
                durationMs = track.durationMs,
                activeEngine = ActiveEngine.NONE,
                activeYouTubeVideoId = null,
                lyrics = track.lyrics,
                isLoadingLyrics = track.lyrics.isNullOrBlank(),
                errorMessage = null
            )
        }

        // Record play history locally in Room.
        scope.launch {
            runCatching { repository.recordRecentTrack(track) }
        }

        // Fetch lyrics in parallel without blocking audio resolution.
        if (track.lyrics.isNullOrBlank()) {
            lyricsJob = scope.launch {
                val lyrics = repository.fetchLyrics(track.id)
                if (_state.value.currentTrack?.id == track.id) {
                    _state.update { it.copy(lyrics = lyrics, isLoadingLyrics = false) }
                }
            }
        }

        // 3. Resolve GET /stream?id=<trackId> manually (302 direct vs 200 JSON YouTube).
        resolveJob = scope.launch {
            val result = repository.resolveStream(track.id)
            if (_state.value.currentTrack?.id != track.id) return@launch

            result.onSuccess { resolution ->
                when (resolution) {
                    is StreamResolution.DirectAudio -> playViaExoPlayer(track, resolution.url)
                    is StreamResolution.YouTube -> playViaYouTube(resolution.videoId)
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        activeEngine = ActiveEngine.NONE,
                        errorMessage = err.message ?: "Stream unavailable"
                    )
                }
                _events.tryEmit(PlaybackUiEvent.Message(err.message ?: "Track stream unavailable."))
            }
        }
    }

    private fun playViaExoPlayer(track: Track, audioUrl: String) {
        usingYouTube = false
        youTubeEngine.stop()

        val controller = mediaController
        if (controller == null) {
            connectMediaController()
            _state.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = "Audio service is still connecting. Tap play to retry."
                )
            }
            return
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .apply {
                if (track.artworkUrl.isNotBlank()) {
                    setArtworkUri(Uri.parse(track.artworkUrl))
                }
            }
            .build()

        val item = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(audioUrl)
            .setMediaMetadata(metadata)
            .build()

        _state.update {
            it.copy(
                activeEngine = ActiveEngine.EXOPLAYER,
                activeYouTubeVideoId = null,
                isBuffering = true,
                errorMessage = null
            )
        }
        controller.volume = _state.value.volume
        controller.setMediaItem(item)
        controller.prepare()
        controller.playWhenReady = true
        controller.play()
    }

    private fun playViaYouTube(videoId: String) {
        stopExoPlayerInternal()
        usingYouTube = true
        _state.update {
            it.copy(
                activeEngine = ActiveEngine.YOUTUBE,
                activeYouTubeVideoId = videoId,
                isBuffering = true,
                errorMessage = null
            )
        }
        youTubeEngine.setVolume(_state.value.volume)
        youTubeEngine.loadAndPlay(videoId)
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
        if (usingYouTube) {
            if (current.isPlaying) {
                youTubeEngine.pause()
                _state.update { it.copy(isPlaying = false) }
            } else {
                youTubeEngine.play()
                _state.update { it.copy(isPlaying = true) }
            }
        } else {
            val controller = mediaController ?: return
            if (controller.isPlaying) {
                controller.pause()
            } else {
                controller.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _state.update { it.copy(positionMs = clamped) }
        if (usingYouTube) {
            youTubeEngine.seekTo(clamped)
        } else {
            mediaController?.seekTo(clamped)
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped) }
        mediaController?.volume = clamped
        youTubeEngine.setVolume(clamped)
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

    fun skipNext(autoAdvanced: Boolean = false, isUnavailableSkip: Boolean = false) {
        val current = _state.value
        val queue = current.queue
        if (queue.isEmpty()) return

        if (autoAdvanced && !isUnavailableSkip && current.repeatMode == RepeatMode.ONE && current.currentTrack != null) {
            seekTo(0L)
            if (usingYouTube) youTubeEngine.play() else mediaController?.play()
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
        playTrack(queue[nextIdx], queue, isUnavailableSkip = isUnavailableSkip)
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

    fun addToQueue(track: Track) {
        _state.update { current ->
            if (current.queue.any { it.id == track.id }) current
            else current.copy(queue = current.queue + track)
        }
        _events.tryEmit(PlaybackUiEvent.Message("Added \"${track.title}\" to queue"))
    }

    fun removeFromQueue(trackId: String) {
        _state.update { current ->
            val updated = current.queue.filterNot { it.id == trackId }
            val newIdx = updated.indexOfFirst { it.id == current.currentTrack?.id }
            current.copy(queue = updated, currentIndex = newIdx)
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    // ---- YouTubeEngineListener ----

    override fun onYouTubeReady() {
        // Engine ready; progress loop will automatically pick up ticks.
    }

    override fun onYouTubeStateChanged(isPlaying: Boolean, isBuffering: Boolean, ended: Boolean) {
        if (!usingYouTube) return
        if (ended) {
            skipNext(autoAdvanced = true)
            return
        }
        if (isPlaying) {
            consecutiveUnavailableSkips = 0
        }
        _state.update {
            it.copy(
                isPlaying = isPlaying,
                isBuffering = isBuffering
            )
        }
    }

    override fun onYouTubeProgress(positionMs: Long, durationMs: Long) {
        if (!usingYouTube) return
        _state.update {
            it.copy(
                positionMs = positionMs,
                durationMs = if (durationMs > 0L) durationMs else it.durationMs
            )
        }
    }

    override fun onYouTubeEmbedBlocked(videoId: String, errorCode: Int) {
        if (!usingYouTube) return
        val failedTrack = _state.value.currentTrack
        youTubeEngine.stop()
        usingYouTube = false

        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = true,
                activeEngine = ActiveEngine.NONE,
                activeYouTubeVideoId = null,
                errorMessage = null
            )
        }

        if (failedTrack == null || failedTrack.id in fallbackAttemptedIds) {
            skipUnavailableAndToast(failedTrack?.id)
            return
        }

        fallbackAttemptedIds.add(failedTrack.id)
        resolveJob?.cancel()
        resolveJob = scope.launch {
            val query = "${failedTrack.title} ${failedTrack.artist}".trim()
            val candidate = repository.searchSilent(query)
                .getOrNull()
                ?.tracks
                ?.filter { it.isNativeStream && it.id != failedTrack.id && it.id !in fallbackAttemptedIds }
                ?.let { pool -> pickBestNativeMatch(failedTrack, pool) }

            if (_state.value.currentTrack?.id != failedTrack.id) return@launch

            if (candidate != null) {
                fallbackAttemptedIds.add(candidate.id)
                val resolution = repository.resolveStream(candidate.id).getOrNull()
                if (_state.value.currentTrack?.id != failedTrack.id) return@launch

                if (resolution is StreamResolution.DirectAudio) {
                    _state.update { current ->
                        val updatedQueue = current.queue.map { q ->
                            if (q.id == failedTrack.id) candidate else q
                        }
                        current.copy(
                            currentTrack = candidate,
                            queue = updatedQueue,
                            durationMs = if (candidate.durationMs > 0L) candidate.durationMs else current.durationMs
                        )
                    }
                    playViaExoPlayer(candidate, resolution.url)
                    return@launch
                }
            }

            skipUnavailableAndToast(failedTrack.id)
        }
    }

    override fun onYouTubeError(videoId: String, errorCode: Int) {
        if (!usingYouTube) return
        val failedTrackId = _state.value.currentTrack?.id
        youTubeEngine.stop()
        usingYouTube = false
        skipUnavailableAndToast(failedTrackId)
    }

    private fun skipUnavailableAndToast(failedTrackId: String?) {
        if (failedTrackId != null && _state.value.currentTrack?.id != failedTrackId) return
        _events.tryEmit(PlaybackUiEvent.Message("Track unavailable in-app — skipping"))
        consecutiveUnavailableSkips++

        val queue = _state.value.queue
        if (queue.size > 1 && consecutiveUnavailableSkips < queue.size) {
            skipNext(autoAdvanced = true, isUnavailableSkip = true)
        } else {
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    activeEngine = ActiveEngine.NONE,
                    activeYouTubeVideoId = null,
                    errorMessage = "Track unavailable in-app."
                )
            }
        }
    }

    private fun pickBestNativeMatch(target: Track, candidates: List<Track>): Track? {
        if (candidates.isEmpty()) return null
        val targetTitle = normalizeForMatch(target.title)
        val targetTitleTokens = targetTitle.split(' ').filter { it.length >= 2 }.toSet()
        val targetArtistTokens = normalizeForMatch(target.artist).split(' ').filter { it.length >= 2 }.toSet()

        var bestTrack: Track? = null
        var bestScore = 0

        for (candidate in candidates) {
            val candTitle = normalizeForMatch(candidate.title)
            val candTitleTokens = candTitle.split(' ').filter { it.length >= 2 }.toSet()
            val candArtistTokens = normalizeForMatch(candidate.artist).split(' ').filter { it.length >= 2 }.toSet()

            var score = 0
            when {
                candTitle == targetTitle && targetTitle.isNotEmpty() -> score += 100
                candTitle.contains(targetTitle) || targetTitle.contains(candTitle) -> score += 50
            }
            score += targetTitleTokens.intersect(candTitleTokens).size * 12
            score += targetArtistTokens.intersect(candArtistTokens).size * 15

            if (score > bestScore) {
                bestScore = score
                bestTrack = candidate
            }
        }

        // Require at least a clear title match so we never substitute an unrelated song.
        return if (bestScore >= 50) bestTrack else null
    }

    private fun normalizeForMatch(raw: String): String =
        raw.lowercase()
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun release() {
        resolveJob?.cancel()
        lyricsJob?.cancel()
        progressJob?.cancel()
        youTubeEngine.stop()
        youTubeEngine.setListener(null)
        mediaController?.removeListener(exoListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}
