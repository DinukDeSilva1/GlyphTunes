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
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin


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

    // The same signal color as the rest of the app, including the camera ring.
    val signal = Color(Settings.shared.signalColor.argb)

    return drawBehind {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outer = size.minDimension / 2f
        // Four lit segments, as on the camera Glyph: ink ahead, signal color behind the head.
        val width = 6.dp.toPx()
        val ring = outer - 10.dp.toPx()
        val topLeft = Offset(center.x - ring, center.y - ring)
        val arc = Size(ring * 2f, ring * 2f)

        fun light(color: Color, start: Float, sweep: Float) {
            if (sweep <= 0f) return
            drawArc(color.copy(alpha = 0.07f + 0.08f * beat), start, sweep, false, topLeft, arc, style = Stroke(width * (2.8f + beat), cap = StrokeCap.Round))
            drawArc(color.copy(alpha = 0.18f + 0.10f * beat), start, sweep, false, topLeft, arc, style = Stroke(width * 1.7f, cap = StrokeCap.Round))
            drawArc(color, start, sweep, false, topLeft, arc, style = Stroke(width, cap = StrokeCap.Round))
        }

        // A fine inner scale of dots that lights up with the song.
        for (i in 0 until 72) {
            val a = (i * 5f - 90f) * PI.toFloat() / 180f
            val r = ring - 11.dp.toPx()
            val on = i / 72f < shown
            drawCircle(if (on) signal.copy(alpha = 0.7f) else ink.copy(alpha = 0.18f), 1.dp.toPx(), Offset(center.x + cos(a) * r, center.y + sin(a) * r))
        }

        var played = shown * 280f
        var head = -80f
        for (start in listOf(-80f, 10f, 100f, 190f)) {
            val red = played.coerceIn(0f, 70f)
            light(ink, start + red, 70f - red)
            light(signal, start, red)
            if (red > 0f) head = start + red
            played -= 70f
        }
        val angle = head * PI.toFloat() / 180f
        val tip = Offset(center.x + cos(angle) * ring, center.y + sin(angle) * ring)
        drawCircle(signal.copy(alpha = 0.18f + 0.12f * beat), width * (1.6f + 0.6f * beat), tip)
        drawCircle(signal, width * 0.85f, tip)
    }
}
