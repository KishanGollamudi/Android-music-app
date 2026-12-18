package com.example.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.data.local.SecureSessionStore
import com.example.data.remote.MehfilJsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class SongPalette(
    val accent: Color,
    val accentSecondary: Color,
    val ambientTop: Color,
    val ambientMid: Color,
    val ambientBottom: Color,
    val surfaceTint: Color,
    val onAccent: Color,
    val isNeutralFallback: Boolean = false
) {
    companion object {
        fun fallbackFor(preset: AccentPreset = AccentPreset.ORANGE): SongPalette = SongPalette(
            accent = preset.primary,
            accentSecondary = preset.secondary,
            ambientTop = preset.ambientTop,
            ambientMid = preset.ambientMid,
            ambientBottom = MehfilCanvasDark,
            surfaceTint = preset.surfaceTint,
            onAccent = preset.onAccent,
            isNeutralFallback = true
        )

        val NeutralFallback = fallbackFor(AccentPreset.ORANGE)
    }
}

/**
 * Extracts vibrant, muted, and dominant colors from the currently playing track's album art
 * using AndroidX Palette + Coil, with an LruCache and low-memory 128px sampling for smooth
 * mid-range device performance.
 */
class DynamicColorEngine(
    private val context: Context,
    private val imageLoader: ImageLoader
) {
    private val cache = LruCache<String, SongPalette>(48)

    suspend fun extractPalette(
        artworkUrl: String?,
        fallbackPreset: AccentPreset = AccentPreset.ORANGE,
        baseUrl: String = SecureSessionStore.DEFAULT_BASE_URL
    ): SongPalette {
        val normalized = MehfilJsonParser.normalizeImageUrl(artworkUrl, baseUrl)
        if (normalized.isNullOrBlank()) {
            return SongPalette.fallbackFor(fallbackPreset)
        }
        cache.get(normalized)?.let { return it }

        val bitmap = loadSampledBitmap(normalized)
            ?: return SongPalette.fallbackFor(fallbackPreset)
        val extracted = withContext(Dispatchers.Default) {
            deriveFromBitmap(bitmap, fallbackPreset)
        }
        cache.put(normalized, extracted)
        return extracted
    }

    private suspend fun loadSampledBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(128, 128)
                .allowHardware(false)
                .build()
            when (val result = imageLoader.execute(request)) {
                is SuccessResult -> (result.drawable as? BitmapDrawable)?.bitmap
                is ErrorResult -> {
                    Log.w("DynamicColorEngine", "Palette bitmap load failed for $url", result.throwable)
                    null
                }
            }
        }.getOrElse {
            Log.w("DynamicColorEngine", "Palette bitmap exception for $url", it)
            null
        }
    }

    private fun deriveFromBitmap(bitmap: Bitmap, fallbackPreset: AccentPreset): SongPalette {
        val palette = Palette.from(bitmap)
            .maximumColorCount(16)
            .generate()

        val vibrant = palette.vibrantSwatch
        val lightVibrant = palette.lightVibrantSwatch
        val darkVibrant = palette.darkVibrantSwatch
        val muted = palette.mutedSwatch
        val darkMuted = palette.darkMutedSwatch
        val dominant = palette.dominantSwatch

        val rawAccentInt = vibrant?.rgb
            ?: lightVibrant?.rgb
            ?: dominant?.rgb
            ?: muted?.rgb
            ?: return SongPalette.fallbackFor(fallbackPreset)

        val rawSecondaryInt = muted?.rgb
            ?: lightVibrant?.rgb
            ?: darkVibrant?.rgb
            ?: rawAccentInt

        val rawAmbientInt = darkVibrant?.rgb
            ?: darkMuted?.rgb
            ?: dominant?.rgb
            ?: rawAccentInt

        val accentColor = boostAccentReadability(Color(rawAccentInt))
        val secondaryColor = boostAccentReadability(Color(rawSecondaryInt))
        val ambientTop = buildDeepAmbient(Color(rawAmbientInt), lightness = 0.27f, saturationBoost = 1.18f)
        val ambientMid = buildDeepAmbient(Color(rawAmbientInt), lightness = 0.14f, saturationBoost = 1.0f)
        val ambientBottom = MehfilCanvasDark
        val surfaceTint = buildDeepAmbient(Color(rawAmbientInt), lightness = 0.19f, saturationBoost = 0.90f)

        val onAccent = if (accentColor.luminance() > 0.48f) {
            Color(0xFF121016)
        } else {
            Color(0xFFFAFAFC)
        }

        return SongPalette(
            accent = accentColor,
            accentSecondary = secondaryColor,
            ambientTop = ambientTop,
            ambientMid = ambientMid,
            ambientBottom = ambientBottom,
            surfaceTint = surfaceTint,
            onAccent = onAccent,
            isNeutralFallback = false
        )
    }

    private fun boostAccentReadability(color: Color): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        hsl[1] = hsl[1].coerceIn(0.36f, 0.94f)
        hsl[2] = hsl[2].coerceIn(0.52f, 0.72f)
        return Color(ColorUtils.HSLToColor(hsl))
    }

    private fun buildDeepAmbient(color: Color, lightness: Float, saturationBoost: Float): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        hsl[1] = (hsl[1] * saturationBoost).coerceIn(0.22f, 0.80f)
        hsl[2] = lightness
        return Color(ColorUtils.HSLToColor(hsl))
    }
}
