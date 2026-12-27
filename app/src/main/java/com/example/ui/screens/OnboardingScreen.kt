package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.NaadaMark
import com.example.ui.components.NaadaWordmark
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilCanvasDark
import com.example.ui.theme.MehfilHairlineBorder
import com.example.ui.theme.MehfilSurfaceDark
import com.example.ui.theme.MehfilTextMuted
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.MehfilTextSecondary

val naadaGenreOptions = listOf(
    "Telugu Hits",
    "Hindi Classics",
    "Lo-Fi",
    "Indie",
    "Devotional",
    "Global Pop",
    "Acoustic",
    "Chill"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    onComplete: (displayName: String, favoriteGenres: List<String>) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSongPalette.current
    var displayName by remember { mutableStateOf("") }
    var selectedGenres by remember { mutableStateOf(setOf<String>()) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MehfilCanvasDark)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        palette.ambientTop.copy(alpha = 0.65f),
                        MehfilCanvasDark,
                        MehfilCanvasDark
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("onboarding_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            NaadaMark(size = 76.dp)
            Spacer(modifier = Modifier.height(12.dp))
            NaadaWordmark(showMark = false, fontSize = 34.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Welcome! Set up your local profile — no account required.",
                style = MaterialTheme.typography.bodyMedium,
                color = MehfilTextSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Display Name") },
                placeholder = { Text("Listener") },
                leadingIcon = {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = MehfilTextSecondary)
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = MehfilHairlineBorder,
                    focusedContainerColor = MehfilSurfaceDark,
                    unfocusedContainerColor = MehfilSurfaceDark,
                    focusedTextColor = MehfilTextPrimary,
                    unfocusedTextColor = MehfilTextPrimary,
                    cursorColor = palette.accent
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        onComplete(
                            displayName.trim().ifBlank { "Listener" },
                            selectedGenres.toList()
                        )
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_name_input")
            )

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Favorite Genres (Optional)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MehfilTextPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                naadaGenreOptions.forEach { genre ->
                    val selected = genre in selectedGenres
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedGenres = if (selected) {
                                selectedGenres - genre
                            } else {
                                selectedGenres + genre
                            }
                        },
                        label = {
                            Text(
                                text = genre,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accent,
                            selectedLabelColor = palette.onAccent,
                            containerColor = MehfilSurfaceDark,
                            labelColor = MehfilTextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = MehfilHairlineBorder,
                            selectedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Button(
                onClick = {
                    onComplete(
                        displayName.trim().ifBlank { "Listener" },
                        selectedGenres.toList()
                    )
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("onboarding_continue_button")
            ) {
                Text(
                    text = "Start Listening",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            TextButton(
                onClick = onSkip,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("onboarding_skip_button")
            ) {
                Text("Skip for now", color = MehfilTextSecondary)
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = stringResource(R.string.creator_attribution),
                style = MaterialTheme.typography.labelSmall,
                color = MehfilTextMuted
            )
        }
    }
}
