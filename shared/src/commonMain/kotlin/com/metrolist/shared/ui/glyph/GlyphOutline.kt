package com.metrolist.shared.ui.glyph

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

object GlyphLevel {
    var value by mutableFloatStateOf(0f)
}

@Composable
fun GlyphOutline() {
    val level by animateFloatAsState(GlyphLevel.value, tween(90))
    Canvas(Modifier.fillMaxSize()) {
        // Wide faint strokes under a sharp core. The grey one keeps white visible on the light theme.
        listOf(18.dp to 0.10f, 11.dp to 0.20f, 6.dp to 0.40f, 3.dp to 1f).forEachIndexed { i, (w, a) ->
            val color = if (i == 0) Color.Gray else Color.White
            drawRoundRect(color.copy(alpha = a * (0.35f + 0.65f * level)), cornerRadius = CornerRadius(36.dp.toPx()), style = Stroke(w.toPx()))
        }
    }
}
