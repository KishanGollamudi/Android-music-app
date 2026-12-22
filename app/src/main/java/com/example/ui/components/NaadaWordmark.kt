package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalSongPalette
import com.example.ui.theme.MehfilTextPrimary
import com.example.ui.theme.OutfitFontFamily

/**
 * Minimal geometric damru (hourglass Indian hand drum) emblem for Naada (नाद),
 * flanked by subtle resonance soundwave arcs with an Iris-to-Mint pastel gradient.
 */
@Composable
fun NaadaMark(
    size: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    val iris = Color(0xFF9D8DF1)
    val mint = Color(0xFF7CE7C7)

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Naada damru emblem" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val sx = w / 108f
        val sy = h / 108f

        val emblemBrush = Brush.linearGradient(
            colors = listOf(iris, mint),
            start = Offset(24f * sx, 28f * sy),
            end = Offset(84f * sx, 80f * sy)
        )

        // Upper damru drum half
        val upper = Path().apply {
            moveTo(43.5f * sx, 31f * sy)
            lineTo(64.5f * sx, 31f * sy)
            cubicTo(67.2f * sx, 31f * sy, 68.7f * sx, 34f * sy, 67.3f * sx, 36.3f * sy)
            lineTo(58.6f * sx, 50.7f * sy)
            cubicTo(58.3f * sx, 51.2f * sy, 57.7f * sx, 51.5f * sy, 57.1f * sx, 51.5f * sy)
            lineTo(50.9f * sx, 51.5f * sy)
            cubicTo(50.3f * sx, 51.5f * sy, 49.7f * sx, 51.2f * sy, 49.4f * sx, 50.7f * sy)
            lineTo(40.7f * sx, 36.3f * sy)
            cubicTo(39.3f * sx, 34f * sy, 40.8f * sx, 31f * sy, 43.5f * sx, 31f * sy)
            close()
        }
        drawPath(path = upper, brush = emblemBrush)

        // Lower damru drum half
        val lower = Path().apply {
            moveTo(50.9f * sx, 56.5f * sy)
            lineTo(57.1f * sx, 56.5f * sy)
            cubicTo(57.7f * sx, 56.5f * sy, 58.3f * sx, 56.8f * sy, 58.6f * sx, 57.3f * sy)
            lineTo(67.3f * sx, 71.7f * sy)
            cubicTo(68.7f * sx, 74f * sy, 67.2f * sx, 77f * sy, 64.5f * sx, 77f * sy)
            lineTo(43.5f * sx, 77f * sy)
            cubicTo(40.8f * sx, 77f * sy, 39.3f * sx, 74f * sy, 40.7f * sx, 71.7f * sy)
            lineTo(49.4f * sx, 57.3f * sy)
            cubicTo(49.7f * sx, 56.8f * sy, 50.3f * sx, 56.5f * sy, 50.9f * sx, 56.5f * sy)
            close()
        }
        drawPath(path = lower, brush = emblemBrush)

        // Waist band
        drawRoundRect(
            brush = emblemBrush,
            topLeft = Offset(47.2f * sx, 52.8f * sy),
            size = Size(13.6f * sx, 2.4f * sy),
            cornerRadius = CornerRadius(1.2f * sx, 1.2f * sy)
        )

        // Left & right striker cords + beads
        drawLine(
            color = iris,
            start = Offset(45.2f * sx, 54f * sy),
            end = Offset(38.6f * sx, 54f * sy),
            strokeWidth = 2.0f * sx,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = iris,
            radius = 2.4f * sx,
            center = Offset(36.5f * sx, 54f * sy)
        )

        drawLine(
            color = mint,
            start = Offset(62.8f * sx, 54f * sy),
            end = Offset(69.4f * sx, 54f * sy),
            strokeWidth = 2.0f * sx,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = mint,
            radius = 2.4f * sx,
            center = Offset(71.5f * sx, 54f * sy)
        )

        // Symmetric curved resonance arcs
        val innerArcLeft = Path().apply {
            moveTo(32.8f * sx, 43f * sy)
            quadraticTo(27.8f * sx, 54f * sy, 32.8f * sx, 65f * sy)
        }
        val outerArcLeft = Path().apply {
            moveTo(27.8f * sx, 38f * sy)
            quadraticTo(21.2f * sx, 54f * sy, 27.8f * sx, 70f * sy)
        }
        val innerArcRight = Path().apply {
            moveTo(75.2f * sx, 43f * sy)
            quadraticTo(80.2f * sx, 54f * sy, 75.2f * sx, 65f * sy)
        }
        val outerArcRight = Path().apply {
            moveTo(80.2f * sx, 38f * sy)
            quadraticTo(86.8f * sx, 54f * sy, 80.2f * sx, 70f * sy)
        }

        val innerStroke = Stroke(width = 2.3f * sx, cap = StrokeCap.Round)
        val outerStroke = Stroke(width = 2.1f * sx, cap = StrokeCap.Round)

        drawPath(innerArcLeft, brush = emblemBrush, style = innerStroke)
        drawPath(outerArcLeft, brush = emblemBrush, style = outerStroke, alpha = 0.82f)
        drawPath(innerArcRight, brush = emblemBrush, style = innerStroke)
        drawPath(outerArcRight, brush = emblemBrush, style = outerStroke, alpha = 0.82f)
    }
}

/**
 * Stylized lowercase `naada.` wordmark paired with the geometric damru glyph.
 */
@Composable
fun NaadaWordmark(
    modifier: Modifier = Modifier,
    showMark: Boolean = true,
    markSize: Dp = 28.dp,
    fontSize: TextUnit = 26.sp,
    spacing: Dp = 10.dp
) {
    val accent = LocalSongPalette.current.accent

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing)
    ) {
        if (showMark) {
            NaadaMark(size = markSize)
        }
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = MehfilTextPrimary)) {
                    append("naada")
                }
                withStyle(SpanStyle(color = accent)) {
                    append(".")
                }
            },
            fontFamily = OutfitFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            letterSpacing = (-0.6).sp
        )
    }
}
