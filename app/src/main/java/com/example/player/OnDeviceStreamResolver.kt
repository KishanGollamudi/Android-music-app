package com.example.player

import android.util.Log
import com.example.data.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request as OkHttpRequest
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NewPipeRequest
import org.schabi.newpipe.extractor.downloader.Response as NewPipeResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

import kotlin.math.abs

data class ResolvedAudioStream(
    val url: String,
    val bitrateKbps: Int,
    val formatName: String,
    val videoTitle: String,
    val matchedChannel: String = "",
    val matchedDurationSec: Long = 0L
)

/**
 * OkHttp-backed [Downloader] bridge required by NewPipeExtractor.
 */
class OkHttpNewPipeDownloader(
    private val client: OkHttpClient = defaultClient()
) : Downloader() {

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: NewPipeRequest): NewPipeResponse {
        val method = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBuilder = OkHttpRequest.Builder().url(url)

        var hasUserAgent = false
        for ((name, values) in headers) {
            if (name.equals("User-Agent", ignoreCase = true)) {
                hasUserAgent = true
            }
            if (values.size > 1) {
                requestBuilder.removeHeader(name)
                values.forEach { value -> requestBuilder.addHeader(name, value) }
            } else if (values.size == 1) {
                requestBuilder.header(name, values[0])
            }
        }
        if (!hasUserAgent) {
            requestBuilder.header("User-Agent", DEFAULT_USER_AGENT)
        }

        val body = dataToSend?.toRequestBody(contentType = null, offset = 0, byteCount = dataToSend.size)
        when (method.uppercase()) {
            "GET" -> requestBuilder.get()
            "HEAD" -> requestBuilder.head()
            "POST" -> requestBuilder.post(body ?: ByteArray(0).toRequestBody(null, 0, 0))
            else -> requestBuilder.method(method, body)
        }

        client.newCall(requestBuilder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("Rate limited (HTTP 429)", url)
            }
            val responseBody = response.body?.string()
            val latestUrl = response.request.url.toString()
            return NewPipeResponse(
                response.code,
                response.message,
                response.headers.toMultimap(),
                responseBody,
                latestUrl
            )
        }
    }

    companion object {
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

        fun defaultClient(baseClient: OkHttpClient = OkHttpClient()): OkHttpClient =
            baseClient.newBuilder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
    }
}

/**
 * Resolves direct ExoPlayer-compatible audio-only stream URLs on-device using NewPipeExtractor,
 * eliminating YouTube WebView embed blocks (Error 101/150/152/153) for international tracks.
 */
class OnDeviceStreamResolver(
    private val downloader: Downloader = OkHttpNewPipeDownloader()
) {
    private data class CacheEntry(
        val stream: ResolvedAudioStream,
        val expiresAtMs: Long
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    fun ensureInitialized() {
        if (initialized) return
        synchronized(initLock) {
            if (!initialized) {
                NewPipe.init(downloader)
                initialized = true
                Log.d(TAG, "NewPipeExtractor initialized")
            }
        }
    }

    fun invalidate(title: String, artist: String, videoId: String? = null) {
        if (!videoId.isNullOrBlank()) {
            cache.remove("yt:$videoId")
        }
        cache.remove(queryCacheKey(title, artist))
    }

    /**
     * Resolves the highest-bitrate ExoPlayer-compatible audio-only stream on [Dispatchers.IO].
     * Uses an in-memory cache with a 2-hour TTL for instant repeat playback.
     */
    suspend fun resolve(
        title: String,
        artist: String,
        videoId: String? = null,
        targetDurationMs: Long = 0L,
        forceRefresh: Boolean = false
    ): Result<ResolvedAudioStream> = withContext(Dispatchers.IO) {
        val startedAtMs = System.currentTimeMillis()
        val ytKey = videoId?.takeIf { it.isNotBlank() }?.let { "yt:$it" }
        val qKey = queryCacheKey(title, artist)

        if (!forceRefresh) {
            val cached = getValidCached(ytKey) ?: getValidCached(qKey)
            if (cached != null) {
                Log.d(
                    TAG,
                    "source=ON_DEVICE_NEWPIPE cache=HIT matchedTitle='${cached.videoTitle}' matchedChannel='${cached.matchedChannel}' matchedDurationSec=${cached.matchedDurationSec} format=${cached.formatName} bitrate=${cached.bitrateKbps}kbps resolveMs=${System.currentTimeMillis() - startedAtMs}"
                )
                return@withContext Result.success(cached)
            }
        } else {
            invalidate(title, artist, videoId)
        }

        try {
            ensureInitialized()
            val service = ServiceList.YouTube
            var lastError: Throwable? = null

            // Strategy 1: Direct extraction when backend supplied a YouTube videoId.
            if (!videoId.isNullOrBlank()) {
                coroutineContext.ensureActive()
                try {
                    val directUrl = "https://www.youtube.com/watch?v=$videoId"
                    val info = StreamInfo.getInfo(service, directUrl)
                    val stream = pickBestAudioStream(info)
                    if (stream != null) {
                        cacheStream(stream, ytKey, qKey)
                        Log.d(
                            TAG,
                            "source=ON_DEVICE_NEWPIPE mode=DIRECT_ID matchedTitle='${stream.videoTitle}' matchedChannel='${stream.matchedChannel}' matchedDurationSec=${stream.matchedDurationSec} format=${stream.formatName} bitrate=${stream.bitrateKbps}kbps resolveMs=${System.currentTimeMillis() - startedAtMs}"
                        )
                        return@withContext Result.success(stream)
                    }
                    Log.w(TAG, "No compatible audio stream for videoId=$videoId, falling back to search")
                } catch (ce: CancellationException) {
                    throw ce
                } catch (bot: Throwable) {
                    if (isBotBlockedError(bot)) {
                        Log.w(TAG, "source=ON_DEVICE_NEWPIPE BOT_BLOCKED mode=DIRECT_ID track='$title' (${bot.message})")
                        return@withContext Result.failure(bot)
                    }
                    lastError = bot
                    Log.w(TAG, "Direct videoId extraction failed for '$title' ($videoId): ${bot.message}")
                }
            }

            // Strategy 2: Scored search — strip YouTube noise tags and pipe suffixes, extract singer if artist is a label.
            val coreTitle = StreamMatchValidator.stripTitleNoise(title).ifBlank { title.trim() }
            val primaryArtist = StreamMatchValidator.extractPrimaryArtist(artist)
                .ifBlank { StreamMatchValidator.extractArtistFromTitle(title) }
            val baseParts = listOf(coreTitle, primaryArtist).filter { it.isNotBlank() }
            val queries = listOf(
                (baseParts + listOf("official", "audio")).joinToString(" "),
                (baseParts + listOf("topic")).joinToString(" ")
            ).distinct()

            for (query in queries) {
                coroutineContext.ensureActive()
                try {
                    val searchExtractor = service.getSearchExtractor(query)
                    searchExtractor.fetchPage()
                    coroutineContext.ensureActive()

                    val rawItems = searchExtractor.initialPage.items
                        .filterIsInstance<StreamInfoItem>()
                        .filter { it.url.isNotBlank() }
                        .filter { it.streamType != StreamType.LIVE_STREAM && it.streamType != StreamType.AUDIO_LIVE_STREAM }
                        .take(8)

                    val rankedCandidates = rankSearchItems(
                        targetTitle = title,
                        targetArtist = artist,
                        targetDurationMs = targetDurationMs,
                        items = rawItems
                    ).take(4)

                    if (rankedCandidates.isEmpty()) {
                        Log.d(TAG, "No suitable candidates for query='$query' — trying fallback if available")
                        continue
                    }

                    for (candidate in rankedCandidates) {
                        coroutineContext.ensureActive()
                        try {
                            val info = StreamInfo.getInfo(service, candidate.url)
                            val stream = pickBestAudioStream(info)
                            if (stream != null) {
                                cacheStream(stream, ytKey, qKey)
                                Log.d(
                                    TAG,
                                    "source=ON_DEVICE_NEWPIPE mode=SEARCH query='$query' matchedTitle='${stream.videoTitle}' matchedChannel='${stream.matchedChannel}' matchedDurationSec=${stream.matchedDurationSec} format=${stream.formatName} bitrate=${stream.bitrateKbps}kbps resolveMs=${System.currentTimeMillis() - startedAtMs}"
                                )
                                return@withContext Result.success(stream)
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            if (isBotBlockedError(t)) {
                                Log.w(
                                    TAG,
                                    "source=ON_DEVICE_NEWPIPE BOT_BLOCKED mode=SEARCH track='$title' candidate='${candidate.name}' resolveMs=${System.currentTimeMillis() - startedAtMs}"
                                )
                                return@withContext Result.failure(t)
                            }
                            lastError = t
                            Log.w(TAG, "Candidate extraction failed for '${candidate.name}': ${t.message}")
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    if (isBotBlockedError(t)) {
                        Log.w(
                            TAG,
                            "source=ON_DEVICE_NEWPIPE BOT_BLOCKED query='$query' track='$title' resolveMs=${System.currentTimeMillis() - startedAtMs}"
                        )
                        return@withContext Result.failure(t)
                    }
                    lastError = t
                    Log.w(TAG, "YouTube search failed for query='$query': ${t.message}")
                }
            }

            Result.failure(lastError ?: IOException("No ExoPlayer-compatible audio stream found for '$title'"))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (isBotBlockedError(t)) {
                Log.w(
                    TAG,
                    "source=ON_DEVICE_NEWPIPE BOT_BLOCKED track='$title' resolveMs=${System.currentTimeMillis() - startedAtMs} err=${t.message}"
                )
            } else {
                Log.w(
                    TAG,
                    "source=ON_DEVICE_NEWPIPE unavailable track='$title' resolveMs=${System.currentTimeMillis() - startedAtMs} err=${t.message}"
                )
            }
            Result.failure(t)
        }
    }

    /**
     * Performs an unauthenticated on-device YouTube track search via NewPipeExtractor
     * as a fallback when the backend Search API is unavailable or returns 401.
     */
    suspend fun searchTracks(query: String, limit: Int = 20): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext Result.success(emptyList())
            try {
                ensureInitialized()
                val searchExtractor = ServiceList.YouTube.getSearchExtractor(trimmed)
                searchExtractor.fetchPage()
                coroutineContext.ensureActive()

                val tracks = searchExtractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .filter { it.url.isNotBlank() }
                    .filter { it.streamType != StreamType.LIVE_STREAM && it.streamType != StreamType.AUDIO_LIVE_STREAM }
                    .mapNotNull { item ->
                        val videoId = extractYouTubeVideoId(item.url) ?: return@mapNotNull null
                        val title = item.name.orEmpty().trim()
                        if (title.isBlank()) return@mapNotNull null
                        val artwork = item.thumbnails
                            .maxByOrNull { it.width * it.height }
                            ?.url
                            .orEmpty()
                            .ifBlank { item.thumbnails.lastOrNull()?.url.orEmpty() }
                        Track(
                            id = videoId,
                            title = title,
                            artist = item.uploaderName.orEmpty().trim().ifBlank { "YouTube" },
                            album = "",
                            artworkUrl = artwork,
                            durationMs = item.duration.coerceAtLeast(0L) * 1000L,
                            source = "youtube"
                        )
                    }
                    .distinctBy { it.id }
                    .take(limit)

                Log.d(TAG, "source=ON_DEVICE_NEWPIPE_SEARCH query='$trimmed' results=${tracks.size}")
                Result.success(tracks)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "source=ON_DEVICE_NEWPIPE_SEARCH failed query='$trimmed' err=${t.message}")
                Result.failure(t)
            }
        }

    private fun extractYouTubeVideoId(url: String): String? {
        YOUTUBE_V_PARAM.find(url)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { return it }
        YOUTUBE_SHORT_URL.find(url)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { return it }
        return null
    }

    private fun getValidCached(key: String?): ResolvedAudioStream? {
        if (key == null) return null
        val entry = cache[key] ?: return null
        return if (System.currentTimeMillis() < entry.expiresAtMs) {
            entry.stream
        } else {
            cache.remove(key)
            null
        }
    }

    private fun cacheStream(stream: ResolvedAudioStream, ytKey: String?, qKey: String) {
        val entry = CacheEntry(
            stream = stream,
            expiresAtMs = System.currentTimeMillis() + CACHE_TTL_MS
        )
        if (ytKey != null) cache[ytKey] = entry
        cache[qKey] = entry
    }

    private fun pickBestAudioStream(info: StreamInfo): ResolvedAudioStream? {
        val candidates = info.audioStreams
            .filter { !it.content.isNullOrBlank() && it.isUrl }

        if (candidates.isEmpty()) return null

        val best = candidates.maxWithOrNull(
            compareBy<AudioStream> { formatPriority(it) }
                .thenBy { effectiveBitrate(it) }
        ) ?: return null

        val formatLabel = listOfNotNull(
            best.format?.suffix?.uppercase()?.takeIf { it.isNotBlank() },
            best.format?.mimeType?.takeIf { it.isNotBlank() }
        ).joinToString(" ").ifBlank { "AUDIO" }

        return ResolvedAudioStream(
            url = best.content,
            bitrateKbps = effectiveBitrate(best),
            formatName = formatLabel,
            videoTitle = info.name.orEmpty(),
            matchedChannel = info.uploaderName.orEmpty(),
            matchedDurationSec = info.duration.coerceAtLeast(0L)
        )
    }

    private fun formatPriority(stream: AudioStream): Int {
        val meta = listOfNotNull(
            stream.format?.name,
            stream.format?.suffix,
            stream.format?.mimeType
        ).joinToString(" ").lowercase()

        return when {
            meta.contains("m4a") || meta.contains("mp4a") || meta.contains("mp4") -> 3
            meta.contains("opus") || meta.contains("webm") -> 2
            else -> 1
        }
    }

    private fun effectiveBitrate(stream: AudioStream): Int {
        val avg = stream.averageBitrate
        if (avg > 0) return avg
        val raw = stream.bitrate
        return if (raw > 1000) raw / 1000 else raw
    }

    private fun rankSearchItems(
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
        items: List<StreamInfoItem>
    ): List<StreamInfoItem> {
        val reqTitleFull = StreamMatchValidator.normalize(targetTitle)
        val reqTitleCore = StreamMatchValidator.normalizeWithoutParens(targetTitle)
        val resolvedArtist = StreamMatchValidator.extractPrimaryArtist(targetArtist)
            .ifBlank { StreamMatchValidator.extractArtistFromTitle(targetTitle) }
        val primaryArtistNorm = StreamMatchValidator.normalize(resolvedArtist)
        val targetDurationSec = if (targetDurationMs > 0L) targetDurationMs / 1000L else 0L

        val scored = items.mapNotNull { item ->
            val rawName = item.name.orEmpty()
            val rawUploader = item.uploaderName.orEmpty()
            val nameFull = StreamMatchValidator.normalize(rawName)
            val uploaderNorm = StreamMatchValidator.normalize(rawUploader)
            var score = 0

            // Title match gate: avoid picking an unrelated track from the same artist's Topic channel.
            val titleMatched = StreamMatchValidator.titleMatches(targetTitle, rawName)
            if (!titleMatched) {
                score -= 80
            }

            // +50 pts: Channel ends in "- Topic" (YouTube Music official studio audio).
            val isTopicChannel = rawUploader.trim().endsWith("- Topic", ignoreCase = true) ||
                uploaderNorm.endsWith(" topic")
            if (isTopicChannel) {
                score += 50
            }

            // +30 pts: Channel/uploader contains the normalized primaryArtist name.
            if (primaryArtistNorm.isNotEmpty() && uploaderNorm.contains(primaryArtistNorm)) {
                score += 30
            }

            // +20 pts: Duration is within ±8 seconds of requested.durationSec.
            val candSec = item.duration
            if (targetDurationSec > 0L && candSec > 0L &&
                abs(candSec - targetDurationSec) <= StreamMatchValidator.MAX_DURATION_DIFF_SEC
            ) {
                score += 20
            } else if (candSec in 1..45) {
                score -= 100
            }

            // -100 pts (reject): Title contains cover/karaoke/live/reaction/shorts/1 hour/slowed/
            // sped up/remix/ringtone/8d unless in the requested title.
            val hasRejectedTerm = StreamMatchValidator.youtubeRejectedTerms.any { term ->
                StreamMatchValidator.containsWholePhrase(nameFull, term) &&
                    !StreamMatchValidator.containsWholePhrase(reqTitleFull, term)
            }
            if (hasRejectedTerm) {
                score -= 100
            }

            Log.d(
                TAG,
                "Candidate score=$score title='$rawName' channel='$rawUploader' durationSec=$candSec targetTitle='$reqTitleCore' targetArtist='$primaryArtistNorm' targetDurationSec=$targetDurationSec"
            )

            // Only accept strictly positive scores.
            if (score > 0) Pair(item, score) else null
        }

        return scored.sortedByDescending { it.second }.map { it.first }
    }

    private fun queryCacheKey(title: String, artist: String): String =
        "q:${StreamMatchValidator.normalizeWithoutParens(title)}|${StreamMatchValidator.normalize(artist)}"

    companion object {
        private const val TAG = "NaadaPlayback"
        private const val CACHE_TTL_MS = 2L * 60 * 60 * 1000L // 2 hours
        private val YOUTUBE_V_PARAM = Regex("""[?&]v=([A-Za-z0-9_-]{6,})""")
        private val YOUTUBE_SHORT_URL = Regex("""(?:youtu\.be|youtube\.com/(?:shorts|embed|live))/([A-Za-z0-9_-]{6,})""")

        private val initLock = Any()

        @Volatile
        private var initialized = false

        fun isBotBlockedError(error: Throwable?): Boolean {
            if (error == null) return false
            if (error is SignInConfirmNotBotException || error is ReCaptchaException) return true
            val msg = error.message.orEmpty()
            return msg.contains("Sign in to confirm that you're not a bot", ignoreCase = true) ||
                msg.contains("LOGIN_REQUIRED", ignoreCase = true) ||
                isBotBlockedError(error.cause)
        }
    }
}
