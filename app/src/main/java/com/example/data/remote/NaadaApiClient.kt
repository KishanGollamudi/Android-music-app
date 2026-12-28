package com.example.data.remote

import android.net.Uri
import com.example.data.local.SessionStore
import com.example.data.model.DetailCollection
import com.example.data.model.HomeShelf
import com.example.data.model.MediaItemType
import com.example.data.model.SearchResults
import com.example.data.model.StreamResolution
import com.example.data.model.UserSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class NaadaApiException(message: String, val statusCode: Int = 0) : IOException(message)

/**
 * Persistent OkHttp CookieJar backed by DataStore (SessionStore).
 * Intentionally persists session cookies (even without Max-Age/Expires) so login sessions
 * like connect.sid survive across requests and app restarts.
 */
private class PersistentCookieJar(
    private val sessionStore: SessionStore,
    private val targetHost: String = "mehfil-fm.onrender.com"
) : CookieJar {

    private val cookieStore = ConcurrentHashMap<String, Cookie>()
    @Volatile
    private var hydrated = false

    private fun ensureHydrated() {
        if (hydrated) return
        synchronized(this) {
            if (hydrated) return
            val saved = runCatching { runBlocking { sessionStore.getCookieHeader() } }.getOrDefault("")
            if (saved.isNotBlank()) {
                saved.split(";")
                    .map { it.trim() }
                    .filter { it.contains("=") }
                    .forEach { pair ->
                        val idx = pair.indexOf('=')
                        if (idx > 0) {
                            val name = pair.substring(0, idx).trim()
                            val value = pair.substring(idx + 1).trim()
                            if (name.isNotBlank() && value.isNotBlank()) {
                                val cookie = Cookie.Builder()
                                    .name(name)
                                    .value(value)
                                    .domain(targetHost)
                                    .path("/")
                                    .secure()
                                    .build()
                                cookieStore[name] = cookie
                            }
                        }
                    }
            }
            hydrated = true
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!isTargetHost(url.host)) return
        ensureHydrated()
        val now = System.currentTimeMillis()
        var changed = false
        for (cookie in cookies) {
            if (cookie.expiresAt < now || cookie.value.isBlank()) {
                if (cookieStore.remove(cookie.name) != null) changed = true
            } else {
                cookieStore[cookie.name] = cookie
                changed = true
            }
        }
        if (changed) {
            val serialized = serializeCookies()
            runCatching { runBlocking { sessionStore.saveCookieHeader(serialized) } }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!isTargetHost(url.host)) return emptyList()
        ensureHydrated()
        val now = System.currentTimeMillis()
        val expired = cookieStore.entries.filter { it.value.expiresAt < now }.map { it.key }
        if (expired.isNotEmpty()) {
            expired.forEach { cookieStore.remove(it) }
            runCatching { runBlocking { sessionStore.saveCookieHeader(serializeCookies()) } }
        }
        return cookieStore.values.toList()
    }

    fun getHeaderString(): String {
        ensureHydrated()
        return serializeCookies()
    }

    suspend fun clear() {
        cookieStore.clear()
        hydrated = true
        sessionStore.clearSession()
    }

    private fun serializeCookies(): String =
        cookieStore.values.joinToString("; ") { "${it.name}=${it.value}" }

    private fun isTargetHost(host: String): Boolean {
        val h = host.lowercase()
        return h == targetHost || h.endsWith(".$targetHost")
    }
}

class NaadaApiClient(
    private val sessionStore: SessionStore,
    baseClient: OkHttpClient = OkHttpClient()
) {

    private val baseUrl = SessionStore.DEFAULT_BASE_URL
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val cookieJar = PersistentCookieJar(sessionStore)

    private val _unauthorizedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val unauthorizedEvents: SharedFlow<Unit> = _unauthorizedEvents.asSharedFlow()

    private fun isPublicPath(encodedPath: String): Boolean =
        encodedPath.endsWith("/api/auth/login") ||
            encodedPath.endsWith("/api/search") ||
            encodedPath.endsWith("/api/home")

    private val headerInterceptor = Interceptor { chain ->
        val original = chain.request()
        val req = original.newBuilder()
            .header("Accept", "application/json")
            .header("User-Agent", "Naada-Android/1.0")
            .build()
        val response = chain.proceed(req)
        if (response.code == 401 &&
            original.url.host.equals("mehfil-fm.onrender.com", ignoreCase = true) &&
            !isPublicPath(original.url.encodedPath)
        ) {
            runCatching { runBlocking { cookieJar.clear() } }
            _unauthorizedEvents.tryEmit(Unit)
        }
        response
    }

    val apiClient: OkHttpClient = baseClient.newBuilder()
        .cookieJar(cookieJar)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .addInterceptor(headerInterceptor)
        .build()

    // Cookie-less derived client (shares ConnectionPool) for public Search & Discover requests.
    private val publicClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("Accept", "application/json")
                .header("User-Agent", "Naada-Android/1.0")
                .build()
            chain.proceed(req)
        }
        .build()

    // Dedicated derived client (shares ConnectionPool) strictly for GET /stream?id= manual redirects.
    private val streamRedirectClient: OkHttpClient = baseClient.newBuilder()
        .cookieJar(cookieJar)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor(headerInterceptor)
        .build()

    suspend fun login(username: String, password: String): Result<UserSession> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("username", username.trim())
                .put("password", password)
                .toString()
            val request = Request.Builder()
                .url("$baseUrl/api/auth/login")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            apiClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = runCatching { JSONObject(body).optString("error") }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "Sign in failed (HTTP ${response.code})"
                    throw NaadaApiException(msg, response.code)
                }
                val json = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
                val userObj = json.optJSONObject("user") ?: json
                val resolvedUser = userObj.optString("username").ifBlank { username.trim() }
                val displayName = userObj.optString("displayName")
                    .ifBlank { userObj.optString("name") }
                    .ifBlank { resolvedUser }
                val cookie = cookieJar.getHeaderString()
                sessionStore.saveSession(resolvedUser, displayName, cookie)
                UserSession(
                    isAuthenticated = true,
                    username = resolvedUser,
                    displayName = displayName,
                    cookieHeader = cookie
                )
            }
        }
    }

    suspend fun checkSession(): Result<UserSession> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("$baseUrl/api/auth/me")
                .get()
                .build()
            apiClient.newCall(request).execute().use { response ->
                if (response.code == 401) {
                    cookieJar.clear()
                    return@runCatching UserSession(isAuthenticated = false)
                }
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw NaadaApiException("Session check failed (${response.code})", response.code)
                }
                val json = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
                val userObj = json.optJSONObject("user") ?: json
                val username = userObj.optString("username").ifBlank { userObj.optString("email") }
                val displayName = userObj.optString("displayName")
                    .ifBlank { userObj.optString("name") }
                    .ifBlank { username.ifBlank { "Listener" } }
                val isAuth = username.isNotBlank() || json.optBoolean("authenticated", false)
                val cookie = cookieJar.getHeaderString()
                if (isAuth) {
                    sessionStore.saveSession(username, displayName, cookie)
                } else {
                    cookieJar.clear()
                }
                UserSession(
                    isAuthenticated = isAuth,
                    username = username,
                    displayName = displayName,
                    cookieHeader = if (isAuth) cookie else ""
                )
            }
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("$baseUrl/api/auth/logout")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            apiClient.newCall(request).execute().close()
        }
        cookieJar.clear()
    }

    private suspend fun executePublicGet(url: String, errorPrefix: String): String {
        val request = Request.Builder()
            .url(url)
            .get()
            .build()

        if (cookieJar.getHeaderString().isBlank()) {
            return publicClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw NaadaApiException("$errorPrefix (${response.code})", response.code)
                }
                body
            }
        }

        var retryAnonymously = false
        val body = apiClient.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            when {
                response.code == 401 -> {
                    retryAnonymously = true
                    null
                }
                !response.isSuccessful -> {
                    throw NaadaApiException("$errorPrefix (${response.code})", response.code)
                }
                else -> responseBody
            }
        }
        if (!retryAnonymously && body != null) {
            return body
        }

        // Clear stale auth cookies and retry public Discover / Search anonymously.
        cookieJar.clear()
        return publicClient.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw NaadaApiException("$errorPrefix (${response.code})", response.code)
            }
            responseBody
        }
    }

    suspend fun fetchHome(): Result<List<HomeShelf>> = withContext(Dispatchers.IO) {
        runCatching {
            val body = executePublicGet("$baseUrl/api/home", "Unable to load home feed")
            NaadaJsonParser.parseHomeShelves(body, baseUrl)
        }
    }

    suspend fun search(query: String): Result<SearchResults> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = Uri.encode(query.trim())
            val body = executePublicGet("$baseUrl/api/search?q=$encoded", "Search unavailable")
            NaadaJsonParser.parseSearchResults(body, baseUrl)
        }
    }

    suspend fun fetchAlbum(id: String): Result<DetailCollection> =
        fetchDetail("album", id, MediaItemType.ALBUM)

    suspend fun fetchPlaylist(id: String): Result<DetailCollection> =
        fetchDetail("playlist", id, MediaItemType.PLAYLIST)

    suspend fun fetchArtist(
        id: String,
        fallbackName: String = "",
        fallbackArtworkUrl: String = ""
    ): Result<DetailCollection> =
        fetchDetail("artist", id, MediaItemType.ARTIST, fallbackName, fallbackArtworkUrl)

    private suspend fun fetchDetail(
        path: String,
        id: String,
        type: MediaItemType,
        fallbackTitle: String = "",
        fallbackArtworkUrl: String = ""
    ): Result<DetailCollection> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("$baseUrl/api/$path/${Uri.encode(id)}")
                    .get()
                    .build()
                apiClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.code == 401) {
                        cookieJar.clear()
                        throw NaadaApiException("Session expired. Please sign in.", 401)
                    }
                    if (!response.isSuccessful) {
                        throw NaadaApiException("Could not load $path (${response.code})", response.code)
                    }
                    NaadaJsonParser.parseDetailCollection(
                        body = body,
                        fallbackId = id,
                        type = type,
                        baseUrl = baseUrl,
                        fallbackTitle = fallbackTitle,
                        fallbackArtworkUrl = fallbackArtworkUrl
                    )
                }
            }
        }

    suspend fun fetchLyrics(trackId: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("$baseUrl/api/lyrics/${Uri.encode(trackId)}")
                .get()
                .build()
            apiClient.newCall(request).execute().use { response ->
                if (response.code == 401) {
                    cookieJar.clear()
                    return@use null
                }
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                NaadaJsonParser.parseLyrics(body)
            }
        }.getOrNull()
    }

    /**
     * Resolves GET /stream?id=<trackId> with manual redirect handling:
     * - HTTP 3xx -> Direct JioSaavn audio URL from Location header (ExoPlayer)
     * - HTTP 200 JSON { "type": "youtube", "videoId": "<id>" } -> YouTube audio fallback
     */
    suspend fun resolveStream(trackId: String): Result<StreamResolution> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$baseUrl/stream?id=${Uri.encode(trackId)}"
            val request = Request.Builder()
                .url(url)
                .get()
                .build()
            streamRedirectClient.newCall(request).execute().use { response ->
                val code = response.code
                if (code == 401) {
                    cookieJar.clear()
                    throw NaadaApiException("Session expired. Please sign in.", 401)
                }
                if (code in 301..308) {
                    val location = response.header("Location")?.trim().orEmpty()
                    if (location.isBlank()) {
                        throw NaadaApiException("Missing redirect location for stream", code)
                    }
                    val resolved = when {
                        location.startsWith("http://") || location.startsWith("https://") -> location
                        location.startsWith("//") -> "https:$location"
                        location.startsWith("/") -> "$baseUrl$location"
                        else -> "$baseUrl/$location"
                    }
                    val headerTitle = response.header("X-Track-Title")?.trim()?.takeIf { it.isNotBlank() }
                    val headerArtist = response.header("X-Track-Artist")?.trim()?.takeIf { it.isNotBlank() }
                    val headerDurMs = response.header("X-Track-Duration")?.toLongOrNull()?.let {
                        if (it > 36_000L) it else it * 1000L
                    }
                    return@use StreamResolution.DirectAudio(
                        url = resolved,
                        matchedTitle = headerTitle,
                        matchedArtist = headerArtist,
                        matchedDurationMs = headerDurMs
                    )
                }
                val body = response.body?.string().orEmpty()
                if (code == 200) {
                    val json = runCatching { JSONObject(body) }.getOrNull()
                    if (json != null) {
                        val type = json.optString("type").lowercase()
                        val videoId = json.optString("videoId").trim()
                        if (type == "youtube" && videoId.isNotBlank()) {
                            return@use StreamResolution.YouTube(videoId)
                        }
                        val directUrl = json.optString("url").ifBlank { json.optString("streamUrl") }.trim()
                        if (directUrl.startsWith("http://") || directUrl.startsWith("https://")) {
                            val mTitle = json.optString("title").ifBlank { json.optString("name") }
                                .takeIf { it.isNotBlank() }
                            val mArtist = json.optString("artist")
                                .ifBlank { json.optString("primaryArtists") }
                                .ifBlank { json.optString("subtitle") }
                                .takeIf { it.isNotBlank() }
                            val rawDurMs = json.optDouble("durationMs", -1.0)
                            val rawDur = json.optDouble("duration", -1.0)
                            val mDurMs = when {
                                rawDurMs > 0 -> rawDurMs.toLong()
                                rawDur > 36_000 -> rawDur.toLong()
                                rawDur > 0 -> (rawDur * 1000.0).toLong()
                                else -> null
                            }
                            return@use StreamResolution.DirectAudio(
                                url = directUrl,
                                matchedTitle = mTitle,
                                matchedArtist = mArtist,
                                matchedDurationMs = mDurMs
                            )
                        }
                    }
                    throw NaadaApiException("Unexpected stream response payload", code)
                }
                throw NaadaApiException("Stream unavailable (HTTP $code)", code)
            }
        }
    }
}
