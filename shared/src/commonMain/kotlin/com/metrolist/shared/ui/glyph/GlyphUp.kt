package com.metrolist.shared.ui.glyph

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.settings.Settings

internal val GlyphInkOnLight = Color(0xFF0B0B0D)

/** Black on light themes, white on dark themes. */
@Composable
fun glyphInk(): Color = if (MaterialTheme.colorScheme.background.luminance() > 0.5f) GlyphInkOnLight else Color.White

/**
 * "Glyph Up" (beta): lights the edge of the element it is applied to, and brightens with the music.
 * The glow is drawn inwards, so scrolling rows and parent clips cannot cut it off.
 *
 * [visibleHeight] is for controls such as chips, whose touch target is taller than what they draw.
 */
@Composable
fun Modifier.glyphUp(
    shape: Shape,
    visibleHeight: Dp? = null,
): Modifier {
    if (!Settings.shared.glyphUp) return this
    val ink = glyphInk()
    // A few brightness steps: redrawing on every audio buffer makes scrolling stutter.
    val beat = remember { derivedStateOf { (GlyphLevel.value * 6).toInt() / 6f } }
    return drawWithCache {
        val visible = visibleHeight?.toPx()
        val padded = visible != null && size.height > visible && size.height <= 48.dp.toPx() + 1f
        val height = if (padded) visible!! else size.height
        val path =
            Path().apply {
                addOutline(shape.createOutline(Size(size.width, height), layoutDirection, this@drawWithCache))
                translate(Offset(0f, (size.height - height) / 2f))
            }
        // How far each layer reaches inwards, and how strong it is.
        val layers = listOf(9.dp to 0.04f, 7.dp to 0.05f, 5.dp to 0.07f, 3.5.dp to 0.11f, 2.4.dp to 0.18f)
        val core = Stroke(3.dp.toPx())
        onDrawWithContent {
            drawContent()
            val level = beat.value
            clipPath(path) {
                layers.forEach { (depth, alpha) ->
                    // Stroke is centred on the edge and clipped, so twice the depth is asked for.
                    drawPath(
                        path,
                        ink.copy(alpha = alpha * (0.7f + 0.9f * level)),
                        style = Stroke(depth.toPx() * 2f * (0.75f + 0.6f * level)),
                    )
                }
                drawPath(path, ink.copy(alpha = 0.75f + 0.25f * level), style = core)
            }
        }
    }
}
