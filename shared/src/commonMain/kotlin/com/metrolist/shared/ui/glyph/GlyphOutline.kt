package com.metrolist.shared.ui.glyph

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.max

object GlyphLevel {
    var value by mutableFloatStateOf(0f)
}

/** Radii of the physical screen corners, in pixels. */
data class GlyphCorners(
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float,
)

object GlyphScreen {
    /** Null where the platform cannot report its corners. */
    var corners by mutableStateOf<GlyphCorners?>(null)

    /** The full player is showing. */
    var playerOpen by mutableStateOf(false)

    /** The app itself is on screen. */
    var appVisible by mutableStateOf(false)

    /** Set by platforms that need a permission before the camera glyph can show. */
    var requestOverlayPermission: (() -> Unit)? = null
}

private val GreyOnLight = Color(0xFF5F6368)

// Many faint layers give a smooth falloff instead of visible bands.
private val LayerWidths = listOf(44.dp, 34.dp, 26.dp, 19.dp, 13.dp, 8.dp)
private val DarkAlphas = floatArrayOf(0.025f, 0.035f, 0.045f, 0.065f, 0.10f, 0.18f)
private val LightAlphas = floatArrayOf(0.054f, 0.075f, 0.097f, 0.14f, 0.215f, 0.40f)

/**
 * Outline Glyph (beta): one continuous light around the screen. The whole frame and the glow it
 * throws inwards swell with the beat.
 */
@Composable
fun GlyphOutline(
    onDark: Boolean,
    /** Corner radius of the surface being outlined; null follows the physical screen. */
    corner: Dp? = null,
    /** When given, a light in [accent] travels once around the frame as the song plays. */
    progress: (() -> Float)? = null,
    accent: Color = Color.Unspecified,
) {
    val surfaceCorner = corner
    var level by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            // No frames are requested while there is no sound to follow.
            snapshotFlow { GlyphLevel.value > 0f }.first { it }
            var last = 0L
            do {
                withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceAtMost(0.1f)
                    last = now
                    // Rise at once on a hit, fall gently.
                    level = max(GlyphLevel.value, level - dt * 2.8f).coerceIn(0f, 1f)
                }
            } while (level > 0f || GlyphLevel.value > 0f)
        }
    }
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val edge = 4.dp.toPx()
            val screen = GlyphScreen.corners
            val fallback = 28.dp.toPx()
            val own = surfaceCorner?.toPx()

            // Follows the curve of the glass: the inner curve is the screen radius less the frame.
            fun radius(corner: Float?) = CornerRadius(((own ?: corner?.takeIf { it > 0f } ?: fallback) - edge).coerceAtLeast(0f))

            val inner =
                Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(edge, edge, size.width - edge, size.height - edge),
                            topLeft = radius(screen?.topLeft),
                            topRight = radius(screen?.topRight),
                            bottomRight = radius(screen?.bottomRight),
                            bottomLeft = radius(screen?.bottomLeft),
                        ),
                    )
                }
            // Everything between the screen edge and the inner curve, so nothing shows behind the border.
            val frame =
                Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(Offset.Zero, size))
                    addPath(inner)
                }
            // The same outline as one line starting at the top centre, for measuring progress along it.
            val track =
                Path().apply {
                    val r = radius(screen?.topLeft).x.coerceAtLeast(0.5f)
                    val right = size.width - edge
                    val bottom = size.height - edge
                    val d = r * 2
                    moveTo(size.width / 2, edge)
                    lineTo(right - r, edge)
                    arcTo(Rect(right - d, edge, right, edge + d), -90f, 90f, false)
                    lineTo(right, bottom - r)
                    arcTo(Rect(right - d, bottom - d, right, bottom), 0f, 90f, false)
                    lineTo(edge + r, bottom)
                    arcTo(Rect(edge, bottom - d, edge + d, bottom), 90f, 90f, false)
                    lineTo(edge, edge + r)
                    arcTo(Rect(edge, edge, edge + d, edge + d), 180f, 90f, false)
                    close()
                }
            val measure = PathMeasure().apply { setPath(track, false) }
            val played = Path()
            onDrawBehind {
                val spread = 0.45f + 0.55f * level
                val strength = 0.35f + 0.65f * level
                // A grey halo on a light page needs more opacity than white on black to look as strong.
                val ink = if (onDark) Color.White else GreyOnLight
                val alphas = if (onDark) DarkAlphas else LightAlphas
                LayerWidths.forEachIndexed { index, width ->
                    drawPath(inner, ink.copy(alpha = alphas[index] * strength), style = Stroke(width.toPx() * spread))
                }
                val core = if (onDark) 0.45f + 0.55f * level else (0.81f + 0.4f * level).coerceAtMost(1f)
                drawPath(frame, lerp(if (onDark) Color.Black else Color.White, ink, core))
                val amount = progress?.invoke()?.coerceIn(0f, 1f) ?: 0f
                if (amount > 0f) {
                    val head = measure.length * amount
                    played.reset()
                    measure.getSegment(0f, head, played, true)
                    drawPath(played, accent, style = Stroke(3.dp.toPx()))
                    val dot = measure.getPosition(head)
                    drawCircle(accent.copy(alpha = 0.25f), (9.dp + 6.dp * level).toPx(), dot)
                    drawCircle(accent, 4.dp.toPx(), dot)
                }
            }
        },
    )
}
