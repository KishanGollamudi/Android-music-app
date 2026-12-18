package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Rich dark-tinted surfaces (never flat pure black)
val MehfilCanvasDark = Color(0xFF141218)
val MehfilSurfaceDark = Color(0xFF1C1924)
val MehfilSurfaceElevated = Color(0xFF262230)
val MehfilHairlineBorder = Color(0x14FFFFFF) // White @ ~8% alpha
val MehfilGlassFill = Color(0xCC1B1823)
val MehfilTextPrimary = Color(0xFFF6F5FA)
val MehfilTextSecondary = Color(0xFFA8A4B8)
val MehfilTextMuted = Color(0xFF747084)
val MehfilLikeActive = Color(0xFFFF4D6D)
val MehfilError = Color(0xFFFF6B6B)

enum class AccentPreset(
    val label: String,
    val primary: Color,
    val secondary: Color,
    val ambientTop: Color,
    val ambientMid: Color,
    val surfaceTint: Color,
    val onAccent: Color
) {
    ORANGE(
        label = "Orange",
        primary = Color(0xFFFF6B2B),
        secondary = Color(0xFFFF9A62),
        ambientTop = Color(0xFF3A1E16),
        ambientMid = Color(0xFF1F161B),
        surfaceTint = Color(0xFF251B20),
        onAccent = Color(0xFF141218)
    ),
    RED(
        label = "Red",
        primary = Color(0xFFFF3B5C),
        secondary = Color(0xFFFF758F),
        ambientTop = Color(0xFF3A1521),
        ambientMid = Color(0xFF1F141C),
        surfaceTint = Color(0xFF261922),
        onAccent = Color(0xFFFAFAFC)
    ),
    BLUE(
        label = "Blue",
        primary = Color(0xFF3B82F6),
        secondary = Color(0xFF70A9FF),
        ambientTop = Color(0xFF16243D),
        ambientMid = Color(0xFF161924),
        surfaceTint = Color(0xFF1B202E),
        onAccent = Color(0xFFFAFAFC)
    ),
    GREEN(
        label = "Green",
        primary = Color(0xFF1DB954),
        secondary = Color(0xFF5CE08A),
        ambientTop = Color(0xFF132E20),
        ambientMid = Color(0xFF151C1B),
        surfaceTint = Color(0xFF192420),
        onAccent = Color(0xFF141218)
    )
}
