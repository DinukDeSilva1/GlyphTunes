package com.metrolist.desktop.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.metrolist.desktop.state.app.UiState
import com.metrolist.desktop.state.playback.LyricsState
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.shared.model.RepeatMode
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.glyph.glyphUp
import com.metrolist.shared.ui.menu.CursorContextMenuState
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Desktop port of the mobile player dock: one plate, a filled cell and a signal dot mark what is on. */
@Composable
internal fun GlyphPlayerDock(
    dialogs: PlayerDialogState,
    playerMenu: CursorContextMenuState,
    toggleWindowFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = playerContentColor()
    val castConnection =
        remember {
            PlayerState.castManager.state
                .map { it.isConnected }
                .distinctUntilChanged()
        }
    val isCasting by castConnection.collectAsState(PlayerState.castManager.state.value.isConnected)
    val repeatMode = PlayerState.repeatMode
    var volumeOpen by remember { mutableStateOf(false) }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .glyphUp(RoundedCornerShape(28.dp))
                .border(1.dp, content.copy(alpha = 0.16f), RoundedCornerShape(28.dp))
                .padding(4.dp),
    ) {
        DockCell(
            MetrolistIcons.AutoMirrored.Outlined.QueueMusic,
            "Queue",
            UiState.showPersistentPlayerDrawer,
            content,
        ) { UiState.togglePersistentPlayerDrawer() }
        val sleepLeft by PlayerState.sleepTimerTimeLeftMs.collectAsState()
        val sleepText =
            (sleepLeft / 1000).takeIf { PlayerState.sleepTimerEnabled && it > 0 }?.let {
                "${it / 60}:${(it % 60).toString().padStart(2, '0')}"
            }
        DockCell(MetrolistIcons.Outlined.Bedtime, "Sleep timer", PlayerState.sleepTimerEnabled, content, sleepText) {
            if (PlayerState.sleepTimerEnabled) PlayerState.clearSleepTimer() else dialogs.showSleep = true
        }
        DockCell(MetrolistIcons.Rounded.Shuffle, "Shuffle", PlayerState.shuffleEnabled, content) {
            PlayerState.toggleShuffle()
        }
        DockCell(MetrolistIcons.Filled.Lyrics, "Lyrics", UiState.showLyricsDrawer, content) {
            LyricsState.toggleLyricsDrawer()
        }
        DockCell(
            if (repeatMode == RepeatMode.ONE) MetrolistIcons.Rounded.RepeatOne else MetrolistIcons.Rounded.Repeat,
            "Repeat",
            repeatMode != RepeatMode.OFF,
            content,
        ) { PlayerState.cycleRepeatMode() }
        Box(Modifier.weight(1f)) {
            DockButton(MetrolistIcons.AutoMirrored.Outlined.VolumeUp, "Volume", volumeOpen, content, Modifier.fillMaxWidth()) {
                volumeOpen = true
            }
            DropdownMenu(expanded = volumeOpen, onDismissRequest = { volumeOpen = false }) {
                Slider(
                    value = PlayerState.volume,
                    onValueChange = { PlayerState.setVolumeLevel(it) },
                    modifier = Modifier.width(180.dp).padding(horizontal = 12.dp),
                )
            }
        }
        if (Settings.shared.isPlayerCastButtonVisible) {
            DockCell(MetrolistIcons.Outlined.Cast, "Cast", isCasting, content) { dialogs.showCast = true }
        }
        if (shouldShowVideoButton() && Settings.shared.showPlayerVideoButton) {
            DockCell(MetrolistIcons.Filled.Movie, "Video", false, content) { PlayerState.toggleFullscreenVideo() }
        }
        if (PlayerState.isVideoActive) {
            DockCell(MetrolistIcons.Default.ClosedCaption, "Subtitles", PlayerState.isSubtitleActive, content) {
                PlayerState.isSubtitleActive = !PlayerState.isSubtitleActive
            }
        }
        val fullscreen = PlayerState.isFullscreen || UiState.isNativeFullscreen
        DockCell(
            if (fullscreen) MetrolistIcons.Outlined.FullscreenExit else MetrolistIcons.Outlined.Fullscreen,
            "Fullscreen",
            false,
            content,
        ) { toggleWindowFullscreen() }
        Box(Modifier.weight(1f)) {
            PlayerMoreMenu(playerMenu, dialogs) {
                DockButton(MetrolistIcons.Default.MoreVert, "More options", playerMenu.expanded, content, Modifier.fillMaxWidth()) {
                    playerMenu.openAnchored()
                }
            }
        }
    }
}

@Composable
private fun RowScope.DockCell(
    icon: ImageVector,
    label: String,
    active: Boolean,
    content: Color,
    text: String? = null,
    onClick: () -> Unit,
) = DockButton(icon, label, active, content, Modifier.weight(1f), text, onClick)

@Composable
private fun DockButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    content: Color,
    modifier: Modifier,
    text: String? = null,
    onClick: () -> Unit,
) {
    val fill by animateColorAsState(content.copy(alpha = if (active) 0.14f else 0f))
    val dot by animateColorAsState(Color(Settings.shared.signalColor.argb).copy(alpha = if (active) 1f else 0f))
    Column(
        modifier =
            modifier
                .height(48.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(fill)
                .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp), tint = content)
        if (text != null) {
            Text(text, style = MaterialTheme.typography.labelSmall, color = content, maxLines = 1)
        } else {
            Spacer(Modifier.height(4.dp))
            Box(Modifier.size(4.dp).background(dot, CircleShape))
        }
    }
}
