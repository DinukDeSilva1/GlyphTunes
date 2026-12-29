package com.metrolist.shared.ui.glyph

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.metrolist.shared.settings.Settings

/** Eases new artwork or text in when the song changes under GlyphMix. */
@Composable
fun Modifier.glyphMixSwap(key: Any?): Modifier {
    val enter = remember { Animatable(1f) }
    var last by remember { mutableStateOf(key) }
    LaunchedEffect(key) {
        if (key != last && Settings.shared.glyphMix) {
            enter.snapTo(0f)
            enter.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
        } else {
            enter.snapTo(1f)
        }
        last = key
    }
    return graphicsLayer {
        val t = enter.value
        alpha = 0.2f + 0.8f * t
        scaleX = 0.92f + 0.08f * t
        scaleY = scaleX
        translationX = (1f - t) * 24.dp.toPx()
    }
}
