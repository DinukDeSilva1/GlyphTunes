package com.metrolist.shared.ui.glyph

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

// Faint Nothing (3a) back plate: ribbon traces, flat plates and screws. Paths are cached, so scrolling stays cheap.
fun Modifier.glyphBackdrop(ink: Color): Modifier =
    drawWithCache {
        // Dark ink on a light page needs more weight to be seen.
        val weight = if (ink.luminance() < 0.5f) 2f else 1f
        val w = size.width
        val h = size.height
        val line = Stroke(1.dp.toPx())
        val gap = 7.dp.toPx()
        val ribbons =
            List(6) { i ->
                val d = i * gap
                Path().apply {
                    moveTo(0f, h * 0.12f + d)
                    lineTo(w * 0.62f, h * 0.12f + d)
                    quadraticTo(w * 0.94f - d, h * 0.12f + d, w * 0.94f - d, h * 0.30f)
                    lineTo(w * 0.94f - d, h * 0.55f)
                    moveTo(w * 0.34f + d, h * 0.36f)
                    lineTo(w * 0.34f + d, h * 0.66f)
                    quadraticTo(w * 0.34f + d, h * 0.80f - d, w * 0.68f, h * 0.80f - d)
                }
            }
        val screws =
            listOf(Offset(w * 0.08f, h * 0.05f), Offset(w * 0.92f, h * 0.68f), Offset(w * 0.10f, h * 0.90f))
        onDrawBehind {
            drawRoundRect(ink.copy(alpha = 0.025f * weight), Offset(0f, h * 0.42f), Size(w * 0.28f, h * 0.24f), CornerRadius(12.dp.toPx()))
            ribbons.forEach { drawPath(it, ink.copy(alpha = 0.07f * weight), style = line) }
            screws.forEach {
                drawCircle(ink.copy(alpha = 0.10f * weight), 9.dp.toPx(), it, style = line)
                drawCircle(ink.copy(alpha = 0.10f * weight), 3.dp.toPx(), it, style = line)
            }
        }
    }
