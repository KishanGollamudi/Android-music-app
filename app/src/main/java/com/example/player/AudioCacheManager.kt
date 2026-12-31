package com.example.player

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.TreeSet

/**
 * Dynamic LRU [CacheEvictor] whose [maxBytes] cap can be updated at runtime from Settings
 * without recreating the underlying [SimpleCache].
 */
@androidx.annotation.OptIn(UnstableApi::class)
class DynamicLruCacheEvictor(@Volatile var maxBytes: Long) : CacheEvictor {
    private val leastRecentlyUsed = TreeSet<CacheSpan>(Comparator { lhs, rhs ->
        val lastTouchDiff = lhs.lastTouchTimestamp - rhs.lastTouchTimestamp
        if (lastTouchDiff == 0L) lhs.compareTo(rhs)
        else if (lastTouchDiff < 0L) -1 else 1
    })
    private var currentSize: Long = 0L

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() {
        // Spans are reported via onSpanAdded during SimpleCache initialization.
    }

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != -1L) {
            evictCache(cache, length)
        }
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        leastRecentlyUsed.add(span)
        currentSize += span.length
        evictCache(cache, 0L)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        leastRecentlyUsed.remove(span)
        currentSize -= span.length
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    fun enforceLimit(cache: Cache, newMaxBytes: Long) {
        maxBytes = newMaxBytes
        evictCache(cache, 0L)
    }

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        val cap = maxBytes.coerceAtLeast(32L * 1024L * 1024L)
        while (currentSize + requiredSpace > cap && leastRecentlyUsed.isNotEmpty()) {
            val oldest = leastRecentlyUsed.first() ?: break
            try {
                cache.removeSpan(oldest)
            } catch (_: Exception) {
                leastRecentlyUsed.remove(oldest)
            }
        }
    }
}

/**
 * Manages a single app-wide Media3 [SimpleCache] + [CacheDataSource.Factory] for offline
 * audio playback and manual track pinning keyed by `track.id` (surviving expiring CDN/stream URLs).
 */
@androidx.annotation.OptIn(UnstableApi::class)
class AudioCacheManager private constructor(context: Context, initialCapMb: Int) {

    private val cacheDir = File(context.applicationContext.filesDir, CACHE_DIR_NAME)
    private val databaseProvider = StandaloneDatabaseProvider(context.applicationContext)
    private val evictor = DynamicLruCacheEvictor(initialCapMb.toLong() * MB)

    val simpleCache: SimpleCache = SimpleCache(cacheDir, evictor, databaseProvider)

    private val upstreamFactory: DefaultHttpDataSource.Factory = DefaultHttpDataSource.Factory()
        .setUserAgent("Naada-Android/1.0")
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(10_000)
        .setReadTimeoutMs(15_000)

    fun buildCacheDataSourceFactory(): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(simpleCache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    fun setMaxCacheSizeMb(capMb: Int) {
        val clamped = capMb.coerceIn(128, 2048)
        runCatching {
            evictor.enforceLimit(simpleCache, clamped.toLong() * MB)
        }
    }

    fun getCacheSizeBytes(): Long = runCatching { simpleCache.cacheSpace }.getOrDefault(0L)

    fun getCacheSizeMb(): Float = getCacheSizeBytes() / MB.toFloat()

    /**
     * Sums cached bytes for keys NOT in [pinnedIds], so users see reclaimable streaming cache.
     */
    fun getNonPinnedCacheSizeBytes(pinnedIds: Set<String>): Long = runCatching {
        simpleCache.keys
            .filter { it !in pinnedIds }
            .sumOf { key ->
                simpleCache.getCachedSpans(key).sumOf { span -> span.length.coerceAtLeast(0L) }
            }
    }.getOrDefault(0L)

    fun isTrackCached(trackId: String): Boolean = runCatching {
        simpleCache.getCachedSpans(trackId).isNotEmpty()
    }.getOrDefault(false)

    /**
     * Clears non-pinned streaming cache entries while preserving every track ID in [pinnedIds].
     * Returns the approximate number of bytes freed.
     */
    suspend fun clearNonPinnedCache(pinnedIds: Set<String>): Long = withContext(Dispatchers.IO) {
        val beforeBytes = getNonPinnedCacheSizeBytes(pinnedIds)
        runCatching {
            val removableKeys = simpleCache.keys.filter { it !in pinnedIds }
            removableKeys.forEach { key ->
                runCatching { simpleCache.removeResource(key) }
            }
        }.onFailure { err ->
            Log.w(TAG, "Error clearing non-pinned audio cache: ${err.message}")
        }
        val afterBytes = getNonPinnedCacheSizeBytes(pinnedIds)
        (beforeBytes - afterBytes).coerceAtLeast(0L)
    }

    suspend fun clearAll(): Unit = withContext(Dispatchers.IO) {
        runCatching {
            val keys = simpleCache.keys.toList()
            keys.forEach { key ->
                runCatching { simpleCache.removeResource(key) }
            }
        }.onFailure { err ->
            Log.w(TAG, "Error clearing audio cache: ${err.message}")
        }
    }

    suspend fun removeTrack(trackId: String): Unit = withContext(Dispatchers.IO) {
        runCatching { simpleCache.removeResource(trackId) }
    }

    /**
     * Downloads and caches an audio stream for offline playback keyed by [trackId].
     */
    suspend fun pinTrack(trackId: String, streamUrl: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val dataSpec = DataSpec.Builder()
                .setUri(streamUrl.toUri())
                .setKey(trackId)
                .build()
            val cacheDataSource = buildCacheDataSourceFactory().createDataSource()
            val writer = CacheWriter(cacheDataSource, dataSpec, ByteArray(DEFAULT_BUFFER_SIZE), null)
            writer.cache()
            Log.d(TAG, "Pinned track '$trackId' into offline SimpleCache")
            Unit
        }.onFailure { err ->
            Log.w(TAG, "Failed to pin track '$trackId': ${err.message}")
        }
    }

    companion object {
        private const val TAG = "NaadaPlayback"
        private const val CACHE_DIR_NAME = "naada_audio_cache"
        private const val KB = 1024L
        private const val MB = 1024L * 1024L
        private const val GB = 1024L * 1024L * 1024L
        private const val DEFAULT_CAP_MB = 512

        fun formatCacheSizeLabel(bytes: Long): String {
            val safe = bytes.coerceAtLeast(0L)
            return when {
                safe < KB -> "$safe B"
                safe < MB -> "${safe / KB} KB"
                safe < GB -> "${safe / MB} MB"
                else -> String.format(java.util.Locale.US, "%.1f GB", safe / GB.toFloat())
            }
        }

        @Volatile
        private var INSTANCE: AudioCacheManager? = null

        fun getInstance(context: Context, initialCapMb: Int = DEFAULT_CAP_MB): AudioCacheManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AudioCacheManager(context.applicationContext, initialCapMb).also {
                    INSTANCE = it
                }
            }
        }
    }
}
