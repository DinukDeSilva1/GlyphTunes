package com.metrolist.desktop.ui.components

import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import com.metrolist.desktop.state.playback.LyricsState
import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.ui.glyph.GlyphLoader
import com.metrolist.shared.model.SongItem
import java.awt.geom.Ellipse2D
import kotlin.math.abs
import kotlin.math.exp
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

private const val PANEL_WIDTH = 300f
private const val PANEL_HEIGHT = 200f
private const val DOT = 18f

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
    val barWidth = (200f + prefs.cameraGlyphSize).coerceIn(130f, 440f)
    val barHeight = (16f + prefs.cameraGlyphOffsetY).coerceIn(10f, 28f)
    // The window stays one size and only its shape moves, so opening never resizes or flickers.
    val width = maxOf(PANEL_WIDTH, barWidth)
    val height = barHeight + DOT + PANEL_HEIGHT
    val progress by animateFloatAsState(if (open) 1f else 0f, tween(360, easing = CubicBezierEasing(0.2f, 0.9f, 0.2f, 1f)))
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
        LaunchedEffect(window, width, barWidth, barHeight) {
            val frame = window ?: return@LaunchedEffect
            snapshotFlow { progress }.collect { p ->
                val middle = width / 2.0
                val bar = barHeight.toDouble()
                val outline = Area(RoundRectangle2D.Double(middle - barWidth / 2, -bar, barWidth.toDouble(), bar * 2, bar, bar))
                outline.add(Area(Ellipse2D.Double(middle - DOT / 2, bar, DOT.toDouble(), DOT.toDouble())))
                if (p > 0f) {
                    val w = PANEL_WIDTH * (0.35 + 0.65 * p)
                    val h = PANEL_HEIGHT * (0.2 + 0.8 * p)
                    outline.add(Area(RoundRectangle2D.Double(middle - w / 2, bar + DOT - 28.0 * (1 - p), w, h, 48.0, 48.0)))
                }
                runCatching { frame.shape = outline }
            }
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
        // No app density scale here: one dp has to match one unit of the window shape.
        MetrolistTheme {
            MaterialTheme(colorScheme = darkColorScheme(surface = Color.Black, surfaceContainerHighest = Color(0xFF26292D))) {
                Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        // The same segmented bar as the player: tap or drag to seek.
                        GlyphSongBar(Modifier.width(barWidth.dp).height(barHeight.dp).padding(horizontal = 10.dp))
                        Canvas(Modifier.size(DOT.dp).clickable { open = !open }) {
                            val beat = if (PlayerState.isPlaying) GlyphLevel.value else 0f
                            val signal = Color(Settings.shared.signalColor.argb)
                            drawCircle(signal.copy(alpha = 0.2f + 0.25f * beat), size.minDimension * (0.34f + 0.12f * beat))
                            drawCircle(signal, size.minDimension * 0.22f)
                        }
                        if (progress > 0f) {
                            Box(
                                Modifier.size(PANEL_WIDTH.dp, PANEL_HEIGHT.dp).graphicsLayer {
                                    transformOrigin = TransformOrigin(0.5f, 0f)
                                    scaleX = 0.35f + 0.65f * progress
                                    scaleY = 0.2f + 0.8f * progress
                                    translationY = -28.dp.toPx() * (1f - progress)
                                    alpha = progress.coerceIn(0f, 1f)
                                },
                            ) { NotchPlayer { ComposeTrayManager.showWindow() } }
                        }
                    }
                }
            }
        }
    }
}

/** The mobile Camera Glyph mini player: song and like, keys, dotted bar, with lyrics on a second page. */
@Composable
private fun NotchPlayer(onOpenApp: () -> Unit) {
    val track = PlayerState.currentTrack ?: return
    var lyrics by remember { mutableStateOf(false) }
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
        AnimatedContent(
            lyrics,
            modifier = Modifier.fillMaxWidth().height(112.dp),
            transitionSpec = {
                val side = if (targetState) 1 else -1
                (slideInHorizontally(tween(320)) { it * side } + fadeIn()) togetherWith
                    (slideOutHorizontally(tween(320)) { -it * side } + fadeOut())
            },
        ) { page ->
            if (page) {
                NotchLyrics(track)
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center) {
                    GlyphTransport(46.dp, Modifier.fillMaxWidth().padding(top = 10.dp))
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

/** As on mobile: lines glide with the song, the current one lit and its neighbours fading away. */
@Composable
private fun NotchLyrics(track: SongItem) {
    LaunchedEffect(track.id) { LyricsState.fetchLyrics(track) }
    val lines = LyricsState.currentLyricsEntries
    if (lines.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { GlyphLoader(Modifier.size(32.dp)) }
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
