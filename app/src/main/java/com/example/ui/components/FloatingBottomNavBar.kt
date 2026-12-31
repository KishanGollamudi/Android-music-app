package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.NavTab
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilTextMuted

@Composable
fun FloatingBottomNavBar(
    activeTab: NavTab,
    isPlaying: Boolean,
    onSelectTab: (NavTab) -> Unit,
    onCenterClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSongPalette.current
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        // Frosted theme-reactive pill surface
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .shadow(16.dp, RoundedCornerShape(26.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(26.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                .border(1.dp, palette.accent.copy(alpha = 0.16f), RoundedCornerShape(26.dp))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            NavPillItem(
                label = "Home",
                icon = if (activeTab == NavTab.HOME) Icons.Rounded.Home else Icons.Outlined.Home,
                selected = activeTab == NavTab.HOME,
                accentColor = palette.accent,
                testTag = "nav_home",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectTab(NavTab.HOME)
                },
                modifier = Modifier.weight(1f)
            )
            NavPillItem(
                label = "Search",
                icon = if (activeTab == NavTab.SEARCH) Icons.Rounded.Search else Icons.Outlined.Search,
                selected = activeTab == NavTab.SEARCH,
                accentColor = palette.accent,
                testTag = "nav_search",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectTab(NavTab.SEARCH)
                },
                modifier = Modifier.weight(1f)
            )

            // Reserve center gap for elevated equalizer button
            Box(modifier = Modifier.size(64.dp))

            NavPillItem(
                label = "Library",
                icon = if (activeTab == NavTab.LIBRARY) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic,
                selected = activeTab == NavTab.LIBRARY,
                accentColor = palette.accent,
                testTag = "nav_library",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectTab(NavTab.LIBRARY)
                },
                modifier = Modifier.weight(1f)
            )
            NavPillItem(
                label = "Profile",
                icon = if (activeTab == NavTab.SETTINGS) Icons.Rounded.Person else Icons.Outlined.Person,
                selected = activeTab == NavTab.SETTINGS,
                accentColor = palette.accent,
                testTag = "nav_settings",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectTab(NavTab.SETTINGS)
                },
                modifier = Modifier.weight(1f)
            )
        }

        // Prominent elevated circular center Now Playing / Equalizer gradient button
        Box(
            modifier = Modifier
                .offset(y = (-14).dp)
                .size(58.dp)
                .shadow(
                    elevation = 14.dp,
                    shape = CircleShape,
                    ambientColor = palette.accent,
                    spotColor = palette.accent
                )
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            palette.accent,
                            palette.accentSecondary
                        )
                    )
                )
                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCenterClick()
                }
                .testTag("nav_center_equalizer"),
            contentAlignment = Alignment.Center
        ) {
            if (isPlaying) {
                AnimatedEqualizerBars(
                    color = palette.onAccent,
                    barCount = 3,
                    maxHeight = 20.dp,
                    barWidth = 3.5.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = "Open Now Playing",
                    tint = palette.onAccent,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun NavPillItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) accentColor else MehfilTextMuted,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) accentColor else MehfilTextMuted,
            maxLines = 1
        )
    }
}
