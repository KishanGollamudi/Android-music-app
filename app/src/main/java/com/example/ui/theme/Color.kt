package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Deep obsidian editorial dark surfaces with elevated frosted glass hierarchy
val MehfilCanvasDark = Color(0xFF0B0C10)
val MehfilSurfaceDark = Color(0xFF161821)
val MehfilSurfaceElevated = Color(0xFF1F222E)
val MehfilHairlineBorder = Color(0x18FFFFFF) // White @ ~9% alpha
val MehfilGlassFill = Color(0xDE161821)
val MehfilTextPrimary = Color(0xFFF6F5FB)
val MehfilTextSecondary = Color(0xFFA9A6BC)
val MehfilTextMuted = Color(0xFF726F86)
val MehfilLikeActive = Color(0xFFFF5C8A)
val MehfilError = Color(0xFFFF7A85)

/**
 * Persistent soft-pastel accent themes for Naada Android.
 * Default is IRIS.
 */
enum class AccentPreset(
    val label: String,
    val apiId: String,
    val primary: Color,
    val secondary: Color,
    val ambientTop: Color,
    val ambientMid: Color,
    val surfaceTint: Color,
    val onAccent: Color
) {
    IRIS(
        label = "Iris",
        apiId = "iris",
        primary = Color(0xFF9D8DF1),
        secondary = Color(0xFF7CE7C7),
        ambientTop = Color(0xFF252041),
        ambientMid = Color(0xFF171625),
        surfaceTint = Color(0xFF1F1D30),
        onAccent = Color(0xFF100E1B)
    ),
    MINT(
        label = "Mint",
        apiId = "mint",
        primary = Color(0xFF7CE7C7),
        secondary = Color(0xFFA7F3D0),
        ambientTop = Color(0xFF143129),
        ambientMid = Color(0xFF121C1B),
        surfaceTint = Color(0xFF182624),
        onAccent = Color(0xFF0E1B16)
    ),
    CLOUD(
        label = "Cloud",
        apiId = "cloud",
        primary = Color(0xFF93C5FD),
        secondary = Color(0xFFBFDBFE),
        ambientTop = Color(0xFF192842),
        ambientMid = Color(0xFF131824),
        surfaceTint = Color(0xFF1A2233),
        onAccent = Color(0xFF0F1726)
    ),
    CYBERPUNK_LAVENDER(
        label = "Cyberpunk",
        apiId = "cyberpunk-lavender",
        primary = Color(0xFFD98BFF),
        secondary = Color(0xFFF0ABFC),
        ambientTop = Color(0xFF391845),
        ambientMid = Color(0xFF1C1226),
        surfaceTint = Color(0xFF2A1836),
        onAccent = Color(0xFF180A21)
    );

    companion object {
        fun fromIdOrName(raw: String?): AccentPreset? {
            if (raw.isNullOrBlank()) return null
            val normalized = raw.trim().lowercase().replace("_", "-").replace(" ", "-")
            return entries.firstOrNull {
                it.name.lowercase().replace("_", "-") == normalized ||
                    it.apiId == normalized ||
                    it.label.lowercase() == normalized ||
                    (normalized.contains("cyber") && it == CYBERPUNK_LAVENDER) ||
                    (normalized.contains("lavender") && it == CYBERPUNK_LAVENDER) ||
                    (normalized.contains("mint") && it == MINT) ||
                    (normalized.contains("cloud") && it == CLOUD) ||
                    (normalized.contains("iris") && it == IRIS)
            }
        }
    }
}
