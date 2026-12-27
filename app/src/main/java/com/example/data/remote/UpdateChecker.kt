package com.example.data.remote

import android.util.Log
import com.example.data.model.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Lightweight GitHub Releases update checker against the official Naada repository.
 */
class UpdateChecker(baseClient: OkHttpClient) {

    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun fetchLatestRelease(currentVersion: String): Result<ReleaseInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Naada-Android/$currentVersion")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@use null
                }
                if (!response.isSuccessful) {
                    throw IllegalStateException("GitHub API returned HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val tag = json.optString("tag_name").trim()
                if (tag.isBlank()) return@use null

                if (compareVersions(tag, currentVersion) <= 0) {
                    return@use null
                }

                val htmlUrl = json.optString("html_url").trim()
                    .takeIf { it.startsWith("https://") }
                    .orEmpty()

                var apkUrl = ""
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        val url = asset.optString("browser_download_url").trim()
                        if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                            apkUrl = url
                            break
                        }
                    }
                }

                val finalDownloadUrl = apkUrl.ifBlank { htmlUrl }
                if (finalDownloadUrl.isBlank()) return@use null

                ReleaseInfo(
                    tagName = tag,
                    name = json.optString("name").ifBlank { "Naada $tag" },
                    body = json.optString("body").trim(),
                    downloadUrl = finalDownloadUrl,
                    htmlUrl = htmlUrl.ifBlank { finalDownloadUrl }
                )
            }
        }.onFailure { err ->
            Log.d(TAG, "Update check skipped/failed: ${err.message}")
        }
    }

    companion object {
        private const val TAG = "NaadaUpdate"
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/KishanGollamudi/Android-music-app/releases/latest"

        /**
         * Returns > 0 if [remote] is newer than [local], 0 if equal, < 0 if older.
         * Handles optional leading 'v'/'V' and pre-release suffixes (e.g. "v1.2.0-beta").
         */
        fun compareVersions(remote: String, local: String): Int {
            fun parseParts(raw: String): List<Int> {
                val cleaned = raw.trim().removePrefix("v").removePrefix("V")
                    .substringBefore("-")
                    .substringBefore("+")
                return cleaned.split(".")
                    .mapNotNull { it.trim().toIntOrNull() }
            }

            val r = parseParts(remote)
            val l = parseParts(local)
            val maxLen = maxOf(r.size, l.size)
            for (i in 0 until maxLen) {
                val rv = r.getOrElse(i) { 0 }
                val lv = l.getOrElse(i) { 0 }
                if (rv != lv) return rv.compareTo(lv)
            }
            return 0
        }
    }
}
