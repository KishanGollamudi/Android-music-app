package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class SongPalette(
    val accent: Color,
    val accentSecondary: Color,
    val ambientTop: Color,
    val ambientMid: Color,
    val ambientBottom: Color,
    val surfaceTint: Color,
    val backgroundColor: Color,
    val surfaceColor: Color,
    val onAccent: Color,
    val isNeutralFallback: Boolean = false
) {
    companion object {
        fun fallbackFor(preset: AccentPreset = AccentPreset.DYNAMIC): SongPalette = SongPalette(
            accent = preset.primary,
            accentSecondary = preset.secondary,
            ambientTop = preset.ambientTop,
            ambientMid = preset.ambientMid,
            ambientBottom = preset.canvasColor,
            surfaceTint = preset.surfaceTint,
            backgroundColor = preset.canvasColor,
            surfaceColor = preset.surfaceColor,
            onAccent = preset.onAccent,
            isNeutralFallback = preset.isDynamic
        )

        val NeutralFallback = fallbackFor(AccentPreset.DYNAMIC)
    }
}

@Immutable
data class AnimatedSongColors(
    val accent: Color,
    val accentSecondary: Color,
    val ambientTop: Color,
    val ambientMid: Color,
    val ambientBottom: Color,
    val surfaceTint: Color,
    val backgroundColor: Color,
    val surfaceColor: Color,
    val onAccent: Color,
    val isNeutralFallback: Boolean
)

val LocalSongPalette = staticCompositionLocalOf {
    AnimatedSongColors(
        accent = SongPalette.NeutralFallback.accent,
        accentSecondary = SongPalette.NeutralFallback.accentSecondary,
        ambientTop = SongPalette.NeutralFallback.ambientTop,
        ambientMid = SongPalette.NeutralFallback.ambientMid,
        ambientBottom = SongPalette.NeutralFallback.ambientBottom,
        surfaceTint = SongPalette.NeutralFallback.surfaceTint,
        backgroundColor = SongPalette.NeutralFallback.backgroundColor,
        surfaceColor = SongPalette.NeutralFallback.surfaceColor,
        onAccent = SongPalette.NeutralFallback.onAccent,
        isNeutralFallback = true
    )
}

val MehfilShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MehfilTheme(
    songPalette: SongPalette = SongPalette.NeutralFallback,
    content: @Composable () -> Unit
) {
    val animSpec = tween<Color>(durationMillis = 420)

    val accent by animateColorAsState(songPalette.accent, animSpec, label = "accent")
    val accentSecondary by animateColorAsState(songPalette.accentSecondary, animSpec, label = "accent2")
    val ambientTop by animateColorAsState(songPalette.ambientTop, animSpec, label = "ambientTop")
    val ambientMid by animateColorAsState(songPalette.ambientMid, animSpec, label = "ambientMid")
    val ambientBottom by animateColorAsState(songPalette.ambientBottom, animSpec, label = "ambientBottom")
    val surfaceTint by animateColorAsState(songPalette.surfaceTint, animSpec, label = "surfaceTint")
    val backgroundColor by animateColorAsState(songPalette.backgroundColor, animSpec, label = "backgroundColor")
    val surfaceColor by animateColorAsState(songPalette.surfaceColor, animSpec, label = "surfaceColor")
    val onAccent by animateColorAsState(songPalette.onAccent, animSpec, label = "onAccent")

    val animatedColors = AnimatedSongColors(
        accent = accent,
        accentSecondary = accentSecondary,
        ambientTop = ambientTop,
        ambientMid = ambientMid,
        ambientBottom = ambientBottom,
        surfaceTint = surfaceTint,
        backgroundColor = backgroundColor,
        surfaceColor = surfaceColor,
        onAccent = onAccent,
        isNeutralFallback = songPalette.isNeutralFallback
    )

    val colorScheme = darkColorScheme(
        primary = accent,
        onPrimary = onAccent,
        secondary = accentSecondary,
        onSecondary = onAccent,
        tertiary = accent,
        background = backgroundColor,
        onBackground = MehfilTextPrimary,
        surface = surfaceColor,
        onSurface = MehfilTextPrimary,
        surfaceVariant = surfaceTint,
        onSurfaceVariant = MehfilTextSecondary,
        outline = MehfilHairlineBorder,
        error = MehfilError
    )

    CompositionLocalProvider(LocalSongPalette provides animatedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = MehfilShapes,
            content = content
        )
    }
}
