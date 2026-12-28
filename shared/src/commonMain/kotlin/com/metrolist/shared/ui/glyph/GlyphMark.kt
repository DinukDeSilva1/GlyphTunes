package com.metrolist.shared.ui.glyph

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color

private val Dots =
    listOf(14 to 4, 14 to 7, 14 to 10, 14 to 13, 14 to 16, 17 to 5, 19 to 8, 11 to 16, 8 to 16, 8 to 19, 11 to 19)

/** The GlyphTunes note, drawn in dots with one red signal dot. */
@Composable
fun GlyphMark(
    modifier: Modifier = Modifier,
    ink: Color = MaterialTheme.colorScheme.onSurface,
) {
    val red = MaterialTheme.colorScheme.tertiary
    Canvas(modifier) {
        val unit = size.minDimension / 24f
        Dots.forEachIndexed { index, (x, y) ->
            drawCircle(if (index == 6) red else ink, 1.35f * unit, Offset(x * unit, y * unit))
        }
    }
}
