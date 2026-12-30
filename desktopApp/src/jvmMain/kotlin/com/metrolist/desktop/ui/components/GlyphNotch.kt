package com.metrolist.desktop.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.metrolist.desktop.state.app.UiState
import com.metrolist.desktop.state.playback.LyricsState
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.desktop.ui.theme.MetrolistTheme
import com.metrolist.desktop.utils.ComposeTrayManager
import com.metrolist.desktop.utils.WaylandScale
import com.metrolist.desktop.window.DesktopWindow
import com.metrolist.desktop.window.WindowFrameStyle
import com.metrolist.shared.api.lyrics.LyricsEntry
import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.components.isLikedAsState
import com.metrolist.shared.ui.glyph.GlyphLevel
import com.metrolist.shared.ui.glyph.GlyphLoader
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.settings.SettingsPageId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.awt.GraphicsEnvironment
import java.awt.KeyboardFocusManager
import java.awt.geom.RoundRectangle2D
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

private const val PANEL_WIDTH = 360f
private const val PANEL_HEIGHT = 140f
private const val OPEN_RADIUS = 28f
private const val OVERSHOOT = 24f

// The window is cut this far outside the drawn island, so that Compose's smooth edge is what shows.
private const val EDGE = 1.5f

// The small handle left behind when the bar is tucked away, and its gap from the top of the screen.
private const val TAB_WIDTH = 44f
private const val TAB_HEIGHT = 14f
private const val TAB_GAP = 3f

// Outside the composable, so the bar stays tucked when it hides and comes back.
private var barTucked by mutableStateOf(false)

/**
 * Size and position of the black island for how far it has slid in ([reveal]), opened ([open]) and shrunk into the
 * handle ([tuck]). [topRadius] is zero while the island hangs from the screen edge.
 */
private data class Island(
    val width: Float,
    val height: Float,
    val top: Float,
    val radius: Float,
    val topRadius: Float,
)

private fun lerp(
    from: Float,
    to: Float,
    fraction: Float,
) = from + (to - from) * fraction

private fun island(
    closedWidth: Float,
    closedHeight: Float,
    reveal: Float,
    open: Float,
    tuck: Float,
): Island {
    val openWidth = maxOf(PANEL_WIDTH, closedWidth)
    val height = lerp(closedHeight + PANEL_HEIGHT * open, TAB_HEIGHT, tuck)
    val radius = lerp(closedHeight / 2 + (OPEN_RADIUS - closedHeight / 2) * open.coerceIn(0f, 1f), TAB_HEIGHT / 2, tuck)
    val width = lerp(closedWidth + (openWidth - closedWidth) * open, TAB_WIDTH, tuck)
    // While sliding in or out the island is also a little narrower, so it grows out of the edge.
    val grown = width * lerp(0.72f, 1f, reveal.coerceIn(0f, 1f))
    val top = lerp(0f, TAB_GAP, tuck) - (height + TAB_GAP) * (1f - reveal)
    return Island(grown, height, top, radius, radius * tuck)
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
    // Appearance settings always show the full bar, so that it can be adjusted.
    val tucked = barTucked && !editing
    val tuck = remember { Animatable(if (tucked) 1f else 0f) }
    LaunchedEffect(tucked) {
        if (tucked) open = false
        tuck.animateTo(if (tucked) 1f else 0f, tween(460, easing = FastOutSlowInEasing))
    }
    val opening = animateFloatAsState(if (open) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 320f))
    LaunchedEffect(wanted, ready) {
        if (!ready) {
            if (!wanted) present = false
            return@LaunchedEffect
        }
        if (wanted) {
            // Let the new window draw before moving, or the first frames of the slide are lost.
            repeat(2) { withFrameNanos { } }
            reveal.animateTo(1f, tween(520, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)))
        } else {
            open = false
            reveal.animateTo(0f, tween(380, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)))
            ready = false
            present = false
        }
    }

    val barLength = (200f + prefs.cameraGlyphSize).coerceIn(130f, 440f)
    val barHeight = (16f + prefs.cameraGlyphOffsetY).coerceIn(10f, 28f)
    // Room for the cover, keys, like button, dot, tuck button and padding around the bar.
    val closedWidth = barLength + 230f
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
            var loose = false
            snapshotFlow { island(closedWidth, closedHeight, reveal.value, opening.value, tuck.value) }.collectLatest {
                // Reshaping the native window every frame stutters. It is freed while the island moves
                // and cut to size once it rests; the window is transparent, so nothing extra shows.
                if (ready) {
                    if (!loose) {
                        runCatching { window?.shape = null }
                        loose = true
                    }
                    delay(120)
                }
                // The top corners stay above the screen edge until the island lets go of it to become the handle.
                val hidden = it.radius - it.topRadius
                val outline =
                    RoundRectangle2D.Double(
                        (width - it.width) / 2.0 - EDGE,
                        (it.top - hidden - EDGE * tuck.value).toDouble(),
                        it.width + EDGE * 2.0,
                        maxOf(1f, it.height + hidden + EDGE * (1f + tuck.value)).toDouble(),
                        (it.radius + EDGE) * 2.0,
                        (it.radius + EDGE) * 2.0,
                    )
                runCatching { window?.shape = outline }
                loose = false
                ready = true
            }
        }
        // No app density scale here: one dp has to match one unit of the window shape.
        MetrolistTheme {
            MaterialTheme(colorScheme = darkColorScheme(surface = Color.Black, surfaceContainerHighest = Color(0xFF26292D))) {
                Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = Color.White) {
                    val shown = opening.value
                    val folded = tuck.value
                    val now = island(closedWidth, closedHeight, reveal.value, shown, folded)
                    val corners =
                        RoundedCornerShape(
                            topStart = now.topRadius.dp,
                            topEnd = now.topRadius.dp,
                            bottomStart = now.radius.dp,
                            bottomEnd = now.radius.dp,
                        )
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Box(
                            Modifier
                                .offset(y = now.top.dp)
                                .requiredSize(now.width.dp, now.height.dp)
                                .clip(corners)
                                .background(Color.Black),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            // The controls keep their size and fade out while the island shrinks around them.
                            if (folded < 0.6f) {
                                Column(
                                    Modifier
                                        .wrapContentSize(Alignment.TopCenter, unbounded = true)
                                        .width(
                                            (
                                                lerp(closedWidth, maxOf(PANEL_WIDTH, closedWidth), shown) *
                                                    lerp(0.72f, 1f, reveal.value.coerceIn(0f, 1f))
                                            ).dp,
                                        ).graphicsLayer { alpha = (1f - folded / 0.45f).coerceIn(0f, 1f) },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    BarControls(
                                        closedHeight,
                                        barHeight,
                                        onToggle = { if (PlayerState.currentTrack != null) open = !open },
                                        onTuck = { barTucked = true },
                                    )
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
                            if (folded > 0.5f) {
                                Box(
                                    Modifier.fillMaxSize().clickable(onClickLabel = "Show Glyph Bar") { barTucked = false },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        Modifier
                                            .size(16.dp, 2.dp)
                                            .graphicsLayer { alpha = ((folded - 0.5f) * 2f).coerceIn(0f, 1f) }
                                            .background(Color.White, CircleShape),
                                    )
                                }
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
private fun BarControls(
    height: Float,
    barHeight: Float,
    onToggle: () -> Unit,
    onTuck: () -> Unit,
) {
    val track = PlayerState.currentTrack
    val signal = Color(Settings.shared.signalColor.argb)
    // A few brightness steps, so the dot does not redraw on every audio buffer while another app is in use.
    val level = remember { derivedStateOf { (GlyphLevel.value * 6).toInt() / 6f } }
    // Eased between the steps so the dot swells instead of flickering.
    val pulse = animateFloatAsState(level.value, tween(90))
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
        Box(
            Modifier.size(18.dp).clip(CircleShape).clickable(onClickLabel = "Tuck away", onClick = onTuck),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(10.dp, 2.dp).background(Color.White.copy(alpha = 0.8f), CircleShape))
        }
    }
}

/** Which song the lyric panel is showing. A new key blends the old panel into the new one. */
private data class LyricsPage(
    val songId: String,
    val lines: List<LyricsEntry>,
    val loading: Boolean,
)

/** As on mobile: lines glide with the song, the current one lit and its neighbours fading away. */
@Composable
private fun NotchLyrics(track: SongItem) {
    LaunchedEffect(track.id) { LyricsState.fetchLyrics(track) }
    // Just after a skip the state still holds the last song's lines, so they are not used until the ids match.
    val current = LyricsState.currentLyricsSongId == track.id
    val lines = if (current) LyricsState.currentLyricsEntries else emptyList()
    val page = LyricsPage(track.id, lines, lines.isEmpty() && (!current || LyricsState.isLyricsLoading))
    AnimatedContent(
        targetState = page,
        contentKey = { Triple(it.songId, it.lines.isEmpty(), it.loading) },
        transitionSpec = {
            (fadeIn(tween(420, delayMillis = 120)) + slideInVertically(tween(540, easing = FastOutSlowInEasing)) { it / 4 }) togetherWith
                (fadeOut(tween(220)) + slideOutVertically(tween(320, easing = FastOutSlowInEasing)) { -it / 4 })
        },
        modifier = Modifier.fillMaxSize().clipToBounds(),
    ) { shown ->
        // The outgoing lines hold still; only the incoming ones follow the song.
        LyricsLines(shown, live = transition.targetState == EnterExitState.Visible)
    }
}

@Composable
private fun LyricsLines(
    page: LyricsPage,
    live: Boolean,
) {
    val lines = page.lines
    if (lines.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (page.loading) {
                GlyphLoader(Modifier.size(32.dp))
            } else {
                Text("No lyrics for this song", color = Color.White.copy(alpha = 0.6f))
            }
        }
        return
    }
    val synced = lines.first().time != lines.last().time
    var focus by remember(page.songId) { mutableFloatStateOf(-1f) }
    LaunchedEffect(lines, live) {
        if (!live) return@LaunchedEffect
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
