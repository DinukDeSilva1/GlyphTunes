package com.metrolist.desktop.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.components.isLikedAsState
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.desktop.ui.DesktopDensityProvider
import com.metrolist.desktop.ui.theme.MetrolistTheme
import com.metrolist.desktop.utils.ComposeTrayManager
import com.metrolist.desktop.window.DesktopWindow
import com.metrolist.desktop.window.WindowFrameStyle
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.glyph.GlyphLevel
import com.metrolist.shared.ui.glyph.glyphMixSwap
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.theme.LocalGlyphDisplayFont
import kotlinx.coroutines.delay
import java.awt.GraphicsEnvironment
import java.awt.geom.Area
import java.awt.geom.Rectangle2D
import java.awt.geom.RoundRectangle2D

private const val PANEL_WIDTH = 360f
private const val PANEL_HEIGHT = 268f

/**
 * The PC Camera Glyph: a slim notch hanging from the top edge of the screen. It only shows while the app is minimised or in
 * the tray, fading in and out like the mobile dot, and opens into the mobile mini player.
 */
@Composable
internal fun GlyphNotchWindow(mainWindow: WindowState) {
    val prefs = Settings.shared
    val wanted =
        prefs.cameraGlyph &&
            PlayerState.currentTrack != null &&
            (mainWindow.isMinimized || !ComposeTrayManager.windowVisible)
    var present by remember { mutableStateOf(false) }
    if (wanted) present = true
    if (!present) return

    var open by remember { mutableStateOf(false) }
    val barWidth = (220f + prefs.cameraGlyphSize).coerceIn(150f, 460f)
    val barHeight = (16f + prefs.cameraGlyphOffsetY).coerceIn(10f, 28f)
    val width = if (open) maxOf(PANEL_WIDTH, barWidth) else barWidth
    val height = if (open) barHeight + PANEL_HEIGHT else barHeight

    // The primary screen, without the taskbar, so a top taskbar is not covered.
    val screen = remember { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }
    val state = remember { WindowState(size = DpSize(width.dp, height.dp)) }
    val room = ((screen.width - width) / 2f).coerceAtLeast(0f)
    val x = screen.x + room + prefs.cameraGlyphOffsetX.coerceIn(-room, room)

    LaunchedEffect(x, width, height) {
        state.position = WindowPosition(x.dp, screen.y.dp)
        state.size = DpSize(width.dp, height.dp)
    }

    DesktopWindow(
        onCloseRequest = { open = false },
        title = "GlyphTunes Glyph Bar",
        state = state,
        resizable = false,
        alwaysOnTop = true,
        transparent = false,
        frameStyle = WindowFrameStyle.Borderless,
    ) {
        val window = awtWindow
        // Rounded bottom corners, square against the screen edge.
        LaunchedEffect(window, width, height, open) {
            val frame = window ?: return@LaunchedEffect
            val radius = if (open) 28.0 else barHeight.toDouble()
            delay(16)
            val w = frame.width.toDouble()
            val h = frame.height.toDouble()
            val outline = Area(RoundRectangle2D.Double(0.0, 0.0, w, h, radius * 2, radius * 2))
            outline.add(Area(Rectangle2D.Double(0.0, 0.0, w, h / 3)))
            runCatching { frame.shape = outline }
        }
        // The same 600 ms fade as the mobile dot.
        LaunchedEffect(window, wanted) {
            val frame = window
            if (frame == null) {
                if (!wanted) present = false
                return@LaunchedEffect
            }
            runCatching { frame.focusableWindowState = false }
            val from = runCatching { if (wanted) 0f else frame.opacity }.getOrDefault(1f)
            val to = if (wanted) 1f else 0f
            for (step in 0..30) {
                val t = step / 30f
                val eased = 1f - (1f - t) * (1f - t)
                runCatching { frame.opacity = from + (to - from) * eased }
                delay(20)
            }
            if (!wanted) {
                open = false
                present = false
            }
        }
        MetrolistTheme {
            DesktopDensityProvider {
                // Black like the bezel, whatever the app theme is.
                MaterialTheme(colorScheme = darkColorScheme(surface = Color.Black, surfaceContainerHighest = Color(0xFF26292D))) {
                    Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
                        Column(Modifier.fillMaxSize()) {
                            NotchStrip(barHeight) { open = !open }
                            AnimatedContent(open, transitionSpec = { fadeIn(tween(360)) togetherWith fadeOut(tween(120)) }) { expanded ->
                                if (expanded) NotchPlayer { ComposeTrayManager.showWindow() }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The collapsed notch: the dot on the left, a segmented song light across the rest. */
@Composable
private fun NotchStrip(
    height: Float,
    onClick: () -> Unit,
) {
    val signal = Color(Settings.shared.signalColor.argb)
    val position = PlayerState.playbackPosition.collectAsState()
    val duration = PlayerState.playbackDuration.collectAsState()
    Canvas(Modifier.fillMaxWidth().height(height.dp).clickable(onClick = onClick)) {
        val beat = if (PlayerState.isPlaying) GlyphLevel.value else 0f
        val middle = size.height / 2f
        val dot = Offset(size.height, middle)
        drawCircle(signal.copy(alpha = 0.2f + 0.25f * beat), size.height * (0.32f + 0.12f * beat), dot)
        drawCircle(signal, size.height * 0.2f, dot)
        val start = size.height * 2f
        val end = size.width - size.height
        val count = 24
        val slot = (end - start) / count
        val played = if (duration.value > 0) (position.value.toFloat() / duration.value).coerceIn(0f, 1f) * count else 0f
        for (i in 0 until count) {
            drawLine(
                if (i < played) Color.White.copy(alpha = 0.8f + 0.2f * beat) else Color.White.copy(alpha = 0.18f),
                Offset(start + i * slot, middle),
                Offset(start + i * slot + slot * 0.55f, middle),
                2.dp.toPx(),
                StrokeCap.Round,
            )
        }
    }
}

/** The mobile Camera Glyph mini player: song and like, keys, dotted bar, with lyrics on a second page. */
@Composable
private fun NotchPlayer(onOpenApp: () -> Unit) {
    val track = PlayerState.currentTrack ?: return
    var lyrics by remember { mutableStateOf(false) }
    val liked = SongLikeState.isLikedAsState(track.id)
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphCover(56.dp, onOpenApp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp).glyphMixSwap(track.id)) {
                Text(track.title, fontFamily = LocalGlyphDisplayFont.current, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    track.artists.joinToString { it.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { PlayerState.toggleLike(track) }) {
                Icon(
                    if (liked) MetrolistIcons.Filled.Favorite else MetrolistIcons.Outlined.FavoriteBorder,
                    "Like",
                    tint = if (liked) Color(Settings.shared.signalColor.argb) else Color.White,
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
            if (lyrics) {
                if (Settings.shared.showLyricsOnPlayer) {
                    ActiveLyricsLine(modifier = Modifier.fillMaxWidth(), inMiniplayer = true)
                } else {
                    TextButton(onClick = { Settings.shared.showLyricsOnPlayer = true }) { Text("Show lyrics") }
                }
            } else {
                Column(Modifier.fillMaxWidth()) {
                    GlyphTransport(56.dp, Modifier.fillMaxWidth())
                    GlyphSongBar()
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            listOf(false, true).forEach { page ->
                Box(
                    Modifier.clickable { lyrics = page }.padding(6.dp).size(width = if (lyrics == page) 16.dp else 6.dp, height = 6.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (lyrics == page) 1f else 0.3f)),
                )
            }
        }
    }
}
