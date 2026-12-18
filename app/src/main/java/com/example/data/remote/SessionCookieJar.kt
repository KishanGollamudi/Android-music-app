package com.example.data.remote

import com.example.data.local.SecureSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

class SessionCookieJar(
    private val sessionStore: SecureSessionStore,
    private val allowedHostProvider: () -> String? = {
        SecureSessionStore.DEFAULT_BASE_URL
    }
) : CookieJar {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cookieCache = ConcurrentHashMap<String, String>()
    @Volatile
    private var initialized = false

    fun ensureLoaded() {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    val saved = runBlocking(Dispatchers.IO) { sessionStore.getCookies() }
                    cookieCache.putAll(saved)
                    initialized = true
                }
            }
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        ensureLoaded()
        var changed = false
        for (cookie in cookies) {
            if (cookie.expiresAt < System.currentTimeMillis()) {
                if (cookieCache.remove(cookie.name) != null) changed = true
            } else {
                cookieCache[cookie.name] = cookie.value
                changed = true
            }
        }
        if (changed) {
            val snapshot = HashMap(cookieCache)
            scope.launch {
                sessionStore.saveCookies(snapshot)
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        ensureLoaded()
        val allowedHost = allowedHostProvider()?.let { raw ->
            runCatching { java.net.URI(raw).host }.getOrNull()
        }
        val defaultHost = runCatching {
            java.net.URI(SecureSessionStore.DEFAULT_BASE_URL).host
        }.getOrNull()
        val isMehfilHost = (allowedHost != null && url.host.equals(allowedHost, ignoreCase = true)) ||
            (defaultHost != null && url.host.equals(defaultHost, ignoreCase = true))
        if (!isMehfilHost) return emptyList()

        return cookieCache.entries.mapNotNull { (name, value) ->
            runCatching {
                Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain(url.host)
                    .path("/")
                    .build()
            }.getOrNull()
        }
    }

    fun getCookieHeader(): String? {
        ensureLoaded()
        if (cookieCache.isEmpty()) return null
        return cookieCache.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun clear() {
        cookieCache.clear()
        initialized = true
    }
}
