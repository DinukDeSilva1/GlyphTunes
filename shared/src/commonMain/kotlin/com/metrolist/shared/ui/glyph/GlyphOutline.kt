package com.metrolist.shared.ui.glyph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.max

object GlyphLevel {
    var value by mutableFloatStateOf(0f)
}

/** Radii of the physical screen corners, in pixels. */
data class GlyphCorners(
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float,
)

object GlyphScreen {
    /** Null where the platform cannot report its corners. */
    var corners by mutableStateOf<GlyphCorners?>(null)
}

/**
 * Outline Glyph (beta): one continuous light around the screen. The whole frame and the glow it
 * throws inwards swell with the beat.
 */
@Composable
fun GlyphOutline(ink: Color) {
    var level by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceAtMost(0.1f)
                last = now
                // Rise at once on a hit, fall gently.
                level = max(GlyphLevel.value, level - dt * 2.8f).coerceIn(0f, 1f)
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val inset = 2.5.dp.toPx()
        val corners = GlyphScreen.corners
        val fallback = 28.dp.toPx()

        // Follows the curve of the glass: the inner curve is the screen radius less the inset.
        fun radius(screen: Float?) = CornerRadius(((screen ?: fallback) - inset).coerceAtLeast(0f))

        val path =
            Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = Rect(inset, inset, size.width - inset, size.height - inset),
                        topLeft = radius(corners?.topLeft),
                        topRight = radius(corners?.topRight),
                        bottomRight = radius(corners?.bottomRight),
                        bottomLeft = radius(corners?.bottomLeft),
                    ),
                )
            }
        val spread = 0.45f + 0.55f * level
        val strength = 0.35f + 0.65f * level
        // Many faint layers give a smooth falloff instead of visible bands.
        val layers =
            listOf(
                44.dp to 0.025f,
                34.dp to 0.035f,
                26.dp to 0.045f,
                19.dp to 0.065f,
                13.dp to 0.10f,
                8.dp to 0.18f,
            )
        layers.forEach { (width, alpha) ->
            drawPath(path, ink.copy(alpha = alpha * strength), style = Stroke(width.toPx() * spread))
        }
        drawPath(path, ink.copy(alpha = 0.45f + 0.55f * level), style = Stroke((3f + 1.5f * level).dp.toPx()))
    }
}
