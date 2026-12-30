package com.metrolist.desktop.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.metrolist.desktop.state.app.UiState
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.desktop.ui.theme.MetrolistTheme
import com.metrolist.desktop.utils.ComposeTrayManager
import com.metrolist.desktop.utils.WaylandScale
import com.metrolist.desktop.window.DesktopWindow
import com.metrolist.desktop.window.WindowFrameStyle
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.components.isLikedAsState
import com.metrolist.shared.ui.glyph.GlyphLevel
import com.metrolist.shared.ui.glyph.glyphMixSwap
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.settings.SettingsPageId
import com.metrolist.shared.ui.theme.LocalGlyphDisplayFont
import kotlinx.coroutines.delay
import java.awt.GraphicsEnvironment
import java.awt.KeyboardFocusManager
import java.awt.geom.RoundRectangle2D
import kotlin.math.roundToInt

private const val PANEL_WIDTH = 320f
private const val PANEL_HEIGHT = 168f
private const val OPEN_RADIUS = 28f
private const val OVERSHOOT = 24f

/** Size and position of the black island for how far it has slid in ([reveal]) and opened ([open]). */
private data class Island(val width: Float, val height: Float, val top: Float, val radius: Float)

private fun island(closedWidth: Float, closedHeight: Float, reveal: Float, open: Float): Island {
    val openWidth = maxOf(PANEL_WIDTH, closedWidth)
    val height = closedHeight + PANEL_HEIGHT * open
    val radius = closedHeight / 2 + (OPEN_RADIUS - closedHeight / 2) * open.coerceIn(0f, 1f)
    return Island(closedWidth + (openWidth - closedWidth) * open, height, -height * (1f - reveal), radius)
}

/**
 * The PC Camera Glyph: an island hanging from the top edge of the screen. It shows whenever another app is in front or
 * GlyphTunes is minimised or in the tray, and while the Appearance settings are open so it can be adjusted live.
 */
@Composable
internal fun GlyphNotchWindow(mainWindow: WindowState) {
    val prefs = Settings.shared
    var appActive by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        // Wayland windows are not AWT windows, so focus cannot be read there.
        if (WaylandScale.isNativeWaylandActive()) return@LaunchedEffect
        // Polling also skips the brief moment with no active window while focus moves inside the app.
        while (true) {
            appActive = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow != null
            delay(250)
        }
    }
    val away = mainWindow.isMinimized || !ComposeTrayManager.windowVisible || !appActive
    val editing = UiState.showSettings && UiState.selectedSettingsPage == SettingsPageId.APPEARANCE
    val wanted = prefs.cameraGlyph && (editing || (away && PlayerState.currentTrack != null))

    var present by remember { mutableStateOf(false) }
    if (wanted) present = true
    if (!present) return

    var open by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    val reveal = remember { Animatable(0f) }
    val opening = animateFloatAsState(if (open) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 320f))
    LaunchedEffect(wanted, ready) {
        if (!ready) {
            if (!wanted) present = false
            return@LaunchedEffect
        }
        if (wanted) {
            reveal.animateTo(1f, tween(380, easing = CubicBezierEasing(0.2f, 0.9f, 0.2f, 1f)))
        } else {
            open = false
            reveal.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
            ready = false
            present = false
        }
    }

    val barLength = (200f + prefs.cameraGlyphSize).coerceIn(130f, 440f)
    val barHeight = (16f + prefs.cameraGlyphOffsetY).coerceIn(10f, 28f)
    // Room for the cover, the dot and the padding around the bar.
    val closedWidth = barLength + 84f
    val closedHeight = maxOf(30f, barHeight + 10f)
    // The window stays one size and only its shape moves, so opening never resizes or flickers.
    val width = maxOf(PANEL_WIDTH, closedWidth) + OVERSHOOT
    val height = closedHeight + PANEL_HEIGHT + OVERSHOOT
    // The primary screen, without the taskbar, so a top taskbar is not covered.
    val screen = remember { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }
    val room = ((screen.width - width) / 2f).coerceAtLeast(0f)
    val x = screen.x + (screen.width - width) / 2f + prefs.cameraGlyphOffsetX.coerceIn(-room, room)
    // The position must be given at creation, or the system places the window near the top left corner.
    // It starts tiny so that no unshaped black rectangle flashes before the shape is applied.
    val state = remember { WindowState(position = WindowPosition(x.dp, screen.y.dp), size = DpSize(1.dp, 1.dp)) }

    DesktopWindow(
        onCloseRequest = { open = false },
        title = "GlyphTunes Glyph Bar",
        state = state,
        resizable = false,
        alwaysOnTop = true,
        // Showing or clicking the bar must not take the keyboard away from the app in front.
        focusable = false,
        frameStyle = WindowFrameStyle.Borderless,
    ) {
        val window = awtWindow
        // A few brightness steps, so the bar does not redraw on every audio buffer while another app is in use.
        val pulse = remember { derivedStateOf { (GlyphLevel.value * 6).toInt() / 6f } }
        LaunchedEffect(window, x, width, height, ready) {
            state.position = WindowPosition(x.dp, screen.y.dp)
            if (ready) state.size = DpSize(width.dp, height.dp)
            window?.setLocation(x.roundToInt(), screen.y)
        }
        LaunchedEffect(window, width, closedWidth, closedHeight) {
            snapshotFlow { island(closedWidth, closedHeight, reveal.value, opening.value) }.collect {
                val outline =
                    RoundRectangle2D.Double(
                        (width - it.width) / 2.0,
                        // The top corners stay above the screen edge.
                        (it.top - it.radius).toDouble(),
                        it.width.toDouble(),
                        maxOf(1f, it.height + it.radius).toDouble(),
                        it.radius * 2.0,
                        it.radius * 2.0,
                    )
                runCatching { window?.shape = outline }
                ready = true
            }
        }
        // No app density scale here: one dp has to match one unit of the window shape.
        MetrolistTheme {
            MaterialTheme(colorScheme = darkColorScheme(surface = Color.Black, surfaceContainerHighest = Color(0xFF26292D))) {
                Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
                    val shown = opening.value
                    val now = island(closedWidth, closedHeight, reveal.value, shown)
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Column(
                            Modifier
                                .offset(y = now.top.dp)
                                .requiredSize(now.width.dp, now.height.dp)
                                .drawWithContent {
                                    drawContent()
                                    val radius = now.radius.dp.toPx()
                                    val line = 1.dp.toPx()
                                    drawRoundRect(
                                        Color.White.copy(alpha = 0.14f),
                                        topLeft = Offset(line / 2, -radius),
                                        size = Size(size.width - line, size.height + radius - line / 2),
                                        cornerRadius = CornerRadius(radius),
                                        style = Stroke(line),
                                    )
                                }.clipToBounds(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val toggle: () -> Unit = { if (PlayerState.currentTrack != null) open = !open }
                            Row(
                                Modifier.fillMaxWidth().height(closedHeight.dp).padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GlyphCover(26.dp, toggle)
                                // The same segmented bar as the player: tap or drag to seek.
                                GlyphSongBar(Modifier.weight(1f).height(barHeight.dp))
                                Canvas(Modifier.size(18.dp).clip(CircleShape).clickable(onClick = toggle)) {
                                    val beat = if (PlayerState.isPlaying) pulse.value else 0f
                                    val signal = Color(Settings.shared.signalColor.argb)
                                    drawCircle(signal.copy(alpha = 0.2f + 0.25f * beat), size.minDimension * (0.34f + 0.12f * beat))
                                    drawCircle(signal, size.minDimension * 0.22f)
                                }
                            }
                            if (shown > 0.01f) {
                                Box(
                                    Modifier.requiredSize(PANEL_WIDTH.dp, PANEL_HEIGHT.dp).graphicsLayer {
                                        alpha = ((shown - 0.3f) / 0.7f).coerceIn(0f, 1f)
                                        scaleX = 0.92f + 0.08f * shown
                                        scaleY = scaleX
                                        translationY = -12.dp.toPx() * (1f - shown)
                                    },
                                ) { NotchPlayer { ComposeTrayManager.showWindow() } }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The mini player inside the island: song and like, keys and the dotted bar. */
@Composable
private fun NotchPlayer(onOpenApp: () -> Unit) {
    val track = PlayerState.currentTrack ?: return
    val liked = SongLikeState.isLikedAsState(track.id)
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphCover(44.dp, onOpenApp)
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
        GlyphTransport(46.dp, Modifier.fillMaxWidth().padding(top = 10.dp))
        GlyphSongBar()
    }
}
