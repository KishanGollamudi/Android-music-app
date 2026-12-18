package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.model.UserSession
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilSurfaceDark
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun SettingsSheet(
    session: UserSession,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSelectAccentPreset: (AccentPreset) -> Unit,
    onSaveSettings: (highQuality: Boolean, cellular: Boolean, baseUrl: String, accentPreset: AccentPreset) -> Unit,
    onLogout: () -> Unit
) {
    val songPalette = LocalSongPalette.current
    var highQuality by remember(settings) { mutableStateOf(settings.highQualityAudio) }
    var cellular by remember(settings) { mutableStateOf(settings.streamOnCellular) }
    var baseUrl by remember(settings) { mutableStateOf(settings.serverBaseUrl) }
    var selectedPreset by remember(settings) { mutableStateOf(settings.accentPreset) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MehfilSurfaceDark,
        contentColor = MehfilTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { testTagsAsResourceId = true }
                .padding(horizontal = 22.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                color = MehfilTextPrimary
            )

            Text(
                text = "Signed in as ${session.displayName.ifBlank { session.username }}",
                style = MaterialTheme.typography.bodyMedium,
                color = MehfilTextSecondary
            )

            HorizontalDivider(color = MehfilHairlineBorder)

            // Default Accent Color Picker (when idle / fallback)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Default Accent Theme",
                    style = MaterialTheme.typography.titleSmall,
                    color = MehfilTextPrimary
                )
                Text(
                    text = "Used when idle; adapts automatically to album art during playback",
                    style = MaterialTheme.typography.bodySmall,
                    color = MehfilTextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AccentPreset.entries.forEach { preset ->
                        val isSelected = preset == selectedPreset
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) preset.primary.copy(alpha = 0.16f)
                                    else Color.White.copy(alpha = 0.04f)
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) preset.primary else MehfilHairlineBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    selectedPreset = preset
                                    onSelectAccentPreset(preset)
                                }
                                .padding(vertical = 10.dp)
                                .testTag("accent_preset_${preset.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(preset.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "${preset.label} selected",
                                        tint = preset.onAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) MehfilTextPrimary else MehfilTextSecondary
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MehfilHairlineBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "High-Bitrate Streaming",
                        style = MaterialTheme.typography.titleSmall,
                        color = MehfilTextPrimary
                    )
                    Text(
                        text = "Prefer 320kbps AAC/FLAC streams",
                        style = MaterialTheme.typography.bodySmall,
                        color = MehfilTextSecondary
                    )
                }
                Switch(
                    checked = highQuality,
                    onCheckedChange = { highQuality = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = songPalette.onAccent,
                        checkedTrackColor = songPalette.accent
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Stream on Cellular",
                        style = MaterialTheme.typography.titleSmall,
                        color = MehfilTextPrimary
                    )
                    Text(
                        text = "Allow playback over 4G / 5G",
                        style = MaterialTheme.typography.bodySmall,
                        color = MehfilTextSecondary
                    )
                }
                Switch(
                    checked = cellular,
                    onCheckedChange = { cellular = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = songPalette.onAccent,
                        checkedTrackColor = songPalette.accent
                    )
                )
            }

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Server Endpoint") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = songPalette.accent,
                    unfocusedBorderColor = MehfilHairlineBorder,
                    focusedTextColor = MehfilTextPrimary,
                    unfocusedTextColor = MehfilTextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onLogout()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Sign Out", color = Color(0xFFFF6B6B))
                }
                Button(
                    onClick = {
                        onSaveSettings(highQuality, cellular, baseUrl, selectedPreset)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = songPalette.accent,
                        contentColor = songPalette.onAccent
                    )
                ) {
                    Text("Save")
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}
