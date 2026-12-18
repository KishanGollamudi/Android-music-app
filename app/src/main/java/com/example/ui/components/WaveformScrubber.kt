package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilTextSecondary
import com.example.ui.theme.TabularNumeralStyle
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun WaveformScrubber(
    trackId: String,
    positionMs: Long,
    durationMs: Long,
    isLiveRadio: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val songPalette = LocalSongPalette.current

    if (isLiveRadio) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(songPalette.accent.copy(alpha = 0.16f))
                    .border(1.dp, songPalette.accent.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(songPalette.accent)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "LIVE STREAM",
                        style = MaterialTheme.typography.labelLarge,
                        color = songPalette.accent
                    )
                }
            }
        }
        return
    }

    val barHeights = remember(trackId) {
        val seed = trackId.hashCode()
        List(46) { idx ->
            val wave1 = sin((idx * 0.37) + (seed % 17)).toFloat()
            val wave2 = sin((idx * 0.81) + (seed % 7)).toFloat()
            val combined = abs(wave1 * 0.6f + wave2 * 0.4f)
            (0.24f + combined * 0.76f).coerceIn(0.22f, 1.0f)
        }
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val playbackFraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val effectiveFraction = if (isDragging) dragFraction else playbackFraction
    val displayPosMs = if (isDragging && durationMs > 0L) {
        (dragFraction * durationMs).toLong()
    } else {
        positionMs
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (durationMs > 0L) {
                            val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSeek((frac * durationMs).toLong())
                        }
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            if (durationMs > 0L) {
                                onSeek((dragFraction * durationMs).toLong())
                            }
                            isDragging = false
                        },
                        onDragCancel = {
                            isDragging = false
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        }
                    )
                }
                .testTag("now_playing_scrubber")
        ) {
            val count = barHeights.size
            val gap = size.width / (count * 2.1f)
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2.5f)
            val maxBarHeight = size.height * 0.78f
            val centerY = size.height / 2f
            val activeCutoff = effectiveFraction * count

            for (i in 0 until count) {
                val x = i * (barWidth + gap)
                val h = barHeights[i] * maxBarHeight
                val top = centerY - h / 2f
                val isPlayed = i <= activeCutoff
                val color = if (isPlayed) {
                    songPalette.accent
                } else {
                    Color.White.copy(alpha = 0.22f)
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, top),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDurationMs(displayPosMs),
                style = TabularNumeralStyle,
                color = MehfilTextSecondary
            )
            Text(
                text = formatDurationMs(durationMs),
                style = TabularNumeralStyle,
                color = MehfilTextSecondary
            )
        }
    }
}
