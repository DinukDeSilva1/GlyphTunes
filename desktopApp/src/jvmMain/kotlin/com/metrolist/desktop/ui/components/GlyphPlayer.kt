package com.metrolist.desktop.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.desktop.state.app.UiState
import com.metrolist.desktop.state.playback.LyricsState
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.components.isLikedAsState
import com.metrolist.shared.ui.glyph.GlyphProgressBar
import com.metrolist.shared.ui.glyph.glyphUp
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.theme.LocalGlyphDisplayFont

/** A round key, as on the mobile player. The filled one is the play button. */
@Composable
internal fun GlyphKey(
    icon: ImageVector,
    label: String,
    size: Dp,
    filled: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (filled) colors.onSurface else colors.surfaceContainerHighest,
        contentColor = if (filled) colors.surface else colors.onSurface,
        modifier = Modifier.size(size).glyphUp(CircleShape),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, label, Modifier.size(size * 0.42f))
        }
    }
}

/** Previous, play and next, laid out like the mobile player. */
@Composable
internal fun GlyphTransport(
    size: Dp,
    modifier: Modifier = Modifier,
    spacing: Dp = size * 0.45f,
) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphKey(MetrolistIcons.Rounded.SkipPrevious, "Previous", size * 0.75f, enabled = PlayerState.canSkipPrevious) {
            PlayerState.skipPrevious()
        }
        GlyphKey(
            if (PlayerState.isPlaying) MetrolistIcons.Rounded.Pause else MetrolistIcons.Rounded.PlayArrow,
            "Play or pause",
            size,
            filled = true,
        ) { PlayerState.togglePlay() }
        GlyphKey(MetrolistIcons.Rounded.SkipNext, "Next", size * 0.75f) { PlayerState.skipNext() }
    }
}

/** The segmented song bar. Seeks once, when the drag is released. */
@Composable
internal fun GlyphSongBar(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val duration = PlayerState.playbackDuration.collectAsState()
    var scrub by remember(PlayerState.currentTrack?.id) { mutableStateOf<Float?>(null) }
    // Moves every frame instead of stepping with each position sample.
    val smooth = rememberPlayerProgressPosition(duration.value, Int.MAX_VALUE, playerIsLiveStream())
    // On a new song the bar drains from where it was to the new position instead of jumping.
    val songId = PlayerState.currentTrack?.id
    val last = remember { floatArrayOf(-1f) }
    val from = remember(songId) { last[0] }
    val carry = remember(songId) { Animatable(if (from < 0f) 0f else 1f) }
    LaunchedEffect(carry) { carry.animateTo(0f, tween(600, easing = FastOutSlowInEasing)) }
    GlyphProgressBar(
        progress = {
            val target =
                scrub ?: if (duration.value > 0) (smooth.longValue.toFloat() / duration.value).coerceIn(0f, 1f) else 0f
            (target + (from - target) * carry.value).also { last[0] = it }
        },
        onSeek = { scrub = it },
        onSeekFinished = {
            scrub?.let { PlayerState.seekTo(it) }
            scrub = null
        },
        enabled = duration.value > 0,
        color = colors.onSurface,
        accent = Color(Settings.shared.signalColor.argb),
        modifier = modifier,
    )
}

/** Round cover inside a progress ring. */
@Composable
internal fun GlyphCover(
    size: Dp,
    onClick: (() -> Unit)? = null,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val signal = Color(Settings.shared.signalColor.argb)
    val position = PlayerState.playbackPosition.collectAsState()
    val duration = PlayerState.playbackDuration.collectAsState()
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .drawBehind {
                val width = 2.dp.toPx()
                val inset = Offset(width / 2, width / 2)
                val arc = Size(this.size.width - width, this.size.height - width)
                val played = if (duration.value > 0) (position.value.toFloat() / duration.value).coerceIn(0f, 1f) else 0f
                drawArc(ink.copy(alpha = 0.16f), 0f, 360f, false, inset, arc, style = Stroke(width))
                drawArc(signal, -90f, played * 360f, false, inset, arc, style = Stroke(width, cap = StrokeCap.Round))
            }.padding(5.dp),
    ) {
        Crossfade(
            targetState = PlayerState.currentArtworkUrl ?: PlayerState.currentTrack?.thumbnail ?: "",
            animationSpec = tween(500),
        ) { url ->
            AsyncImage(url = url, modifier = Modifier.fillMaxSize().clip(CircleShape))
        }
    }
}

/** The mobile mini player, stretched for the PC: song on the left, keys in the middle, tools on the right. */
@Composable
internal fun GlyphBottomPlayer(toggleWindowFullscreen: () -> Unit) {
    val track = PlayerState.currentTrack ?: return
    val colors = MaterialTheme.colorScheme
    val liked = SongLikeState.isLikedAsState(track.id)
    var volumeOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth().glyphUp(RoundedCornerShape(40.dp)),
            shape = RoundedCornerShape(40.dp),
            color = colors.surfaceContainer,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            BoxWithConstraints {
                val wide = maxWidth >= 900.dp
                Row(
                    Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        GlyphCover(56.dp) { PlayerState.enterExpanded() }
                        AnimatedContent(
                            targetState = track,
                            contentKey = { it.id },
                            transitionSpec = {
                                (fadeIn(tween(360, delayMillis = 90)) + slideInVertically(tween(450)) { it / 3 }) togetherWith
                                    (fadeOut(tween(160)) + slideOutVertically(tween(250)) { -it / 3 })
                            },
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp)
                                    .clickable { PlayerState.enterExpanded() },
                        ) { song ->
                            Column(Modifier.fillMaxWidth()) {
                                Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    song.artists.joinToString { it.name },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    GlyphTransport(52.dp, spacing = 14.dp)
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { PlayerState.toggleLike(track) }) {
                            Icon(
                                if (liked) MetrolistIcons.Filled.Favorite else MetrolistIcons.Outlined.FavoriteBorder,
                                "Like",
                                tint = if (liked) Color(Settings.shared.signalColor.argb) else colors.onSurface,
                            )
                        }
                        if (wide) {
                            IconButton(onClick = { UiState.togglePersistentPlayerDrawer() }) {
                                Icon(MetrolistIcons.AutoMirrored.Outlined.QueueMusic, "Queue")
                            }
                            IconButton(onClick = { LyricsState.toggleLyricsDrawer() }) {
                                Icon(MetrolistIcons.Filled.Lyrics, "Lyrics")
                            }
                            Box {
                                IconButton(onClick = { volumeOpen = true }) {
                                    Icon(MetrolistIcons.AutoMirrored.Outlined.VolumeUp, "Volume")
                                }
                                DropdownMenu(expanded = volumeOpen, onDismissRequest = { volumeOpen = false }) {
                                    Slider(
                                        value = PlayerState.volume,
                                        onValueChange = { PlayerState.setVolumeLevel(it) },
                                        modifier = Modifier.width(180.dp).padding(horizontal = 12.dp),
                                    )
                                }
                            }
                        }
                        IconButton(onClick = toggleWindowFullscreen) {
                            Icon(MetrolistIcons.Outlined.Fullscreen, "Fullscreen")
                        }
                    }
                }
            }
        }
    }
}

/** The headphones and video switch at the top of the mobile player. */
@Composable
internal fun GlyphModeSwitch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(false, true).forEach { video ->
            val selected = video == PlayerState.isVideoActive
            val shape =
                if (video) {
                    RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 22.dp, bottomEnd = 22.dp)
                } else {
                    RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp, topEnd = 8.dp, bottomEnd = 8.dp)
                }
            Surface(
                onClick = { if (video && !selected) PlayerState.toggleFullscreenVideo() },
                shape = shape,
                color = if (selected) colors.onSurface else colors.surfaceContainerHighest,
                contentColor = if (selected) colors.surface else colors.onSurface,
                modifier = Modifier.size(56.dp, 44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (video) MetrolistIcons.Filled.Movie else MetrolistIcons.Filled.Headphones,
                        if (video) "Video" else "Audio",
                        Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
