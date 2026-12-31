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
 * Persistent themes for Naada Android.
 * DYNAMIC adapts reactively to the currently playing song's artwork (default).
 * Fixed presets (IRIS, MINT, CLOUD, CYBERPUNK_LAVENDER) visibly apply across the whole app.
 */
enum class AccentPreset(
    val label: String,
    val description: String,
    val apiId: String,
    val primary: Color,
    val secondary: Color,
    val ambientTop: Color,
    val ambientMid: Color,
    val surfaceTint: Color,
    val canvasColor: Color,
    val surfaceColor: Color,
    val onAccent: Color,
    val isDynamic: Boolean = false
) {
    DYNAMIC(
        label = "Dynamic Artwork",
        description = "Adapts colors to the playing song",
        apiId = "dynamic",
        primary = Color(0xFF9D8DF1),
        secondary = Color(0xFF7CE7C7),
        ambientTop = Color(0xFF252041),
        ambientMid = Color(0xFF171625),
        surfaceTint = Color(0xFF1F1D30),
        canvasColor = Color(0xFF0B0C10),
        surfaceColor = Color(0xFF161821),
        onAccent = Color(0xFF100E1B),
        isDynamic = true
    ),
    IRIS(
        label = "Iris Night",
        description = "Soft violet & mint on deep indigo",
        apiId = "iris",
        primary = Color(0xFF9D8DF1),
        secondary = Color(0xFF7CE7C7),
        ambientTop = Color(0xFF2D2357),
        ambientMid = Color(0xFF19152E),
        surfaceTint = Color(0xFF241F3E),
        canvasColor = Color(0xFF0E0B1A),
        surfaceColor = Color(0xFF19152B),
        onAccent = Color(0xFF100E1B)
    ),
    MINT(
        label = "Emerald Mint",
        description = "Fresh mint accents on deep jade",
        apiId = "mint",
        primary = Color(0xFF6EE7B7),
        secondary = Color(0xFF99F6E4),
        ambientTop = Color(0xFF134036),
        ambientMid = Color(0xFF0F2622),
        surfaceTint = Color(0xFF16322C),
        canvasColor = Color(0xFF071311),
        surfaceColor = Color(0xFF10221E),
        onAccent = Color(0xFF062019)
    ),
    CLOUD(
        label = "Sky Cloud",
        description = "Crisp ice blue on midnight slate",
        apiId = "cloud",
        primary = Color(0xFF7DD3FC),
        secondary = Color(0xFFBFDBFE),
        ambientTop = Color(0xFF173154),
        ambientMid = Color(0xFF111D30),
        surfaceTint = Color(0xFF182840),
        canvasColor = Color(0xFF080F1B),
        surfaceColor = Color(0xFF111B2D),
        onAccent = Color(0xFF071829)
    ),
    CYBERPUNK_LAVENDER(
        label = "Cyberpunk",
        description = "Electric orchid on plum obsidian",
        apiId = "cyberpunk-lavender",
        primary = Color(0xFFE879F9),
        secondary = Color(0xFFF472B6),
        ambientTop = Color(0xFF471856),
        ambientMid = Color(0xFF24112E),
        surfaceTint = Color(0xFF331840),
        canvasColor = Color(0xFF120817),
        surfaceColor = Color(0xFF21102A),
        onAccent = Color(0xFF1E0726)
    );

    companion object {
        fun fromIdOrName(raw: String?): AccentPreset? {
            if (raw.isNullOrBlank()) return null
            val normalized = raw.trim().lowercase().replace("_", "-").replace(" ", "-")
            return entries.firstOrNull {
                it.name.lowercase().replace("_", "-") == normalized ||
                    it.apiId == normalized ||
                    it.label.lowercase().replace(" ", "-") == normalized ||
                    (normalized.contains("dynamic") && it == DYNAMIC) ||
                    (normalized.contains("artwork") && it == DYNAMIC) ||
                    (normalized.contains("cyber") && it == CYBERPUNK_LAVENDER) ||
                    (normalized.contains("lavender") && it == CYBERPUNK_LAVENDER) ||
                    (normalized.contains("mint") && it == MINT) ||
                    (normalized.contains("cloud") && it == CLOUD) ||
                    (normalized.contains("iris") && it == IRIS)
            }
        }
    }
}
