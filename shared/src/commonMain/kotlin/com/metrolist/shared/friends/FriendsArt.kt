package com.metrolist.shared.friends

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.images.AsyncImage

private val FriendAccents =
    listOf(
        Color(0xFFFF5C7A),
        Color(0xFF7C6CFF),
        Color(0xFF00C2A8),
        Color(0xFFFFA63D),
        Color(0xFF3DA5FF),
        Color(0xFFE264E8),
        Color(0xFF8BD346),
    )

internal val LiveGreen = Color(0xFF45D619)

/** The same friend always gets the same colour, on every device. */
internal fun accentFor(uid: String): Color = FriendAccents[(uid.hashCode() and Int.MAX_VALUE) % FriendAccents.size]

internal fun signalColor(): Color = Color(Settings.shared.signalColor.argb)

internal fun Color.readable(): Color = if (luminance() > 0.4f) Color.Black else Color.White

/** A record with the cover or photo as its label. It turns while [spinning]. */
@Composable
internal fun Record(
    art: String?,
    size: Dp,
    accent: Color,
    modifier: Modifier = Modifier,
    spinning: Boolean = false,
    letter: String = "",
) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(spinning) {
        while (spinning) {
            angle.snapTo(angle.value % 360f)
            angle.animateTo(angle.value + 360f, tween(4_200, easing = LinearEasing))
        }
    }
    Box(modifier.size(size).graphicsLayer { rotationZ = angle.value }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = this.size.minDimension / 2f
            drawCircle(Color(0xFF0C0C0F), radius)
            for (ring in 1..4) {
                drawCircle(Color.White.copy(alpha = 0.09f), radius * (1f - ring * 0.07f), style = Stroke(1.dp.toPx()))
            }
            // Two highlights, so that the turning is visible even with a plain label.
            val inset = radius * 0.16f
            val arc = Size((radius - inset) * 2f, (radius - inset) * 2f)
            listOf(200f, 20f).forEach { start ->
                drawArc(accent.copy(alpha = 0.7f), start, 45f, false, Offset(inset, inset), arc, style = Stroke(1.5.dp.toPx()))
            }
        }
        val label = Modifier.size(size * 0.58f).clip(CircleShape)
        if (art.isNullOrBlank()) {
            Box(label.background(accent), contentAlignment = Alignment.Center) {
                Text(letter, color = accent.readable(), style = MaterialTheme.typography.titleMedium)
            }
        } else {
            AsyncImage(url = art, modifier = label, shape = CircleShape)
        }
        Box(Modifier.size(size * 0.07f).clip(CircleShape).background(Color(0xFF0C0C0F)))
    }
}

/** Small bouncing bars that mark something playing right now. */
@Composable
internal fun LiveBars(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition()
    val levels =
        listOf(520, 380, 610, 450).map { duration ->
            transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(duration), RepeatMode.Reverse))
        }
    Canvas(modifier.size(16.dp, 14.dp)) {
        val bar = size.width / 7f
        levels.forEachIndexed { i, level ->
            val height = size.height * level.value
            drawRoundRect(color, Offset(i * bar * 2f, size.height - height), Size(bar, height), CornerRadius(bar / 2f))
        }
    }
}
