package com.metrolist.desktop.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.glyph.GlyphLevel
import com.metrolist.shared.ui.glyph.GlyphOutline
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Outline Glyph and the PC version of the Camera Glyph, drawn over the whole window. */
@Composable
internal fun GlyphOverlays() {
    val prefs = Settings.shared
    val colors = MaterialTheme.colorScheme
    val lit = PlayerState.isPlaying && (prefs.glyphOutline || prefs.glyphUp)
    // Desktop has no audio analysis yet, so the lights pulse at a steady tempo.
    LaunchedEffect(lit) {
        while (lit) {
            GlyphLevel.value = 0.9f
            delay(90)
            GlyphLevel.value = 0.05f
            delay(410)
        }
        GlyphLevel.value = 0f
    }
    Box(Modifier.fillMaxSize()) {
        if (prefs.glyphOutline) GlyphOutline(onDark = colors.surface.luminance() < 0.5f)
        if (prefs.cameraGlyph && PlayerState.currentTrack != null) {
            val signal = Color(prefs.signalColor.argb)
            val position = PlayerState.playbackPosition.collectAsState()
            val width = prefs.cameraGlyphSize.takeIf { it >= 120f } ?: 240f
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(prefs.cameraGlyphOffsetX.roundToInt(), prefs.cameraGlyphOffsetY.roundToInt()) }
                    .padding(top = 6.dp)
                    .size(width.dp, 20.dp)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            prefs.cameraGlyphOffsetX += drag.x
                            prefs.cameraGlyphOffsetY = (prefs.cameraGlyphOffsetY + drag.y).coerceAtLeast(0f)
                        }
                    }.clickable { PlayerState.togglePlay() },
            ) {
                Canvas(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp)) {
                    val duration = PlayerState.playbackDuration.value
                    val at = position.value
                    val progress = if (duration > 0) (at.toFloat() / duration).coerceIn(0f, 1f) else 0f
                    val y = size.height / 2
                    drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
                    drawLine(signal, Offset(0f, y), Offset(size.width * progress, y), size.height, StrokeCap.Round)
                }
            }
        }
    }
}
