package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.ListeningStats
import com.example.data.model.LocalProfile
import com.example.data.model.ReleaseInfo
import com.example.data.model.UpdateCheckState
import com.example.data.model.UserSession
import com.example.ui.components.NaadaMark
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilCanvasDark
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilSurfaceDark
import com.example.ui.theme.MehfilSurfaceElevated
import com.example.ui.theme.MehfilTextMuted
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary
import java.util.Locale

private val cacheCapOptionsMb = listOf(128, 256, 512, 1024, 2048)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    session: UserSession,
    profile: LocalProfile,
    stats: ListeningStats,
    activeTheme: AccentPreset,
    audioCacheSizeMb: Float,
    audioCacheCapMb: Int,
    audioCacheSizeLabel: String? = null,
    updateState: UpdateCheckState,
    onUpdateProfile: (displayName: String, favoriteGenres: List<String>) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onSelectCacheCapMb: (Int) -> Unit,
    onSelectTheme: (AccentPreset) -> Unit,
    onClearCache: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateRelease: (ReleaseInfo) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val palette = LocalSongPalette.current
    var showEditProfileDialog by remember { mutableStateOf(false) }

    val resolvedName = profile.displayName.ifBlank {
        session.displayName.ifBlank { session.username.ifBlank { "Listener" } }
    }
    val cacheSizeLabel = audioCacheSizeLabel?.takeIf { it.isNotBlank() }
        ?: String.format(Locale.US, "%.1f MB", audioCacheSizeMb)
    val listeningMinutes = (stats.totalListeningMs / 60_000L).toInt()
    val listeningLabel = if (listeningMinutes >= 60) {
        "${listeningMinutes / 60}h ${listeningMinutes % 60}m"
    } else {
        "${listeningMinutes}m"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("settings_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MehfilTextPrimary
                )
            }
            Text(
                text = "Settings & Profile",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MehfilTextPrimary
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. Local Profile & Listening Stats
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(20.dp))
                    .testTag("settings_profile_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(palette.accent, palette.accentSecondary))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val initial = resolvedName.firstOrNull()?.uppercaseChar()?.toString()
                            if (!initial.isNullOrBlank()) {
                                Text(
                                    text = initial,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = palette.onAccent
                                )
                            } else {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = palette.onAccent)
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = resolvedName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MehfilTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (profile.favoriteGenres.isNotEmpty()) {
                                    profile.favoriteGenres.joinToString(" • ")
                                } else {
                                    "Local Profile • No account required"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MehfilTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { showEditProfileDialog = true },
                            modifier = Modifier.testTag("settings_edit_profile_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit profile",
                                tint = palette.accent
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatChip(label = "Plays", value = "${stats.tracksPlayed}", modifier = Modifier.weight(1f))
                        StatChip(label = "Listened", value = listeningLabel, modifier = Modifier.weight(1f))
                        StatChip(label = "Likes", value = "${stats.likedCount}", modifier = Modifier.weight(1f))
                        StatChip(label = "Lists", value = "${stats.playlistCount}", modifier = Modifier.weight(1f))
                    }
                }
            }

            // 2. Theme Selector (Dynamic Artwork + Fixed Presets)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "App Theme",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MehfilTextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Pick Dynamic Artwork to follow the playing song, or lock a custom theme across every screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MehfilTextSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AccentPreset.entries.forEach { preset ->
                            val selected = preset == activeTheme
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) preset.surfaceTint else MaterialTheme.colorScheme.background.copy(alpha = 0.55f))
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) preset.primary else MehfilHairlineBorder,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onSelectTheme(preset) }
                                    .padding(horizontal = 14.dp)
                                    .testTag("theme_option_${preset.apiId}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(listOf(preset.primary, preset.secondary))
                                        )
                                        .border(1.dp, MehfilHairlineBorder, CircleShape)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MehfilTextPrimary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = preset.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MehfilTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected theme",
                                        tint = preset.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Offline Audio Cache
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = palette.accentSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Storage & Cache",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MehfilTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$cacheSizeLabel cached",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = palette.accentSecondary
                        )
                    }
                    Text(
                        text = "Maximum cache size • Offline pinned songs stay saved when clearing cache",
                        style = MaterialTheme.typography.bodySmall,
                        color = MehfilTextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        cacheCapOptionsMb.forEach { capMb ->
                            val selected = capMb == audioCacheCapMb
                            val label = if (capMb >= 1024) "${capMb / 1024} GB" else "$capMb MB"
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCacheCapMb(capMb) },
                                label = { Text(label) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.accentSecondary,
                                    selectedLabelColor = palette.onAccent,
                                    containerColor = MehfilSurfaceElevated,
                                    labelColor = MehfilTextSecondary
                                ),
                                border = null,
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onClearCache,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MehfilHairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_clear_cache_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MehfilTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear Audio Cache ($cacheSizeLabel)", color = MehfilTextPrimary)
                    }
                }
            }

            // 4. Backup & Restore (JSON via SAF)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MehfilSurfaceDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Backup & Restore",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MehfilTextPrimary
                    )
                    Text(
                        text = "Save or restore your profile, stats, Likes, and playlists as a JSON file on your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MehfilTextSecondary
                    )
                    Text(
                        text = "Tip: Export a backup before installing updates to keep your Likes & playlists safe.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accentSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportBackup,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MehfilHairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_export_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Backup,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export", color = MehfilTextPrimary, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onImportBackup,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MehfilHairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_import_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Restore,
                                contentDescription = null,
                                tint = palette.accentSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import", color = MehfilTextPrimary, maxLines = 1)
                        }
                    }
                }
            }

            // 5. GitHub Releases Update Checker & Optional Cloud Account
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MehfilSurfaceDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "App Updates",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MehfilTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MehfilTextMuted
                        )
                    }

                    val statusText = when (updateState) {
                        UpdateCheckState.Idle -> "Check GitHub Releases for newer APKs."
                        UpdateCheckState.Checking -> "Checking for updates..."
                        is UpdateCheckState.UpToDate -> "You're up to date (v${updateState.currentVersion})."
                        is UpdateCheckState.Available -> "New release ${updateState.release.tagName} is available!"
                        is UpdateCheckState.Error -> updateState.message
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (updateState is UpdateCheckState.Available) palette.accentSecondary else MehfilTextSecondary
                    )

                    if (updateState is UpdateCheckState.Available) {
                        Button(
                            onClick = { onOpenUpdateRelease(updateState.release) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_download_update_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Download ${updateState.release.tagName}", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    OutlinedButton(
                        onClick = onCheckForUpdates,
                        enabled = updateState !is UpdateCheckState.Checking,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MehfilHairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_check_updates_button")
                    ) {
                        if (updateState is UpdateCheckState.Checking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = palette.accent,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = MehfilTextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Check for Updates", color = MehfilTextPrimary)
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = if (session.isAuthenticated) {
                            "Cloud account: ${session.displayName.ifBlank { session.username }}"
                        } else {
                            "Optional cloud sync: signed out (using local profile)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MehfilTextMuted
                    )

                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.accent),
                        border = BorderStroke(1.dp, MehfilHairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (session.isAuthenticated) "Sign Out" else "Sign In to Server (Optional)")
                    }
                }
            }

            // 6. About section crediting creator
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MehfilSurfaceDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(20.dp))
                    .testTag("settings_about_card")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "About",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MehfilTextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    NaadaMark(size = 54.dp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MehfilTextPrimary
                    )
                    Text(
                        text = "${stringResource(R.string.splash_tagline)} • v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MehfilTextMuted
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.creator_attribution),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.accent,
                        modifier = Modifier.testTag("settings_creator_attribution")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showEditProfileDialog) {
        EditProfileDialog(
            initialName = profile.displayName,
            initialGenres = profile.favoriteGenres,
            onDismiss = { showEditProfileDialog = false },
            onSave = { name, genres ->
                showEditProfileDialog = false
                onUpdateProfile(name, genres)
            }
        )
    }
}

@Composable
private fun StatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MehfilCanvasDark.copy(alpha = 0.55f))
            .border(1.dp, MehfilHairlineBorder, RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MehfilTextPrimary,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MehfilTextMuted,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditProfileDialog(
    initialName: String,
    initialGenres: List<String>,
    onDismiss: () -> Unit,
    onSave: (name: String, genres: List<String>) -> Unit
) {
    val palette = LocalSongPalette.current
    var name by remember(initialName) { mutableStateOf(initialName) }
    var genres by remember(initialGenres) { mutableStateOf(initialGenres.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MehfilSurfaceDark,
        titleContentColor = MehfilTextPrimary,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Edit Profile",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = MehfilHairlineBorder,
                        focusedTextColor = MehfilTextPrimary,
                        unfocusedTextColor = MehfilTextPrimary,
                        cursorColor = palette.accent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_profile_name_input")
                )
                Text(
                    text = "Favorite Genres",
                    style = MaterialTheme.typography.labelLarge,
                    color = MehfilTextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    naadaGenreOptions.forEach { genre ->
                        val selected = genre in genres
                        FilterChip(
                            selected = selected,
                            onClick = {
                                genres = if (selected) genres - genre else genres + genre
                            },
                            label = { Text(genre) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.accent,
                                selectedLabelColor = palette.onAccent,
                                containerColor = MehfilSurfaceElevated,
                                labelColor = MehfilTextSecondary
                            ),
                            border = null,
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = MehfilTextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim().ifBlank { "Listener" }, genres.toList()) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("edit_profile_save_button")
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
