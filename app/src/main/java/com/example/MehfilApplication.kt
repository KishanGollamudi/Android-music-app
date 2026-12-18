package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.MehfilDatabase
import com.example.data.local.SecureSessionStore
import com.example.data.remote.AuthInterceptor
import com.example.data.remote.MehfilApiService
import com.example.data.remote.SessionCookieJar
import com.example.data.repository.MehfilRepository
import com.example.player.PlayerController
import com.example.ui.theme.DynamicColorEngine
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {

    val sessionStore = SecureSessionStore(application)
    val database = MehfilDatabase.getInstance(application)
    val cookieJar: SessionCookieJar by lazy {
        SessionCookieJar(sessionStore) { authInterceptor.cachedBaseUrl }
    }
    val authInterceptor: AuthInterceptor by lazy {
        AuthInterceptor(sessionStore, cookieJar)
    }

    val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Dedicated OkHttpClient for Coil image loading.
     * Strips Referer, Cookie, and Authorization for external CDN hosts (c.saavncdn.com, dzcdn.net, etc.)
     * across redirects, omits image/avif so CDNs serve JPEG/PNG/WebP decodable by BitmapFactory,
     * and rejects non-image HTTP/HTML error responses before Coil can cache them.
     */
    val imageOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val response = chain.proceed(chain.request())
                val ctype = response.header("Content-Type").orEmpty().lowercase()
                val isInvalidBody = !response.isSuccessful ||
                    ctype.startsWith("text/") ||
                    ctype.contains("html") ||
                    ctype.contains("json") ||
                    ctype.contains("xml") ||
                    ctype.contains("avif")
                if (isInvalidBody) {
                    val preview = runCatching { response.peekBody(160).string() }.getOrDefault("")
                    android.util.Log.w(
                        "MehfilArt",
                        "Rejected final image HTTP ${response.code} ctype='$ctype' url=${response.request.url} preview=$preview"
                    )
                    response.close()
                    throw java.net.ProtocolException("Invalid image response HTTP ${response.code} ($ctype)")
                }
                response
            }
            .addNetworkInterceptor { chain ->
                val original = chain.request()
                val mehfilHost = authInterceptor.cachedBaseUrl.toHttpUrlOrNull()?.host
                    ?: SecureSessionStore.DEFAULT_BASE_URL.toHttpUrlOrNull()?.host
                val isMehfilHost = mehfilHost != null &&
                    original.url.host.equals(mehfilHost, ignoreCase = true)

                val builder = original.newBuilder()
                    .removeHeader("Referer")
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    )
                    .header("Accept", "image/jpeg,image/png,image/webp,*/*;q=0.8")

                if (isMehfilHost) {
                    cookieJar.getCookieHeader()?.let { cookie ->
                        builder.header("Cookie", cookie)
                    }
                    authInterceptor.cachedToken?.takeIf { it.isNotBlank() }?.let { token ->
                        builder.header("Authorization", "Bearer $token")
                    }
                } else {
                    builder.removeHeader("Cookie")
                    builder.removeHeader("Authorization")
                }

                chain.proceed(builder.build())
            }
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    val apiService: MehfilApiService by lazy {
        Retrofit.Builder()
            .baseUrl(SecureSessionStore.DEFAULT_BASE_URL + "/")
            .client(okHttpClient)
            .build()
            .create(MehfilApiService::class.java)
    }

    val repository: MehfilRepository by lazy {
        MehfilRepository(
            api = apiService,
            okHttpClient = okHttpClient,
            sessionStore = sessionStore,
            cookieJar = cookieJar,
            authInterceptor = authInterceptor,
            likedSongDao = database.likedSongDao(),
            playlistDao = database.playlistDao(),
            savedLibraryDao = database.savedLibraryDao()
        )
    }

    val imageLoader: ImageLoader by lazy {
        ImageLoader.Builder(application)
            .okHttpClient(imageOkHttpClient)
            .respectCacheHeaders(false)
            .memoryCache {
                MemoryCache.Builder(application)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(application.cacheDir.resolve("mehfil_image_cache_v2"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .crossfade(250)
            .build()
    }

    val dynamicColorEngine: DynamicColorEngine by lazy {
        DynamicColorEngine(application, imageLoader)
    }

    val playerController: PlayerController by lazy {
        PlayerController(application, sessionStore, repository)
    }
}

class MehfilApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Clear any legacy poisoned disk cache entries from earlier header/redirect bugs
        runCatching { cacheDir.resolve("mehfil_image_cache").deleteRecursively() }
        runCatching { cacheDir.resolve("image_cache").deleteRecursively() }
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = container.imageLoader
}
