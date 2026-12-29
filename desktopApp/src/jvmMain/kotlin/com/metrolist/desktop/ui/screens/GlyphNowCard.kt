package com.metrolist.desktop.ui.screens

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
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.glyph.glyphNowRing
import com.metrolist.shared.ui.glyph.glyphUp
import com.metrolist.shared.ui.theme.LocalGlyphDisplayFont

private fun progressNow(position: Long, duration: Long) =
    if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

/** Desktop port of the mobile Home resume card and Shuffle key. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GlyphHomeHeader(onShuffle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.onSurface
    val signal = Color(Settings.shared.signalColor.argb)
    val position = PlayerState.playbackPosition.collectAsState()
    val duration = PlayerState.playbackDuration.collectAsState()
    Column(
        Modifier.padding(horizontal = 20.dp).widthIn(max = 520.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("\u266A GlyphTunes", fontFamily = LocalGlyphDisplayFont.current, style = MaterialTheme.typography.headlineSmall)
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
        Button(
            onClick = onShuffle,
            modifier = Modifier.fillMaxWidth().height(56.dp).glyphUp(CircleShape),
            colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = colors.surface),
        ) {
            Text("Shuffle")
        }
        // Mobile beta switches.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val prefs = Settings.shared
            FilterChip(prefs.glyphOutline, { prefs.glyphOutline = !prefs.glyphOutline }, { Text("Outline Glyph") })
            FilterChip(prefs.glyphUp, { prefs.glyphUp = !prefs.glyphUp }, { Text("Glyph Up") })
            FilterChip(prefs.cameraGlyph, { prefs.cameraGlyph = !prefs.cameraGlyph }, { Text("Glyph Bar") })
            FilterChip(prefs.glyphMix, { prefs.glyphMix = !prefs.glyphMix }, { Text("GlyphMix") })
            AssistChip({ GlyphPanels.showRecognize = true }, { Text("Recognize music") })
            AssistChip({ GlyphPanels.showFriends = true }, { Text("Friends") })
        }
        if (Settings.shared.cameraGlyph) {
            Text("Bar width (drag the bar to move it)", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = Settings.shared.cameraGlyphSize.takeIf { it >= 120f } ?: 240f,
                onValueChange = { Settings.shared.cameraGlyphSize = it },
                valueRange = 120f..600f,
            )
        }
    }
}
