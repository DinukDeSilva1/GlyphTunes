package com.metrolist.desktop.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.shared.friends.Friend
import com.metrolist.shared.friends.FriendsClient
import com.metrolist.shared.friends.FriendsConfig
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.glyph.GlyphLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Friend activity and message popups. The Glyph Bar is its own window, see GlyphNotchWindow. */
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

    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = notice != null,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 70.dp),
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
