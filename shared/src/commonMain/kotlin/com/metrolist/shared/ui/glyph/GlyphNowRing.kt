package com.metrolist.shared.ui.glyph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

private val GlyphRed = Color(0xFFD71921)

// Length of the red head, in degrees, and the number of steps it cools into ink over.
private const val TAIL_DEGREES = 56f
private const val TAIL_STEPS = 28

// Seconds each value takes to cover most of the way to its target.
private const val PROGRESS_EASE = 0.18f
private const val BEAT_RISE = 0.06f
private const val BEAT_FALL = 0.30f

/** A record inside one continuous light bar that fills with the song: red at the head, ink behind it. */
@Composable
fun Modifier.glyphNowRing(
    progress: () -> Float,
    ink: Color,
): Modifier {
    val target by rememberUpdatedState(progress)
    var shown by remember {
        mutableFloatStateOf(Snapshot.withoutReadObservation { progress().coerceIn(0f, 1f) })
    }
    var beat by remember { mutableFloatStateOf(0f) }

    // Eases towards the player's values on every frame, and sleeps once there is nothing left to move.
    LaunchedEffect(Unit) {
        fun moving() = shown != target().coerceIn(0f, 1f) || beat != GlyphLevel.value
        while (true) {
            snapshotFlow { moving() }.first { it }
            var last = withFrameNanos { it }
            while (moving()) {
                withFrameNanos { now ->
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    last = now
                    val goal = target().coerceIn(0f, 1f)
                    val next = shown + (goal - shown) * (1f - exp(-dt / PROGRESS_EASE))
                    shown = if (abs(goal - next) < 0.0002f) goal else next
                    val level = GlyphLevel.value
                    val ease = if (level > beat) BEAT_RISE else BEAT_FALL
                    val pulse = beat + (level - beat) * (1f - exp(-dt / ease))
                    beat = if (abs(level - pulse) < 0.005f) level else pulse
                }
            }
        }
    }

    return drawBehind {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outer = size.minDimension / 2f
        val width = 7.dp.toPx()
        val ring = outer - 6.dp.toPx()
        val topLeft = Offset(center.x - ring, center.y - ring)
        val arc = Size(ring * 2f, ring * 2f)
        val sweep = shown * 360f

        // Grooves of the record.
        for (i in 0..2) {
            drawCircle(ink.copy(alpha = 0.18f), outer - (15 + i * 4).dp.toPx(), center, style = Stroke(1.dp.toPx()))
        }
        // The unlit bar.
        drawCircle(ink.copy(alpha = 0.12f), ring, center, style = Stroke(width))

        // Angles start at twelve o'clock.
        fun light(color: Color, start: Float, length: Float, stroke: Float, cap: StrokeCap) {
            drawArc(color, start - 90f, length, false, topLeft, arc, style = Stroke(stroke, cap = cap))
        }

        if (sweep > 0f) {
            // Soft glow, swelling with the beat.
            light(ink.copy(alpha = 0.04f + 0.04f * beat), 0f, sweep, width * (2.4f + 0.7f * beat), StrokeCap.Round)
            light(ink.copy(alpha = 0.07f + 0.06f * beat), 0f, sweep, width * (1.7f + 0.4f * beat), StrokeCap.Round)
            light(ink, 0f, sweep, width, StrokeCap.Round)

            // Short solid steps rather than a sweep gradient, which leaves a seam at twelve o'clock.
            val tail = min(sweep, TAIL_DEGREES)
            val step = tail / TAIL_STEPS
            for (i in 0 until TAIL_STEPS) {
                val start = sweep - tail + i * step
                val color = lerp(ink, GlyphRed, (i + 1f) / TAIL_STEPS)
                // Each step overlaps the next, so no hairline shows between them.
                light(color, start, min(step + 0.6f, sweep - start), width, StrokeCap.Butt)
            }
        }

        val angle = (sweep - 90f) * PI.toFloat() / 180f
        val head = Offset(center.x + cos(angle) * ring, center.y + sin(angle) * ring)
        drawCircle(GlyphRed.copy(alpha = 0.08f + 0.08f * beat), width * (1.4f + 0.5f * beat), head)
        drawCircle(GlyphRed.copy(alpha = 0.20f), width * (0.95f + 0.15f * beat), head)
        drawCircle(GlyphRed, width / 2f + 0.5.dp.toPx(), head)
    }
}
