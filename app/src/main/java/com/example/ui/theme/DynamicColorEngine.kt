package com.example.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DynamicColorEngine(
    private val context: Context,
    private val imageLoader: ImageLoader
) {
    private val cache = LruCache<String, SongPalette>(40)

    suspend fun extractPalette(
        artworkUrl: String?,
        fallbackPreset: AccentPreset = AccentPreset.DYNAMIC
    ): SongPalette {
        if (!fallbackPreset.isDynamic) {
            return SongPalette.fallbackFor(fallbackPreset)
        }
        val url = artworkUrl?.trim().orEmpty()
        if (url.isBlank()) return SongPalette.fallbackFor(fallbackPreset)
        cache.get(url)?.let { return it }

        val bitmap = loadSampledBitmap(url) ?: return SongPalette.fallbackFor(fallbackPreset)
        val palette = withContext(Dispatchers.Default) {
            deriveFromBitmap(bitmap, fallbackPreset)
        }
        cache.put(url, palette)
        return palette
    }

    private suspend fun loadSampledBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(128, 128)
                .allowHardware(false)
                .build()
            val result = imageLoader.execute(request)
            (result as? SuccessResult)?.drawable?.let { (it as? BitmapDrawable)?.bitmap }
        }.getOrNull()
    }

    private fun deriveFromBitmap(bitmap: Bitmap, fallbackPreset: AccentPreset): SongPalette {
        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        val rawAccent = palette.vibrantSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
            ?: return SongPalette.fallbackFor(fallbackPreset)
        val rawSecondary = palette.mutedSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: rawAccent
        val rawAmbient = palette.darkVibrantSwatch?.rgb
            ?: palette.darkMutedSwatch?.rgb
            ?: rawAccent

        val accent = boostAccent(Color(rawAccent))
        val secondary = boostAccent(Color(rawSecondary))
        val ambientTop = deepAmbient(Color(rawAmbient), lightness = 0.25f)
        val ambientMid = deepAmbient(Color(rawAmbient), lightness = 0.13f)
        val surfaceTint = deepAmbient(Color(rawAmbient), lightness = 0.18f)
        val canvasTint = deepAmbient(Color(rawAmbient), lightness = 0.055f)
        val surfaceTintDark = deepAmbient(Color(rawAmbient), lightness = 0.105f)
        val onAccent = if (accent.luminance() > 0.48f) Color(0xFF12131A) else Color(0xFFF5F4FA)

        return SongPalette(
            accent = accent,
            accentSecondary = secondary,
            ambientTop = ambientTop,
            ambientMid = ambientMid,
            ambientBottom = canvasTint,
            surfaceTint = surfaceTint,
            backgroundColor = canvasTint,
            surfaceColor = surfaceTintDark,
            onAccent = onAccent,
            isNeutralFallback = false
        )
    }

    private fun boostAccent(color: Color): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        hsl[1] = hsl[1].coerceIn(0.35f, 0.90f)
        hsl[2] = hsl[2].coerceIn(0.55f, 0.74f)
        return Color(ColorUtils.HSLToColor(hsl))
    }

    private fun deepAmbient(color: Color, lightness: Float): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        hsl[1] = hsl[1].coerceIn(0.20f, 0.72f)
        hsl[2] = lightness
        return Color(ColorUtils.HSLToColor(hsl))
    }
}
