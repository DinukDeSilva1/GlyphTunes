package com.metrolist.shared.ui.glyph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Segmented glowing progress bar with continuous seeking. */
@Composable
fun GlyphProgressBar(
    progress: () -> Float,
    onSeek: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    enabled: Boolean,
    color: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val seek by rememberUpdatedState(onSeek)
    val finish by rememberUpdatedState(onSeekFinished)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(progress().coerceIn(0f, 1f), 0f..1f)
                if (enabled) {
                    setProgress { value ->
                        seek(value.coerceIn(0f, 1f))
                        finish()
                        true
                    }
                }
            }.pointerInput(enabled, rtl) {
                if (!enabled) return@pointerInput
                detectTapGestures { position ->
                    val fraction = (position.x / size.width).coerceIn(0f, 1f)
                    seek(if (rtl) 1f - fraction else fraction)
                    finish()
                }
            }.pointerInput(enabled, rtl) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = { finish() },
                    onDragCancel = { finish() },
                ) { change, _ ->
                    change.consume()
                    val fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    seek(if (rtl) 1f - fraction else fraction)
                }
            },
    ) {
        val count = 32
        val gap = 3.dp.toPx()
        val width = (size.width - gap * (count - 1)) / count
        val height = 10.dp.toPx()
        val top = (size.height - height) / 2
        val radius = CornerRadius(2.dp.toPx())
        val filled = progress().coerceIn(0f, 1f) * count
        repeat(count) { index ->
            val slot = if (rtl) count - 1 - index else index
            val left = slot * (width + gap)
            val amount = (filled - index).coerceIn(0f, 1f)
            val head = index == filled.toInt().coerceAtMost(count - 1)
            // The accent fades off the segment just passed instead of jumping to the next one.
            val trail = (1f - (filled - index - 1f)).coerceIn(0f, 1f)
            val lit = if (head) accent else if (amount >= 1f) lerp(color, accent, trail) else color
            drawRoundRect(color.copy(alpha = 0.18f), Offset(left, top), Size(width, height), radius)
            if (amount > 0f || head) {
                val strength = amount
                for (ring in 1..3) {
                    val spread = (ring * 1.5f).dp.toPx()
                    drawRoundRect(
                        lit.copy(alpha = 0.07f * strength),
                        Offset(left - spread, top - spread),
                        Size(width + spread * 2, height + spread * 2),
                        CornerRadius(radius.x + spread),
                    )
                }
                val fill = width * amount
                drawRoundRect(lit, Offset(if (rtl) left + width - fill else left, top), Size(fill, height), radius)
            }
        }
    }
}

/** Small lit groove under the selected item. */
fun Modifier.glyphStrip(
    visible: Boolean,
    color: Color,
): Modifier =
    drawBehind {
        if (!visible) return@drawBehind
        val top = size.height + 1.dp.toPx()
        drawRoundRect(color.copy(alpha = 0.25f), Offset(0f, top - 1.dp.toPx()), Size(size.width, 4.dp.toPx()), CornerRadius(4.dp.toPx()))
        drawRoundRect(color, Offset(size.width * 0.2f, top), Size(size.width * 0.6f, 2.dp.toPx()), CornerRadius(2.dp.toPx()))
    }

/** Hairline under each song row, with a lit groove beside the current one. */
fun Modifier.glyphRow(
    current: Boolean,
    line: Color,
    light: Color,
): Modifier =
    drawWithContent {
        drawContent()
        val hair = 1.dp.toPx()
        drawRoundRect(
            line,
            Offset(hair / 2, hair / 2),
            Size(size.width - hair, size.height - hair),
            CornerRadius(14.dp.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(hair),
        )
        if (current) {
            val inset = 12.dp.toPx()
            drawRoundRect(light.copy(alpha = 0.25f), Offset(0f, inset), Size(6.dp.toPx(), size.height - inset * 2), CornerRadius(3.dp.toPx()))
            drawRoundRect(light, Offset(2.dp.toPx(), inset + 2.dp.toPx()), Size(2.dp.toPx(), size.height - inset * 2 - 4.dp.toPx()), CornerRadius(1.dp.toPx()))
        }
    }
