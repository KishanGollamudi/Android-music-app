package com.example

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.NaadaDatabase
import com.example.data.local.SessionStore
import com.example.data.remote.LrcLibClient
import com.example.data.remote.NaadaApiClient
import com.example.data.repository.NaadaRepository
import com.example.player.NaadaPlaybackController
import com.example.player.OkHttpNewPipeDownloader
import com.example.player.OnDeviceStreamResolver
import com.example.ui.theme.DynamicColorEngine
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    // Shared OkHttp base client reusing a single TLS ConnectionPool & Dispatcher across the app.
    val sharedOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val sessionStore = SessionStore(context)
    val database = NaadaDatabase.getInstance(context)
    val apiClient = NaadaApiClient(sessionStore, sharedOkHttpClient)
    val lrcLibClient = LrcLibClient(sharedOkHttpClient)
    val repository = NaadaRepository(apiClient, sessionStore, database.naadaDao(), lrcLibClient)

    private val imageOkHttpClient = sharedOkHttpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val imageLoader: ImageLoader = ImageLoader.Builder(context)
        .okHttpClient(imageOkHttpClient)
        .memoryCache {
            MemoryCache.Builder(context)
                .maxSizePercent(0.20)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve("naada_art_cache"))
                .maxSizeBytes(64L * 1024 * 1024)
                .build()
        }
        .crossfade(true)
        .respectCacheHeaders(false)
        .build()

    val dynamicColorEngine = DynamicColorEngine(context, imageLoader)
    val streamResolver = OnDeviceStreamResolver(
        OkHttpNewPipeDownloader(OkHttpNewPipeDownloader.defaultClient(sharedOkHttpClient))
    ).apply {
        runCatching { ensureInitialized() }
    }
    val playbackController = NaadaPlaybackController(
        context = context,
        repository = repository,
        streamResolver = streamResolver
    )
}

class NaadaApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = container.imageLoader
}
