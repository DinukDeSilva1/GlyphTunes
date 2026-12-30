package com.metrolist.desktop.ui.components

import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.exp
import kotlin.math.abs
import com.metrolist.shared.ui.glyph.GlyphLoader
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.desktop.state.playback.LyricsState
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.settings.SettingsPageId
import kotlinx.coroutines.delay
import java.awt.GraphicsEnvironment
import java.awt.KeyboardFocusManager
import java.awt.geom.RoundRectangle2D
import kotlin.math.roundToInt

private const val PANEL_WIDTH = 360f
private const val PANEL_HEIGHT = 140f
private const val OPEN_RADIUS = 28f
private const val OVERSHOOT = 24f
// The window is cut this far outside the drawn island, so that Compose's smooth edge is what shows.
private const val EDGE = 1.5f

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
    // Appearance is shown by default, before any page is recorded as selected.
    val page = UiState.selectedSettingsPage
    val editing = UiState.showSettings && (page == null || page == SettingsPageId.APPEARANCE)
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
    // Room for the cover, keys, like button, dot and padding around the bar.
    val closedWidth = barLength + 206f
    val closedHeight = maxOf(40f, barHeight + 16f)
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
        // Per-pixel transparency lets the rounded corners be anti-aliased.
        transparent = true,
        frameStyle = WindowFrameStyle.Borderless,
    ) {
        val window = awtWindow
        LaunchedEffect(window, x, width, height, ready) {
            state.position = WindowPosition(x.dp, screen.y.dp)
            if (ready) state.size = DpSize(width.dp, height.dp)
            window?.setLocation(x.roundToInt(), screen.y)
        }
        LaunchedEffect(window, width, closedWidth, closedHeight) {
            snapshotFlow { island(closedWidth, closedHeight, reveal.value, opening.value) }.collect {
                val outline =
                    RoundRectangle2D.Double(
                        (width - it.width) / 2.0 - EDGE,
                        // The top corners stay above the screen edge.
                        (it.top - it.radius).toDouble(),
                        it.width + EDGE * 2.0,
                        maxOf(1f, it.height + it.radius + EDGE).toDouble(),
                        (it.radius + EDGE) * 2.0,
                        (it.radius + EDGE) * 2.0,
                    )
                runCatching { window?.shape = outline }
                ready = true
            }
        }
        // No app density scale here: one dp has to match one unit of the window shape.
        MetrolistTheme {
            MaterialTheme(colorScheme = darkColorScheme(surface = Color.Black, surfaceContainerHighest = Color(0xFF26292D))) {
                Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = Color.White) {
                    val shown = opening.value
                    val now = island(closedWidth, closedHeight, reveal.value, shown)
                    val corners = RoundedCornerShape(bottomStart = now.radius.dp, bottomEnd = now.radius.dp)
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Column(
                            Modifier
                                .offset(y = now.top.dp)
                                .requiredSize(now.width.dp, now.height.dp)
                                .clip(corners)
                                .background(Color.Black),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BarControls(closedHeight, barHeight) { if (PlayerState.currentTrack != null) open = !open }
                            val track = PlayerState.currentTrack
                            if (shown > 0.01f && track != null) {
                                Box(
                                    Modifier
                                        .requiredSize(maxOf(PANEL_WIDTH, closedWidth).dp, PANEL_HEIGHT.dp)
                                        .graphicsLayer {
                                            alpha = ((shown - 0.3f) / 0.7f).coerceIn(0f, 1f)
                                            translationY = -12.dp.toPx() * (1f - shown)
                                        }.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
                                ) { NotchLyrics(track) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Everything but the lyrics lives in the bar: cover, keys, seeking, like and the dot that drops the lyrics. */
@Composable
private fun BarControls(height: Float, barHeight: Float, onToggle: () -> Unit) {
    val track = PlayerState.currentTrack
    val signal = Color(Settings.shared.signalColor.argb)
    // A few brightness steps, so the dot does not redraw on every audio buffer while another app is in use.
    val pulse = remember { derivedStateOf { (GlyphLevel.value * 6).toInt() / 6f } }
    Row(
        Modifier.fillMaxWidth().height(height.dp).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphCover(26.dp) { ComposeTrayManager.showWindow() }
        GlyphTransport(32.dp, Modifier.width(88.dp), spacing = 4.dp)
        // The same segmented bar as the player: tap or drag to seek.
        GlyphSongBar(Modifier.weight(1f).height(barHeight.dp))
        val liked = track != null && SongLikeState.isLikedAsState(track.id)
        Box(
            Modifier.size(26.dp).clip(CircleShape).clickable(enabled = track != null) { track?.let { PlayerState.toggleLike(it) } },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (liked) MetrolistIcons.Filled.Favorite else MetrolistIcons.Outlined.FavoriteBorder,
                "Like",
                Modifier.size(18.dp),
                tint = if (liked) signal else Color.White,
            )
        }
        Canvas(Modifier.size(18.dp).clip(CircleShape).clickable(onClickLabel = "Lyrics", onClick = onToggle)) {
            val beat = if (PlayerState.isPlaying) pulse.value else 0f
            drawCircle(signal.copy(alpha = 0.2f + 0.25f * beat), size.minDimension * (0.34f + 0.12f * beat))
            drawCircle(signal, size.minDimension * 0.22f)
        }
    }
}

/** As on mobile: lines glide with the song, the current one lit and its neighbours fading away. */
@Composable
private fun NotchLyrics(track: SongItem) {
    LaunchedEffect(track.id) { LyricsState.fetchLyrics(track) }
    val lines = LyricsState.currentLyricsEntries
    if (lines.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (LyricsState.isLyricsLoading) {
                GlyphLoader(Modifier.size(32.dp))
            } else {
                Text("No lyrics for this song", color = Color.White.copy(alpha = 0.6f))
            }
        }
        return
    }
    val synced = lines.first().time != lines.last().time
    var focus by remember(lines) { mutableFloatStateOf(-1f) }
    LaunchedEffect(lines) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                last = now
                val offset =
                    LyricsUtils.combinedLyricsOffsetMs(LyricsState.currentLyricsOffsetMs, Settings.shared.globalLyricsOffsetMs)
                val position = LyricsUtils.lyricsPositionForOffset(PlayerState.currentMediaPositionMs(), offset)
                val duration = PlayerState.playbackDuration.value
                val target =
                    when {
                        synced -> lines.indexOfLast { it.time <= position + 250 }.coerceAtLeast(0).toFloat()
                        duration > 0 -> position.toFloat() / duration * lines.lastIndex
                        else -> 0f
                    }
                focus =
                    if (focus < 0f || abs(target - focus) > 4f) target else focus + (target - focus) * (1f - exp(-dt / 0.14f))
            }
        }
    }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = constraints.maxWidth
        val blocks =
            remember(lines, wide, style) {
                lines.map {
                    measurer.measure(it.text, style, TextOverflow.Ellipsis, maxLines = 2, constraints = Constraints.fixedWidth(wide))
                }
            }
        Canvas(Modifier.fillMaxSize().clipToBounds()) {
            var y = 0f
            val centers = blocks.map { block -> (y + block.size.height / 2f).also { y += block.size.height + 12.dp.toPx() } }
            val at = focus.coerceIn(0f, lines.lastIndex.toFloat())
            val low = at.toInt()
            val high = (low + 1).coerceAtMost(lines.lastIndex)
            val scroll = centers[low] + (centers[high] - centers[low]) * (at - low)
            blocks.forEachIndexed { i, block ->
                val center = size.height / 2f + centers[i] - scroll
                val near = if (synced) (1f - abs(i - at)).coerceIn(0f, 1f) else 0.5f
                val edge = (1.25f - abs(center - size.height / 2f) / (size.height / 2f)).coerceIn(0f, 1f)
                if (edge > 0f) {
                    drawText(block, Color.White.copy(alpha = (0.35f + 0.65f * near) * edge), Offset(0f, center - block.size.height / 2f))
                }
            }
        }
    }
}
