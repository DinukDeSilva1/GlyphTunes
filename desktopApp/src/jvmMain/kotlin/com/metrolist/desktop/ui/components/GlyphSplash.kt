package com.metrolist.desktop.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

// The dots of the mobile splash (glyph_splash.xml), on its 108 unit canvas, in the order they pop in.
private val SplashDots =
    listOf(
        30 to 72, 36 to 78, 36 to 72, 42 to 78, 36 to 66, 42 to 72, 42 to 66, 48 to 72, 48 to 66, 48 to 60,
        48 to 54, 48 to 48, 48 to 42, 48 to 36, 48 to 30, 54 to 36, 54 to 30, 60 to 36, 72 to 42, 60 to 30,
        66 to 36, 72 to 36, 78 to 42, 66 to 30, 78 to 36, 78 to 48,
    )
private val Overshoot = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

/** Shown once per launch. */
private var splashDone = false

/** The mobile start animation: the dot note builds itself, then fades into the app. */
@Composable
internal fun GlyphSplash() {
    if (splashDone) return
    var visible by remember { mutableStateOf(true) }
    if (!visible) return
    val clock = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        clock.animateTo(1100f, tween(1100, easing = LinearEasing))
        fade.animateTo(0f, tween(260))
        splashDone = true
        visible = false
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(Color(0xFF111315)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(240.dp)) {
            val unit = size.minDimension / 108f
            SplashDots.forEachIndexed { index, (x, y) ->
                val t = ((clock.value - index * 25f) / 300f).coerceIn(0f, 1f)
                if (t > 0f) {
                    drawCircle(
                        if (index == SplashDots.lastIndex) Color(0xFFFF5D68) else Color(0xFFF2F2F0),
                        2.4f * unit * Overshoot.transform(t),
                        Offset(x * unit, y * unit),
                    )
                }
            }
        }
    }
}
