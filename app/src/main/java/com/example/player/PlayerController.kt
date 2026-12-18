package com.example.player

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.SecureSessionStore
import com.example.data.model.RepeatMode
import com.example.data.model.Track
import com.example.data.repository.MehfilRepository
import com.example.player.MehfilPlaybackService.Companion.toMediaItem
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = 0,
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val radioSourceTitle: String? = null
)

class PlayerController(
    private val context: Context,
    private val sessionStore: SecureSessionStore,
    private val repository: MehfilRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _playbackErrors = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val playbackErrors: SharedFlow<String> = _playbackErrors.asSharedFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var playQueueJob: Job? = null
    private var isRestoringSnapshot = false
    private val retriedTrackIds = HashSet<String>()
    private var consecutiveErrorCount = 0

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                consecutiveErrorCount = 0
            }
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startProgressTicker()
            } else {
                persistPositionNow()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            val controller = mediaController
            val dur = controller?.duration?.takeIf { it > 0 }
                ?: _state.value.currentTrack?.durationSec?.times(1000L)
                ?: 0L
            _state.update { it.copy(isBuffering = buffering, durationMs = dur) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncFromController()
            persistQueueSnapshot()
            maybeExtendRadioQueue()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            persistQueueSnapshot()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val mapped = when (repeatMode) {
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                else -> RepeatMode.OFF
            }
            _state.update { it.copy(repeatMode = mapped) }
            persistQueueSnapshot()
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w("PlayerController", "Playback error (${error.errorCodeName})", error)
            handlePlaybackError()
        }
    }

    init {
        scope.launch {
            restoreSnapshotOnColdStart()
            connectController()
        }
    }

    private suspend fun restoreSnapshotOnColdStart() {
        val snapshot = sessionStore.getPlaybackSnapshot()
        if (snapshot.queue.isNotEmpty()) {
            val sanitizedQueue = snapshot.queue.map { tr ->
                if (tr.streamUrl?.contains("/api/stream/") == true) tr.copy(streamUrl = null) else tr
            }
            repository.cacheTracks(sanitizedQueue)
            val idx = snapshot.currentIndex.coerceIn(0, sanitizedQueue.lastIndex)
            val track = sanitizedQueue[idx]
            _state.update {
                it.copy(
                    queue = sanitizedQueue,
                    currentIndex = idx,
                    currentTrack = track,
                    positionMs = snapshot.positionMs,
                    durationMs = track.durationSec * 1000L,
                    shuffleEnabled = snapshot.shuffleEnabled,
                    repeatMode = snapshot.repeatMode
                )
            }
        }
    }

    private fun connectController() {
        val token = SessionToken(context, ComponentName(context, MehfilPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)

                    // Hydrate service with saved snapshot without auto-playing (or triggering 404 before user taps Play)
                    if (controller.mediaItemCount == 0 && _state.value.queue.isNotEmpty()) {
                        scope.launch {
                            isRestoringSnapshot = true
                            val baseUrl = sessionStore.getBaseUrl()
                            val snapshot = _state.value
                            val items = snapshot.queue.map { it.toMediaItem(baseUrl) }
                            controller.setMediaItems(items, snapshot.currentIndex, snapshot.positionMs)
                            controller.shuffleModeEnabled = snapshot.shuffleEnabled
                            controller.repeatMode = snapshot.repeatMode.toPlayerRepeatMode()
                            controller.pause()
                            isRestoringSnapshot = false
                        }
                    } else if (controller.mediaItemCount > 0) {
                        syncFromController()
                        if (controller.isPlaying) startProgressTicker()
                    }
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun handlePlaybackError() {
        val controller = mediaController ?: return
        val currentIdx = controller.currentMediaItemIndex.takeIf { it in _state.value.queue.indices }
            ?: _state.value.currentIndex
        val track = _state.value.queue.getOrNull(currentIdx) ?: _state.value.currentTrack

        _state.update { it.copy(isPlaying = false, isBuffering = false) }

        if (track == null) return

        // Try refreshing the stream URL once if not yet retried
        if (!track.isLiveRadio && retriedTrackIds.add(track.id)) {
            scope.launch {
                val resolved = repository.resolvePlayableTrack(track, forceRefresh = true)
                val oldUrl = track.resolvedStreamUrl(sessionStore.getBaseUrl())
                val newUrl = resolved.resolvedStreamUrl(sessionStore.getBaseUrl())
                if (!resolved.streamUrl.isNullOrBlank() && newUrl != oldUrl) {
                    val baseUrl = sessionStore.getBaseUrl()
                    val updatedQueue = _state.value.queue.toMutableList()
                    if (currentIdx in updatedQueue.indices) {
                        updatedQueue[currentIdx] = resolved
                    }
                    _state.update { it.copy(queue = updatedQueue, currentTrack = resolved) }
                    if (currentIdx < controller.mediaItemCount) {
                        controller.replaceMediaItem(currentIdx, resolved.toMediaItem(baseUrl))
                    } else {
                        controller.setMediaItem(resolved.toMediaItem(baseUrl))
                    }
                    controller.prepare()
                    controller.play()
                    return@launch
                }
                finishUnrecoverableError(controller, track)
            }
        } else {
            finishUnrecoverableError(controller, track)
        }
    }

    private fun finishUnrecoverableError(controller: MediaController, track: Track) {
        consecutiveErrorCount++
        _playbackErrors.tryEmit("Stream unavailable for \"${track.title}\"")
        controller.pause()
    }

    fun playQueue(
        tracks: List<Track>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        radioSourceTitle: String? = null
    ) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        retriedTrackIds.clear()
        consecutiveErrorCount = 0
        playQueueJob?.cancel()
        repository.cacheTracks(tracks)

        playQueueJob = scope.launch {
            val baseUrl = sessionStore.getBaseUrl()
            val controller = mediaController
            val rawSelected = tracks[safeIndex]

            _state.update {
                it.copy(
                    queue = tracks,
                    currentIndex = safeIndex,
                    currentTrack = rawSelected,
                    isBuffering = true,
                    positionMs = 0L,
                    durationMs = rawSelected.durationSec * 1000L,
                    shuffleEnabled = shuffle,
                    radioSourceTitle = radioSourceTitle
                )
            }

            // Resolve fresh stream URL before preparing ExoPlayer
            val resolvedSelected = repository.resolvePlayableTrack(rawSelected)
            val updatedQueue = tracks.toMutableList()
            updatedQueue[safeIndex] = resolvedSelected

            if (resolvedSelected.streamUrl.isNullOrBlank()) {
                _state.update {
                    it.copy(
                        queue = updatedQueue,
                        currentTrack = resolvedSelected,
                        isBuffering = false,
                        isPlaying = false
                    )
                }
                _playbackErrors.tryEmit("Audio stream unavailable for \"${resolvedSelected.title}\"")
                return@launch
            }

            _state.update {
                it.copy(
                    queue = updatedQueue,
                    currentTrack = resolvedSelected
                )
            }

            if (controller != null) {
                val items = updatedQueue.map { it.toMediaItem(baseUrl) }
                controller.shuffleModeEnabled = shuffle
                controller.setMediaItems(items, safeIndex, 0L)
                controller.prepare()
                controller.play()
            }
            persistQueueSnapshot()

            // Pre-resolve upcoming items in background so ExoPlayer pre-buffering never hits unresolved 404 URLs
            if (updatedQueue.size > 1 && controller != null) {
                val order = ((safeIndex + 1) until updatedQueue.size) + (0 until safeIndex)
                for (i in order) {
                    val item = updatedQueue[i]
                    if (!item.isLiveRadio && item.streamUrl.isNullOrBlank()) {
                        val resolved = repository.resolvePlayableTrack(item)
                        if (!resolved.streamUrl.isNullOrBlank() && i < _state.value.queue.size) {
                            val currentQueue = _state.value.queue.toMutableList()
                            if (currentQueue.getOrNull(i)?.id == resolved.id) {
                                currentQueue[i] = resolved
                                _state.update { it.copy(queue = currentQueue) }
                                if (i < controller.mediaItemCount) {
                                    controller.replaceMediaItem(i, resolved.toMediaItem(baseUrl))
                                }
                            }
                        }
                    }
                }
                persistQueueSnapshot()
            }
        }
    }

    fun playTrack(track: Track, contextQueue: List<Track>? = null) {
        val queue = if (!contextQueue.isNullOrEmpty() && contextQueue.any { it.id == track.id }) {
            contextQueue
        } else {
            listOf(track)
        }
        val idx = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playQueue(queue, idx)
    }

    fun addToQueue(track: Track) {
        scope.launch {
            val resolved = repository.resolvePlayableTrack(track)
            val baseUrl = sessionStore.getBaseUrl()
            val updated = _state.value.queue + resolved
            _state.update { it.copy(queue = updated) }
            mediaController?.let { controller ->
                controller.addMediaItem(resolved.toMediaItem(baseUrl))
                if (controller.mediaItemCount == 1) {
                    controller.prepare()
                    controller.play()
                }
            }
            persistQueueSnapshot()
        }
    }

    fun playQueueIndex(index: Int) {
        val queue = _state.value.queue
        if (index !in queue.indices) return
        val controller = mediaController ?: return
        val target = queue[index]
        retriedTrackIds.remove(target.id)
        consecutiveErrorCount = 0

        scope.launch {
            val resolved = repository.resolvePlayableTrack(target)
            if (resolved.streamUrl.isNullOrBlank()) {
                _state.update { it.copy(isBuffering = false, isPlaying = false) }
                _playbackErrors.tryEmit("Audio stream unavailable for \"${target.title}\"")
                return@launch
            }
            val baseUrl = sessionStore.getBaseUrl()
            if (resolved.streamUrl != target.streamUrl && index < controller.mediaItemCount) {
                val mutable = _state.value.queue.toMutableList()
                mutable[index] = resolved
                _state.update { it.copy(queue = mutable, currentTrack = resolved) }
                controller.replaceMediaItem(index, resolved.toMediaItem(baseUrl))
            }
            if (index < controller.mediaItemCount) {
                controller.seekToDefaultPosition(index)
                controller.prepare()
                controller.play()
            }
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            val current = _state.value.currentTrack
            if (controller.playbackState == Player.STATE_IDLE && current != null) {
                retriedTrackIds.remove(current.id)
                scope.launch {
                    val resolved = repository.resolvePlayableTrack(current, forceRefresh = current.streamUrl.isNullOrBlank())
                    if (resolved.streamUrl.isNullOrBlank()) {
                        _state.update { it.copy(isBuffering = false, isPlaying = false) }
                        _playbackErrors.tryEmit("Audio stream unavailable for \"${current.title}\"")
                        return@launch
                    }
                    val baseUrl = sessionStore.getBaseUrl()
                    val idx = controller.currentMediaItemIndex
                    if (resolved.streamUrl != current.streamUrl && idx in _state.value.queue.indices) {
                        val mutable = _state.value.queue.toMutableList()
                        mutable[idx] = resolved
                        _state.update { it.copy(queue = mutable, currentTrack = resolved) }
                        controller.replaceMediaItem(idx, resolved.toMediaItem(baseUrl))
                    }
                    controller.prepare()
                    controller.play()
                }
            } else {
                controller.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        controller.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
        persistPositionNow()
    }

    fun skipNext() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            val nextIdx = controller.nextMediaItemIndex
            if (nextIdx in _state.value.queue.indices) {
                playQueueIndex(nextIdx)
            } else {
                controller.seekToNextMediaItem()
                controller.prepare()
                controller.play()
            }
        }
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3000L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            val prevIdx = controller.previousMediaItemIndex
            if (prevIdx in _state.value.queue.indices) {
                playQueueIndex(prevIdx)
            } else {
                controller.seekToPreviousMediaItem()
                controller.prepare()
                controller.play()
            }
        } else {
            controller.seekTo(0L)
        }
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val controller = mediaController ?: return
        val nextMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        controller.repeatMode = nextMode
    }

    fun stopAndClear() {
        playQueueJob?.cancel()
        mediaController?.stop()
        mediaController?.clearMediaItems()
        _state.update { PlaybackUiState() }
        scope.launch {
            sessionStore.savePlaybackSnapshot(emptyList(), 0, 0L, false, RepeatMode.OFF)
        }
    }

    private fun syncFromController() {
        val controller = mediaController ?: return
        val queue = _state.value.queue
        val idx = controller.currentMediaItemIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
        val track = queue.getOrNull(idx)
        val dur = controller.duration.takeIf { it > 0 }
            ?: track?.durationSec?.times(1000L)
            ?: 0L
        _state.update {
            it.copy(
                currentIndex = idx,
                currentTrack = track ?: it.currentTrack,
                isPlaying = controller.isPlaying,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = dur,
                shuffleEnabled = controller.shuffleModeEnabled,
                repeatMode = when (controller.repeatMode) {
                    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                    else -> RepeatMode.OFF
                }
            )
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            var tickCount = 0
            while (isActive) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it > 0 }
                        ?: _state.value.currentTrack?.durationSec?.times(1000L)
                        ?: _state.value.durationMs
                    _state.update { it.copy(positionMs = pos, durationMs = dur) }
                    tickCount++
                    if (tickCount % 10 == 0) {
                        sessionStore.updatePlaybackPosition(pos, controller.currentMediaItemIndex)
                    }
                } else if (controller != null && !controller.isPlaying) {
                    break
                }
                delay(500L)
            }
        }
    }

    private fun persistPositionNow() {
        if (isRestoringSnapshot) return
        val pos = mediaController?.currentPosition ?: _state.value.positionMs
        val idx = mediaController?.currentMediaItemIndex ?: _state.value.currentIndex
        scope.launch {
            sessionStore.updatePlaybackPosition(pos, idx)
        }
    }

    private fun persistQueueSnapshot() {
        if (isRestoringSnapshot) return
        val s = _state.value
        scope.launch {
            sessionStore.savePlaybackSnapshot(
                queue = s.queue,
                currentIndex = s.currentIndex,
                positionMs = s.positionMs,
                shuffleEnabled = s.shuffleEnabled,
                repeatMode = s.repeatMode
            )
        }
    }

    private fun maybeExtendRadioQueue() {
        val current = _state.value
        if (current.radioSourceTitle == null) return
        val track = current.currentTrack ?: return
        if (track.isLiveRadio) return
        if (current.queue.size - current.currentIndex <= 2) {
            scope.launch {
                val more = repository.fetchRadioForSong(track.id).getOrNull().orEmpty()
                val existingIds = _state.value.queue.map { it.id }.toSet()
                val fresh = more.filter { it.id !in existingIds }
                if (fresh.isNotEmpty()) {
                    val baseUrl = sessionStore.getBaseUrl()
                    _state.update { it.copy(queue = it.queue + fresh) }
                    mediaController?.addMediaItems(fresh.map { it.toMediaItem(baseUrl) })
                    persistQueueSnapshot()
                }
            }
        }
    }

    private fun RepeatMode.toPlayerRepeatMode(): Int = when (this) {
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
    }
}
