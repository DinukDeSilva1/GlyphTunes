package com.metrolist.shared.ui.glyph

import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The GlyphTunes note, loading dot by dot. */
@Composable
fun GlyphLoader(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    val head by rememberInfiniteTransition(label = "glyphLoader").animateFloat(
        initialValue = 0f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "head",
    )
    val red = MaterialTheme.colorScheme.tertiary
    Canvas(modifier.size(48.dp)) {
        val unit = size.minDimension / 24f
        val dots = listOf(11 to 19, 8 to 19, 8 to 16, 11 to 16, 14 to 16, 14 to 13, 14 to 10, 14 to 7, 14 to 4, 17 to 5, 19 to 8)
        dots.forEachIndexed { i, (x, y) ->
            val lit = (head - i).coerceIn(0f, 1f) * (14f - head).coerceIn(0f, 1f)
            val ink = if (i == dots.lastIndex) red else color
            drawCircle(ink.copy(alpha = 0.12f + 0.88f * lit), 1.35f * unit, Offset(x * unit, y * unit))
        }
    }
}

/** The note filling dot by dot as [progress] goes from 0 to 1. */
@Composable
fun GlyphProgressNote(progress: () -> Float, modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val unit = size.minDimension / 24f
        val dots = listOf(11 to 19, 8 to 19, 8 to 16, 11 to 16, 14 to 16, 14 to 13, 14 to 10, 14 to 7, 14 to 4, 17 to 5, 19 to 8)
        val head = progress().coerceIn(0f, 1f) * dots.size
        dots.forEachIndexed { i, (x, y) ->
            val lit = (head - i).coerceIn(0f, 1f)
            drawCircle(color.copy(alpha = 0.18f + 0.82f * lit), 1.35f * unit, Offset(x * unit, y * unit))
        }
    }
}
