package com.example.player

import android.util.Log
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
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class ResolvedAudioStream(
    val url: String,
    val bitrateKbps: Int,
    val formatName: String,
    val videoTitle: String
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
                    "source=ON_DEVICE_NEWPIPE cache=HIT track='$title' format=${cached.formatName} bitrate=${cached.bitrateKbps}kbps resolveMs=${System.currentTimeMillis() - startedAtMs}"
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
                            "source=ON_DEVICE_NEWPIPE mode=DIRECT_ID track='$title' format=${stream.formatName} bitrate=${stream.bitrateKbps}kbps resolveMs=${System.currentTimeMillis() - startedAtMs}"
                        )
                        return@withContext Result.success(stream)
                    }
                    Log.w(TAG, "No compatible audio stream for videoId=$videoId, falling back to search")
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    lastError = t
                    Log.w(TAG, "Direct videoId extraction failed for '$title' ($videoId): ${t.message}")
                }
            }

            // Strategy 2: On-device search fallback "{title} {artist} audio".
            coroutineContext.ensureActive()
            val query = listOf(title.trim(), artist.trim(), "audio")
                .filter { it.isNotBlank() }
                .joinToString(" ")

            val searchExtractor = service.getSearchExtractor(query)
            searchExtractor.fetchPage()
            coroutineContext.ensureActive()

            val items = searchExtractor.initialPage.items
                .filterIsInstance<StreamInfoItem>()
                .filter { it.url.isNotBlank() }
                .filter { it.streamType != StreamType.LIVE_STREAM && it.streamType != StreamType.AUDIO_LIVE_STREAM }

            val rankedCandidates = rankSearchItems(title, artist, items).take(3)
            if (rankedCandidates.isEmpty()) {
                return@withContext Result.failure(
                    lastError ?: IOException("No playable search matches for '$query'")
                )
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
                            "source=ON_DEVICE_NEWPIPE mode=SEARCH track='$title' match='${candidate.name}' format=${stream.formatName} bitrate=${stream.bitrateKbps}kbps resolveMs=${System.currentTimeMillis() - startedAtMs}"
                        )
                        return@withContext Result.success(stream)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    lastError = t
                    Log.w(TAG, "Candidate extraction failed for '${candidate.name}': ${t.message}")
                }
            }

            Result.failure(lastError ?: IOException("No ExoPlayer-compatible audio stream found for '$title'"))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.e(
                TAG,
                "source=ON_DEVICE_NEWPIPE FAILED track='$title' resolveMs=${System.currentTimeMillis() - startedAtMs} err=${t.message}",
                t
            )
            Result.failure(t)
        }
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
            videoTitle = info.name.orEmpty()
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
        items: List<StreamInfoItem>
    ): List<StreamInfoItem> {
        val titleNorm = normalizeText(targetTitle)
        val titleTokens = titleNorm.split(' ').filter { it.length >= 2 }.toSet()
        val artistTokens = normalizeText(targetArtist).split(' ').filter { it.length >= 2 }.toSet()

        return items.sortedByDescending { item ->
            val nameNorm = normalizeText(item.name.orEmpty())
            val uploaderNorm = normalizeText(item.uploaderName.orEmpty())
            var score = 0

            if (titleNorm.isNotEmpty() && nameNorm.contains(titleNorm)) score += 60
            val nameTokens = nameNorm.split(' ').filter { it.length >= 2 }.toSet()
            score += titleTokens.intersect(nameTokens).size * 15
            score += artistTokens.count { token -> nameNorm.contains(token) || uploaderNorm.contains(token) } * 18

            // Slightly prefer official audio / topic uploads over covers, remixes, or shorts.
            if (nameNorm.contains("audio") || uploaderNorm.contains("topic")) score += 12
            if (nameNorm.contains("live") && !titleNorm.contains("live")) score -= 18
            if (nameNorm.contains("cover") && !titleNorm.contains("cover")) score -= 25
            if (nameNorm.contains("karaoke") && !titleNorm.contains("karaoke")) score -= 35
            if (item.duration in 1..45) score -= 40

            score
        }
    }

    private fun queryCacheKey(title: String, artist: String): String =
        "q:${normalizeText(title)}|${normalizeText(artist)}"

    private fun normalizeText(raw: String): String =
        raw.lowercase()
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    companion object {
        private const val TAG = "NaadaPlayback"
        private const val CACHE_TTL_MS = 2L * 60 * 60 * 1000L // 2 hours

        private val initLock = Any()

        @Volatile
        private var initialized = false
    }
}
