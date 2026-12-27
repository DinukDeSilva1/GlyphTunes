package com.metrolist.shared.ui.glyph

import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.MaterialTheme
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
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val ink = if (light) Color(0xFF6B6B6B) else Color.White
    Canvas(Modifier.fillMaxSize()) {
        val level = GlyphLevel.value
        val swell = 0.5f + 1.7f * level
        listOf(22.dp to 0.10f, 13.dp to 0.22f, 7.dp to 0.45f, 3.dp to 1f).forEach { (w, a) ->
            drawRoundRect(
                ink.copy(alpha = a * (0.2f + 0.8f * level)),
                cornerRadius = CornerRadius(36.dp.toPx()),
                style = Stroke(w.toPx() * swell),
            )
        }
    }
}
