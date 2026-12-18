package com.example.player

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.MehfilApplication
import com.example.data.local.SecureSessionStore
import com.example.data.model.Track
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException

private class UnplayableStreamException(message: String) : IOException(message)

@OptIn(UnstableApi::class)
class MehfilPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        val app = application as MehfilApplication
        val container = app.container

        val baseHttpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setUserAgent(
                "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 Mehfil-Android/1.0"
            )

        // Attach Cookie/Bearer auth headers ONLY for requests targeting the mehfil-fm backend host
        val hostScopedFactory = DataSource.Factory {
            val delegate = baseHttpFactory.createDataSource()
            object : DataSource {
                override fun addTransferListener(transferListener: TransferListener) {
                    delegate.addTransferListener(transferListener)
                }

                override fun open(dataSpec: DataSpec): Long {
                    val targetSpec = if (dataSpec.uri.scheme == "mehfil" && dataSpec.uri.host == "resolve") {
                        val trackId = Uri.decode(dataSpec.uri.pathSegments.firstOrNull().orEmpty())
                        val cachedTrack = container.repository.getCachedTrack(trackId)
                            ?: Track(id = trackId, title = "", artist = "")
                        val resolved = runBlocking(Dispatchers.IO) {
                            container.repository.resolvePlayableTrack(cachedTrack)
                        }
                        val baseUrl = container.authInterceptor.cachedBaseUrl
                            .ifBlank { SecureSessionStore.DEFAULT_BASE_URL }
                        val resolvedUriStr = resolved.resolvedStreamUrl(baseUrl)
                            ?: throw UnplayableStreamException("Audio stream unavailable for track $trackId")
                        dataSpec.buildUpon().setUri(Uri.parse(resolvedUriStr)).build()
                    } else {
                        dataSpec
                    }

                    val mehfilHost = container.authInterceptor.cachedBaseUrl.toHttpUrlOrNull()?.host
                        ?: SecureSessionStore.DEFAULT_BASE_URL.toHttpUrlOrNull()?.host
                    val reqHost = targetSpec.uri.host
                    val enrichedSpec = if (mehfilHost != null && reqHost != null &&
                        reqHost.equals(mehfilHost, ignoreCase = true)
                    ) {
                        val headers = HashMap(targetSpec.httpRequestHeaders)
                        container.cookieJar.getCookieHeader()?.let { headers["Cookie"] = it }
                        container.authInterceptor.cachedToken?.takeIf { it.isNotBlank() }?.let { token ->
                            headers["Authorization"] = "Bearer $token"
                        }
                        targetSpec.buildUpon().setHttpRequestHeaders(headers).build()
                    } else {
                        targetSpec
                    }
                    return try {
                        delegate.open(enrichedSpec)
                    } catch (e: Exception) {
                        android.util.Log.e("MehfilPlayer", "DataSource open failed uri=${enrichedSpec.uri}", e)
                        throw e
                    }
                }

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    return delegate.read(buffer, offset, length)
                }

                override fun getUri(): Uri? = delegate.uri

                override fun getResponseHeaders(): Map<String, List<String>> = delegate.responseHeaders

                override fun close() = delegate.close()
            }
        }

        val noRetry404Policy = object : DefaultLoadErrorHandlingPolicy() {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val ex = loadErrorInfo.exception
                if (ex is UnplayableStreamException) return C.TIME_UNSET
                if (ex is HttpDataSource.InvalidResponseCodeException &&
                    (ex.responseCode == 404 || ex.responseCode == 403 || ex.responseCode == 410)
                ) {
                    return C.TIME_UNSET
                }
                return super.getRetryDelayMsFor(loadErrorInfo)
            }
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(hostScopedFactory)
            .setLoadErrorHandlingPolicy(noRetry404Policy)

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            1001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .setCallback(object : MediaSession.Callback {
                override fun onPlaybackResumption(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                    serviceScope.launch {
                        val snapshot = container.sessionStore.getPlaybackSnapshot()
                        val baseUrl = container.sessionStore.getBaseUrl()
                        if (snapshot.queue.isEmpty()) {
                            future.set(
                                MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
                            )
                        } else {
                            val sanitized = snapshot.queue.map { tr ->
                                if (tr.streamUrl?.contains("/api/stream/") == true) tr.copy(streamUrl = null) else tr
                            }
                            container.repository.cacheTracks(sanitized)
                            val items = sanitized.map { it.toMediaItem(baseUrl) }
                            val index = snapshot.currentIndex.coerceIn(0, items.lastIndex)
                            future.set(
                                MediaSession.MediaItemsWithStartPosition(
                                    items,
                                    index,
                                    snapshot.positionMs
                                )
                            )
                        }
                    }
                    return future
                }
            })
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = mediaSession?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun Track.toMediaItem(baseUrl: String): MediaItem {
            val streamUri = resolvedStreamUrl(baseUrl)
                ?: "mehfil://resolve/${Uri.encode(id)}"
            val artUri = resolvedArtworkUrl(baseUrl)?.let { Uri.parse(it) }
            val extras = Bundle().apply {
                putString("track_id", id)
                putString("album_id", albumId)
                putString("artist_id", artistId)
                putInt("duration_sec", durationSec)
                putBoolean("is_live_radio", isLiveRadio)
                putString("radio_tag", radioTag)
            }
            val metadata = MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(artUri)
                .setExtras(extras)
                .build()

            return MediaItem.Builder()
                .setMediaId(id)
                .setUri(streamUri)
                .setMediaMetadata(metadata)
                .build()
        }
    }
}
