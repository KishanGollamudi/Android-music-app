package com.example.data.remote

import android.net.Uri
import android.util.Log
import com.example.data.model.LyricLine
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
    val plainLyrics: String? = null
) {
    val isEmpty: Boolean
        get() = syncedLines.isEmpty() && plainLyrics.isNullOrBlank()
}

/**
 * Parses standard LRC timestamps (`[mm:ss.xx]`, `[mm:ss.xxx]`, `[mm:ss]`) into sorted [LyricLine] entries.
 */
object LrcParser {
    private val timeTagRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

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
 * Fetches time-synced LRC (and plain fallback) lyrics directly on-device from LRCLib
 * with an in-memory per-track cache.
 */
class LrcLibClient(baseClient: OkHttpClient) {

    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val cache = ConcurrentHashMap<String, LyricsPayload>()

    suspend fun fetchLyrics(
        trackId: String,
        title: String,
        artist: String,
        durationMs: Long
    ): LyricsPayload = withContext(Dispatchers.IO) {
        cache[trackId]?.let { return@withContext it }

        val cleanTitle = cleanQueryPart(title)
        val cleanArtist = cleanQueryPart(artist.substringBefore(",").substringBefore("&"))
        if (cleanTitle.isBlank()) {
            return@withContext LyricsPayload()
        }

        // 1. Try exact lookup via /api/get
        val getPayload = fetchExact(cleanTitle, cleanArtist, durationMs)
        if (getPayload != null && getPayload.syncedLines.isNotEmpty()) {
            cache[trackId] = getPayload
            return@withContext getPayload
        }

        // 2. Fallback to /api/search picking the closest match (preferring synced LRC).
        val searchPayload = fetchSearch(cleanTitle, cleanArtist, durationMs)
        val chosen = when {
            searchPayload != null && searchPayload.syncedLines.isNotEmpty() -> searchPayload
            getPayload != null && !getPayload.isEmpty -> getPayload
            searchPayload != null && !searchPayload.isEmpty -> searchPayload
            else -> LyricsPayload()
        }

        cache[trackId] = chosen
        chosen
    }

    private fun fetchExact(title: String, artist: String, durationMs: Long): LyricsPayload? {
        return runCatching {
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
                .header("User-Agent", "Naada-Android/1.0 (https://github.com)")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                parsePayload(JSONObject(body))
            }
        }.onFailure { err ->
            Log.d(TAG, "LRCLib /api/get miss for '$title': ${err.message}")
        }.getOrNull()
    }

    private fun fetchSearch(title: String, artist: String, durationMs: Long): LyricsPayload? {
        return runCatching {
            val urlBuilder = StringBuilder("https://lrclib.net/api/search?track_name=")
                .append(Uri.encode(title))
            if (artist.isNotBlank()) {
                urlBuilder.append("&artist_name=").append(Uri.encode(artist))
            }
            val request = Request.Builder()
                .url(urlBuilder.toString())
                .header("User-Agent", "Naada-Android/1.0 (https://github.com)")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                val arr = JSONArray(body)
                if (arr.length() == 0) return@use null

                val targetSec = if (durationMs > 1000L) durationMs / 1000.0 else -1.0
                var bestPayload: LyricsPayload? = null
                var bestScore = Int.MIN_VALUE

                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val payload = parsePayload(obj)
                    if (payload.isEmpty) continue

                    var score = 0
                    if (payload.syncedLines.isNotEmpty()) score += 100
                    val itemDuration = obj.optDouble("duration", -1.0)
                    if (targetSec > 0 && itemDuration > 0) {
                        val diff = abs(itemDuration - targetSec)
                        score += when {
                            diff <= 3.0 -> 40
                            diff <= 10.0 -> 20
                            diff <= 30.0 -> 0
                            else -> -25
                        }
                    }
                    if (score > bestScore) {
                        bestScore = score
                        bestPayload = payload
                    }
                }
                bestPayload
            }
        }.onFailure { err ->
            Log.d(TAG, "LRCLib /api/search miss for '$title': ${err.message}")
        }.getOrNull()
    }

    private fun parsePayload(obj: JSONObject): LyricsPayload {
        val syncedRaw = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plainRaw = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        return LyricsPayload(
            syncedLines = LrcParser.parse(syncedRaw),
            plainLyrics = plainRaw
        )
    }

    private fun cleanQueryPart(raw: String): String =
        raw.replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    companion object {
        private const val TAG = "NaadaPlayback"
    }
}
