package com.example.data.remote

import android.net.Uri
import android.util.Log
import com.example.data.model.LyricLine
import com.example.player.StreamMatchValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class LyricsPayload(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLyrics: String? = null,
    val isInstrumental: Boolean = false,
    val errorMessage: String? = null
) {
    val isEmpty: Boolean
        get() = !isInstrumental && syncedLines.isEmpty() && plainLyrics.isNullOrBlank()
}

/**
 * Parses standard LRC timestamps (`[mm:ss.xx]`, `[mm:ss.xxx]`, `[mm:ss]`) including
 * multi-timestamp lines (`[00:12.34][01:45.67]Line text`) into timestamp-sorted [LyricLine] entries.
 */
object LrcParser {
    private val timeTagRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(lrcRaw: String?): List<LyricLine> {
        if (lrcRaw.isNullOrBlank()) return emptyList()
        val result = mutableListOf<LyricLine>()

        for (rawLine in lrcRaw.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val matches = timeTagRegex.findAll(line).toList()
            if (matches.isEmpty()) continue

            val text = line.replace(timeTagRegex, "").trim()
            if (text.isEmpty()) continue

            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = match.groupValues[3]
                val millis = when (fracRaw.length) {
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    3 -> fracRaw.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val totalMs = (minutes * 60_000L) + (seconds * 1_000L) + millis
                result.add(LyricLine(timeMs = totalMs, text = text))
            }
        }

        return result.sortedBy { it.timeMs }
    }
}

/**
 * Shared title/artist sanitization and candidate scoring helpers for LRCLib.
 * Pure Kotlin (no Android framework calls) so JVM unit tests verify behavior directly.
 */
object LrcLibMatcher {
    data class SanitizedQuery(
        val title: String,
        val artist: String
    )

    fun sanitize(rawTitle: String, rawArtist: String): SanitizedQuery {
        val cleanTitle = StreamMatchValidator.stripTitleNoise(rawTitle).ifBlank { rawTitle.trim() }
        val artistFromField = rawArtist
            .substringBefore(",")
            .substringBefore("&")
            .substringBefore(" feat.")
            .substringBefore(" ft.")
            .trim()
        val cleanArtist = if (
            artistFromField.isBlank() ||
            StreamMatchValidator.isPlaceholderArtist(artistFromField) ||
            StreamMatchValidator.isGenericLabelOrChannel(artistFromField)
        ) {
            StreamMatchValidator.extractArtistFromTitle(rawTitle)
        } else {
            artistFromField
        }
        return SanitizedQuery(title = cleanTitle, artist = cleanArtist)
    }

    /** Computes [0.0, 1.0] case/punctuation-insensitive title similarity. */
    fun titleSimilarity(requestedTitle: String, candidateTitle: String): Double {
        val reqNorm = StreamMatchValidator.normalizeWithoutParens(requestedTitle)
        val candNorm = StreamMatchValidator.normalizeWithoutParens(candidateTitle)
        if (reqNorm.isBlank() || candNorm.isBlank()) return 0.0
        if (reqNorm == candNorm) return 1.0
        if (candNorm.contains(reqNorm) || reqNorm.contains(candNorm)) {
            val minLen = minOf(reqNorm.length, candNorm.length).toDouble()
            val maxLen = maxOf(reqNorm.length, candNorm.length).toDouble()
            return (0.75 + 0.25 * (minLen / maxLen)).coerceIn(0.0, 1.0)
        }
        val reqTokens = reqNorm.split(' ').filter { it.length >= 2 }.toSet()
        val candTokens = candNorm.split(' ').filter { it.length >= 2 }.toSet()
        if (reqTokens.isEmpty() || candTokens.isEmpty()) return 0.0
        val overlap = reqTokens.intersect(candTokens).size.toDouble()
        val union = reqTokens.union(candTokens).size.toDouble()
        return if (union > 0.0) overlap / union else 0.0
    }

    fun scoreCandidate(
        requestedTitle: String,
        candidateTitle: String,
        requestedDurationSec: Double,
        candidateDurationSec: Double,
        hasSynced: Boolean,
        hasPlain: Boolean,
        isInstrumental: Boolean
    ): Int {
        val sim = titleSimilarity(requestedTitle, candidateTitle)
        var score = (sim * 100.0).toInt()

        if (sim < 0.35) {
            score -= 60
        }

        if (requestedDurationSec > 0.0 && candidateDurationSec > 0.0) {
            val diff = abs(candidateDurationSec - requestedDurationSec)
            score += when {
                diff <= 3.0 -> 50
                diff <= 10.0 -> 25
                diff <= 20.0 -> 5
                else -> -35
            }
        }

        score += when {
            hasSynced -> 45
            hasPlain -> 15
            isInstrumental -> 10
            else -> -100
        }
        return score
    }
}

/**
 * Fetches time-synced LRC, plain, and instrumental lyrics directly on-device from LRCLib:
 * - Stage 1: `GET /api/get` (exact cleaned title, artist, duration)
 * - Stage 2: `GET /api/search?track_name=...&artist_name=...`
 * - Stage 3: `GET /api/search?q=<cleaned_title>`
 * Respects HTTP 429 `Retry-After` and caches positive + negative results for the session.
 */
class LrcLibClient(baseClient: OkHttpClient) {

    private sealed interface FetchOutcome {
        data class Hit(val payload: LyricsPayload) : FetchOutcome
        data object Miss : FetchOutcome
        data class RateLimited(val retryAfterSeconds: Long) : FetchOutcome
        data class Error(val message: String) : FetchOutcome
    }

    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // In-memory session cache storing synced, plain, instrumental, AND negative (empty) hits.
    private val cache = ConcurrentHashMap<String, LyricsPayload>()

    @Volatile
    private var rateLimitedUntilMs: Long = 0L

    suspend fun fetchLyrics(
        trackId: String,
        title: String,
        artist: String,
        durationMs: Long,
        forceRefresh: Boolean = false
    ): LyricsPayload = withContext(Dispatchers.IO) {
        val sanitized = LrcLibMatcher.sanitize(title, artist)
        val normalizedKey = "q:${StreamMatchValidator.normalizeWithoutParens(sanitized.title)}|${StreamMatchValidator.normalize(sanitized.artist)}"

        if (!forceRefresh) {
            cache[trackId]?.let { return@withContext it }
            cache[normalizedKey]?.let {
                cache[trackId] = it
                return@withContext it
            }
        } else {
            cache.remove(trackId)
            cache.remove(normalizedKey)
        }

        if (sanitized.title.isBlank()) {
            return@withContext LyricsPayload()
        }

        val now = System.currentTimeMillis()
        if (now < rateLimitedUntilMs) {
            val waitSec = ((rateLimitedUntilMs - now) / 1000L).coerceAtLeast(1L)
            return@withContext LyricsPayload(errorMessage = "Rate limited by LRCLib — try again in ${waitSec}s")
        }

        // Stage 1: Exact match via /api/get
        val getOutcome = fetchExact(sanitized.title, sanitized.artist, durationMs)
        when (getOutcome) {
            is FetchOutcome.RateLimited -> {
                markRateLimited(getOutcome.retryAfterSeconds)
                return@withContext LyricsPayload(errorMessage = "Rate limited by LRCLib — try again in ${getOutcome.retryAfterSeconds}s")
            }
            is FetchOutcome.Hit -> {
                if (getOutcome.payload.syncedLines.isNotEmpty() || getOutcome.payload.isInstrumental) {
                    storeInCache(trackId, normalizedKey, getOutcome.payload)
                    return@withContext getOutcome.payload
                }
            }
            else -> Unit
        }
        val exactFallback = (getOutcome as? FetchOutcome.Hit)?.payload

        // Stage 2: Structured search via /api/search?track_name=<cleaned>&artist_name=<cleaned>
        val structuredOutcome = fetchSearch(
            url = buildStructuredSearchUrl(sanitized.title, sanitized.artist),
            requestedTitle = sanitized.title,
            durationMs = durationMs,
            stageLabel = "stage2"
        )
        if (structuredOutcome is FetchOutcome.RateLimited) {
            markRateLimited(structuredOutcome.retryAfterSeconds)
            val chosen = exactFallback ?: LyricsPayload(
                errorMessage = "Rate limited by LRCLib — try again in ${structuredOutcome.retryAfterSeconds}s"
            )
            if (exactFallback != null) storeInCache(trackId, normalizedKey, exactFallback)
            return@withContext chosen
        }
        val structuredHit = (structuredOutcome as? FetchOutcome.Hit)?.payload
        if (structuredHit != null && structuredHit.syncedLines.isNotEmpty()) {
            storeInCache(trackId, normalizedKey, structuredHit)
            return@withContext structuredHit
        }

        // Stage 3: Broad keyword search via /api/search?q=<cleaned_title>
        val broadHit = if (exactFallback == null && structuredHit == null) {
            val broadOutcome = fetchSearch(
                url = "https://lrclib.net/api/search?q=${Uri.encode(sanitized.title)}",
                requestedTitle = sanitized.title,
                durationMs = durationMs,
                stageLabel = "stage3"
            )
            if (broadOutcome is FetchOutcome.RateLimited) {
                markRateLimited(broadOutcome.retryAfterSeconds)
                return@withContext LyricsPayload(
                    errorMessage = "Rate limited by LRCLib — try again in ${broadOutcome.retryAfterSeconds}s"
                )
            }
            (broadOutcome as? FetchOutcome.Hit)?.payload
        } else {
            null
        }

        val chosen = when {
            structuredHit != null && structuredHit.syncedLines.isNotEmpty() -> structuredHit
            broadHit != null && broadHit.syncedLines.isNotEmpty() -> broadHit
            exactFallback != null && !exactFallback.isEmpty -> exactFallback
            structuredHit != null && !structuredHit.isEmpty -> structuredHit
            broadHit != null && !broadHit.isEmpty -> broadHit
            else -> LyricsPayload()
        }

        // Cache positive and negative ("not found") results for the session so we don't spam LRCLib.
        val hasHardNetworkError = chosen.isEmpty &&
            getOutcome is FetchOutcome.Error &&
            structuredOutcome is FetchOutcome.Error
        if (!hasHardNetworkError) {
            storeInCache(trackId, normalizedKey, chosen)
            chosen
        } else {
            LyricsPayload(errorMessage = "Couldn't reach LRCLib. Tap retry to try again.")
        }
    }

    private fun storeInCache(trackId: String, normalizedKey: String, payload: LyricsPayload) {
        cache[trackId] = payload
        cache[normalizedKey] = payload
    }

    private fun markRateLimited(retryAfterSeconds: Long) {
        val clamped = retryAfterSeconds.coerceIn(5L, 120L)
        rateLimitedUntilMs = System.currentTimeMillis() + clamped * 1_000L
        Log.w(TAG, "LRCLib HTTP 429 — backing off for ${clamped}s")
    }

    private fun buildStructuredSearchUrl(title: String, artist: String): String {
        val sb = StringBuilder("https://lrclib.net/api/search?track_name=")
            .append(Uri.encode(title))
        if (artist.isNotBlank()) {
            sb.append("&artist_name=").append(Uri.encode(artist))
        }
        return sb.toString()
    }

    private fun parseRetryAfterSeconds(header: String?): Long =
        header?.trim()?.toLongOrNull()?.coerceIn(5L, 120L) ?: 30L

    private fun fetchExact(title: String, artist: String, durationMs: Long): FetchOutcome {
        return try {
            val urlBuilder = StringBuilder("https://lrclib.net/api/get?track_name=")
                .append(Uri.encode(title))
            if (artist.isNotBlank()) {
                urlBuilder.append("&artist_name=").append(Uri.encode(artist))
            }
            if (durationMs > 1000L) {
                urlBuilder.append("&duration=").append(durationMs / 1000L)
            }
            val request = Request.Builder()
                .url(urlBuilder.toString())
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 429 -> FetchOutcome.RateLimited(
                        parseRetryAfterSeconds(response.header("Retry-After"))
                    )
                    response.code == 404 -> FetchOutcome.Miss
                    !response.isSuccessful -> FetchOutcome.Error("HTTP ${response.code}")
                    else -> {
                        val body = response.body?.string().orEmpty()
                        val payload = parsePayload(JSONObject(body))
                        if (payload.isEmpty) FetchOutcome.Miss else FetchOutcome.Hit(payload)
                    }
                }
            }
        } catch (err: Exception) {
            Log.d(TAG, "LRCLib /api/get error for '$title': ${err.message}")
            FetchOutcome.Error(err.message ?: "Network error")
        }
    }

    private fun fetchSearch(
        url: String,
        requestedTitle: String,
        durationMs: Long,
        stageLabel: String
    ): FetchOutcome {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 429 -> FetchOutcome.RateLimited(
                        parseRetryAfterSeconds(response.header("Retry-After"))
                    )
                    response.code == 404 -> FetchOutcome.Miss
                    !response.isSuccessful -> FetchOutcome.Error("HTTP ${response.code}")
                    else -> {
                        val body = response.body?.string().orEmpty()
                        val arr = JSONArray(body)
                        if (arr.length() == 0) return@use FetchOutcome.Miss

                        val targetSec = if (durationMs > 1000L) durationMs / 1000.0 else -1.0
                        var bestPayload: LyricsPayload? = null
                        var bestScore = Int.MIN_VALUE

                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val payload = parsePayload(obj)
                            if (payload.isEmpty) continue

                            val candidateTitle = obj.optString("trackName")
                                .ifBlank { obj.optString("name") }
                            val itemDuration = obj.optDouble("duration", -1.0)
                            val score = LrcLibMatcher.scoreCandidate(
                                requestedTitle = requestedTitle,
                                candidateTitle = candidateTitle,
                                requestedDurationSec = targetSec,
                                candidateDurationSec = itemDuration,
                                hasSynced = payload.syncedLines.isNotEmpty(),
                                hasPlain = !payload.plainLyrics.isNullOrBlank(),
                                isInstrumental = payload.isInstrumental
                            )
                            if (score > bestScore) {
                                bestScore = score
                                bestPayload = payload
                            }
                        }

                        if (bestPayload != null && bestScore > 0) {
                            Log.d(TAG, "LRCLib $stageLabel hit for '$requestedTitle' score=$bestScore synced=${bestPayload.syncedLines.isNotEmpty()} instrumental=${bestPayload.isInstrumental}")
                            FetchOutcome.Hit(bestPayload)
                        } else {
                            FetchOutcome.Miss
                        }
                    }
                }
            }
        } catch (err: Exception) {
            Log.d(TAG, "LRCLib $stageLabel error for '$requestedTitle': ${err.message}")
            FetchOutcome.Error(err.message ?: "Network error")
        }
    }

    private fun parsePayload(obj: JSONObject): LyricsPayload {
        val isInstrumental = obj.optBoolean("instrumental", false)
        val syncedRaw = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plainRaw = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        return LyricsPayload(
            syncedLines = LrcParser.parse(syncedRaw),
            plainLyrics = plainRaw,
            isInstrumental = isInstrumental
        )
    }

    companion object {
        private const val TAG = "NaadaPlayback"
        const val USER_AGENT = "Naada/0.0.4 (https://github.com/KishanGollamudi/Android-music-app)"
    }
}
