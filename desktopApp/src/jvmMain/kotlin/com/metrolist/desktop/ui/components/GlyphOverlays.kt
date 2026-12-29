package com.metrolist.desktop.ui.components

import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.shared.friends.Friend
import com.metrolist.shared.friends.FriendsClient
import com.metrolist.shared.friends.FriendsConfig
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.glyph.GlyphLevel
import com.metrolist.shared.ui.glyph.GlyphOutline
import com.metrolist.shared.ui.glyph.glyphMixSwap
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val BarTop = 40.dp

/** Outline Glyph, the PC version of the Camera Glyph with its mini player, and friend message popups. */
@Composable
internal fun GlyphOverlays() {
    val prefs = Settings.shared
    val colors = MaterialTheme.colorScheme
    // The audio output sets the level while music plays; clear it when playback stops.
    LaunchedEffect(PlayerState.isPlaying) {
        if (!PlayerState.isPlaying) GlyphLevel.value = 0f
    }

    // Tell friends what is playing; refreshed so the Live badge does not expire.
    val playing = PlayerState.currentTrack?.takeIf { PlayerState.isPlaying }
    LaunchedEffect(playing?.id) {
        val song = playing ?: return@LaunchedEffect
        delay(3_000)
        while (true) {
            try {
                FriendsClient.publish(song)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline; the next round retries.
            }
            delay(4 * 60_000L)
        }
    }

    var notice by remember { mutableStateOf<Pair<Friend, String>?>(null) }
    var shown by remember { mutableStateOf<Pair<Friend, String>?>(null) }
    LaunchedEffect(prefs.friendsName) {
        if (!FriendsConfig.ready || prefs.friendsName.isBlank()) return@LaunchedEffect
        val seen = mutableMapOf<String, String>()
        while (true) {
            try {
                FriendsClient.friends().forEach { friend ->
                    val last = FriendsClient.messages(friend.uid, 1).lastOrNull()
                    val id = last?.id.orEmpty()
                    val before = seen.put(friend.uid, id)
                    if (before != null && before != id && last != null && last.from != prefs.friendsUid) {
                        val text =
                            last.song?.let { "Sent a song: ${it.title}" }
                                ?: last.album?.let { "Sent an album: ${it.title}" }
                                ?: last.text
                        val next = friend to text
                        shown = next
                        notice = next
                        delay(6_000)
                        notice = null
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline; poll again.
            }
            delay(10_000)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (prefs.glyphOutline) GlyphOutline(onDark = colors.surface.luminance() < 0.5f)
        if (prefs.cameraGlyph && PlayerState.currentTrack != null) GlyphBar(maxWidth.value, maxHeight.value)
        AnimatedVisibility(
            visible = notice != null,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = BarTop + 30.dp),
            enter = fadeIn() + scaleIn(initialScale = 0.2f, transformOrigin = TransformOrigin(0.5f, 0f)),
            exit = fadeOut() + scaleOut(targetScale = 0.2f, transformOrigin = TransformOrigin(0.5f, 0f)),
        ) {
            shown?.let { (friend, message) ->
                Surface(
                    onClick = {
                        notice = null
                        GlyphPanels.showFriends = true
                    },
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surfaceContainerHigh,
                    shadowElevation = 8.dp,
                ) {
                    Row(
                        Modifier.widthIn(max = 360.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        friend.photo?.takeIf { it.isNotBlank() }?.let {
                            AsyncImage(url = it, modifier = Modifier.size(40.dp).clip(CircleShape))
                        }
                        Column {
                            Text("@${friend.name}", style = MaterialTheme.typography.labelLarge)
                            Text(message, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    GlyphPanelHost()
}

/** A pill that opens into a mini player when clicked. Offsets are stored in pixels. */
@Composable
private fun BoxWithConstraintsScope.GlyphBar(
    windowWidth: Float,
    windowHeight: Float,
) {
    val prefs = Settings.shared
    val track = PlayerState.currentTrack ?: return
    val signal = Color(prefs.signalColor.argb)
    val position = PlayerState.playbackPosition.collectAsState()
    val duration = PlayerState.playbackDuration.collectAsState()
    var open by remember { mutableStateOf(false) }
    val width = if (open) 340f else prefs.cameraGlyphSize.takeIf { it >= 120f } ?: 240f
    val density = LocalDensity.current
    val limitX = with(density) { ((windowWidth - width) / 2).coerceAtLeast(0f).dp.toPx() }
    val limitY = with(density) { (windowHeight - 220f).coerceAtLeast(0f).dp.toPx() }

    fun progress() = if (duration.value > 0) (position.value.toFloat() / duration.value).coerceIn(0f, 1f) else 0f

    val barWidth by animateDpAsState(width.dp, tween(260))

    Surface(
        color = Color.Black,
        contentColor = Color.White,
        shape = RoundedCornerShape(if (open) 28.dp else 12.dp),
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .offset {
                    IntOffset(
                        prefs.cameraGlyphOffsetX.coerceIn(-limitX, limitX).roundToInt(),
                        prefs.cameraGlyphOffsetY.coerceIn(0f, limitY).roundToInt(),
                    )
                }.padding(top = BarTop)
                .width(barWidth)
                .pointerInput(limitX, limitY) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        prefs.cameraGlyphOffsetX = (prefs.cameraGlyphOffsetX + drag.x).coerceIn(-limitX, limitX)
                        prefs.cameraGlyphOffsetY = (prefs.cameraGlyphOffsetY + drag.y).coerceIn(0f, limitY)
                    }
                }.clickable { open = !open },
    ) {
        AnimatedContent(
            targetState = open,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
        ) { expanded ->
        if (!expanded) {
            Canvas(Modifier.fillMaxWidth().height(22.dp).padding(horizontal = 12.dp, vertical = 9.dp)) {
                val y = size.height / 2
                drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
                drawLine(signal, Offset(0f, y), Offset(size.width * progress(), y), size.height, StrokeCap.Round)
            }
        } else {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(url = track.thumbnail, modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
                    Column(Modifier.weight(1f).padding(start = 12.dp).glyphMixSwap(track.id)) {
                        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            track.artists.joinToString { it.name },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // Seek once on release rather than on every drag step.
                var scrub by remember(track.id) { mutableStateOf<Float?>(null) }
                Slider(
                    value = scrub ?: progress(),
                    onValueChange = { scrub = it },
                    onValueChangeFinished = {
                        scrub?.let { PlayerState.seekTo(it) }
                        scrub = null
                    },
                    colors =
                        SliderDefaults.colors(
                            thumbColor = signal,
                            activeTrackColor = signal,
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                        ),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    IconButton(onClick = { PlayerState.skipPrevious() }) {
                        Icon(MetrolistIcons.Rounded.SkipPrevious, "Previous")
                    }
                    IconButton(onClick = { PlayerState.togglePlay() }) {
                        Icon(
                            if (PlayerState.isPlaying) MetrolistIcons.Rounded.Pause else MetrolistIcons.Rounded.PlayArrow,
                            "Play or pause",
                        )
                    }
                    IconButton(onClick = { PlayerState.skipNext() }) {
                        Icon(MetrolistIcons.Rounded.SkipNext, "Next")
                    }
                }
            }
        }
        }
    }
}
