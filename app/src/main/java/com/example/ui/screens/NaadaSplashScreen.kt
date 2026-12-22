package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.NaadaMark
import com.example.ui.components.NaadaWordmark
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilCanvasDark
import com.example.ui.theme.MehfilTextMuted
import com.example.ui.theme.MehfilTextSecondary

@Composable
fun NaadaSplashScreen(
    isWakingServer: Boolean = false,
    modifier: Modifier = Modifier
) {
    val songPalette = LocalSongPalette.current
    var started by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        started = true
    }

    val entryAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "splashEntryAlpha"
    )

    val entryScale by animateFloatAsState(
        targetValue = if (started) 1f else 0.90f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "splashEntryScale"
    )

    val pulseTransition = rememberInfiniteTransition(label = "splashPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MehfilCanvasDark)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        songPalette.ambientTop.copy(alpha = 0.70f),
                        MehfilCanvasDark,
                        songPalette.ambientBottom
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("naada_splash_screen")
    ) {
        // Centered ambient radial halo + minimal Naada mark + wordmark + tagline
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .alpha(entryAlpha)
                .scale(entryScale),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(168.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    songPalette.accent.copy(alpha = glowAlpha),
                                    Color.Transparent
                                )
                            )
                        )
                )
                NaadaMark(
                    size = 84.dp,
                    modifier = Modifier.scale(pulseScale)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            NaadaWordmark(
                showMark = false,
                fontSize = 40.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.splash_tagline),
                style = MaterialTheme.typography.bodyMedium.copy(
                    letterSpacing = 0.8.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = MehfilTextSecondary
            )

            Spacer(modifier = Modifier.height(28.dp))

            AnimatedVisibility(
                visible = isWakingServer,
                enter = fadeIn(tween(350))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = songPalette.accent,
                        strokeWidth = 1.8.dp
                    )
                    Text(
                        text = "Waking up Naada server…",
                        style = MaterialTheme.typography.labelMedium,
                        color = MehfilTextSecondary
                    )
                }
            }
        }

        // Bottom creator attribution respecting navigation bar insets
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp)
                .alpha(entryAlpha),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.creator_attribution),
                style = MaterialTheme.typography.labelMedium.copy(
                    letterSpacing = 0.6.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = MehfilTextMuted.copy(alpha = 0.88f),
                modifier = Modifier.testTag("splash_creator_attribution")
            )
        }
    }
}
