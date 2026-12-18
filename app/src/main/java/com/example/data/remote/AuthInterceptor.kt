package com.example.data.remote

import com.example.data.local.SecureSessionStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(
    private val sessionStore: SecureSessionStore,
    private val cookieJar: SessionCookieJar
) : Interceptor {

    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sessionExpired: SharedFlow<Unit> = _sessionExpired.asSharedFlow()

    @Volatile
    var cachedToken: String? = null

    @Volatile
    var cachedBaseUrl: String = SecureSessionStore.DEFAULT_BASE_URL

    private val defaultHost = SecureSessionStore.DEFAULT_BASE_URL.toHttpUrlOrNull()?.host

    override fun intercept(chain: Interceptor.Chain): Response {
        cookieJar.ensureLoaded()
        val original = chain.request()

        val session = runBlocking {
            if (cachedToken == null) {
                sessionStore.getSession().also { cachedToken = it.token }
            } else {
                null
            }
        }
        val token = cachedToken ?: session?.token
        val targetBase = cachedBaseUrl.toHttpUrlOrNull()

        // Only rewrite URLs targeting our API host; never hijack external CDN requests
        val isApiRequest = original.url.host.equals(defaultHost, ignoreCase = true) ||
            (targetBase != null && original.url.host.equals(targetBase.host, ignoreCase = true))

        val newUrl = if (isApiRequest && targetBase != null && original.url.host != targetBase.host) {
            original.url.newBuilder()
                .scheme(targetBase.scheme)
                .host(targetBase.host)
                .port(targetBase.port)
                .build()
        } else {
            original.url
        }

        val builder = original.newBuilder().url(newUrl)

        if (isApiRequest) {
            builder.header("Accept", "application/json")
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
        }

        val response = chain.proceed(builder.build())

        if (isApiRequest) {
            val path = newUrl.encodedPath
            val isAuthRoute = path.contains("/login") || path.contains("/register") || path.contains("/ping")
            if (response.code == 401 && !isAuthRoute) {
                _sessionExpired.tryEmit(Unit)
            }
        }
        return response
    }
}
