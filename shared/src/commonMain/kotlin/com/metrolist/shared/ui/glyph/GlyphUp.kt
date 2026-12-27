package com.metrolist.shared.ui.glyph

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.metrolist.shared.settings.Settings

/** Greyish black on light themes, white on dark themes, so the light stays visible on both. */
@Composable
fun glyphInk(): Color = if (MaterialTheme.colorScheme.background.luminance() > 0.5f) Color(0xFF38383B) else Color.White

/** "Glyph Up" (beta): lights the outline of the element it is applied to. */
@Composable
fun Modifier.glyphUp(shape: Shape): Modifier {
    if (!Settings.shared.glyphUp) return this
    val ink = glyphInk()
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        // Wide and faint to narrow and bright reads as a glow without needing a blur.
        val layers = listOf(10.dp to 0.05f, 6.5.dp to 0.09f, 3.5.dp to 0.18f, 1.4.dp to 0.85f)
        onDrawWithContent {
            drawContent()
            layers.forEach { (width, alpha) ->
                drawOutline(outline, ink.copy(alpha = alpha), style = Stroke(width.toPx()))
            }
        }
    }
}
