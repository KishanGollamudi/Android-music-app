package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.util.Log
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
    private val streamResolver: OnDeviceStreamResolver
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

    private data class CachedDirectUrl(val url: String, val cachedAtMs: Long)

    private val prefetchedNativeStreams = ConcurrentHashMap<String, CachedDirectUrl>()
    private var activeStreamSource: String = SOURCE_NONE
    private var activeVideoId: String? = null
    private val refreshedOnErrorIds = mutableSetOf<String>()

    private val exoListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying, isBuffering = false) }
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
                            durationMs = dur,
                            isPlaying = mediaController?.isPlaying == true,
                            errorMessage = null
                        )
                    }
                    scheduleNextTrackPrefetch()
                }
                Player.STATE_ENDED -> {
                    Log.d(TAG, "ExoPlayer STATE_ENDED track='${_state.value.currentTrack?.title}' — advancing queue")
                    skipNext(autoAdvanced = true)
                }
                Player.STATE_IDLE -> {
                    _state.update { it.copy(isBuffering = false) }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val currentTrack = _state.value.currentTrack
            Log.e(
                TAG,
                "ExoPlayer error source=$activeStreamSource track='${currentTrack?.title}' code=${error.errorCodeName} msg=${error.message}",
                error
            )

            // If a cached NewPipe URL expired (e.g., 403), force-refresh once before surfacing an error.
            if (
                currentTrack != null &&
                activeStreamSource == SOURCE_ON_DEVICE_NEWPIPE &&
                refreshedOnErrorIds.add(currentTrack.id)
            ) {
                Log.d(TAG, "Retrying expired ON_DEVICE_NEWPIPE URL for '${currentTrack.title}'")
                _state.update { it.copy(isPlaying = false, isBuffering = true, errorMessage = null) }
                resolveJob?.cancel()
                resolveJob = scope.launch {
                    val refreshed = streamResolver.resolve(
                        title = currentTrack.title,
                        artist = currentTrack.artist,
                        videoId = activeVideoId,
                        forceRefresh = true
                    )
                    if (_state.value.currentTrack?.id != currentTrack.id) return@launch
                    refreshed.onSuccess { stream ->
                        playViaExoPlayer(currentTrack, stream.url, SOURCE_ON_DEVICE_NEWPIPE, activeVideoId)
                    }.onFailure { err ->
                        showPlaybackFailure("Could not resolve audio stream for this track", err)
                    }
                }
                return
            }

            showPlaybackFailure("Could not resolve audio stream for this track", error)
        }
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
                val interval = if (_state.value.isPlaying) 200L else 500L
                delay(interval)
                val current = _state.value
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
                syncedLyrics = emptyList(),
                isLoadingLyrics = true,
                errorMessage = null
            )
        }

        Log.d(TAG, "playTrack requested title='${track.title}' artist='${track.artist}' id='${track.id}' native=${track.isNativeStream}")

        // Record play history locally in Room.
        scope.launch {
            runCatching { repository.recordRecentTrack(track) }
        }

        // Fetch time-synced LRCLib lyrics (with backend plain fallback) in parallel without blocking audio.
        lyricsJob = scope.launch {
            val payload = repository.fetchLyricsBundle(track)
            if (_state.value.currentTrack?.id == track.id) {
                _state.update {
                    it.copy(
                        lyrics = payload.plainLyrics ?: it.lyrics,
                        syncedLyrics = payload.syncedLines,
                        isLoadingLyrics = false
                    )
                }
            }
        }

        // 3. Resolve stream: Priority 1 prefetched or JioSaavn 302 -> ExoPlayer; Priority 2 NewPipeExtractor -> ExoPlayer.
        resolveJob = scope.launch {
            val startedAtMs = System.currentTimeMillis()
            try {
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
                        val elapsed = System.currentTimeMillis() - startedAtMs
                        prefetchedNativeStreams[track.id] = CachedDirectUrl(resolution.url, System.currentTimeMillis())
                        Log.d(TAG, "source=$SOURCE_NATIVE_SAAVN track='${track.title}' resolveMs=$elapsed")
                        playViaExoPlayer(track, resolution.url, SOURCE_NATIVE_SAAVN, null)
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

    private suspend fun resolveOnDeviceAndPlay(
        track: Track,
        videoId: String?,
        startedAtMs: Long
    ) {
        // Attempt 1 (uses 2h TTL cache when available).
        var result = streamResolver.resolve(
            title = track.title,
            artist = track.artist,
            videoId = videoId,
            forceRefresh = false
        )
        if (_state.value.currentTrack?.id != track.id) return

        // One retry on failure with a fresh lookup.
        if (result.isFailure) {
            Log.w(
                TAG,
                "source=$SOURCE_ON_DEVICE_NEWPIPE attempt=1 failed for '${track.title}' (${result.exceptionOrNull()?.message}) — retrying once"
            )
            result = streamResolver.resolve(
                title = track.title,
                artist = track.artist,
                videoId = videoId,
                forceRefresh = true
            )
            if (_state.value.currentTrack?.id != track.id) return
        }

        val elapsed = System.currentTimeMillis() - startedAtMs
        result.onSuccess { stream ->
            Log.d(
                TAG,
                "source=$SOURCE_ON_DEVICE_NEWPIPE track='${track.title}' format=${stream.formatName} bitrate=${stream.bitrateKbps}kbps resolveMs=$elapsed"
            )
            playViaExoPlayer(track, stream.url, SOURCE_ON_DEVICE_NEWPIPE, videoId)
        }.onFailure { err ->
            Log.e(
                TAG,
                "source=$SOURCE_ON_DEVICE_NEWPIPE FAILED after retry track='${track.title}' resolveMs=$elapsed err=${err.message}",
                err
            )
            showPlaybackFailure("Could not resolve audio stream for this track", err)
        }
    }

    private suspend fun playViaExoPlayer(
        track: Track,
        audioUrl: String,
        sourceTag: String,
        videoId: String?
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
        Log.d(TAG, "ExoPlayer started source=$sourceTag track='${track.title}'")
        scheduleNextTrackPrefetch()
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
                        prefetchedNativeStreams[nextTrack.id] = CachedDirectUrl(res.url, System.currentTimeMillis())
                        Log.d(TAG, "Prefetch cached NATIVE_SAAVN for '${nextTrack.title}'")
                    }
                    is StreamResolution.YouTube -> {
                        streamResolver.resolve(nextTrack.title, nextTrack.artist, res.videoId, forceRefresh = false)
                        Log.d(TAG, "Prefetch warmed ON_DEVICE_NEWPIPE for '${nextTrack.title}'")
                    }
                    null -> {
                        streamResolver.resolve(nextTrack.title, nextTrack.artist, null, forceRefresh = false)
                        Log.d(TAG, "Prefetch attempted ON_DEVICE_NEWPIPE for '${nextTrack.title}'")
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                Log.d(TAG, "Prefetch skipped for '${nextTrack.title}': ${err.message}")
            }
        }
    }

    private fun showPlaybackFailure(userMessage: String, error: Throwable?) {
        if (error != null) {
            Log.e(TAG, "$userMessage (${error.message})")
        }
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                activeEngine = ActiveEngine.NONE,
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

    fun release() {
        resolveJob?.cancel()
        lyricsJob?.cancel()
        progressJob?.cancel()
        prefetchJob?.cancel()
        mediaController?.removeListener(exoListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    companion object {
        private const val TAG = "NaadaPlayback"
        private const val SOURCE_NONE = "NONE"
        private const val SOURCE_NATIVE_SAAVN = "NATIVE_SAAVN"
        private const val SOURCE_ON_DEVICE_NEWPIPE = "ON_DEVICE_NEWPIPE"
        private const val NATIVE_PREFETCH_TTL_MS = 30L * 60L * 1_000L
    }
}
