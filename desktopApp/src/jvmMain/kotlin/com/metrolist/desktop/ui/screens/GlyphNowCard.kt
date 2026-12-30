package com.metrolist.desktop.ui.screens

import com.metrolist.desktop.state.app.DesktopNavigation
import com.metrolist.shared.ui.navigation.Screen
import androidx.compose.ui.graphics.vector.ImageVector
import com.metrolist.shared.ui.glyph.glyphMixSwap
import com.metrolist.desktop.ui.components.GlyphPanels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.glyph.glyphNowRing
import com.metrolist.shared.ui.glyph.glyphUp
import com.metrolist.shared.ui.theme.LocalGlyphDisplayFont

private fun progressNow(position: Long, duration: Long) =
    if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

/** Desktop port of the mobile Home resume card and Shuffle key. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun GlyphHomeHeader(onShuffle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.onSurface
    val signal = Color(Settings.shared.signalColor.argb)
    val position = PlayerState.playbackPosition.collectAsState()
    val duration = PlayerState.playbackDuration.collectAsState()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        val wide = maxWidth >= 720.dp

        @Composable
        fun resume(modifier: Modifier) {
            Column(modifier) {
                PlayerState.currentTrack?.let { track ->
                    Surface(
                        onClick = { PlayerState.togglePlay() },
                        modifier = Modifier.fillMaxWidth().glyphUp(RoundedCornerShape(24.dp)),
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surfaceContainer,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Column(
                            Modifier
                                .drawBehind {
                                    val step = 12.dp.toPx()
                                    var y = step
                                    while (y < size.height * 0.75f) {
                                        var x = step
                                        while (x < size.width - step / 2) {
                                            drawCircle(ink.copy(alpha = 0.08f), 1.dp.toPx(), Offset(x, y))
                                            x += step
                                        }
                                        y += step
                                    }
                                }.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.size(224.dp).glyphNowRing({ progressNow(position.value, duration.value) }, ink),
                                contentAlignment = Alignment.Center) {
                                AsyncImage(url = track.thumbnail, modifier = Modifier.size(172.dp).clip(CircleShape))
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (PlayerState.isPlaying) "\u25CF NOW PLAYING" else "\u25CF RESUME",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = signal,
                                    )
                                    Text(
                                        track.title,
                                        modifier = Modifier.glyphMixSwap(track.id),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontFamily = LocalGlyphDisplayFont.current,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                val percent by remember {
                                    derivedStateOf { (progressNow(position.value, duration.value) * 100).toInt() }
                                }
                                Text("$percent%", fontFamily = LocalGlyphDisplayFont.current, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        @Composable
        fun actions(modifier: Modifier) {
            Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onShuffle,
                        modifier = Modifier.weight(1f).height(56.dp).glyphUp(CircleShape),
                        colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = colors.surface),
                    ) {
                        Icon(MetrolistIcons.Rounded.Shuffle, null, Modifier.padding(end = 8.dp).size(20.dp))
                        Text("Shuffle")
                    }
                    OutlinedButton(
                        onClick = { GlyphPanels.showRecognize = true },
                        modifier = Modifier.weight(1f).height(56.dp).glyphUp(CircleShape),
                    ) {
                        Icon(MetrolistIcons.Rounded.Mic, null, Modifier.padding(end = 8.dp).size(20.dp))
                        Text("Recognize music", maxLines = 1)
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val places =
                        buildList<Triple<String, ImageVector, () -> Unit>> {
                            add(Triple("History", MetrolistIcons.Outlined.MusicHistory) { DesktopNavigation.navigate(Screen.History) })
                            add(Triple("Statistics", MetrolistIcons.Outlined.SsidChart) { DesktopNavigation.navigate(Screen.Statistics) })
                            if (Settings.shared.listenTogetherEnabled) {
                                add(Triple("Together", MetrolistIcons.Outlined.Group) { DesktopNavigation.navigate(Screen.ListenTogether) })
                            }
                            add(Triple("Friends", MetrolistIcons.Outlined.Person) { GlyphPanels.showFriends = true })
                        }
                    places.forEach { (label, icon, open) ->
                        OutlinedButton(onClick = open, modifier = Modifier.height(44.dp).glyphUp(CircleShape)) {
                            Icon(icon, null, Modifier.padding(end = 8.dp).size(18.dp))
                            Text(label)
                        }
                    }
                }
                val queue by PlayerState.queue.items.collectAsState()
                val index by PlayerState.queue.currentIndex.collectAsState()
                val next = queue.drop(index + 1).take(4)
                if (wide && next.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surfaceContainer,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text("\u25CF UP NEXT", style = MaterialTheme.typography.labelMedium, color = signal)
                            next.forEach { song ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { PlayerState.playTrack(song, queue) }.padding(top = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AsyncImage(url = song.thumbnail, modifier = Modifier.size(44.dp).clip(CircleShape))
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        }
                    }
                }
            }
        }

        if (wide && PlayerState.currentTrack != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                resume(Modifier.weight(1f))
                actions(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                resume(Modifier.fillMaxWidth())
                actions(Modifier.fillMaxWidth())
            }
        }
    }
}
