package com.example.ui.components

import android.util.Log
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.MehfilApplication
import com.example.data.local.SecureSessionStore
import com.example.data.remote.MehfilJsonParser
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilSurfaceElevated
import com.example.ui.theme.MehfilTextMuted

@Composable
fun rememberMehfilImageLoader(): ImageLoader {
    val context = LocalContext.current
    return (context.applicationContext as MehfilApplication).container.imageLoader
}

@Composable
fun GlassContainer(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    backgroundColor: Color = Color(0xCC1C1924),
    borderColor: Color = MehfilHairlineBorder,
    borderWidth: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .border(width = borderWidth, color = borderColor, shape = shape),
        content = content
    )
}

@Composable
fun MehfilArtwork(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    showBorder: Boolean = true
) {
    val imageLoader = rememberMehfilImageLoader()
    val palette = LocalSongPalette.current
    val context = LocalContext.current
    val baseUrl = remember(context) {
        (context.applicationContext as MehfilApplication)
            .container
            .authInterceptor
            .cachedBaseUrl
            .ifBlank { SecureSessionStore.DEFAULT_BASE_URL }
    }
    val resolvedUrl = remember(url, baseUrl) {
        MehfilJsonParser.normalizeImageUrl(url, baseUrl)
    }

    var isLoading by remember(resolvedUrl) { mutableStateOf(!resolvedUrl.isNullOrBlank()) }
    var hasError by remember(resolvedUrl) { mutableStateOf(false) }

    val containerMod = modifier
        .clip(shape)
        .background(MehfilSurfaceElevated)
        .then(
            if (showBorder) Modifier.border(1.dp, MehfilHairlineBorder, shape)
            else Modifier
        )

    Box(
        modifier = containerMod,
        contentAlignment = Alignment.Center
    ) {
        if (resolvedUrl.isNullOrBlank() || hasError) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(palette.surfaceTint, MehfilSurfaceElevated)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = contentDescription,
                    tint = MehfilTextMuted
                )
            }
        } else {
            if (isLoading) {
                SkeletonBox(modifier = Modifier.fillMaxSize(), shape = shape)
            }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(resolvedUrl)
                    .crossfade(true)
                    .build(),
                imageLoader = imageLoader,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onLoading = {
                    isLoading = true
                    hasError = false
                },
                onSuccess = {
                    isLoading = false
                    hasError = false
                },
                onError = { state ->
                    isLoading = false
                    hasError = true
                    Log.e("MehfilArt", "Failed URL=$resolvedUrl", state.result.throwable)
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp)
) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val shift by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer"
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF1C1924),
            Color(0xFF2B2736),
            Color(0xFF1C1924)
        ),
        start = Offset(shift, 0f),
        end = Offset(shift + 300f, 300f)
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

fun formatDurationSec(seconds: Int): String {
    if (seconds <= 0) return "0:00"
    val mins = seconds / 60
    val secs = seconds % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}

fun formatDurationMs(millis: Long): String {
    if (millis <= 0L) return "0:00"
    val totalSec = (millis / 1000L).toInt()
    val mins = totalSec / 60
    val secs = totalSec % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}
