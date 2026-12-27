package com.metrolist.shared.ui.glyph

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val GlyphRed = Color(0xFFD71921)

// Share of the circle over which the red head cools into the ink colour.
private const val RED_TAIL = 0.14f

/** A record inside one continuous light bar that fills with the song: red at the head, ink behind it. */
fun Modifier.glyphNowRing(
    progress: () -> Float,
    ink: Color,
): Modifier =
    drawBehind {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outer = size.minDimension / 2f
        val width = 7.dp.toPx()
        val ring = outer - 6.dp.toPx()
        val topLeft = Offset(center.x - ring, center.y - ring)
        val arc = Size(ring * 2f, ring * 2f)
        val done = progress().coerceIn(0f, 1f)
        val level = GlyphLevel.value

        // Grooves of the record.
        for (i in 0..2) {
            drawCircle(ink.copy(alpha = 0.18f), outer - (15 + i * 4).dp.toPx(), center, style = Stroke(1.dp.toPx()))
        }
        // The unlit bar.
        drawCircle(ink.copy(alpha = 0.12f), ring, center, style = Stroke(width))

        // Turned so that the bar starts at twelve o'clock.
        rotate(-90f, center) {
            if (done > 0f) {
                val tail = min(done, RED_TAIL)
                val brush =
                    Brush.sweepGradient(
                        0f to ink,
                        done - tail to ink,
                        done to GlyphRed,
                        // Red past the head for its round end, then ink again for the round end at the start.
                        done + (1f - done) / 2f to GlyphRed,
                        done + (1f - done) / 2f to ink,
                        1f to ink,
                        center = center,
                    )
                listOf(2.6f to 0.05f, 2.0f to 0.08f, 1.5f to 0.14f, 1f to 1f).forEach { (scale, alpha) ->
                    val glow = if (scale > 1f) alpha * (0.7f + level) else alpha
                    drawArc(
                        brush = brush,
                        startAngle = 0f,
                        sweepAngle = done * 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arc,
                        alpha = glow.coerceAtMost(1f),
                        style = Stroke(width * scale * if (scale > 1f) 1f + 0.3f * level else 1f, cap = StrokeCap.Round),
                    )
                }
            }
            val angle = done * 2f * PI.toFloat()
            val head = Offset(center.x + cos(angle) * ring, center.y + sin(angle) * ring)
            drawCircle(GlyphRed.copy(alpha = 0.10f + 0.10f * level), width * (1.5f + 0.4f * level), head)
            drawCircle(GlyphRed.copy(alpha = 0.20f), width, head)
            drawCircle(GlyphRed, width / 2f, head)
        }
    }
