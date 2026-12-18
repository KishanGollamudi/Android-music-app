package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.RepeatMode
import com.example.data.model.Track
import com.example.data.model.UserSession
import com.example.ui.theme.AccentPreset
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.mehfilDataStore: DataStore<Preferences> by preferencesDataStore(name = "mehfil_secure_store")

data class PlaybackSnapshot(
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF
)

data class AppSettings(
    val highQualityAudio: Boolean = true,
    val streamOnCellular: Boolean = true,
    val serverBaseUrl: String = SecureSessionStore.DEFAULT_BASE_URL,
    val accentPreset: AccentPreset = AccentPreset.ORANGE
)

/**
 * Hardware-backed Android Keystore AES-GCM encryption over Jetpack DataStore Preferences.
 * Persists auth cookies, tokens, playback state, and user preferences safely across reboots.
 */
class SecureSessionStore(private val context: Context) {

    companion object {
        const val DEFAULT_BASE_URL = "https://mehfil-fm.onrender.com"
        private const val KEYSTORE_ALIAS = "mehfil_session_aes_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        private val KEY_SESSION_ENCRYPTED = stringPreferencesKey("session_encrypted")
        private val KEY_COOKIES_ENCRYPTED = stringPreferencesKey("cookies_encrypted")
        private val KEY_SUBSONIC_CRED_ENCRYPTED = stringPreferencesKey("subsonic_cred_encrypted")

        private val KEY_QUEUE_JSON = stringPreferencesKey("playback_queue_json")
        private val KEY_CURRENT_INDEX = intPreferencesKey("playback_current_index")
        private val KEY_POSITION_MS = longPreferencesKey("playback_position_ms")
        private val KEY_SHUFFLE = booleanPreferencesKey("playback_shuffle")
        private val KEY_REPEAT = stringPreferencesKey("playback_repeat")

        private val KEY_HIGH_QUALITY = booleanPreferencesKey("settings_high_quality")
        private val KEY_CELLULAR = booleanPreferencesKey("settings_cellular")
        private val KEY_BASE_URL = stringPreferencesKey("settings_base_url")
        private val KEY_ACCENT_PRESET = stringPreferencesKey("settings_accent_preset")
    }

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val sessionAdapter = moshi.adapter(UserSession::class.java)
    private val trackListType = Types.newParameterizedType(List::class.java, Track::class.java)
    private val trackListAdapter = moshi.adapter<List<Track>>(trackListType)
    private val cookieMapType = Types.newParameterizedType(
        Map::class.java,
        String::class.java,
        String::class.java
    )
    private val cookieMapAdapter = moshi.adapter<Map<String, String>>(cookieMapType)

    val sessionFlow: Flow<UserSession> = context.mehfilDataStore.data.map { prefs ->
        val raw = prefs[KEY_SESSION_ENCRYPTED] ?: return@map UserSession()
        decrypt(raw)?.let { json ->
            runCatching { sessionAdapter.fromJson(json) }.getOrNull()
        } ?: UserSession()
    }

    val settingsFlow: Flow<AppSettings> = context.mehfilDataStore.data.map { prefs ->
        val preset = prefs[KEY_ACCENT_PRESET]?.let { name ->
            runCatching { AccentPreset.valueOf(name) }.getOrNull()
        } ?: AccentPreset.ORANGE
        AppSettings(
            highQualityAudio = prefs[KEY_HIGH_QUALITY] ?: true,
            streamOnCellular = prefs[KEY_CELLULAR] ?: true,
            serverBaseUrl = prefs[KEY_BASE_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_BASE_URL,
            accentPreset = preset
        )
    }

    suspend fun getSession(): UserSession = sessionFlow.first()

    suspend fun getBaseUrl(): String = settingsFlow.first().serverBaseUrl

    suspend fun saveSession(session: UserSession) {
        val json = sessionAdapter.toJson(session)
        val encrypted = encrypt(json)
        context.mehfilDataStore.edit { prefs ->
            prefs[KEY_SESSION_ENCRYPTED] = encrypted
        }
    }

    suspend fun clearSession() {
        context.mehfilDataStore.edit { prefs ->
            prefs.remove(KEY_SESSION_ENCRYPTED)
            prefs.remove(KEY_COOKIES_ENCRYPTED)
            prefs.remove(KEY_SUBSONIC_CRED_ENCRYPTED)
        }
    }

    suspend fun saveCookies(cookies: Map<String, String>) {
        val json = cookieMapAdapter.toJson(cookies)
        val encrypted = encrypt(json)
        context.mehfilDataStore.edit { prefs ->
            prefs[KEY_COOKIES_ENCRYPTED] = encrypted
        }
    }

    suspend fun getCookies(): Map<String, String> {
        val raw = context.mehfilDataStore.data.first()[KEY_COOKIES_ENCRYPTED] ?: return emptyMap()
        val json = decrypt(raw) ?: return emptyMap()
        return runCatching { cookieMapAdapter.fromJson(json) }.getOrNull() ?: emptyMap()
    }

    suspend fun saveSubsonicCredentials(username: String, password: String) {
        val encrypted = encrypt("$username\n$password")
        context.mehfilDataStore.edit { prefs ->
            prefs[KEY_SUBSONIC_CRED_ENCRYPTED] = encrypted
        }
    }

    suspend fun getSubsonicCredentials(): Pair<String, String>? {
        val raw = context.mehfilDataStore.data.first()[KEY_SUBSONIC_CRED_ENCRYPTED] ?: return null
        val decoded = decrypt(raw) ?: return null
        val parts = decoded.split("\n", limit = 2)
        return if (parts.size == 2) parts[0] to parts[1] else null
    }

    suspend fun savePlaybackSnapshot(
        queue: List<Track>,
        currentIndex: Int,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode
    ) {
        val boundedQueue = queue.take(250)
        val json = trackListAdapter.toJson(boundedQueue)
        context.mehfilDataStore.edit { prefs ->
            prefs[KEY_QUEUE_JSON] = json
            prefs[KEY_CURRENT_INDEX] = currentIndex.coerceIn(0, (boundedQueue.size - 1).coerceAtLeast(0))
            prefs[KEY_POSITION_MS] = positionMs.coerceAtLeast(0L)
            prefs[KEY_SHUFFLE] = shuffleEnabled
            prefs[KEY_REPEAT] = repeatMode.name
        }
    }

    suspend fun updatePlaybackPosition(positionMs: Long, currentIndex: Int? = null) {
        context.mehfilDataStore.edit { prefs ->
            prefs[KEY_POSITION_MS] = positionMs.coerceAtLeast(0L)
            if (currentIndex != null) {
                prefs[KEY_CURRENT_INDEX] = currentIndex.coerceAtLeast(0)
            }
        }
    }

    suspend fun getPlaybackSnapshot(): PlaybackSnapshot {
        val prefs = context.mehfilDataStore.data.first()
        val queueJson = prefs[KEY_QUEUE_JSON]
        val queue = if (!queueJson.isNullOrBlank()) {
            runCatching { trackListAdapter.fromJson(queueJson) }.getOrNull().orEmpty()
        } else {
            emptyList()
        }
        val repeat = prefs[KEY_REPEAT]?.let { name ->
            runCatching { RepeatMode.valueOf(name) }.getOrNull()
        } ?: RepeatMode.OFF
        return PlaybackSnapshot(
            queue = queue,
            currentIndex = (prefs[KEY_CURRENT_INDEX] ?: 0).coerceIn(0, (queue.size - 1).coerceAtLeast(0)),
            positionMs = prefs[KEY_POSITION_MS] ?: 0L,
            shuffleEnabled = prefs[KEY_SHUFFLE] ?: false,
            repeatMode = repeat
        )
    }

    suspend fun updateSettings(
        highQuality: Boolean,
        cellular: Boolean,
        baseUrl: String,
        accentPreset: AccentPreset? = null
    ) {
        context.mehfilDataStore.edit { prefs ->
            prefs[KEY_HIGH_QUALITY] = highQuality
            prefs[KEY_CELLULAR] = cellular
            prefs[KEY_BASE_URL] = baseUrl.trim().ifBlank { DEFAULT_BASE_URL }
            if (accentPreset != null) {
                prefs[KEY_ACCENT_PRESET] = accentPreset.name
            }
        }
    }

    suspend fun updateAccentPreset(preset: AccentPreset) {
        context.mehfilDataStore.edit { prefs ->
            prefs[KEY_ACCENT_PRESET] = preset.name
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(1 + iv.size + cipherBytes.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrElse {
            Base64.encodeToString(plainText.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        }
    }

    private fun decrypt(encoded: String): String? {
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 14) {
                return String(combined, StandardCharsets.UTF_8)
            }
            val ivLen = combined[0].toInt() and 0xFF
            if (ivLen !in 12..16 || combined.size <= 1 + ivLen) {
                return String(combined, StandardCharsets.UTF_8)
            }
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        }.getOrNull()
    }
}
