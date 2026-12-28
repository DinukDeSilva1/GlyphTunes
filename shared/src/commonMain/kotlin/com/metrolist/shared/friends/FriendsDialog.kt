package com.metrolist.shared.friends

import com.metrolist.shared.state.GlobalYouTubeRepository
import kotlinx.coroutines.flow.last
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.playback.LocalPlaybackController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun FriendsDialog(onDismiss: () -> Unit) {
    var open by remember { mutableStateOf<Friend?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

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

    Dialog(onDismissRequest = { if (open != null) open = null else onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { if (open != null) open = null else onDismiss() }) { Text("Back") }
                    Text(open?.name?.let { "@$it" } ?: "Friends (Beta)", style = MaterialTheme.typography.titleLarge)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                val friend = open
                when {
                    !FriendsConfig.ready -> Text("Friends isn't set up in this build yet. Follow docs/FRIENDS_SETUP.md.")
                    Settings.shared.friendsEmail.isBlank() -> Login(::attempt)
                    Settings.shared.friendsName.isBlank() -> ClaimName { name -> attempt { FriendsClient.claim(name) } }
                    friend != null -> Chat(friend, ::attempt)
                    else -> FriendList(::attempt) { open = it }
                }
            }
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
private fun ColumnScope.FriendList(attempt: (suspend () -> Unit) -> Unit, onOpen: (Friend) -> Unit) {
    var friends by remember { mutableStateOf<List<Friend>>(emptyList()) }
    var code by remember { mutableStateOf("") }
    val playback = LocalPlaybackController.current
    LaunchedEffect(Unit) {
        while (true) {
            attempt { friends = FriendsClient.friends() }
            delay(15_000)
        }
    }
    val clipboard = LocalClipboardManager.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        SelectionContainer(Modifier.weight(1f)) { Text("@${Settings.shared.friendsName}  ·  your code: ${Settings.shared.friendsCode}") }
        TextButton(onClick = { clipboard.setText(AnnotatedString(Settings.shared.friendsCode)) }) { Text("Copy") }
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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(code, { code = it.uppercase().filter(Char::isLetterOrDigit).take(8) }, Modifier.weight(1f), label = { Text("Friend's code") }, singleLine = true)
        Button(
            enabled = code.length == 8,
            onClick = {
                attempt {
                    FriendsClient.addFriend(code)
                    code = ""
                    friends = FriendsClient.friends()
                }
            },
        ) { Text("Add") }
    }
    TextButton(onClick = { FriendsClient.logout() }) { Text("Log out ${Settings.shared.friendsEmail}") }
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (friends.isEmpty()) item { Text("No friends yet. Send someone your code, or enter theirs.") }
        items(friends, key = { it.uid }) { friend ->
            var expanded by remember { mutableStateOf(false) }
            Card(Modifier.animateItem().fillMaxWidth().clickable { onOpen(friend) }) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(friend, 44)
                        Text("  @${friend.name}", style = MaterialTheme.typography.titleMedium)
                    }
                    friend.now?.let { song ->
                        Text(if (FriendsClient.isLive(friend)) "● Listening now" else "Last played", color = MaterialTheme.colorScheme.primary)
                        SongRow(song) { playback.play(song) }
                    }
                    if (expanded) friend.recent.drop(1).forEach { song -> SongRow(song) { playback.play(song) } }
                    Row {
                        TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide history" else "History") }
                        TextButton(
                            onClick = {
                                attempt {
                                    FriendsClient.removeFriend(friend.uid)
                                    friends = friends - friend
                                }
                            },
                        ) { Text("Remove") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Sleeve(art: String?, title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.width(220.dp).clickable(onClick = onClick).padding(10.dp)) {
        AsyncImage(url = art, modifier = Modifier.size(200.dp).clip(MaterialTheme.shapes.medium), shape = MaterialTheme.shapes.medium)
        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SongRow(song: SongItem, onPlay: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(url = song.thumbnail, modifier = Modifier.size(44.dp).clip(MaterialTheme.shapes.small), shape = MaterialTheme.shapes.small)
        Text("  ${song.title} · ${song.artists.joinToString { it.name }}", maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ColumnScope.Chat(friend: Friend, attempt: (suspend () -> Unit) -> Unit) {
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    val playback = LocalPlaybackController.current
    val state by playback.state.collectAsState()
    LaunchedEffect(friend.uid) {
        while (true) {
            attempt { messages = FriendsClient.messages(friend.uid) }
            delay(2_000)
        }
    }

    fun send(text: String, song: SongItem? = null, album: SharedAlbum? = null) =
        attempt {
            FriendsClient.message(friend.uid, text, song, album)
            messages = FriendsClient.messages(friend.uid)
        }

    var picking by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(friend, 40)
        Text(if (FriendsClient.isLive(friend)) "  Listening now" else "  @${friend.name}")
    }

    // Newest at the bottom, and the list stays there as messages arrive.
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(messages.asReversed(), key = { it.id }) { message ->
            val mine = message.from == Settings.shared.friendsUid
            Box(Modifier.animateItem().fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                Surface(
                    color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.large,
                ) {
                    val song = message.song
                    val album = message.album
                    if (album != null) {
                        Sleeve(album.art, album.title, "▶  Album · ${album.artist}") {
                            attempt {
                                val songs = GlobalYouTubeRepository.instance.getAlbumPages(album.id).last().songs
                                check(songs.isNotEmpty()) { "Couldn't open that album" }
                                playback.playQueue(songs)
                            }
                        }
                    } else if (song == null) {
                        Text(message.text, Modifier.widthIn(max = 280.dp).padding(12.dp))
                    } else {
                        Sleeve(song.thumbnail, song.title, "▶  ${song.artists.joinToString { it.name }}") { playback.play(song) }
                    }
                }
            }
        }
    }
    if (messages.isEmpty()) Text("Say hi, or tap ◎ to send a song.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (picking) {
        SongPicker(state.currentSong) { song ->
            picking = false
            send("", song)
        }
    }
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { picking = !picking }) { Text(if (picking) "✕" else "◎") }
            TextField(
                draft,
                { draft = it.take(500) },
                Modifier.weight(1f),
                placeholder = { Text("Message…") },
                maxLines = 4,
                colors =
                    TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
            )
            if (draft.isNotBlank()) {
                TextButton(
                    onClick = {
                        val text = draft.trim()
                        draft = ""
                        send(text)
                    },
                ) { Text("Send") }
            }
        }
    }
}

@Composable
private fun SongPicker(current: SongItem?, onPick: (SongItem) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    LaunchedEffect(query) {
        results = emptyList()
        if (query.isBlank()) return@LaunchedEffect
        delay(400)
        try {
            results = GlobalYouTubeRepository.instance.search(query).filterIsInstance<SongItem>()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search a song") }, singleLine = true)
    LazyColumn(Modifier.heightIn(max = 240.dp)) {
        items(if (query.isBlank()) listOfNotNull(current) else results) { song -> SongRow(song) { onPick(song) } }
    }
}

@Composable
private fun Avatar(friend: Friend, size: Int) {
    val modifier = Modifier.size(size.dp).clip(CircleShape)
    if (friend.photo.isNullOrBlank()) {
        Surface(modifier, color = MaterialTheme.colorScheme.primaryContainer) {
            Box(contentAlignment = Alignment.Center) { Text(friend.name.take(1).uppercase()) }
        }
    } else {
        AsyncImage(url = friend.photo, modifier = modifier, shape = CircleShape)
    }
}

@Composable
private fun Login(attempt: (suspend () -> Unit) -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val valid = "@" in email && password.length >= 6
    Text("Log in to GlyphTunes", style = MaterialTheme.typography.headlineMedium)
    OutlinedTextField(email, { email = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true)
    OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password (6+)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
    Button(onClick = { attempt { FriendsClient.login(email, password, false) } }, enabled = valid, modifier = Modifier.fillMaxWidth()) { Text("Log in") }
    TextButton(onClick = { attempt { FriendsClient.login(email, password, true) } }, enabled = valid) { Text("Create account") }
}
