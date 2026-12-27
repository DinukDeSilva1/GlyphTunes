package com.metrolist.shared.ui.glyph

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A record in a ring of glyph dots: the dots light with the song's progress, with a red dot at the head. */
fun Modifier.glyphNowRing(
    progress: () -> Float,
    ink: Color,
): Modifier =
    drawBehind {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outer = size.minDimension / 2f
        val count = 48
        val head = (progress().coerceIn(0f, 1f) * (count - 1)).toInt()
        val ring = outer - 5.dp.toPx()
        repeat(count) { i ->
            val angle = (i.toFloat() / count) * 2f * PI.toFloat() - PI.toFloat() / 2f
            val at = Offset(center.x + cos(angle) * ring, center.y + sin(angle) * ring)
            val color = if (i == head) Color(0xFFD71921) else ink
            if (i <= head) drawCircle(color.copy(alpha = 0.14f), 6.dp.toPx(), at)
            drawCircle(color.copy(alpha = if (i <= head) 1f else 0.18f), 2.6.dp.toPx(), at)
        }
        // Grooves of the record.
        for (i in 0..2) {
            drawCircle(ink.copy(alpha = 0.14f), outer - (14 + i * 4).dp.toPx(), center, style = Stroke(1.dp.toPx()))
        }
    }
