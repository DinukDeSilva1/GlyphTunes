package com.metrolist.shared.ui.glyph

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/** Sets the content in the middle of a grooved round plate, like a record. */
fun Modifier.glyphDisc(plate: Color, line: Color): Modifier =
    drawBehind {
        val outer = size.minDimension / 2f
        drawCircle(plate, outer)
        drawCircle(line, outer - 1.dp.toPx(), style = Stroke(1.dp.toPx()))
        for (i in 1..4) drawCircle(line, outer * (1f - i * 0.04f), style = Stroke(1.dp.toPx()))
    }.layout { measurable, constraints ->
        if (!constraints.hasBoundedWidth || !constraints.hasBoundedHeight) {
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        } else {
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val inner = (minOf(width, height) * 0.76f).toInt()
            val placeable = measurable.measure(Constraints.fixed(inner, inner))
            layout(width, height) { placeable.place((width - inner) / 2, (height - inner) / 2) }
        }
    }.clip(CircleShape)
