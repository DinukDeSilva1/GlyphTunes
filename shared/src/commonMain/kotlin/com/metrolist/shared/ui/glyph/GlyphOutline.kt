package com.metrolist.shared.ui.glyph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max

object GlyphLevel {
    var value by mutableFloatStateOf(0f)
}

/**
 * Outline Glyph (beta): the segmented glyph bar wrapped around the screen. Light climbs both sides
 * from the bottom with each beat, and a slow runner speeds up as the song gets busier.
 */
@Composable
fun GlyphOutline() {
    val ink = glyphInk()
    var level by remember { mutableFloatStateOf(0f) }
    var vibe by remember { mutableFloatStateOf(0f) }
    var runner by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceAtMost(0.1f)
                last = now
                val target = GlyphLevel.value
                // Rise at once on a hit, fall gently.
                level = max(target, level - dt * 2.8f).coerceIn(0f, 1f)
                vibe += (target - vibe) * (dt * 0.8f)
                runner = (runner + dt * (0.03f + vibe * 0.22f)) % 1f
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val inset = 6.dp.toPx()
        val path =
            Path().apply {
                addRoundRect(
                    RoundRect(Rect(inset, inset, size.width - inset, size.height - inset), CornerRadius(30.dp.toPx())),
                )
            }
        val measure = PathMeasure().apply { setPath(path, false) }
        val length = measure.length
        if (length <= 0f) return@Canvas
        val count = 72
        val slot = length / count
        val dash = slot * 0.62f
        // Find the bottom centre, so the light spreads evenly up both sides.
        var bottom = 0f
        var best = Float.MAX_VALUE
        for (i in 0 until 200) {
            val d = length * i / 200f
            val p: Offset = measure.getPosition(d)
            val score = abs(p.x - size.width / 2f) + abs(p.y - (size.height - inset)) * 4f
            if (score < best) {
                best = score
                bottom = d / length
            }
        }
        val reach = level * 0.5f
        val segment = Path()
        for (i in 0 until count) {
            val at = (i + 0.5f) / count
            val apart = abs(at - bottom)
            val fromBottom = if (apart > 0.5f) 1f - apart else apart
            val behind = ((runner - at) % 1f + 1f) % 1f
            val trail = if (behind < 0.12f) 1f - behind / 0.12f else 0f
            val beat = if (fromBottom <= reach) 0.45f + 0.55f * level else 0f
            val light = max(beat, trail * (0.35f + 0.65f * level))
            segment.reset()
            measure.getSegment(i * slot, i * slot + dash, segment, true)
            val color = if (fromBottom <= reach && fromBottom > reach - 1f / count) Color(0xFFD71921) else ink
            if (light > 0f) {
                drawPath(segment, color.copy(alpha = 0.07f * light), style = Stroke(16.dp.toPx(), cap = StrokeCap.Round))
                drawPath(segment, color.copy(alpha = 0.18f * light), style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
            }
            drawPath(segment, color.copy(alpha = 0.16f + 0.84f * light), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}
