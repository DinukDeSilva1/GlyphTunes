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

/** A ring of eight dots with a light that runs around it. */
@Composable
fun GlyphLoader(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    val head by rememberInfiniteTransition(label = "glyphLoader").animateFloat(
        initialValue = 0f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "head",
    )
    Canvas(modifier.size(48.dp)) {
        val ring = size.minDimension * 0.34f
        repeat(8) { i ->
            val angle = i * PI.toFloat() / 4f
            val age = (head - i + 8f) % 8f
            drawCircle(
                color = color.copy(alpha = 1f - age / 9f),
                radius = size.minDimension * 0.07f,
                center = Offset(center.x + ring * cos(angle), center.y + ring * sin(angle)),
            )
        }
    }
}
