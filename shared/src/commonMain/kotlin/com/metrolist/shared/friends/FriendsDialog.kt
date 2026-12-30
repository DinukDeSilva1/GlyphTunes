package com.metrolist.shared.friends

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.glyph.GlyphLoader
import com.metrolist.shared.ui.glyph.glyphPress
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.playback.LocalPlaybackController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun FriendsDialog(onDismiss: () -> Unit) {
    var open by remember { mutableStateOf<Friend?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }

    fun attempt(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Network errors can carry the request URL, and with it the sign-in token.
                error = (e as? IllegalStateException)?.message ?: "Couldn't connect. Check your internet."
            }
        }
    }

    Dialog(
        onDismissRequest = { if (open != null) open = null else onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().glow(open?.let { accentFor(it.uid) } ?: signalColor())) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = appear.value
                            translationY = (1f - appear.value) * 28.dp.toPx()
                        }.safeDrawingPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = { if (open != null) open = null else onDismiss() }) {
                            Icon(MetrolistIcons.AutoMirrored.Filled.ArrowBack, "Back")
                        }
                        Text(
                            if (open == null) "Friends" else "Chat",
                            Modifier.padding(start = 12.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Surface(Modifier.padding(start = 8.dp), shape = CircleShape, color = signalColor().copy(alpha = 0.18f)) {
                            Text("BETA", Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    error?.let {
                        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.errorContainer) {
                            Text(it, Modifier.fillMaxWidth().padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                    when {
                        !FriendsConfig.ready -> {
                            Text("Friends isn't set up in this build yet. Follow docs/FRIENDS_SETUP.md.")
                        }

                        Settings.shared.friendsEmail.isBlank() -> {
                            Form { Login(::attempt) }
                        }

                        Settings.shared.friendsName.isBlank() -> {
                            Form { ClaimName { name -> attempt { FriendsClient.claim(name) } } }
                        }

                        else -> {
                            AnimatedContent(
                                targetState = open,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentKey = { it?.uid },
                                transitionSpec = {
                                    val direction = if (targetState != null) 1 else -1
                                    (
                                        slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { direction * it / 6 } +
                                            fadeIn(tween(260, 60))
                                    ).togetherWith(slideOutHorizontally(tween(260)) { -direction * it / 8 } + fadeOut(tween(140)))
                                },
                            ) { friend ->
                                if (friend != null) {
                                    Chat(friend, ::attempt) { open = null }
                                } else {
                                    FriendList(::attempt) { open = it }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Two soft lights that drift behind the screen, so that it never looks still. */
@Composable
private fun Modifier.glow(color: Color): Modifier {
    val drift =
        rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(9_000), RepeatMode.Reverse))
    val second = MaterialTheme.colorScheme.tertiary
    return drawBehind {
        val radius = size.maxDimension * 0.55f
        listOf(
            color.copy(alpha = 0.20f) to Offset(size.width * (0.05f + 0.35f * drift.value), size.height * 0.02f),
            second.copy(alpha = 0.14f) to Offset(size.width * (0.95f - 0.35f * drift.value), size.height * 0.98f),
        ).forEach { (light, center) ->
            drawCircle(Brush.radialGradient(listOf(light, Color.Transparent), center, radius), radius, center)
        }
    }
}

@Composable
private fun Form(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Record(null, 96.dp, signalColor(), spinning = true, letter = "@")
            content()
        }
    }
}

@Composable
private fun ClaimName(onClaim: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Text("Claim your name", style = MaterialTheme.typography.headlineMedium)
    Text("3 to 16 letters, numbers or _. You can't change it later.")
    OutlinedTextField(
        value = name,
        onValueChange = { value -> name = value.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(16) },
        prefix = { Text("@") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = { onClaim(name) }, enabled = name.length >= 3, modifier = Modifier.fillMaxWidth()) { Text("Claim") }
}

@Composable
private fun FriendList(
    attempt: (suspend () -> Unit) -> Unit,
    onOpen: (Friend) -> Unit,
) {
    var friends by remember { mutableStateOf<List<Friend>>(emptyList()) }
    var previews by remember { mutableStateOf<Map<String, ChatMessage>>(emptyMap()) }
    var loaded by remember { mutableStateOf(false) }
    var manage by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            attempt {
                friends = FriendsClient.friends()
                loaded = true
                previews =
                    friends
                        .mapNotNull { friend -> FriendsClient.messages(friend.uid, 1).lastOrNull()?.let { friend.uid to it } }
                        .toMap()
            }
            delay(15_000)
        }
    }
    val playback = LocalPlaybackController.current
    val listening = friends.filter(FriendsClient::isLive)
    val withSongs = friends.filter { it.now != null }.sortedByDescending { it.nowAt }
    // Whoever wrote last comes first. Message ids are time ordered.
    val ordered = friends.sortedByDescending { previews[it.uid]?.id.orEmpty() }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(330.dp),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "@${Settings.shared.friendsName}",
                        style = MaterialTheme.typography.headlineLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        when {
                            listening.size == 1 -> "@${listening.first().name} is listening now"
                            listening.size > 1 -> "${listening.size} friends are listening now"
                            friends.size == 1 -> "1 friend"
                            else -> "${friends.size} friends"
                        },
                        color = if (listening.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else LiveGreen,
                    )
                }
                Button(
                    onClick = { manage = !manage },
                    colors = ButtonDefaults.buttonColors(containerColor = signalColor(), contentColor = signalColor().readable()),
                ) {
                    Icon(if (manage) MetrolistIcons.Filled.Close else MetrolistIcons.Filled.PersonAdd, null, Modifier.size(18.dp))
                    Text(if (manage) "Done" else "Add", Modifier.padding(start = 6.dp))
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            AnimatedVisibility(manage, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                ManagePanel(attempt) { friends = it }
            }
        }
        if (withSongs.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(withSongs, key = { it.uid }) { friend ->
                        val song = friend.now ?: return@items
                        val live = FriendsClient.isLive(friend)
                        Column(
                            Modifier
                                .animateItem()
                                .width(92.dp)
                                .glyphPress()
                                .clip(MaterialTheme.shapes.large)
                                .clickable { playback.play(song) }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Record(song.thumbnail, 76.dp, if (live) LiveGreen else accentFor(friend.uid), spinning = live)
                            Text(friend.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                song.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        if (!loaded) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { GlyphLoader(Modifier.size(40.dp)) }
            }
        } else if (friends.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Record(null, 140.dp, signalColor(), spinning = true, letter = "+")
                    Text("It's quiet in here", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleLarge)
                    Text("Tap Add and swap codes with a friend.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(ordered, key = { it.uid }) { friend ->
            Box(Modifier.animateItem()) {
                FriendCard(friend, previews[friend.uid], { onOpen(friend) }) { friend.now?.let { playback.play(it) } }
            }
        }
    }
}

@Composable
private fun FriendCard(
    friend: Friend,
    last: ChatMessage?,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
) {
    val accent = accentFor(friend.uid)
    val live = FriendsClient.isLive(friend)
    val shape = RoundedCornerShape(32.dp)
    val mine = last?.from == Settings.shared.friendsUid
    val preview =
        last?.let { message ->
            val text = message.song?.let { "♪ ${it.title}" } ?: message.album?.let { "◎ ${it.title}" } ?: message.text
            if (mine) "You: $text" else text
        } ?: "Say hi 👋"
    Column(
        Modifier
            .fillMaxWidth()
            .glyphPress()
            .clip(shape)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.34f), MaterialTheme.colorScheme.surfaceContainerHigh)))
            .border(1.dp, accent.copy(alpha = 0.5f), shape)
            .clickable(onClick = onOpen)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Record(friend.photo, 68.dp, accent, spinning = live, letter = friend.name.take(1).uppercase())
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(friend.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (live) LiveBars(LiveGreen, Modifier.padding(end = 6.dp))
                    Text(
                        friend.now?.let { if (live) it.title else "Last played ${it.title}" } ?: "Nothing played yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (live) LiveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (friend.now != null) {
                FilledIconButton(
                    onClick = onPlay,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = accent, contentColor = accent.readable()),
                ) { Icon(MetrolistIcons.Filled.PlayArrow, "Play what ${friend.name} played") }
            }
        }
        Surface(
            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        ) {
            Text(
                preview,
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ManagePanel(
    attempt: (suspend () -> Unit) -> Unit,
    onFriends: (List<Friend>) -> Unit,
) {
    var code by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    Column(plate().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Your code", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SelectionContainer {
                    Text(Settings.shared.friendsCode, style = MaterialTheme.typography.headlineMedium, color = signalColor())
                }
            }
            FilledTonalIconButton(onClick = { clipboard.setText(AnnotatedString(Settings.shared.friendsCode)) }) {
                Icon(MetrolistIcons.Filled.ContentCopy, "Copy code")
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                code,
                { code = it.uppercase().filter(Char::isLetterOrDigit).take(8) },
                Modifier.weight(1f),
                label = { Text("Friend's code") },
                singleLine = true,
            )
            Button(
                enabled = code.length == 8,
                onClick = {
                    attempt {
                        FriendsClient.addFriend(code)
                        code = ""
                        onFriends(FriendsClient.friends())
                    }
                },
            ) { Text("Add") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Share my listening", Modifier.weight(1f))
            Switch(
                checked = Settings.shared.friendsShareActivity,
                onCheckedChange = {
                    Settings.shared.friendsShareActivity = it
                    if (!it) attempt { FriendsClient.stopSharing() }
                },
            )
        }
        TextButton(onClick = { FriendsClient.logout() }) { Text("Log out ${Settings.shared.friendsEmail}") }
    }
}

@Composable
internal fun plate(): Modifier =
    Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(28.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))

@Composable
private fun Login(attempt: (suspend () -> Unit) -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val valid = "@" in email && password.length >= 6
    Text("Log in to GlyphTunes", style = MaterialTheme.typography.headlineMedium)
    OutlinedTextField(email, { email = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true)
    OutlinedTextField(
        password,
        { password = it },
        Modifier.fillMaxWidth(),
        label = { Text("Password (6+)") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
    )
    Button(onClick = {
        attempt { FriendsClient.login(email, password, false) }
    }, enabled = valid, modifier = Modifier.fillMaxWidth()) { Text("Log in") }
    TextButton(onClick = { attempt { FriendsClient.login(email, password, true) } }, enabled = valid) { Text("Create account") }
}
